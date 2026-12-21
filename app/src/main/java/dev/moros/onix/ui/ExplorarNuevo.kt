package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.ContentPaste
import androidx.compose.material.icons.outlined.GraphicEq
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Mic
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Categoria
import dev.moros.onix.data.Categorias
import dev.moros.onix.data.Franja
import dev.moros.onix.data.ListaYt
import dev.moros.onix.data.ListasYt
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.franjaDe
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.theme.CormorantGaramond
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import java.util.Calendar

/** Sombra del texto que va encima de una foto. */
private val SOMBRA_FOTO = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.55f), Offset(0f, 2f), 14f)

/** Un momento de Explorar: lo que se ve, el título grande, su descripción y el estado de ánimo de YouTube que lo arma. */
internal data class MomentoExplorar(val clave: String, val boton: String, val titulo: String, val descripcion: String, val animo: String, val semillas: List<String> = emptyList()) {
    val categoria: Categoria get() = Categorias.deAnimo(animo)
}

/** "Ahorita" cambia con la hora del día (y los viernes y sábados en la noche, de fiesta). */
internal fun momentoDeAhorita(ahora: Long = System.currentTimeMillis()): MomentoExplorar {
    val dia = Calendar.getInstance().apply { timeInMillis = ahora }.get(Calendar.DAY_OF_WEEK)
    return when (franjaDe(ahora)) {
        Franja.MADRUGADA -> MomentoExplorar("ahorita", "Ahorita", "Para la madrugada", "Calmado, sin sobresaltos", "Relajarse")
        Franja.MANANA -> MomentoExplorar("ahorita", "Ahorita", "Para la mañana", "Para arrancar con buen ánimo", "Para sentirse bien")
        Franja.TARDE -> MomentoExplorar("ahorita", "Ahorita", "Para esta tarde", "Con ritmo, sin cansar", "Energía")
        Franja.NOCHE -> if (dia == Calendar.FRIDAY || dia == Calendar.SATURDAY) {
            MomentoExplorar("ahorita", "Ahorita", "Para esta noche", "Ya es fin de semana", "Fin de semana")
        } else {
            MomentoExplorar("ahorita", "Ahorita", "Para esta noche", "Para bajarle al día", "Relajarse")
        }
    }
}

internal val MOMENTOS_EXPLORAR = listOf(
    MomentoExplorar("energia", "Sin frenos", "Sin frenos", "Ritmo y energía", "Energía"),
    MomentoExplorar("manejar", "Manejar", "Para el camino", "Ventanas abajo, volumen arriba", "Para el camino"),
    MomentoExplorar("fiesta", "Fiesta", "Para la fiesta", "Que nadie se quede sentado", "Fiesta"),
    MomentoExplorar("concentrarse", "Concentrarse", "Para concentrarte", "Sin letras que distraigan", "Concentración"),
    MomentoExplorar("entrenar", "Entrenar", "Para entrenar", "Al 100, sin bajarle", "Ejercicio"),
    MomentoExplorar("llorar", "Para llorar", "Para llorar a gusto", "Desamor y del bueno", "Tristeza"),
    MomentoExplorar("romance", "Romance", "Para dedicar", "Las de mandar por mensaje", "Romance"),
    MomentoExplorar("dormir", "Dormir", "Para dormir", "Suavecito hasta que caigas", "Dormir"),
)

/**
 * El mix de un momento, armado por Foster con TU gusto ([dev.moros.onix.data.Gusto]); YouTube solo pone materia prima.
 * - Mitad tuyas: canciones que te gustan (nunca las que siempre brincas) que ENCAJAN en el momento: salen en las
 *   playlists de ese ánimo (también las buscadas con tus géneros) o su artista sale ahí. En "Ahorita" además cuenta
 *   lo que escuchas a esta hora.
 * - Mitad nuevas: de esas playlists, primero tus artistas, luego los que salen en las radios de tus canciones
 *   ([relacionados]); de artistas que no tienen nada que ver contigo, máximo 1 de cada 4.
 * Máximo 3 por artista (2 de las nuevas). El orden cambia cada día y es el mismo durante el día.
 */
internal data class MixMomento(val canciones: List<dev.moros.onix.data.Recomendacion>)

