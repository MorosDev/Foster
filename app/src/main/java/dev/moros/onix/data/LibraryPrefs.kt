package dev.moros.onix.data

import android.content.Context
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import dev.moros.onix.theme.ajustes
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

enum class EstiloLetra(val etiqueta: String) {
    SUAVE("Suave"), PULSO("Pulso"), RESALTAR("Resaltar"), FIJO("Sin animación")
}

enum class LibraryView { LISTA, CUADRICULA }

/** Qué pasa cuando se acaba la cola. */
enum class AlTerminar(val nombre: String, val corto: String) {
    SEGUIR("Seguir con parecidas", "Seguir"),
    REPETIR("Repetir la cola", "Repetir"),
    REPETIR_UNA("Repetir la canción", "Una"),
    DETENER("Detener", "Detener"),
}

/** Cómo pasa de una canción a otra. Hay un solo ajuste: el interruptor de Automix de la cola mueve este mismo. */
enum class EntreCanciones { CORTE, FUNDIDO, AUTOMIX }

/**
 * Lo que queda al mover el interruptor de Automix, que no sabe de fundidos: al apagarlo se regresa a [antes], lo que había
 * cuando se prendió. Sin eso, quien usa Fundido lo perdería por probar Automix una vez.
 */
internal fun EntreCanciones.conAutomix(prendido: Boolean, antes: EntreCanciones?): EntreCanciones = when {
    prendido -> EntreCanciones.AUTOMIX
    this != EntreCanciones.AUTOMIX -> this
    else -> antes?.takeIf { it != EntreCanciones.AUTOMIX } ?: EntreCanciones.CORTE
}

/** Favoritos, forma de ver la biblioteca y comportamiento, guardados entre sesiones. */
class LibraryPrefs(private val context: Context) {
    private val estiloKey = stringPreferencesKey("animacion_letra")
    val estiloLetra = context.ajustes.data.map { prefs ->
        EstiloLetra.entries.firstOrNull { it.name == prefs[estiloKey] } ?: EstiloLetra.PULSO
    }

    suspend fun setEstiloLetra(estilo: EstiloLetra) {
        context.ajustes.edit { it[estiloKey] = estilo.name }
    }

    private val favoritosKey = stringSetPreferencesKey("favoritos")
    private val vistaKey = stringPreferencesKey("vista_biblioteca")
    private val bienvenidaKey = booleanPreferencesKey("bienvenida_vista")
    private val ordenKey = stringPreferencesKey("orden_biblioteca")
    private val whatsappKey = booleanPreferencesKey("incluir_whatsapp")
    private val detenerKey = booleanPreferencesKey("detener_al_cerrar")
    private val ignoradasKey = stringSetPreferencesKey("carpetas_ignoradas")
    private val alTerminarKey = stringPreferencesKey("al_terminar")
    private val fundidoKey = intPreferencesKey("fundido_segundos")

    /** Al acabarse la cola (por defecto: seguir con parecidas). */
    val alTerminar: Flow<AlTerminar> = context.ajustes.data.map { prefs ->
        prefs[alTerminarKey]?.let { runCatching { AlTerminar.valueOf(it) }.getOrNull() } ?: AlTerminar.SEGUIR
    }

    suspend fun setAlTerminar(valor: AlTerminar) {
        context.ajustes.edit { it[alTerminarKey] = valor.name }
    }

    /** Carpetas que dijiste que no quieres como playlist. */
    val carpetasIgnoradas: Flow<Set<String>> = context.ajustes.data.map { it[ignoradasKey].orEmpty() }

    suspend fun ignorarCarpeta(carpeta: String) {
        context.ajustes.edit { it[ignoradasKey] = it[ignoradasKey].orEmpty() + carpeta }
    }

    val welcomeSeen: Flow<Boolean> = context.ajustes.data.map { it[bienvenidaKey] ?: false }

    suspend fun setWelcomeSeen(vista: Boolean = true) {
        context.ajustes.edit { it[bienvenidaKey] = vista }
    }

    val favorites: Flow<Set<Long>> = context.ajustes.data.map { prefs ->
        prefs[favoritosKey].orEmpty().mapNotNull { it.toLongOrNull() }.toSet()
    }

    val view: Flow<LibraryView> = context.ajustes.data.map { prefs ->
        prefs[vistaKey]?.let { runCatching { LibraryView.valueOf(it) }.getOrNull() } ?: LibraryView.LISTA
    }

    val orden: Flow<Orden> = context.ajustes.data.map { prefs ->
        prefs[ordenKey]?.let { runCatching { Orden.valueOf(it) }.getOrNull() } ?: Orden.TITULO
    }

    /** Mostrar notas de voz y audios de WhatsApp en la biblioteca (por defecto no). */
    val incluirWhatsApp: Flow<Boolean> = context.ajustes.data.map { it[whatsappKey] ?: false }

