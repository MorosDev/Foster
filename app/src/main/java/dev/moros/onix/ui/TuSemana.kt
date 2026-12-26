package dev.moros.onix.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.Song
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import java.util.Calendar
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Un pedazo de lo que has oído: siete días o un mes. */
internal class Tramo(
    val ms: Long, /** Las que sonaron de verdad y cuántas de ellas nunca habías oído. */ val canciones: Int, val nuevas: Int,
    /** "Del 19 al 25 de diciembre". */
    val fechas: String,
    val artista: String?, val artistaMs: Long, val artistaCancion: Song?,
    val dias: List<DiaDeTramo>,
    /** Hay algo más atrás. */
    val hayAntes: Boolean,
)

/** [nombre] = lo que va debajo de su barra: la inicial del día o el número; vacío si no cabe. */
internal class DiaDeTramo(val nombre: String, val ms: Long, val hoy: Boolean)

private val INICIALES = arrayOf("D", "L", "M", "M", "J", "V", "S")

private fun Calendar.alAmanecer() = apply { set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }

/**
 * Los siete días que terminan hoy o el mes en que vas; con [atras], los de antes. Las cuentas van por día del calendario y no de 24 en 24 horas: el día que cambia el
 * horario mide otra cosa.
 */
internal fun tramoDe(r: List<Escucha>, porId: Map<Long, Song>, mes: Boolean, atras: Int = 0, ahora: Long = System.currentTimeMillis()): Tramo {
    val hoy = Calendar.getInstance().apply { timeInMillis = ahora }.alAmanecer()
    val desde = hoy.clone() as Calendar
    val fin: Calendar
    if (mes) {
        desde.set(Calendar.DAY_OF_MONTH, 1)
        desde.add(Calendar.MONTH, -atras)
        fin = (desde.clone() as Calendar).apply { add(Calendar.MONTH, 1) }
    } else {
        desde.add(Calendar.DAY_OF_YEAR, -6 - 7 * atras)
        fin = (desde.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, 7) }
    }
    // En el mes en que vas, los días que faltan también tienen su lugar: si no, las barras cambiarían de ancho cada mañana.
    val orillas = ArrayList<Long>()
    val c = desde.clone() as Calendar
    while (c < fin) { orillas += c.timeInMillis; c.add(Calendar.DAY_OF_YEAR, 1) }
    val a = desde.timeInMillis
    val z = fin.timeInMillis
    val suyas = r.filter { it.inicio in a until z }
    val porDia = LongArray(orillas.size)
    suyas.forEach { e -> orillas.binarySearch(e.inicio).let { if (it >= 0) it else -it - 2 }.let { if (it in porDia.indices) porDia[it] += e.escuchadoMs } }
    val antes = HashSet<Long>()
    r.forEach { if (it.inicio < a) antes += it.id }
    val del = suyas.filter { it.artista.isNotBlank() }.groupBy { artistaPrincipal(it.artista) }.maxByOrNull { (_, l) -> l.sumOf { it.escuchadoMs } }
    val ultimo = if (mes && atras == 0) hoy else (fin.clone() as Calendar).apply { add(Calendar.DAY_OF_YEAR, -1) }
    return Tramo(
        ms = suyas.sumOf { it.escuchadoMs },
        canciones = suyas.count { it.completa || it.escuchadoMs >= 30_000 },
        nuevas = suyas.map { it.id }.distinct().count { it !in antes },
        fechas = entreDias(desde, ultimo, hoy.get(Calendar.YEAR)),
        artista = del?.key, artistaMs = del?.value?.sumOf { it.escuchadoMs } ?: 0L,
        artistaCancion = del?.value?.groupingBy { it.id }?.eachCount()?.maxByOrNull { it.value }?.key?.let { porId[it] },
        dias = orillas.mapIndexed { i, t ->
            val nombre = if (!mes) INICIALES[Calendar.getInstance().apply { timeInMillis = t }.get(Calendar.DAY_OF_WEEK) - 1] else if (i % 7 == 0) "${i + 1}" else ""
            DiaDeTramo(nombre, porDia[i], t == hoy.timeInMillis)
        },
        hayAntes = antes.isNotEmpty(),
    )
}

