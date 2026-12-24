package dev.moros.onix.playback

import android.content.Context
import android.media.MediaDataSource
import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import dev.moros.onix.data.Remotas
import java.io.File

/**
 * De dónde lee el reproductor cada canción:
 * - Tus archivos: directo, como siempre (sin caché: ya están en el celular).
 * - Las de internet ("onixyt://<id>"): pasan por una caché de [LIMITE] en la app. Lo que ya sonó se lee de ahí
 *   (no gasta datos si la repites); lo que falta se pide a YouTube con el link que saca yt-dlp justo antes
 *   ([Remotas.enlace]) y sus cabeceras. Cuando la caché se llena, se borra lo que hace más tiempo no suena.
 *   No es "guardar sin conexión": no se elige qué guardar y puede borrarse en cualquier momento.
 */
@UnstableApi
object Fuentes {
    const val LIMITE = 400L * 1024 * 1024

    @Volatile private var cache: SimpleCache? = null

    /** Una sola caché por proceso (la carpeta no se puede abrir dos veces). */
    private fun cache(context: Context): SimpleCache = cache ?: synchronized(this) {
        cache ?: SimpleCache(
            File(context.cacheDir, "streaming"),
            LeastRecentlyUsedCacheEvictor(LIMITE),
            StandaloneDatabaseProvider(context),
        ).also { cache = it }
    }

    fun liberar() = synchronized(this) {
        runCatching { cache?.release() }
        cache = null
    }

    /** Cuánto ocupa la caché ahora, en bytes (si no está abierta, lo que pesa su carpeta). */
    fun ocupado(context: Context? = null): Long = runCatching {
        cache?.cacheSpace ?: context?.let { c -> File(c.cacheDir, "streaming").walkBottomUp().filter { it.isFile }.sumOf { it.length() } } ?: 0L
    }.getOrDefault(0L)

    /** Borra lo guardado de las canciones de internet (se vuelve a bajar si las escuchas otra vez). */
    fun borrar(context: Context) = synchronized(this) {
        runCatching {
            val c = cache(context.applicationContext)
            c.keys.toList().forEach { clave -> runCatching { c.removeResource(clave) } }
        }
    }

    private fun clave(ytId: String) = "yt:$ytId"

    /**
     * Las de internet: primero la caché; lo que falta, con el link de [Remotas.enlace]. El colchón pide sin
     * [anotarFallo] para que un fallo de fondo no haga que el reproductor se rinda después con esa canción.
     */
    private fun deInternet(app: Context, http: DataSource.Factory, anotarFallo: () -> Boolean): CacheDataSource.Factory {
        val conLink = ResolvingDataSource.Factory(http) { spec ->
            val ytId = spec.uri.host
            if (ytId == null) {
                spec
            } else {
                val e = Remotas.enlace(app, ytId, anotarFallo())
                spec.withUri(Uri.parse(e.url)).let { if (e.cabeceras.isEmpty()) it else it.withAdditionalHeaders(e.cabeceras) }
            }
        }
        return CacheDataSource.Factory()
            .setCache(cache(app))
            .setUpstreamDataSourceFactory(conLink)
            // La misma canción siempre se guarda con la misma clave (el link de YouTube cambia cada vez).
            .setCacheKeyFactory { spec -> "yt:" + (spec.uri.host ?: spec.uri.toString()) }
            .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
    }

