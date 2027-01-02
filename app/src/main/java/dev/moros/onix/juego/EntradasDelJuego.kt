package dev.moros.onix.juego

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Servicio
import dev.moros.onix.data.Song
import dev.moros.onix.data.TopMexico
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.normalTexto
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.theme.Diseno
import dev.moros.onix.theme.DisenoElegido
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.SOBRE_VINO
import dev.moros.onix.theme.VINO_DE_FOSTER
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.tintasDeInicio
import dev.moros.onix.ui.Conexion
import dev.moros.onix.ui.EncabezadoExplorar
import dev.moros.onix.ui.ImagenSuave
import dev.moros.onix.ui.LocalHojaDeInicio
import dev.moros.onix.ui.OnixSheet
import dev.moros.onix.ui.OnixText
import dev.moros.onix.ui.PortadaPlana
import dev.moros.onix.ui.TituloInicio
import dev.moros.onix.ui.esquinaInicio
import dev.moros.onix.ui.formaPortada
import dev.moros.onix.ui.orillaInicio
import dev.moros.onix.ui.tarjetaDeInicio
import dev.moros.onix.ui.tituloDeCartel
import dev.moros.onix.ui.tocableHundido
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

// ── En el Inicio: la de hoy ──

/** Las cinco de hoy tapadas; las que ya jugaste se van destapando con sus puntos. */
@Composable
internal fun AdivinaLaDeHoy(p: Partida, racha: Int, porId: Map<Long, Song>, onJugar: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    TituloInicio(Juego.NOMBRE)
    Column(Modifier.padding(horizontal = orillaInicio()).fillMaxWidth().tarjetaDeInicio(esquinaInicio(24.dp)).tocableHundido(onJugar, 0.98f).padding(16.dp)) {
        val jugadas = p.rondas.count { it.fin }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            p.preguntas.forEachIndexed { i, q ->
                val r = p.rondas.getOrNull(i)?.takeIf { it.fin }
                val song = remember(q, r != null) { if (r != null) Juego.cancion(q.cancion, porId) else null }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    val forma = esquinaInicio(12.dp)
                    if (song != null) PortadaPlana(song, 72.dp, Modifier.fillMaxWidth().aspectRatio(1f).clip(forma)) else FundaTapada(forma, Modifier.fillMaxWidth().aspectRatio(1f))
                    if (jugadas > 0) {
                        Spacer(Modifier.height(8.dp))
                        Rayitas(r?.puntos ?: 0, e.texto, alto = 12.dp, ancho = 4.dp)
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                val (titulo, abajo) = when {
                    p.acabo -> "${p.puntos} de ${p.total}" to if (racha > 1) "$racha días seguidos" else CuentasDelJuego.comoTeFue(p.puntos, p.total)
                    jugadas > 0 -> "Llevas ${p.puntos} ${if (p.puntos == 1) "punto" else "puntos"}" to "Te ${if (p.preguntas.size - jugadas == 1) "falta una" else "faltan ${p.preguntas.size - jugadas}"}"
                    else -> "Cinco de las tuyas" to if (racha > 1) "Llevas $racha días seguidos" else "Suena un segundo y escoges cuál es"
                }
                OnixText(titulo, size = o.text(16), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, maxLines = 2, alto = 1.2.em, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(4.dp))
                OnixText(abajo, size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
            Spacer(Modifier.width(16.dp))
            // En Foster el vino es lo que se aprieta; en los demás temas ese color sería ajeno a la pantalla.
            val (fondo, letra) = if (LocalHojaDeInicio.current != null) VINO_DE_FOSTER to SOBRE_VINO else e.texto to e.fondo
            Box(Modifier.heightIn(min = 48.dp).clip(CircleShape).background(fondo).padding(horizontal = 24.dp), contentAlignment = Alignment.Center) {
                OnixText(if (p.acabo) "Otras cinco" else if (p.empezo) "Seguir" else "Jugar", size = o.text(15), color = letra, weight = FontWeight.Bold, numerosFijos = false)
            }
        }
    }
}

// ── En Explorar: las que quieras ──

/** Un artista de los que se pueden escoger, con una portada suya. */
private class DeQuien(val nombre: String, val portada: Song)

/** Los artistas de [tuyas], el que más oyes primero. Sin internet, solo los que alcanzan con lo que hay en el celular. */
private fun deQuienes(tuyas: List<Song>, conRed: Boolean): List<DeQuien> =
    tuyas.withIndex().groupBy { normalTexto(artistaPrincipal(it.value.artist)) }.values
        .filter { it.size >= if (conRed) 2 else Juego.DE_UN_ARTISTA }
        .sortedByDescending { l -> l.sumOf { 1.0 / (10 + it.index) } }
        .take(40).map { l -> DeQuien(artistaPrincipal(l.first().value.artist), l.first().value) }

/** Cuatro maneras de jugar. [tuyas] = tu música, la que más oyes primero. */
@Composable
internal fun AdivinaEnExplorar(tuyas: List<Song>, porId: Map<Long, Song>, onJugar: (String) -> Unit, onOir: (Song) -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { Juego.cargar(context) }
    val conRed = !Conexion.soloLocal && Servicio.YOUTUBE.activo
    val artistas by produceState(emptyList<DeQuien>(), tuyas, conRed) { value = withContext(Dispatchers.Default) { deQuienes(tuyas, conRed) } }
    if (tuyas.size < PARA_JUGAR && !conRed) return
    var escoge by remember { mutableStateOf<String?>(null) }
    EncabezadoExplorar(Juego.NOMBRE, "Suena un segundo y escoges cuál es")
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        val maneras = buildList<@Composable (Modifier) -> Unit> {
            if (tuyas.size >= PARA_JUGAR) add { m ->
                Manera("Tu música", mejorDe(Juego.TUYA) ?: "Cinco de las tuyas", null, m, { onJugar(Juego.TUYA) }) { Asomada { PortadaPlana(tuyas.first(), 88.dp, it) } }
            }
            if (artistas.isNotEmpty()) add { m ->
                Manera("Un artista", mejorDe(Juego.ARTISTA) ?: "De los que más oyes", 262f, m, { escoge = Juego.ARTISTA }) {
                    PortadaPlana(artistas.first().portada, 88.dp, Modifier.align(Alignment.TopEnd).offset(x = 16.dp, y = (-16).dp).size(88.dp).clip(CircleShape))
                }
            }
            if (conRed) {
                add { m -> Manera("Una época", mejorDe(Juego.EPOCA) ?: "De los 60 a los 2010", 158f, m, { escoge = Juego.EPOCA }) { Enorme("80") } }
                add { m ->
                    val primera = TopMexico.clasificacion?.lista?.canciones?.firstOrNull()?.portada
                    Manera("México", mejorDe(Juego.MEXICO) ?: "Lo más oído ahorita", 46f, m, { onJugar(Juego.MEXICO) }) {
                        if (primera == null) Enorme("#1") else Asomada { Box(it) { ImagenSuave(rememberImagenRemota(primera), Modifier.fillMaxSize()) } }
                    }
                }
            }
        }
        maneras.chunked(2).forEach { dos ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) { dos.forEach { it(Modifier.weight(1f)) } }
        }
        Juego.guardado?.let { CuentasDelJuego.laQueSeResiste(it.marcas.values) }?.let { m ->
            val song = remember(m) { Juego.cancion(m.cancion, porId) }
            if (song != null) SeResiste(song, m.fallas) { onOir(song) }
        }
    }
    when (escoge) {
        Juego.ARTISTA -> OnixSheet({ escoge = null }) { EscogeArtista(artistas) { escoge = null; onJugar("${Juego.ARTISTA}:$it") } }
        Juego.EPOCA -> OnixSheet({ escoge = null }) { EscogeEpoca { escoge = null; onJugar("${Juego.EPOCA}:${it.clave}") } }
    }
}