/** "Del 19 al 25 de diciembre", "Del 28 de noviembre al 4 de diciembre"; el año solo si no es este. */
private fun entreDias(a: Calendar, b: Calendar, esteAnio: Int): String {
    val es = Locale("es", "MX")
    fun mes(c: Calendar) = c.getDisplayName(Calendar.MONTH, Calendar.LONG, es).orEmpty().lowercase()
    val primero = "${a.get(Calendar.DAY_OF_MONTH)}" + if (a.get(Calendar.MONTH) != b.get(Calendar.MONTH)) " de ${mes(a)}" else ""
    val anio = if (b.get(Calendar.YEAR) != esteAnio) " de ${b.get(Calendar.YEAR)}" else ""
    if (a == b) return "El ${b.get(Calendar.DAY_OF_MONTH)} de ${mes(b)}$anio"
    return "Del $primero al ${b.get(Calendar.DAY_OF_MONTH)} de ${mes(b)}$anio"
}

/** «24.9 h», «42 min». */
internal fun horasDe(ms: Long): String = if (ms < 3_600_000L) "${ms / 60_000} min" else String.format(Locale("es", "MX"), "%.1f h", ms / 3_600_000f)

/** «2 h 37 min». */
internal fun duracionHumana(ms: Long): String {
    val min = ms / 60_000
    return if (min < 60) "$min min" else if (min % 60 == 0L) "${min / 60} h" else "${min / 60} h ${min % 60} min"
}

private fun cuentaDe(t: Tramo): String = when {
    t.canciones == 0 -> "Sin escuchas en estos días"
    t.nuevas == 0 -> cuantas(t.canciones)
    else -> "${cuantas(t.canciones)}, ${t.nuevas} ${if (t.nuevas == 1) "nueva" else "nuevas"}"
}