internal fun artistaPrincipal(a: String): String =
    a.split(",", "&", " y ", " feat", " ft.", " x ").first().trim()

internal fun armarMixMomento(
    perfil: dev.moros.onix.data.Gusto.Perfil,
    material: List<ListaYt>,
    relacionados: Set<String>,
    clave: String,
    franja: dev.moros.onix.data.Franja?,
    cuantas: Int = 40,
    semillas: List<String> = emptyList(),
    descubrimiento: Boolean = false,
): MixMomento? {
    val n = { t: String -> dev.moros.onix.data.normalTexto(t) }
    val k = { c: dev.moros.onix.data.Recomendacion -> dev.moros.onix.data.Gusto.clave(c.titulo, c.artista) }
    val dia = java.time.LocalDate.now().toEpochDay()
    val azar = java.util.Random(dia * 31 + clave.hashCode())
    // La materia prima: canciones de las playlists del momento, sin repetidas ni relleno.
    val pool = LinkedHashMap<String, dev.moros.onix.data.Recomendacion>()
    for (l in material) for (c in l.canciones) {
        if (c.ytId == null || esRelleno(c) || perfil.noTeGusta(c.titulo, c.artista)) continue
        pool.putIfAbsent(k(c), c)
    }
    val enMomento = HashMap<String, Int>()
    for (c in pool.values) { val a = n(artistaPrincipal(c.artista)); if (a.isNotBlank()) enMomento[a] = (enMomento[a] ?: 0) + 1 }


    for (a in semillas) enMomento[n(artistaPrincipal(a))] = 3
    // Tus canciones que encajan.
    val tuyas = perfil.canciones.values.asSequence()
        // "Tuya" de verdad: con corazón, o la escuchaste en 2 días distintos y suma (una que sonó una vez porque Foster
        // te la puso no cuenta: si no, un mix malo se volvía "tus gustos" al día siguiente).
        .filter { (it.favorita || (it.dias >= 2 && it.puntos >= 1.5)) && !it.noTeGusta && perfil.artista(it.artista) > -2.0 }
        .mapNotNull { c ->
            val veces = enMomento[n(artistaPrincipal(c.artista))] ?: 0
            var encaje = when {
                c.clave in pool -> 3.0
                veces > 0 -> 1.0 + minOf(1.0, veces / 3.0)
                else -> 0.0
            }
            if (franja != null) encaje = encaje * 0.5 + c.enFranja(franja) * 3.0 * minOf(1.0, c.reales / 3.0)
            if (encaje <= 0.2) null else c to encaje * maxOf(0.05, 0.5 + dev.moros.onix.data.Gusto.puntuar(perfil, c.titulo, c.artista, dev.moros.onix.data.Gusto.Seccion.EXPLORAR)) * (0.75 + azar.nextDouble() * 0.5)
        }
        .sortedByDescending { it.second }.map { it.first }.toList()
    val porArtista = HashMap<String, Int>()
    fun cabe(artista: String, tope: Int): Boolean {
        val a = n(artistaPrincipal(artista))
        val v = porArtista[a] ?: 0
        if (v >= tope) return false
        porArtista[a] = v + 1
        return true
    }
    val mitad = if (descubrimiento) cuantas / 3 else cuantas / 2
    val deTi = mutableListOf<dev.moros.onix.data.Recomendacion>()
    for (c in tuyas) {
        if (deTi.size >= mitad) break
        if (!cabe(c.artista, 3)) continue
        val r = c.comoRecomendacion()
        if (r.ytId == null && dev.moros.onix.data.CancionesLocalesMix.de(r) == null) {
            // Archivo del celular: se anota para que el mix lo toque con el archivo.
            dev.moros.onix.data.CancionesLocalesMix.anotar(dev.moros.onix.data.Song(c.id, dev.moros.onix.data.songUri(c.id), c.titulo, c.artista, "", c.duracionMs))
        }
        deTi += r
    }
    // Nuevas: de la materia prima, ordenadas por qué tanto se parecen a lo tuyo.
    val yaTuyas = deTi.map(k).toSet()
    val candidatas = pool.values.filter { c ->
        k(c) !in yaTuyas && !perfil.noTeGusta(c.titulo, c.artista) && (perfil.de(c.titulo, c.artista)?.reales ?: 0) < 3 &&
            // Artista nuevo que brincaste 2 veces hace poco: un rato fuera ("¿le atina?").
            !dev.moros.onix.data.Aciertos.enPausa(c.artista)
    }
        .map { c ->
            val a = n(artistaPrincipal(c.artista))
            val afinidad = when {
                perfil.artista(c.artista) > 0 -> 3.0
                a in relacionados -> 2.0
                // Artista que no conoces pero cuyas etiquetas caen en tus núcleos (p. ej. otro de regional mexicano).
                else -> 2.0 * (dev.moros.onix.data.Nucleos.encajeDe(c.artista) ?: 0.0)
            }
            val novedad = if (descubrimiento && perfil.artista(c.artista) <= 0 && afinidad > 0.0) 2.5 else 0.0
            c to novedad + afinidad + dev.moros.onix.data.Gusto.puntuar(perfil, c.titulo, c.artista, dev.moros.onix.data.Gusto.Seccion.EXPLORAR) + azar.nextDouble() * 1.5
        }.sortedByDescending { it.second }
    val nuevas = mutableListOf<dev.moros.onix.data.Recomendacion>()
    // Ajena = artista que no es tuyo ni sale en las radios de tus canciones (antes lo decidía el puntaje con azar y se
    // colaba pop genérico). Pocas: 1 de cada 4 como mucho y nunca más que la mitad de lo que sí es tuyo o afín.
    fun afin(c: dev.moros.onix.data.Recomendacion) = perfil.artista(c.artista) > 0 || n(artistaPrincipal(c.artista)) in relacionados ||
        (dev.moros.onix.data.Nucleos.encajeDe(c.artista) ?: 0.0) >= 0.25
    val afinesHay = candidatas.count { (c, _) -> afin(c) }
    // Cuántas ajenas: además, según qué tanto le ha atinado Foster con lo lejano (×0.5 si lo brincas, ×1.4 si lo aceptas).
    val topeAjenas = limiteSinAfinidad(cuantas, deTi.size + afinesHay,
        dev.moros.onix.data.Aciertos.factor(dev.moros.onix.data.Aciertos.Nivel.LEJANO), perfil.reales < 5)
    var ajenas = 0
    for ((c, _) in candidatas) {
        if (deTi.size + nuevas.size >= cuantas) break
        val ajena = !afin(c)
        if (ajena && ajenas >= topeAjenas) continue
        if (!cabe(c.artista, 2)) continue
        if (ajena) ajenas++
        nuevas += c
    }
    // Una tuya, una nueva (si se acaba un lado, sigue el otro).
    val mix = mutableListOf<dev.moros.onix.data.Recomendacion>()
    val a = deTi.toMutableList()
    val b = nuevas.toMutableList()
    while (a.isNotEmpty() || b.isNotEmpty()) {
        if (a.isNotEmpty() && (mix.size % 2 == 0 || b.isEmpty())) mix += a.removeAt(0) else mix += b.removeAt(0)
    }
    if (mix.isEmpty()) {
        // Sin coincidencias con el historial, conserva el ánimo y limita la tanda de prueba.
        for ((c, _) in candidatas) {
            if (mix.size >= minOf(8, cuantas)) break
            if (cabe(c.artista, 1)) mix += c
        }
    }
    if (mix.isEmpty()) return null
    return MixMomento(mix.distinctBy { it.clave })
}

