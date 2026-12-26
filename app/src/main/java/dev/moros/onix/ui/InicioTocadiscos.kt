package dev.moros.onix.ui

import dev.moros.onix.theme.tarjeta
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.coerceAtLeast
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.R
import dev.moros.onix.data.Descubrimiento
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.grimorio.ColoresGrimorio
import dev.moros.onix.grimorio.MiniaturaGrimorio
import dev.moros.onix.grimorio.Sellitos
import dev.moros.onix.grimorio.rememberGrimorioDeHoy
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import dev.moros.onix.theme.TintasPortada
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import dev.moros.onix.theme.LuzClara
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.abs

/**
 * Arriba del Inicio: el logo y tu foto, el saludo con la fecha y "Para ti, hoy" como un tocadiscos. El disco de
 * enfrente gira con la portada de su canción en la etiqueta; se desliza para cambiarlo o se toca uno del cajón de
 * abajo. El Grimorio es el primer disco, con lacre alrededor de la etiqueta. Detrás de todo, la luz de la portada del
 * disco que está enfrente.
 */
@Composable
internal fun TocadiscosInicio(
    hoy: List<Descubrimiento>,
    player: PlayerState,
    perfil: Perfil,
    /** Tocar una: suena o, si ya es la que suena, pausa o sigue. */
    onTocar: (List<Song>, Int) -> Unit,
    onMenu: (Recomendacion) -> Unit,
    onOpenPerfil: () -> Unit,
    /** Con Grimorio, su disco va PRIMERO. */
    onAbrirGrimorio: (() -> Unit)?,
    /** Cuánto dejar para la barra de la hora; null = lo que mida. Las muestras de Ajustes ya están debajo de ella. */
    arriba: Dp? = null,
) {
    val extra = if (onAbrirGrimorio != null) 1 else 0
    // En una muestra, una canción: es lo que va a verse casi siempre.
    val estado = rememberPagerState(if (LocalEnMuestra.current && hoy.isNotEmpty()) extra else 0) { hoy.size + extra }
    val canciones = remember(hoy) { hoy.map { Remotas.registrar(it.rec) } }
    val grimorio = if (extra == 1) rememberGrimorioDeHoy() else null
    val fotoGrimorio = rememberImagenRemota(grimorio?.foto, grande = true)
    // La portada del disco de enfrente pone la luz de fondo.
    val actual = estado.currentPage
    val portadaActual = if (actual < extra) fotoGrimorio else rememberImagenRemota(hoy.getOrNull(actual - extra)?.rec?.portada, grande = true)

    Box {
        LuzDeLaPortada(portadaActual, grimorio = actual < extra, modifier = Modifier.matchParentSize())
        Column(if (arriba != null) Modifier.padding(top = arriba) else Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
            CabezaInicio(perfil, onOpenPerfil)
            if (!LocalEnMuestra.current) AvisoConexion()
            if (hoy.size + extra > 0) HorizontalPager(
                estado,
                Modifier.fillMaxWidth().padding(top = 16.dp),
                key = { if (it < extra) "grimorio" else hoy[it - extra].rec.clave },
            ) { p ->
                if (p < extra && grimorio != null) {
                    DiscoEnElPlato(
                        estado, p, fotoGrimorio, lacre = true,
                        etiqueta = "Grimorio · ${grimorio.pagina}", colorEtiqueta = ColoresGrimorio.tintaTenue,
                        titulo = grimorio.artista ?: "Artista del día",
                        subtitulo = grimorio.estado,
                        onTocar = { onAbrirGrimorio?.invoke() }, onMantener = {},
                    ) { if (grimorio.total > 0) Sellitos(grimorio.total, grimorio.hechas) }
                } else {
                    val i = p - extra
                    val d = hoy[i]
                    val portada = rememberImagenRemota(d.rec.portada, grande = true)
                    val esta = player.song?.id == canciones[i].id
                    DiscoEnElPlato(
                        estado, p, portada, lacre = false,
                        etiqueta = "Para ti · ${i + 1} de ${hoy.size}", colorEtiqueta = Onix.inicio.sobreFotoTenue,
                        titulo = d.rec.titulo, subtitulo = d.rec.artista,
                        onTocar = { onTocar(canciones, i) }, onMantener = { onMenu(d.rec) },
                    ) {
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(Onix.inicio.sobreFoto).tocableHundido({ onTocar(canciones, i) }, 0.9f),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(if (esta && player.isPlaying) IconosRepro.pausa else IconosRepro.play, if (esta && player.isPlaying) "Pausar" else "Escuchar",
                                tint = TintasPortada.carbon, modifier = Modifier.size(24.dp))
                        }
                    }
                }
            }
            CajonDeDiscos(hoy, extra, estado)
            Spacer(Modifier.height(16.dp))
        }
    }
}