@Composable
private fun mejorDe(modo: String): String? = Juego.mejor(modo)?.let { "Tu mejor: $it de ${POR_PARTIDA * TRAMOS.size}" }

/** Una manera de jugar, del color de [tono] (null = el vino de Foster). En Disco, el color lo pone la canción que suena. */
@Composable
private fun Manera(nombre: String, abajo: String, tono: Float?, modifier: Modifier, onClick: () -> Unit, arte: @Composable BoxScope.() -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val fondo = remember(e, tono, DisenoElegido.diseno) {
        if (DisenoElegido.diseno == Diseno.DISCO) e.tarjeta else tintasDeInicio(tono?.let { Color.hsl(it, 0.62f, 0.5f) } ?: VINO_DE_FOSTER, e.oscuro, viva = true).cabeza
    }
    Box(modifier.height(136.dp).tocableHundido(onClick, 0.96f).clip(formaPortada(20.dp)).background(fondo)) {
        arte()
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            OnixText(nombre, size = o.text(18), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.3).sp, align = TextAlign.Start, numerosFijos = false)
            Spacer(Modifier.height(4.dp))
            OnixText(abajo, size = o.text(13), color = e.texto.copy(alpha = 0.78f), align = TextAlign.Start, numerosFijos = false)
        }
    }
}