    fun fabrica(context: Context, enPrimerPlano: () -> Boolean = { true }): DataSource.Factory {
        val app = context.applicationContext
        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true)
        val locales = DefaultDataSource.Factory(app, http)
        val remotas = deInternet(app, http, enPrimerPlano)
        // Modo video: "onixvid://<id>/v" = la imagen, "/a" = el sonido del video (sin caché: solo con internet).
        val videos = ResolvingDataSource.Factory(http) { spec ->
            val id = spec.uri.host
            if (id == null) {
                spec
            } else {
                val e = dev.moros.onix.data.Videos.enlace(app, id, spec.uri.path?.trim('/') ?: "v")
                spec.withUri(Uri.parse(e.url)).let { if (e.cabeceras.isEmpty()) it else it.withAdditionalHeaders(e.cabeceras) }
            }
        }
        return DataSource.Factory {
            PorTipo(locales.createDataSource(), remotas.createDataSource(), videos.createDataSource())
        }
    }

    /** Para bajar una canción completa a la caché (el colchón). */
    fun paraColchon(context: Context): CacheDataSource {
        val app = context.applicationContext
        return deInternet(app, DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true), anotarFallo = { false }).createDataSource()
    }

    /**
     * Los primeros [bytes] de una canción de internet, en memoria. No pasan por la caché: si al sonar el link fuera de otra calidad, se
     * juntarían pedazos de dos archivos distintos. El link sí se queda guardado y es el que usa el reproductor. null = no se pudo.
     */
    internal fun principio(context: Context, ytId: String, bytes: Int): ByteArray? {
        val e = Remotas.enlace(context.applicationContext, ytId, anotarFallo = false)
        val http = DefaultHttpDataSource.Factory().setAllowCrossProtocolRedirects(true).createDataSource()
        try {
            http.open(DataSpec.Builder().setUri(Uri.parse(e.url)).setHttpRequestHeaders(e.cabeceras).setLength(bytes.toLong()).build())
            val datos = ByteArray(bytes)
            var van = 0
            while (van < bytes) {
                val n = http.read(datos, van, bytes - van)
                if (n < 0) break
                van += n
            }
            return if (van == bytes) datos else datos.copyOf(van).takeIf { van > 0 }
        } catch (falla: androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) {
            // Mejor saberlo ahora: el reproductor pedirá otro link en vez de tropezarse con este.
            Remotas.rechazadoAlSonar(context.applicationContext, ytId)
            return null
        } finally {
            runCatching { http.close() }
        }
    }

    /** El analizador solo puede leer los bytes ya guardados por el reproductor o el colchón. */
    internal fun cacheParaAutomix(context: Context, uri: Uri, completo: Boolean): MediaDataSource? {
        val id = uri.host ?: return null
        val c = cache(context.applicationContext)
        val key = clave(id)
        val largo = androidx.media3.datasource.cache.ContentMetadata.getContentLength(c.getContentMetadata(key))
        val disponibles = c.getCachedLength(key, 0L, Long.MAX_VALUE)
        if (!cacheSuficienteAutomix(disponibles, largo, completo)) return null
        val fuente = CacheDataSource.Factory()
            .setCache(c)
            .setCacheWriteDataSinkFactory(null)
            .createDataSource()
        val solicitud = DataSpec.Builder().setUri(uri).setKey(key).setLength(disponibles).build()
        return object : MediaDataSource() {
            private var siguiente = -1L

            override fun getSize() = disponibles

            @Synchronized
            override fun readAt(position: Long, buffer: ByteArray, offset: Int, size: Int): Int {
                if (size == 0) return 0
                if (position !in 0L until disponibles) return -1
                if (position != siguiente) {
                    close()
                    fuente.open(solicitud.subrange(position))
                    siguiente = position
                }
                val leidos = fuente.read(buffer, offset, minOf(size.toLong(), disponibles - position).toInt())
                if (leidos > 0) siguiente += leidos
                return leidos
            }

            @Synchronized
            override fun close() {
                siguiente = -1L
                fuente.close()
            }
        }
    }

    /** ¿Está la canción entera en la caché? (entonces suena sin internet). */
    fun completa(context: Context, ytId: String): Boolean = !Remotas.esSoundCloud(ytId) && runCatching {
        val c = cache(context.applicationContext)
        val largo = androidx.media3.datasource.cache.ContentMetadata.getContentLength(c.getContentMetadata(clave(ytId)))
        largo > 0 && c.isCached(clave(ytId), 0, largo)
    }.getOrDefault(false)

    /** Quita una canción de la caché. */
    fun quitar(context: Context, ytId: String) {
        runCatching { cache(context.applicationContext).removeResource(clave(ytId)) }
    }

    /** Elige al abrir: las de internet por la caché, tus archivos directo. */
    private class PorTipo(
        private val local: DataSource,
        private val remota: DataSource,
        private val video: DataSource,
    ) : DataSource {
        private var actual: DataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            local.addTransferListener(transferListener)
            remota.addTransferListener(transferListener)
            video.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val fuente = when (dataSpec.uri.scheme) {
                Remotas.ESQUEMA -> remota
                dev.moros.onix.data.Videos.ESQUEMA -> video
                else -> local
            }
            actual = fuente
            return fuente.open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            requireNotNull(actual).read(buffer, offset, length)

        override fun getUri(): Uri? = actual?.uri

        override fun getResponseHeaders(): Map<String, List<String>> = actual?.responseHeaders ?: emptyMap()

        override fun close() {
            try {
                actual?.close()
            } finally {
                actual = null
            }
        }
    }
}

// Para buscar el final necesitamos conocer la longitud y tener el archivo sin huecos.
internal fun cacheSuficienteAutomix(disponibles: Long, largo: Long, completo: Boolean) =
    if (completo) largo > 0 && disponibles >= largo else inicioEnCacheSuficiente(disponibles, largo)

// Un prefijo de 512 KiB cubre diez segundos incluso a 320 kbps. Se verifica también el PCM real.
internal fun inicioEnCacheSuficiente(disponibles: Long, largo: Long): Boolean =
    disponibles >= 512L * 1024L || (largo > 0 && disponibles >= largo)