/**
 * "Fuera de tu radar": de lo que el algoritmo te recomienda (las filas de Recomendaciones, que salen de lo que
 * escuchas), solo artistas que NO tienes ni has escuchado. Una por artista, revueltas por día.
 */
internal fun fueraDeTuRadar(filas: List<dev.moros.onix.data.FilaDescubrir>, conocidos: Set<String>, cuantas: Int = 12): List<dev.moros.onix.data.Recomendacion> {
    val azar = java.util.Random(java.time.LocalDate.now().toEpochDay() * 13 + 5)
    val vistos = HashSet<String>()
    // Primero los que caen en tus núcleos; luego los desconocidos; al final los que se sabe que no tienen que ver.
    return filas.flatMap { it.canciones }.shuffled(azar)
        .sortedByDescending { dev.moros.onix.data.Nucleos.encajeDe(it.artista) ?: 0.15 }
        .filter { c ->
            val a = dev.moros.onix.data.normalTexto(artistaPrincipal(c.artista))
            c.ytId != null && a.isNotBlank() && a !in conocidos && !esRelleno(c) && !dev.moros.onix.data.Aciertos.enPausa(c.artista) && vistos.add(a)
        }.take(cuantas)
}

/**
 * Lo que no es una canción de verdad: "Música relajante para dormir", "30 minutos de lluvia", "Piano 432 Hz", canales
 * tipo "Relax Music" o "Sleep Music". Se cuela en las playlists de momentos de YouTube y no se pone en el mix.
 */