/** Una portada que se sale por la esquina de arriba. */
@Composable
private fun BoxScope.Asomada(portada: @Composable (Modifier) -> Unit) {
    portada(Modifier.align(Alignment.TopEnd).offset(x = 16.dp, y = (-16).dp).size(88.dp).graphicsLayer { rotationZ = 12f; shadowElevation = 8.dp.toPx(); shape = RoundedCornerShape(8.dp); clip = true })
}

@Composable
private fun BoxScope.Enorme(texto: String) {
    OnixText(texto, size = 88.sp, color = Onix.inicio.texto.copy(alpha = 0.2f), weight = FontWeight.ExtraBold, letterSpacing = (-4).sp, alto = 1.em, numerosFijos = false,
        modifier = Modifier.align(Alignment.TopEnd).offset(x = if (texto.length > 1 && texto[0] == '#') (-4).dp else 8.dp, y = (-16).dp).semantics { contentDescription = "" })
}

/** La que llevas varias veces sin adivinar: tocarla la pone completa, para que ya no se te vaya. */
@Composable
private fun SeResiste(song: Song, fallas: Int, onOir: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).tocableHundido(onOir, 0.98f).tarjetaDeInicio(formaPortada(20.dp)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
        PortadaPlana(song, 48.dp, Modifier.size(48.dp).clip(formaPortada(8.dp)))
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            OnixText("La que se te resiste", size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            OnixText(tituloDeCartel(song.title), size = o.text(15), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
        Spacer(Modifier.width(12.dp))
        OnixText("$fallas veces", size = o.text(13), color = e.tenue, numerosFijos = false)
    }
}

@Composable
private fun EscogeArtista(artistas: List<DeQuien>, onEscoge: (String) -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    OnixText("¿De quién?", size = o.text(22), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp))
    LazyColumn(Modifier.fillMaxWidth().heightIn(max = 480.dp)) {
        items(artistas, key = { it.nombre }) { a ->
            Row(Modifier.fillMaxWidth().heightIn(min = 64.dp).tocableHundido({ onEscoge(a.nombre) }, 0.98f), verticalAlignment = Alignment.CenterVertically) {
                PortadaPlana(a.portada, 48.dp, Modifier.size(48.dp).clip(CircleShape))
                Spacer(Modifier.width(12.dp))
                OnixText(a.nombre, size = o.text(16), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
                Icon(Icons.Outlined.ChevronRight, null, tint = e.tenue, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
private fun EscogeEpoca(onEscoge: (Epoca) -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    OnixText("¿De cuándo?", size = o.text(22), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth().padding(bottom = 16.dp))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Epoca.entries.chunked(2).forEach { dos ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                dos.forEach { q ->
                    Box(Modifier.weight(1f).heightIn(min = 72.dp).tocableHundido({ onEscoge(q) }, 0.96f).background(e.grupoHoja, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) {
                        OnixText(q.nombre, size = o.text(18), color = e.texto, weight = FontWeight.Bold, numerosFijos = false)
                    }
                }
            }
        }
    }
}