/**
 * Cambia cada hora mientras se ve (y al volver a la app): con la app abierta de un día para otro, el Inicio seguía
 * diciendo "Buenas noches" y la fecha de ayer.
 */
@Composable
private fun rememberHoraDelDia(): Long {
    fun ahora() = Calendar.getInstance().run { get(Calendar.YEAR) * 100_000L + get(Calendar.DAY_OF_YEAR) * 100L + get(Calendar.HOUR_OF_DAY) }
    val ciclo = LocalLifecycleOwner.current.lifecycle
    val hora by produceState(ahora(), ciclo) {
        ciclo.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                value = ahora()
                delay(60_000L - System.currentTimeMillis() % 60_000L)
            }
        }
    }
    return hora
}

/** "Buenas noches", tu nombre (vacío si no lo has puesto) y "Jueves 24 de diciembre". */
internal class Saludo(val saludo: String, val nombre: String, val fecha: String) {
    /** En un solo renglón. */
    val completo = if (nombre.isEmpty()) saludo else "$saludo, $nombre"
}

@Composable
internal fun rememberSaludo(perfil: Perfil): Saludo {
    val hora = rememberHoraDelDia()
    return remember(hora, perfil.nombre) {
        Saludo(
            when (Calendar.getInstance().get(Calendar.HOUR_OF_DAY)) {
                in 5..11 -> "Buenos días"
                in 12..18 -> "Buenas tardes"
                else -> "Buenas noches"
            },
            perfil.nombre.trim().substringBefore(' '),
            SimpleDateFormat("EEEE d 'de' MMMM", Locale("es", "MX")).format(Date()).replaceFirstChar { it.uppercase() },
        )
    }
}

/** El renglón de arriba: el logo, tu foto y, si el diseño la lleva, la lupa. */
@Composable
internal fun FirmaInicio(perfil: Perfil, onBuscar: (() -> Unit)?, margen: Dp = 16.dp) {
    val e = Onix.inicio
    // La foto se toca en 48 pero mide 40: sin descontar esos 4 quedaba metida respecto a lo de abajo.
    Row(Modifier.fillMaxWidth().height(56.dp).padding(start = margen, end = (margen - 4.dp).coerceAtLeast(0.dp)), verticalAlignment = Alignment.CenterVertically) {
        Image(
            painterResource(R.drawable.firma_foster),
            contentDescription = "Foster",
            colorFilter = if (e.oscuro) null else ColorFilter.tint(e.texto),
            // El arranque sube su logo justo aquí: se le dice dónde quedó (y que ya no está al salir).
            modifier = Modifier.height(32.dp).onGloballyPositioned {
                Arranque.destino = it.boundsInWindow()
                Arranque.colorDestino = if (e.oscuro) null else e.texto
            }.graphicsLayer { alpha = if (Arranque.enCurso) 0f else 1f },
        )
        DisposableEffect(Unit) { onDispose { Arranque.destino = null } }
        Spacer(Modifier.weight(1f))
        if (onBuscar != null) {
            ControlSlot(onClick = onBuscar) { Icon(IconosAjustes.lupa, "Buscar", tint = e.texto) }
            Spacer(Modifier.width(8.dp))
        }
        FotoConMenu(perfil, 40.dp)
    }
}

/**
 * El logo a la izquierda y tu foto a la derecha; debajo el saludo según la hora y la fecha. Va también cuando aún no
 * hay "Para ti, hoy".
 */