    /** Fundido entre canciones, en segundos (0 = sin fundido). Lo aplica el servicio de reproducción. */
    val fundido: Flow<Int> = context.ajustes.data.map { it[fundidoKey] ?: 0 }

    suspend fun setFundido(segundos: Int) {
        context.ajustes.edit { it[fundidoKey] = segundos }
    }

    private val entreKey = stringPreferencesKey("entre_canciones")
    private val antesDeAutomixKey = stringPreferencesKey("entre_canciones_antes")

    /** Sin elegir todavía: lo que dijera el fundido de antes (con segundos = Fundido). */
    private fun entreDe(p: Preferences): EntreCanciones =
        EntreCanciones.entries.firstOrNull { it.name == p[entreKey] }
            ?: if ((p[fundidoKey] ?: 0) > 0) EntreCanciones.FUNDIDO else EntreCanciones.CORTE

    val entreCanciones: Flow<EntreCanciones> = context.ajustes.data.map(::entreDe)

    suspend fun setEntreCanciones(modo: EntreCanciones) {
        context.ajustes.edit { p -> ponerEntre(p, modo) }
    }

    /** El interruptor de Automix de la cola. */
    suspend fun setAutomix(prendido: Boolean) {
        context.ajustes.edit { p ->
            ponerEntre(p, entreDe(p).conAutomix(prendido, EntreCanciones.entries.firstOrNull { it.name == p[antesDeAutomixKey] }))
        }
    }

    private fun ponerEntre(p: MutablePreferences, modo: EntreCanciones) {
        val hoy = entreDe(p)
        if (modo == EntreCanciones.AUTOMIX && hoy != EntreCanciones.AUTOMIX) p[antesDeAutomixKey] = hoy.name
        p[entreKey] = modo.name
    }

    /** Los segundos del fundido aunque ahora no se use (para no perderlos al cambiar a Corte y regresar). */
    val segundosFundido: Flow<Int> = context.ajustes.data.map { (it[fundidoKey] ?: 0).takeIf { s -> s > 0 } ?: 3 }

    /** El fundido que de verdad se aplica: solo con "Fundido" elegido. */
    val fundidoEfectivo: Flow<Int> = context.ajustes.data.map { p ->
        val modo = EntreCanciones.entries.firstOrNull { it.name == p[entreKey] }
        val seg = p[fundidoKey] ?: 0
        when (modo) {
            null -> seg
            EntreCanciones.FUNDIDO -> seg.takeIf { it > 0 } ?: 3
            else -> 0
        }
    }

    /** Al quitar Foster de recientes: detener la música (true) o seguir sonando (false). */
    val detenerAlCerrar: Flow<Boolean> = context.ajustes.data.map { it[detenerKey] ?: false }

    /** Marca o desmarca (valor fijo, no "alternar": si tocas rápido varias veces, gana el último toque). */
    suspend fun setFavorite(id: Long, favorita: Boolean) {
        context.ajustes.edit { prefs ->
            val actual = prefs[favoritosKey].orEmpty()
            val clave = id.toString()
            if ((clave in actual) != favorita) Acciones.anotar(context, if (favorita) Acciones.FAVORITA else Acciones.QUITAR_FAVORITA, id)
            prefs[favoritosKey] = if (favorita) actual + clave else actual - clave
        }
        if (favorita) RecientesBib.favorita(context, id)
    }

    suspend fun toggleFavorite(id: Long) {
        context.ajustes.edit { prefs ->
            val actual = prefs[favoritosKey].orEmpty()
            val clave = id.toString()
            if (clave !in actual) RecientesBib.favorita(context, id)
            Acciones.anotar(context, if (clave in actual) Acciones.QUITAR_FAVORITA else Acciones.FAVORITA, id)
            prefs[favoritosKey] = if (clave in actual) actual - clave else actual + clave
        }
    }

    /** Suma favoritos (al importar un respaldo); no quita los que ya tienes. */
    suspend fun agregarFavoritos(ids: Collection<Long>) {
        if (ids.isEmpty()) return
        context.ajustes.edit { prefs -> prefs[favoritosKey] = prefs[favoritosKey].orEmpty() + ids.map { it.toString() } }
    }

    suspend fun setView(view: LibraryView) {
        context.ajustes.edit { it[vistaKey] = view.name }
    }

    suspend fun setOrden(orden: Orden) {
        context.ajustes.edit { it[ordenKey] = orden.name }
    }

    suspend fun setIncluirWhatsApp(valor: Boolean) {
        context.ajustes.edit { it[whatsappKey] = valor }
    }

    suspend fun setDetenerAlCerrar(valor: Boolean) {
        context.ajustes.edit { it[detenerKey] = valor }
    }
}