internal fun esRelleno(c: dev.moros.onix.data.Recomendacion): Boolean {
    fun plano(x: String) = java.text.Normalizer.normalize(x, java.text.Normalizer.Form.NFD).replace(Regex("\\p{Mn}+"), "").lowercase()
    val t = plano(c.titulo)
    val a = plano(c.artista)
    val palabras = listOf("musica relajante", "relaxing", "relax music", "sleep music", "musica para dormir", "musica para estudiar",
        "study music", "lofi beats", "white noise", "ruido blanco", "sonidos de", "lluvia para", "rain sounds", "meditacion", "meditation",
        "asmr", "binaural")
    if (palabras.any { it in t }) return true
    if (Regex("""\b\d+\s*(hz\b|(min|minutos|minutes|hora|horas|hour|hours|hrs?)\s+(de|of)\b)""").containsMatchIn(t)) return true
    if (c.titulo.length > 90) return true
    if (Regex("""\b(relax|relaxing|sleep|meditation|study|spa|yoga|lofi|ambient|calm|zen)\b""").containsMatchIn(a) &&
        Regex("""\b(music|musica|sounds|beats)\b""").containsMatchIn(a)) return true
    return false
}

/**
 * "De la comunidad" con cara nuestra: tarjetas altas y angostas (se ven 2 y media), mosaico de 4 portadas de SUS
 * canciones (no la portada de la playlist), nombre, cuántas y play encima del mosaico.
 */
@Composable
internal fun ComunidadExplorar(listas: List<ListaYt>, onAbrir: (ListaYt) -> Unit, onTocar: (ListaYt, Int) -> Unit) {
    androidx.compose.foundation.lazy.LazyRow(
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        items(listas.size, key = { "cm-" + listas[it].id }) { n -> TarjetaComunidadNueva(listas[n], onAbrir, onTocar) }
    }
}