/** «Tu semana» y «Tu mes» en el mismo lugar: horas, canciones, las barras por día y tu artista. Las flechas van a los de antes. */
@Composable
internal fun TuSemana(registro: List<Escucha>, porId: Map<Long, Song>, primero: Tramo, onArtista: (String) -> Unit, onVerTodo: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    var mes by rememberSaveable { mutableStateOf(false) }
    var atras by rememberSaveable { mutableIntStateOf(0) }
    val t by produceState(primero, registro, porId, mes, atras) {
        value = if (!mes && atras == 0) primero else withContext(Dispatchers.Default) { tramoDe(registro, porId, mes, atras) }
    }
    TituloInicio(if (mes) "Tu mes" else "Tu semana", alLado = { SemanaOMes(mes) { mes = it; atras = 0 } })
    Column(Modifier.padding(horizontal = orillaInicio()).fillMaxWidth().tarjetaDeInicio(esquinaInicio(16.dp)).animateContentSize(tween(240)).padding(16.dp)) {
        Row {
            Column(Modifier.weight(1f)) {
                OnixText(horasDe(t.ms), size = o.text(32), color = e.texto, weight = FontWeight.Bold, letterSpacing = (-0.8).sp, align = TextAlign.Start, numerosFijos = false, alto = 1.1.em)
                Spacer(Modifier.height(4.dp))
                OnixText(t.fechas, size = o.text(13), color = e.tenue, maxLines = 2, align = TextAlign.Start, numerosFijos = false)
                Spacer(Modifier.height(4.dp))
                OnixText(cuentaDe(t), size = o.text(13), color = e.texto, weight = FontWeight.SemiBold, maxLines = 2, align = TextAlign.Start, numerosFijos = false)
            }
            Flecha(IconosBib.atras, "Los de antes", t.hayAntes) { atras++ }
            Flecha(IconosBib.adelante, "Los que siguen", atras > 0) { atras-- }
        }
        Barras(t, mes)
        t.artista?.let { a ->
            Spacer(Modifier.height(16.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(e.linea.copy(alpha = e.linea.alpha * 0.6f)))
            Row(Modifier.fillMaxWidth().tocableHundido({ onArtista(a) }, 0.98f).padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                key(a) { CaraArtista(a, t.artistaCancion, Modifier.size(48.dp)) }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    OnixText(if (mes) "Tu artista del mes" else "Tu artista de la semana", size = o.text(12), color = e.tenue, align = TextAlign.Start, numerosFijos = false)
                    OnixText(a, size = o.text(15), color = e.texto, weight = FontWeight.Bold, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                }
                Spacer(Modifier.width(12.dp))
                OnixText(duracionHumana(t.artistaMs), size = o.text(13), color = e.tenue, numerosFijos = false)
            }
        } ?: Spacer(Modifier.height(16.dp))
        Box(Modifier.fillMaxWidth().height(48.dp).tocableHundido(onVerTodo, 0.98f).pintada(RoundedCornerShape(24.dp), tintaDe(e.linea) { it.boton }), contentAlignment = Alignment.Center) {
            OnixText("Ver estadísticas", size = o.text(14), color = e.texto, weight = FontWeight.SemiBold, numerosFijos = false)
        }
    }
}

@Composable
private fun SemanaOMes(mes: Boolean, onElegir: (Boolean) -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    Row(Modifier.pintada(RoundedCornerShape(24.dp), tintaDe(e.linea) { it.tarjeta }).padding(4.dp)) {
        listOf(false to "Semana", true to "Mes").forEach { (cual, nombre) ->
            val si = mes == cual
            val fondo by animateColorAsState(if (si) e.texto else e.texto.copy(alpha = 0f), tween(200), label = "tramo")
            Box(Modifier.height(32.dp).pintada(RoundedCornerShape(16.dp)) { fondo }.clickableSinOnda { onElegir(cual) }.padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
                OnixText(nombre, size = o.text(13), color = if (si) e.fondo else e.texto, weight = FontWeight.SemiBold, numerosFijos = false)
            }
        }
    }
}

@Composable
private fun Flecha(icono: ImageVector, que: String, se: Boolean, onClick: () -> Unit) {
    val e = Onix.inicio
    val alfa by animateFloatAsState(if (se) 1f else 0.3f, tween(200), label = "flecha")
    Box(Modifier.size(40.dp).then(if (se) Modifier.clickableSinOnda(onClick) else Modifier), contentAlignment = Alignment.Center) {
        Icon(icono, que, tint = e.texto, modifier = Modifier.size(20.dp).graphicsLayer { alpha = alfa })
    }
}

private const val ALTO_DE_BARRAS = 72

/** Una barra por día: hoy va clara. En un mes son delgadas y solo unas llevan su número. */
@Composable
private fun Barras(t: Tramo, mes: Boolean) {
    val o = Onix.current
    val e = Onix.inicio
    val max = t.dias.maxOf { it.ms }.coerceAtLeast(1L)
    val barra = tintaDe(e.linea) { it.barra }
    val dicho = "${t.dias.count { it.ms > 0 }} de ${t.dias.size} días con música"
    Column(Modifier.padding(top = 24.dp).semantics { contentDescription = dicho }) {
        Row(Modifier.fillMaxWidth().height(ALTO_DE_BARRAS.dp), horizontalArrangement = Arrangement.spacedBy(if (mes) 3.dp else 6.dp), verticalAlignment = Alignment.Bottom) {
            t.dias.forEachIndexed { i, d ->
                key(mes, i) {
                    val alto by animateFloatAsState((d.ms.toFloat() / max).coerceAtLeast(if (mes) 0.04f else 0.08f), tween(360, easing = ASENTAR), label = "barra")
                    val hoy = d.hoy
                    Box(Modifier.weight(1f).fillMaxHeight(alto).pintada(RoundedCornerShape(if (mes) 2.dp else 6.dp)) { if (hoy) e.texto else barra() })
                }
            }
        }
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth().clearAndSetSemantics {}, horizontalArrangement = Arrangement.spacedBy(if (mes) 0.dp else 6.dp)) {
            // En el mes, cada número ocupa el ancho de su semana y arranca donde su barra.
            if (mes) t.dias.chunked(7).forEach { s ->
                OnixText(s.first().nombre, size = o.text(12), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(s.size.toFloat()))
            } else t.dias.forEach { d ->
                OnixText(d.nombre, size = o.text(12), color = if (d.hoy) e.texto else e.tenue, weight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
            }
        }
    }
}