@Composable
internal fun CabezaInicio(perfil: Perfil, onOpenPerfil: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val s = rememberSaludo(perfil)
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
        FirmaInicio(perfil, onBuscar = null, margen = 0.dp)
        Spacer(Modifier.height(8.dp))
        OnixText(if (s.nombre.isEmpty()) s.saludo else "${s.saludo},\n${s.nombre}", size = o.text(28), color = e.texto, weight = FontWeight.Bold,
            letterSpacing = (-0.5).sp, maxLines = 2, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        Spacer(Modifier.height(4.dp))
        OnixText(s.fecha, size = o.text(13), color = e.tenue, weight = FontWeight.SemiBold, align = TextAlign.Start,
            numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

/**
 * La portada chica y ya desenfocada. Achicarla sin desenfocar dejaba cuadros al estirarla a toda la pantalla (cada
 * pixel se volvía un bloque); con el desenfoque hecho aquí, estirarla queda liso en cualquier Android (el `blur` de
 * Compose solo existe desde Android 12) y se calcula una vez por portada.
 */
internal fun luzDesenfocada(original: android.graphics.Bitmap, lado: Int = 64, radio: Int = 6, pasadas: Int = 3): android.graphics.Bitmap {
    val chica = android.graphics.Bitmap.createScaledBitmap(original, lado, lado, true)
    val px = IntArray(lado * lado)
    chica.getPixels(px, 0, lado, 0, 0, lado, lado)
    val tmp = IntArray(px.size)
    // Caja de un lado y luego del otro, varias veces: se parece a un desenfoque gaussiano y cuesta poco.
    repeat(pasadas) {
        cajaBorrosa(px, tmp, lado, radio, horizontal = true)
        cajaBorrosa(tmp, px, lado, radio, horizontal = false)
    }
    return android.graphics.Bitmap.createBitmap(px, lado, lado, android.graphics.Bitmap.Config.ARGB_8888)
}

private fun cajaBorrosa(de: IntArray, a: IntArray, lado: Int, radio: Int, horizontal: Boolean) {
    val n = radio * 2 + 1
    for (fila in 0 until lado) {
        var r = 0; var g = 0; var b = 0
        fun en(i: Int): Int {
            val k = i.coerceIn(0, lado - 1)
            return if (horizontal) de[fila * lado + k] else de[k * lado + fila]
        }
        for (i in -radio..radio) { val c = en(i); r += (c shr 16) and 0xFF; g += (c shr 8) and 0xFF; b += c and 0xFF }
        for (i in 0 until lado) {
            val destino = if (horizontal) fila * lado + i else i * lado + fila
            a[destino] = (0xFF shl 24) or ((r / n) shl 16) or ((g / n) shl 8) or (b / n)
            val sale = en(i - radio); val entra = en(i + radio + 1)
            r += ((entra shr 16) and 0xFF) - ((sale shr 16) and 0xFF)
            g += ((entra shr 8) and 0xFF) - ((sale shr 8) and 0xFF)
            b += (entra and 0xFF) - (sale and 0xFF)
        }
    }
}

/** La portada de enfrente, muy desenfocada, detrás de lo de arriba; se apaga hacia el carbón. */
@Composable
private fun LuzDeLaPortada(portada: ImageBitmap?, grimorio: Boolean, modifier: Modifier) {
    val e = Onix.inicio
    if (!e.oscuro) return LuzDeArriba(portada, LuzClara.PANTALLA, e.fondo, 0.38f, modifier, mas = 88.dp)
    val borrosa by produceState<ImageBitmap?>(null, portada) {
        value = portada?.let { img ->
            withContext(Dispatchers.Default) {
                runCatching {
                    val original = img.asAndroidBitmap()
                    val suave = if (original.config == android.graphics.Bitmap.Config.HARDWARE) original.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else original
                    luzDesenfocada(suave).asImageBitmap()
                }.getOrNull()
            }
        }
    }
    Box(modifier) {
        Crossfade(borrosa, animationSpec = tween(700), label = "luzInicio") { img ->
            if (img != null) Image(
                img, null, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High,
                alpha = e.caracter.luz,
                // El Grimorio, más hacia el vino de su papel.
                colorFilter = if (grimorio) ColorFilter.tint(ColoresGrimorio.vino.copy(alpha = 0.35f), androidx.compose.ui.graphics.BlendMode.SrcAtop) else null,
                modifier = Modifier.fillMaxSize(),
            )
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to e.fondo.copy(alpha = 0.1f), 0.55f to e.fondo.copy(alpha = 0.45f), 1f to e.fondo)))
    }
}

/**
 * Una página del tocadiscos: el disco (gira solo el de enfrente) y a su lado qué es. Al deslizar, el disco rueda
 * hacia el lado al que se va y el texto se desvanece.
 */
@Composable
private fun DiscoEnElPlato(
    estado: PagerState,
    pagina: Int,
    etiquetaImagen: ImageBitmap?,
    lacre: Boolean,
    etiqueta: String,
    colorEtiqueta: Color,
    titulo: String,
    subtitulo: String,
    onTocar: () -> Unit,
    onMantener: () -> Unit,
    abajo: @Composable () -> Unit,
) {
    val e = Onix.inicio
    val pantalla = LocalConfiguration.current.screenWidthDp
    val lado = (pantalla * 0.46f).coerceIn(144f, 200f).dp
    val vuelta by cicloInfinito(0f, 360f, infiniteRepeatable(tween(8000, easing = LinearEasing), RepeatMode.Restart), "vuelta")
    fun desfase() = (estado.currentPage - pagina) + estado.currentPageOffsetFraction
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp).toqueSinOnda(onTocar, onMantener),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Disco(etiquetaImagen, lacre, lado) { if (estado.settledPage == pagina) vuelta + desfase() * 160f else desfase() * 160f }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f).graphicsLayer { alpha = (1f - abs(desfase()) * 1.6f).coerceIn(0f, 1f) }) {
            OnixText(etiqueta.uppercase(), size = 11.sp, color = colorEtiqueta, weight = FontWeight.Bold, letterSpacing = 1.2.sp,
                align = TextAlign.Start, maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(6.dp))
            OnixText(titulo, size = 22.sp, color = e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp,
                align = TextAlign.Start, maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            OnixText(subtitulo, size = 14.sp, color = e.tenue, weight = FontWeight.Medium, align = TextAlign.Start,
                maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(16.dp))
            abajo()
        }
    }
}