@Composable
private fun TarjetaComunidadNueva(l: ListaYt, onAbrir: (ListaYt) -> Unit, onTocar: (ListaYt, Int) -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val portadas = l.canciones.mapNotNull { it.portada }.distinct().take(4)
    Column(Modifier.width(168.dp).tocableHundido({ onAbrir(l) }, 0.97f)) {
        Box(Modifier.size(168.dp).clip(RoundedCornerShape(16.dp)).background(e.tarjeta)) {
            if (portadas.size >= 4) {
                Column {
                    for (fila in 0..1) Row {
                        for (col in 0..1) {
                            val img = rememberImagenRemota(portadas[fila * 2 + col])
                            ImagenSuave(img, Modifier.size(84.dp))
                        }
                    }
                }
            } else {
                val img = rememberImagenRemota(portadas.firstOrNull() ?: l.portada, grande = true)
                ImagenSuave(img, Modifier.fillMaxSize())
            }
            // Velo abajo para que el play se lea sobre cualquier portada.
            Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0.55f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.45f))))
            Box(
                Modifier.align(Alignment.BottomEnd).padding(8.dp).size(40.dp).clip(CircleShape).background(e.sobreFoto)
                    .tocableHundido({ onTocar(l, 0) }, 0.9f),
                contentAlignment = Alignment.Center,
            ) {
                if (ListasYt.abriendo == l.id) {
                    androidx.compose.material3.CircularProgressIndicator(color = Color(0xFF151417), strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                } else {
                    Icon(Icons.Filled.PlayArrow, "Reproducir", tint = Color(0xFF151417), modifier = Modifier.size(24.dp))
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        OnixText(l.titulo, size = o.text(15), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, maxLines = 2,
            numerosFijos = false, modifier = Modifier.fillMaxWidth())
        val cuantas = l.canciones.size.takeIf { it > 0 } ?: l.total
        OnixText(listOfNotNull(l.autor.takeIf { it.isNotBlank() }, cuantas?.let { "$it canciones" }).joinToString(" · "),
            size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 1, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

/** El buscador cerrado: la barra larga (tocarla lo abre) y los dos círculos, voz y ¿qué suena?. */
@Composable
internal fun BuscadorExplorar(onAbrir: () -> Unit, onDictar: () -> Unit, onReconocer: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Row(
            Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(e.tarjeta.copy(alpha = .62f)).border(1.dp, e.texto.copy(alpha = .18f), RoundedCornerShape(24.dp))
                .clickableSinOnda(onAbrir).padding(horizontal = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(Icons.Outlined.Search, null, tint = e.tenue, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(12.dp))
            OnixText("Canciones, artistas…", size = o.text(15), color = e.tenue, align = TextAlign.Start, maxLines = 1, modifier = Modifier.weight(1f))
        }
        Spacer(Modifier.width(8.dp))
        CirculoBuscador(Icons.Outlined.Mic, "Buscar con la voz", onDictar)
        Spacer(Modifier.width(8.dp))
        CirculoBuscador(Icons.Outlined.GraphicEq, "¿Qué canción suena?", onReconocer)
    }
}

@Composable
private fun CirculoBuscador(icono: ImageVector, descripcion: String, onClick: () -> Unit) {
    val e = Onix.inicio
    Box(
        Modifier.size(48.dp).clip(CircleShape).background(e.tarjeta.copy(alpha = .62f)).border(1.dp, e.texto.copy(alpha = .18f), CircleShape).tocableHundido(onClick, 0.9f),
        contentAlignment = Alignment.Center,
    ) { Icon(icono, descripcion, tint = e.texto, modifier = Modifier.size(20.dp)) }
}

/** Título de sección del Explorar nuevo (como el del Inicio): 20 ExtraBold y, a la derecha, a dónde ir. */
@Composable
internal fun TituloExplorar(texto: String, detalle: String? = null, accion: String? = null, onAccion: (() -> Unit)? = null) {
    val o = Onix.current
    val e = Onix.inicio
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f)) {
            OnixText(texto, size = o.text(20), color = e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp,
                align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            if (detalle != null) {
                OnixText(detalle, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
        }
        if (accion != null && onAccion != null) {
            OnixText(accion, size = o.text(13), color = e.tenue, weight = FontWeight.Bold, modifier = Modifier.clickableSinOnda(onAccion).padding(vertical = 4.dp))
        }
    }
}

/** Tres tonos apagados y cercanos entre sí (para que no se vean "de juguete"), siempre los mismos para un nombre. */
internal fun mezclaDe(nombre: String): List<Color> {
    val base = Math.floorMod(nombre.hashCode(), 360).toFloat()
    return listOf(0f, 28f, -34f).mapIndexed { i, d ->
        Color.hsl((base + d + 360f) % 360f, 0.42f + i * 0.06f, 0.34f - i * 0.03f).copy(alpha = 0.9f)
    }
}

/**
 * El buscador abierto sin nada escrito: las otras formas de buscar (pegar link, voz, ¿qué suena?) y tus búsquedas
 * recientes. Las recientes viven en SharedPreferences "busquedas".
 */
@Composable
internal fun PanelBuscador(
    recientes: List<String>,
    onPegarLink: (() -> Unit)?,
    onDictar: () -> Unit,
    onReconocer: () -> Unit,
    onBuscar: (String) -> Unit,
    onBorrarRecientes: () -> Unit,
) {
    val o = Onix.current
    val e = Onix.inicio
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onPegarLink != null) FormaDeBuscar(Icons.Outlined.ContentPaste, "Pegar link", onPegarLink)
            FormaDeBuscar(Icons.Outlined.Mic, "Con la voz", onDictar)
            FormaDeBuscar(Icons.Outlined.GraphicEq, "¿Qué suena?", onReconocer)
        }
        if (recientes.isNotEmpty()) {
            TituloExplorar("Recientes", accion = "Borrar", onAccion = onBorrarRecientes)
            recientes.forEach { r ->
                Row(
                    Modifier.fillMaxWidth().height(48.dp).clickableSinOnda { onBuscar(r) }.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.History, null, tint = e.tenue, modifier = Modifier.size(20.dp))
                    Spacer(Modifier.width(16.dp))
                    OnixText(r, size = o.text(15), color = e.texto, align = TextAlign.Start, maxLines = 1, numerosFijos = false, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun FormaDeBuscar(icono: ImageVector, texto: String, onClick: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Row(
        Modifier.height(40.dp).clip(RoundedCornerShape(20.dp)).background(e.tarjeta).border(1.dp, e.linea, RoundedCornerShape(20.dp))
            .tocableHundido(onClick, 0.95f).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icono, null, tint = e.texto, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        OnixText(texto, size = o.text(14), color = e.texto, weight = FontWeight.SemiBold, numerosFijos = false)
    }
}

/** Búsquedas recientes (las últimas 8, la más nueva primero). */
internal object RecientesExplorar {
    private const val MAX = 8
    fun leer(context: android.content.Context): List<String> =
        context.getSharedPreferences("busquedas", android.content.Context.MODE_PRIVATE).getString("recientes", null)
            ?.split('\n')?.filter { it.isNotBlank() }.orEmpty()

    fun anotar(context: android.content.Context, texto: String) {
        val t = texto.trim()
        if (t.isEmpty()) return
        val nuevas = (listOf(t) + leer(context).filterNot { it.equals(t, ignoreCase = true) }).take(MAX)
        context.getSharedPreferences("busquedas", android.content.Context.MODE_PRIVATE).edit().putString("recientes", nuevas.joinToString("\n")).apply()
    }

    fun quitar(context: android.content.Context, texto: String) {
        val nuevas = leer(context).filterNot { it.equals(texto, ignoreCase = true) }
        context.getSharedPreferences("busquedas", android.content.Context.MODE_PRIVATE).edit().putString("recientes", nuevas.joinToString("\n")).apply()
    }

    fun borrar(context: android.content.Context) {
        context.getSharedPreferences("busquedas", android.content.Context.MODE_PRIVATE).edit().remove("recientes").apply()
    }
}

/**
 * Tu gusto ([dev.moros.onix.data.Gusto]) calculado de fondo con el registro, lo que tienes, tus favoritas, tus
 * playlists y lo de la bienvenida. Se recalcula cuando cambia alguno.
 */
@Composable
internal fun rememberGusto(registro: List<dev.moros.onix.data.Escucha>?, biblioteca: List<dev.moros.onix.data.Song>): dev.moros.onix.data.Gusto.Perfil {
    val context = androidx.compose.ui.platform.LocalContext.current
    val prefs = remember(context) { dev.moros.onix.data.LibraryPrefs(context) }
    val favoritos by prefs.favorites.collectAsState(initial = emptySet())
    val playlists by dev.moros.onix.data.PlaylistStore.get(context).playlists.collectAsState()
    val bloqueadasVersion = dev.moros.onix.data.NoMeInteresa.version
    return rememberEnFondo("gusto", listOf(registro?.size, biblioteca.size, favoritos, playlists.sumOf { it.canciones.size }, bloqueadasVersion),
        dev.moros.onix.data.Gusto.enMemoria ?: dev.moros.onix.data.Gusto.Perfil.VACIO) {
        dev.moros.onix.data.Gusto.calcular(registro.orEmpty(), biblioteca, favoritos, playlists.flatMap { it.canciones }.toSet(),
            dev.moros.onix.data.GustosArranque.artistas(context), dev.moros.onix.data.NoMeInteresa.claves(context),
            kotlinx.coroutines.runBlocking { dev.moros.onix.data.Acciones.todas(context) })
    }
}

/** La portada de una canción de un mix: la de internet, o la del archivo si es una tuya del celular ("local:<id>"). */
@Composable
internal fun rememberPortadaMix(c: dev.moros.onix.data.Recomendacion): androidx.compose.ui.graphics.ImageBitmap? {
    val local = if (c.ytId == null) c.clave.removePrefix("local:").toLongOrNull() else null
    return if (local != null) dev.moros.onix.data.rememberArtwork(dev.moros.onix.data.songUri(local), 160.dp)
    else rememberImagenRemota(c.portada?.replace("/maxresdefault.", "/mqdefault."))
}