/**
 * Un vinilo: surcos y brillo quietos (son círculos y la luz no se mueve con el disco); solo la etiqueta gira, que
 * es donde se nota la vuelta.
 */
@Composable
internal fun Disco(etiqueta: ImageBitmap?, lacre: Boolean, lado: Dp, giro: () -> Float) {
    Box(
        Modifier.size(lado).graphicsLayer { shadowElevation = 16.dp.toPx(); shape = CircleShape; clip = true }
            .drawBehind { dibujarSurcos() },
        contentAlignment = Alignment.Center,
    ) {
        val etiquetaLado = lado * 0.38f
        Box(
            Modifier.size(etiquetaLado).graphicsLayer { rotationZ = giro() }.clip(CircleShape)
                .background(if (lacre) ColoresGrimorio.baseSello else TintasPortada.surco)
                .then(if (lacre) Modifier.border(3.dp, ColoresGrimorio.lacre, CircleShape) else Modifier),
        ) {
            if (etiqueta != null) ImagenSuave(etiqueta, Modifier.fillMaxSize())
            else if (lacre) MiniaturaGrimorio(Modifier.fillMaxSize())
        }
        Box(Modifier.size(lado * 0.04f).clip(CircleShape).background(TintasPortada.disco))
    }
}

/** El Grimorio y las 10 de hoy. */
private const val FUNDAS = 11

/** Las de hoy como fundas en un cajón: la de enfrente sobresale. Tocar una la pone en el plato. */
@Composable
private fun CajonDeDiscos(hoy: List<Descubrimiento>, extra: Int, estado: PagerState) {
    val e = Onix.inicio
    val alcance = rememberCoroutineScope()
    Row(
        Modifier.fillMaxWidth().height(56.dp).padding(horizontal = 16.dp).padding(top = 0.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        val total = hoy.size + extra
        // Con menos discos de los de siempre (aún no llegan, o no hay internet), cada funda conserva su ancho.
        for (p in 0 until maxOf(total, FUNDAS)) {
            if (p >= total) {
                Spacer(Modifier.weight(1f))
                continue
            }
            val elegida = estado.currentPage == p
            val alto by animateDpAsState(if (elegida) 56.dp else 40.dp, tween(250), label = "funda")
            val forma = RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp)
            Box(
                Modifier.weight(1f).height(alto).graphicsLayer { alpha = if (elegida) 1f else 0.6f }
                    .tarjeta(forma)
                    .clickableSinOnda { alcance.launch { estado.animateScrollToPage(p) } },
            ) {
                if (p < extra) {
                    MiniaturaGrimorio(Modifier.fillMaxSize())
                    Box(Modifier.fillMaxWidth().height(3.dp).background(ColoresGrimorio.lacre))
                } else {
                    ImagenSuave(rememberImagenRemota(hoy[p - extra].rec.portada), Modifier.fillMaxSize())
                }
            }
        }
    }
}
