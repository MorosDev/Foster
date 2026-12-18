package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.ArtistaRecomendado
import dev.moros.onix.data.ArtistasSeguidos
import dev.moros.onix.data.Descubrimiento
import dev.moros.onix.data.Ediciones
import dev.moros.onix.data.Escucha
import dev.moros.onix.data.Estrenos
import dev.moros.onix.data.Mix
import dev.moros.onix.data.Perfil
import dev.moros.onix.data.PlayLog
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.Recomendaciones
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.artistaPrincipal
import dev.moros.onix.data.conInternet
import dev.moros.onix.data.descubrimientosDiarios
import dev.moros.onix.data.esRemota
import dev.moros.onix.data.haceUnAnio
import dev.moros.onix.data.masEscuchadas
import dev.moros.onix.data.olvidadas
import dev.moros.onix.data.rememberImagenRemota
import dev.moros.onix.data.topArtistas
import dev.moros.onix.playback.PlayerState
import dev.moros.onix.theme.CormorantGaramond
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/** Lo tuyo del Inicio nuevo, armado en segundo plano con lo escuchado al entrar. */
private class TuyoNuevo(
    val top: List<Song> = emptyList(),
    val semana: Semana? = null,
    val haceUnAnio: List<Song> = emptyList(),
    val olvidadas: List<Pair<Song, Long>> = emptyList(),
)

/** "Tu semana en Foster": horas escuchadas en 7 días, el artista que más sonó y cuántos días seguidos llevas. */
private class Semana(val horas: Float, val artista: String?, val racha: Int, val dias: List<Pair<String, Long>> = emptyList())

private const val DIA_MS = 24 * 60 * 60 * 1000L

private fun semanaDe(r: List<Escucha>, ahora: Long = System.currentTimeMillis()): Semana? {
    val recientes = r.filter { ahora - it.inicio < 7 * DIA_MS }
    if (recientes.isEmpty()) return null
    val ms = recientes.sumOf { it.escuchadoMs }
    val artista = recientes.filter { it.artista.isNotBlank() }.groupBy { artistaPrincipal(it.artista) }
        .maxByOrNull { (_, l) -> l.sumOf { it.escuchadoMs } }?.key
    // Racha: días seguidos (hasta hoy o hasta ayer) con algo escuchado.
    val dias = r.map { diaDe(it.inicio) }.toHashSet()
    var d = diaDe(ahora)
    if (d !in dias) d -= 1
    var racha = 0
    while (d in dias) { racha++; d-- }
    // Los 7 días (el último es hoy) con su inicial y lo escuchado, para las barritas.
    val porDia = recientes.groupBy { diaDe(it.inicio) }.mapValues { (_, l) -> l.sumOf { it.escuchadoMs } }
    val iniciales = arrayOf("D", "L", "M", "M", "J", "V", "S")
    val siete = (6 downTo 0).map { atras ->
        val c = Calendar.getInstance().apply { timeInMillis = ahora - atras * DIA_MS }
        iniciales[c.get(Calendar.DAY_OF_WEEK) - 1] to (porDia[diaDe(c.timeInMillis)] ?: 0L)
    }
    return Semana(ms / 3_600_000f, artista, racha, siete)
}

private fun diaDe(ms: Long): Long {
    val c = Calendar.getInstance().apply { timeInMillis = ms }
    return c.get(Calendar.YEAR) * 400L + c.get(Calendar.DAY_OF_YEAR)
}

/**
 * El Inicio: arriba la firma y "Para ti, hoy" (las 10 de hoy en cartas, con la tira de las 10 abajo); luego el
 * Grimorio, tus mixes, volver a escuchar (rejilla de 3 filas), tu semana, estrenos de tus artistas, hace un año,
 * olvidadas y artistas que sigues. Como el de antes, no se mueve mientras lo ves: lo nuevo se ve al volver a entrar
 * o al deslizar para refrescar.
 */
@Composable
fun InicioOnix(
    biblioteca: List<Song>,
    porId: Map<Long, Song>,
    favoritos: Set<Long>,
    playlists: List<Playlist>,
    perfil: Perfil,
    player: PlayerState,
    onPlay: (List<Song>, Int) -> Unit,
    onOpenMix: (Mix) -> Unit,
    onSongMenu: (Song) -> Unit,
    onOpenArtista: (ArtistaRecomendado) -> Unit,
    onOpenLista: (dev.moros.onix.data.ListaYt) -> Unit,
    /** Un estreno: si es un sencillo de una canción, suena; si no, se abre. */
    onAbrirEstreno: (dev.moros.onix.data.ListaYt) -> Unit,
    onRecomendacionMenu: (dev.moros.onix.data.Recomendacion) -> Unit,
    onIrAExplorar: () -> Unit,
    onAbrirGrimorio: (() -> Unit)?,
    onOpenPerfil: () -> Unit,
    cargando: Boolean = false,
) {
    val o = Onix.current
    val e = Onix.inicio
    val context = LocalContext.current
    val alcance = rememberCoroutineScope()
    val enLinea = dev.moros.onix.data.rememberHayInternet()
    val soloLocal = Conexion.soloLocal

    var registro by remember { mutableStateOf(PlayLog.enMemoria) }
    LaunchedEffect(Unit) { if (registro == null) registro = PlayLog(context).all() }
    val tuyo = rememberEnFondo("inicio-nuevo", listOf(registro, porId, biblioteca), TuyoNuevo()) {
        val r = registro.orEmpty()
        val todas = conInternet(r, porId)
        val ultima = r.groupBy { it.id }.mapValues { (_, l) -> l.maxOf { it.inicio } }
        TuyoNuevo(
            top = masEscuchadas(r, todas),
            semana = semanaDe(r),
            haceUnAnio = haceUnAnio(r, porId),
            olvidadas = olvidadas(r, biblioteca).map { s -> s to (ultima[s.id] ?: (s.dateAdded * 1000)) },
        )
    }
    val top = if (soloLocal) tuyo.top.filterNot { it.esRemota } else tuyo.top

    // La edición del día (mixes), como el Inicio de antes.
    val baseEntrada = remember { Ediciones.baseAhora() }
    var edicion by remember { mutableStateOf(Ediciones.actual) }
    val viva = Ediciones.actual
    LaunchedEffect(viva) {
        val ed = edicion
        if (viva != null && (ed == null || (ed.base != baseEntrada && viva.base == baseEntrada))) edicion = viva
    }
    var esperaVencida by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { kotlinx.coroutines.delay(5_000); esperaVencida = true }
    val listo = !cargando && (edicion?.base == baseEntrada || esperaVencida)
    val remotasEd = remember(edicion) { edicion?.let { Ediciones.remotasDe(it) }.orEmpty() }
    val mixes = remember(edicion, porId, remotasEd, soloLocal) {
        edicion?.let { Ediciones.mixesDe(it, porId, remotasEd) }.orEmpty().let { todos ->
            if (soloLocal) todos.filter { m -> m.canciones.any { !it.esRemota } } else todos
        }
    }

    // "Para ti, hoy": las 10 de hoy (los descubrimientos diarios).
    val filas = rememberAlEntrar(Recomendaciones.enMemoria) { it != null }
    val hoy = rememberEnFondo<List<Descubrimiento>>("inicio-hoy", listOf(filas), emptyList()) {
        descubrimientosDiarios(filas.orEmpty(), 10).filter { it.rec.ytId != null }
    }.takeUnless { soloLocal }.orEmpty()
    // "¿Le atina?": las 10 de hoy cuentan como recomendadas (lo que hagas con ellas los próximos días dice si le atinó).
    LaunchedEffect(hoy) { dev.moros.onix.data.Aciertos.anotar(context, dev.moros.onix.data.Aciertos.INICIO, hoy.map { it.rec.titulo to it.rec.artista }, deRadio = true) }

    // Estrenos de tus artistas (una vez al día, de fondo).
    LaunchedEffect(Unit) {
        val artistas = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { topArtistas(PlayLog.enMemoria.orEmpty(), biblioteca, 6) }
        if (artistas.isNotEmpty()) Estrenos.pedir(context, artistas)
    }
    val estrenos = rememberAlEntrar(Estrenos.enMemoria) { it != null }.orEmpty().takeUnless { soloLocal }.orEmpty()
    LaunchedEffect(Unit) { if (ArtistasSeguidos.lista.isEmpty()) ArtistasSeguidos.cargar(context) }
    val seguidos = ArtistasSeguidos.lista

    var refrescando by remember { mutableStateOf(false) }
    val lista = rememberLazyListState()
    SubirAlTocarPestana { lista.animateScrollToItem(0) }
    val espacioAbajo = LocalEspacioMini.current

    // Grano muy fino encima de todo el Inicio (como el Grimorio, mucho más tenue). No toma toques.
    val grano = remember { dev.moros.onix.grimorio.granoDePapel() }
    val pincelGrano = remember(grano) {
        androidx.compose.ui.graphics.ShaderBrush(androidx.compose.ui.graphics.ImageShader(grano, androidx.compose.ui.graphics.TileMode.Repeated, androidx.compose.ui.graphics.TileMode.Repeated))
    }
    val alfaGrano = if (e.oscuro) 0.06f else 0.035f
    // Secciones ya vistas: la primera vez que llegan a la pantalla entran subiendo; después ya no.
    val vistas = remember { HashSet<String>() }
    Box(Modifier.fillMaxSize().background(e.fondo).drawWithContent { drawContent(); drawRect(pincelGrano, alpha = alfaGrano) }) {
        DeslizarParaRefrescar(
            refrescando = refrescando,
            onRefrescar = {
                refrescando = true
                alcance.launch {
                    registro = PlayLog(context).all()
                    edicion = Ediciones.asegurar(
                        context,
                        dev.moros.onix.data.InsumosEdicion(
                            registro = registro.orEmpty(), biblioteca = biblioteca, porId = porId, favoritos = favoritos, playlists = playlists,
                            filas = Recomendaciones.enMemoria, comunidad = dev.moros.onix.data.ListasYt.estado["comunidad"],
                            comunidadCargando = dev.moros.onix.data.ListasYt.cargando("comunidad"), enLinea = enLinea,
                        ),
                        refrescar = true,
                    )
                    refrescando = false
                }
            },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(Modifier.fillMaxSize(), state = lista, contentPadding = PaddingValues(bottom = 16.dp + espacioAbajo)) {
                // 1 · Para ti, hoy (cartas enmarcadas). Sin las de hoy (sin internet, o aún no llegan): solo la firma.
                if (hoy.isNotEmpty()) item(key = "hoy") {
                    ParaTiHoy(hoy, player, perfil, onPlay, onRecomendacionMenu, onOpenPerfil, onAbrirGrimorio)
                } else item(key = "firma") {
                    Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                        FirmaInicio(perfil, onOpenPerfil)
                        AvisoConexion()
                        if (!soloLocal && enLinea && filas == null) {
                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().height(336.dp).clip(RoundedCornerShape(24.dp)).background(e.tarjeta))
                        }
                        Spacer(Modifier.height(16.dp))
                    }
                }

                // 2 · El Grimorio de hoy: con las cartas de hoy va como su PRIMERA carta; sin ellas, su tarjeta.
                if (hoy.isEmpty()) onAbrirGrimorio?.let { abrir ->
                    item(key = "grimorio") {
                        Column {
                            Spacer(Modifier.height(24.dp))
                            dev.moros.onix.grimorio.TarjetaGrimorio(abrir, Modifier.padding(horizontal = 16.dp))
                        }
                    }
                }

                // Rolo, el DJ (beta): la muestra también usa archivos locales.
                if (listo) item(key = "rolo") {
                    Column {
                        Spacer(Modifier.height(24.dp))
                        CartaRoloInicio(top.filterNot { it.esRemota }.take(3), Modifier.padding(horizontal = 16.dp))
                    }
                }

                // 3 · Tus mixes.
                if (listo && mixes.isNotEmpty()) itemSuave(key = "mixes") { EntraAlVer("mixes", vistas) {
                    TituloInicio("Tus mixes")
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(mixes, key = { it.id }) { m -> TarjetaMixFranja(m, onClick = { onOpenMix(m) }) }
                    }
                } }

                // 4 · Volver a escuchar: rejilla de 3 filas que se desliza (caben 9 sin bajar).
                if (top.size >= 3) itemSuave(key = "volver") { EntraAlVer("volver", vistas) {
                    TituloInicio("Volver a escuchar", "Ver todo") {
                        onOpenMix(Mix("volver", "Volver a escuchar", "Lo que más pones en Foster", top))
                    }
                    VolverAEscuchar(top.take(18), player, onPlay, onSongMenu)
                } }

                // 5 · Tu semana en Foster.
                tuyo.semana?.let { s ->
                    itemSuave(key = "semana") { EntraAlVer("semana", vistas) {
                        TituloInicio("Tu semana en Foster")
                        TuSemana(s)
                    } }
                }

                // 6 · Estrenos de tus artistas.
                if (estrenos.isNotEmpty()) itemSuave(key = "estrenos") { EntraAlVer("estrenos", vistas) {
                    TituloInicio("Estrenos de tus artistas")
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        items(estrenos, key = { "es-" + (it.lista.album ?: it.lista.id) }) { es -> TarjetaEstreno(es) { onAbrirEstreno(es.lista) } }
                    }
                } }

                // 7 · Hace un año.
                if (tuyo.haceUnAnio.isNotEmpty()) itemSuave(key = "anio") { EntraAlVer("anio", vistas) {
                    TituloInicio("Hace un año")
                    HaceUnAnio(tuyo.haceUnAnio) { onPlay(tuyo.haceUnAnio, 0) }
                } }

                // 8 · Olvidadas.
                if (tuyo.olvidadas.size >= 3) itemSuave(key = "olvidadas") { EntraAlVer("olvidadas", vistas) {
                    val canciones = tuyo.olvidadas.map { it.first }
                    TituloInicio("Olvidadas", "Ver todas") {
                        onOpenMix(Mix("olvidadas", "Olvidadas", "Canciones tuyas que no pones hace mucho", canciones))
                    }
                    tuyo.olvidadas.take(3).forEachIndexed { i, (s, cuando) ->
                        FilaInicio(s, "${s.artist} · ${haceCuanto(cuando)}", sonando = player.song?.id == s.id,
                            onClick = { onPlay(canciones, i) }, onMantener = { onSongMenu(s) })
                    }
                } }

                // 9 · Artistas que sigues.
                if (seguidos.isNotEmpty()) itemSuave(key = "seguidos") { EntraAlVer("seguidos", vistas) {
                    TituloInicio("Artistas que sigues")
                    LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        items(seguidos, key = { "s-" + it.nombre }) { a ->
                            val ar = ArtistaRecomendado(a.nombre, a.canal, emptyList())
                            CirculoArtista(ar) { onOpenArtista(ar) }
                        }
                    }
                } }

                if (listo && biblioteca.isEmpty() && !cargando) itemSuave(key = "sin-musica") {
                    Spacer(Modifier.height(24.dp))
                    TarjetaGuia(
                        titulo = "Aún no tienes música",
                        texto = "Busca canciones en Explorar: escúchalas sin descargar o bájalas a tu celular. Lo que bajes aparece aquí.",
                        boton = "Ir a Explorar",
                        onClick = onIrAExplorar,
                    )
                }
            }
        }
    }
}

/**
 * Arriba de Inicio, sobre el carbón: la firma de Foster centrada, la fecha
 * debajo y el perfil a la derecha. Sin ⋮: los ajustes viven en el perfil.
 */
@Composable
private fun FirmaInicio(perfil: Perfil, onOpenPerfil: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val fecha = remember {
        SimpleDateFormat("EEEE, d 'de' MMMM", Locale("es", "MX")).format(Date()).replaceFirstChar { it.uppercase() }
    }
    Box(Modifier.fillMaxWidth().height(80.dp).padding(horizontal = 8.dp)) {
        Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
            // La firma: 44 de alto; el ancho sale de su propia proporción.
            androidx.compose.foundation.Image(
                androidx.compose.ui.res.painterResource(dev.moros.onix.R.drawable.firma_onix),
                contentDescription = "Foster",
                colorFilter = if (e.oscuro) null else androidx.compose.ui.graphics.ColorFilter.tint(e.texto),
                modifier = Modifier.height(44.dp),
            )
            Spacer(Modifier.height(4.dp))
            OnixText(fecha, size = o.text(13), color = e.tenue, weight = FontWeight.SemiBold, numerosFijos = false)
        }
        Box(Modifier.align(Alignment.CenterEnd).size(48.dp).clip(CircleShape).clickableSinOnda(onOpenPerfil), contentAlignment = Alignment.Center) {
            Avatar(perfil, 36.dp)
        }
    }
}

/**
 * Una sección del Inicio que entra subiendo y apareciendo la PRIMERA vez que llega a la pantalla (así, al bajar, van
 * entrando escalonadas). Lo que ya se vio no vuelve a animarse.
 */
@Composable
private fun EntraAlVer(clave: String, vistas: HashSet<String>, contenido: @Composable () -> Unit) {
    val yaVista = remember { clave in vistas }
    val avance = remember { androidx.compose.animation.core.Animatable(if (yaVista) 1f else 0f) }
    LaunchedEffect(Unit) {
        if (!yaVista) {
            vistas += clave
            avance.animateTo(1f, androidx.compose.animation.core.tween(560, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)))
        }
    }
    Column(Modifier.graphicsLayer { alpha = avance.value; translationY = (1f - avance.value) * 24.dp.toPx() }) { contenido() }
}

/** Título de sección: 20 ExtraBold a la izquierda, y a la derecha "Ver todo" si hay a dónde ir. 32 de aire arriba. */
@Composable
private fun TituloInicio(texto: String, accion: String? = null, onAccion: (() -> Unit)? = null) {
    val o = Onix.current
    val e = Onix.inicio
    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 32.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        OnixText(texto, size = o.text(20), color = e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp,
            align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
        if (accion != null && onAccion != null) {
            OnixText(accion, size = o.text(13), color = e.tenue, weight = FontWeight.Bold, modifier = Modifier.clickableSinOnda(onAccion).padding(vertical = 8.dp))
        }
    }
}

/**
 * Las 10 de hoy en cartas enmarcadas (sin llegar hasta arriba): arriba la firma sobre el carbón; cada carta con su razón, título en letra antigua, artista y play, y la
 * siguiente asomándose. Detrás, una luz muy suave del color de la carta que tienes enfrente. Abajo, la tira de las 10.
 */
@Composable
private fun ParaTiHoy(
    hoy: List<Descubrimiento>,
    player: PlayerState,
    perfil: Perfil,
    onPlay: (List<Song>, Int) -> Unit,
    onMenu: (dev.moros.onix.data.Recomendacion) -> Unit,
    onOpenPerfil: () -> Unit,
    /** Con Grimorio, su carta va PRIMERO y en la tira es un lacre. */
    onAbrirGrimorio: (() -> Unit)? = null,
) {
    val o = Onix.current
    val e = Onix.inicio
    val pantalla = LocalConfiguration.current.screenWidthDp
    val ancho = (pantalla - 72).coerceIn(240, 336).dp
    val alto = ancho * 1.1f
    val forma = RoundedCornerShape(24.dp)
    // Página 0 = el Grimorio (si hay); las de hoy van después. `p` = página del pager, `i` = índice en `hoy`.
    val extra = if (onAbrirGrimorio != null) 1 else 0
    val estado = rememberPagerState(pageCount = { hoy.size + extra })
    val alcance = rememberCoroutineScope()
    val canciones = remember(hoy) { hoy.map { Remotas.registrar(it.rec) } }

    // La luz de ambiente: el color de cada portada (se calcula al llegar su imagen), muy bajo de saturación.
    val colores = remember(hoy, extra) { androidx.compose.runtime.mutableStateMapOf<Int, Color>().also { if (extra == 1) it[0] = dev.moros.onix.grimorio.ColoresGrimorio.vino } }
    // Qué tan clara es la parte de abajo de cada portada (donde va el texto): con portadas claras el velo se oscurece.
    val claridades = remember(hoy, extra) { androidx.compose.runtime.mutableStateMapOf<Int, Float>() }
    val base = colores[estado.currentPage] ?: colores.values.firstOrNull()
    val luz by androidx.compose.animation.animateColorAsState(
        base?.let { luzDe(it, e.oscuro) } ?: Color.Transparent,
        androidx.compose.animation.core.tween(800), label = "luz",
    )

    Column(
        Modifier.drawBehind {
            // Resplandor bajo las cartas (no pinta la pantalla): centrado en la carta, se apaga hacia afuera y hacia abajo.
            val centro = androidx.compose.ui.geometry.Offset(size.width / 2f, 80.dp.toPx() + alto.toPx() * 0.55f)
            drawRect(Brush.radialGradient(listOf(luz, luz.copy(alpha = 0f)), center = centro, radius = size.width * 0.95f))
        },
    ) {
        Box(Modifier.windowInsetsPadding(WindowInsets.statusBars)) { FirmaInicio(perfil, onOpenPerfil) }
        AvisoConexion()
        HorizontalPager(
            estado,
            Modifier.fillMaxWidth().height(alto),
            contentPadding = PaddingValues(start = 16.dp, end = (pantalla.dp - 16.dp - ancho)),
            pageSpacing = 12.dp,
            key = { if (it < extra) "grimorio" else hoy[it - extra].rec.clave },
        ) { p ->
            if (p < extra) {
                Box(
                    Modifier.fillMaxSize().clip(forma).border(1.dp, dev.moros.onix.grimorio.ColoresGrimorio.vinoBorde, forma)
                        .tocableHundido({ onAbrirGrimorio?.invoke() }, 0.98f),
                ) { dev.moros.onix.grimorio.CartaGrimorioInicio(Modifier.fillMaxSize()) }
            } else {
            val i = p - extra
            val d = hoy[i]
            val portada = rememberImagenRemota(d.rec.portada, grande = true)
            LaunchedEffect(portada) {
                if (portada != null && p !in colores) {
                    kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { colorDominante(portada) }?.let { colores[p] = it }
                }
                if (portada != null && p !in claridades) {
                    claridades[p] = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { claridadAbajo(portada) }
                }
            }
            val esta = player.song?.id == canciones[i].id
            // Como las tarjetas de antes de Explorar: al quedar enfrente, la foto se acerca despacio desde 1.14 y el
            // texto llega desvanecido un instante después. Al salir se prepara para la próxima vez.
            val acercamiento = remember { androidx.compose.animation.core.Animatable(1.14f) }
            val textoAlfa = remember { androidx.compose.animation.core.Animatable(0f) }
            val enfrente = estado.settledPage == p
            LaunchedEffect(enfrente, portada != null) {
                if (!enfrente) {
                    if (estado.currentPage != p) { acercamiento.snapTo(1.14f); textoAlfa.snapTo(0f) }
                    return@LaunchedEffect
                }
                if (portada == null) return@LaunchedEffect
                launch { acercamiento.animateTo(1f, androidx.compose.animation.core.tween(1400, easing = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f))) }
                launch { kotlinx.coroutines.delay(300); textoAlfa.animateTo(1f, androidx.compose.animation.core.tween(700)) }
            }
            Box(
                Modifier.fillMaxSize().clip(forma).background(e.tarjeta).border(1.dp, Color.White.copy(alpha = 0.08f), forma)
                    .toqueSinOnda({ onPlay(canciones, i) }, { onMenu(d.rec) }),
            ) {
                // La foto va un poco más lenta que el dedo (paralaje) y se acerca al llegar; todo dentro del marco.
                ImagenSuave(portada, Modifier.fillMaxSize().graphicsLayer {
                    val desfase = (estado.currentPage - p) + estado.currentPageOffsetFraction
                    translationX = desfase * size.width * 0.25f
                    scaleX = acercamiento.value
                    scaleY = acercamiento.value
                })
                // Velo abajo para que se lea el texto (siempre oscuro: el texto va encima de la foto). Con portadas
                // claras ("Para ti, hoy" no se leía) empieza más arriba y es más oscuro.
                val clara = (((claridades[p] ?: 0f) - 0.35f) / 0.35f).coerceIn(0f, 1f)
                Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
                    (0.45f - 0.15f * clara) to Color.Transparent,
                    0.72f to Color.Black.copy(alpha = 0.38f + 0.30f * clara),
                    1f to Color.Black.copy(alpha = 0.78f + 0.14f * clara),
                )))
                val sombra = androidx.compose.ui.graphics.Shadow(Color.Black.copy(alpha = 0.35f + 0.35f * clara), androidx.compose.ui.geometry.Offset(0f, 1f), 8f)
                val tenue = e.sobreFotoTenue.copy(alpha = e.sobreFotoTenue.alpha + (1f - e.sobreFotoTenue.alpha) * clara * 0.6f)
                Row(
                    Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(16.dp).graphicsLayer { alpha = textoAlfa.value },
                    verticalAlignment = Alignment.Bottom,
                ) {
                    Column(Modifier.weight(1f)) {
                        OnixText("Para ti, hoy · ${d.razon}", size = o.text(12), color = tenue, weight = FontWeight.SemiBold, align = TextAlign.Start,
                            numerosFijos = false, sombra = sombra, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(4.dp))
                        OnixText(d.rec.titulo, size = 32.sp, color = e.sobreFoto, fontOverride = CormorantGaramond, weight = FontWeight.SemiBold,
                            align = TextAlign.Start, maxLines = 2, numerosFijos = false, sombra = sombra, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(2.dp))
                        OnixText(d.rec.artista, size = o.text(14), color = tenue, weight = FontWeight.Medium, align = TextAlign.Start,
                            numerosFijos = false, sombra = sombra, modifier = Modifier.fillMaxWidth())
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(Modifier.size(48.dp).clip(CircleShape).background(e.sobreFoto).tocableHundido({ onPlay(canciones, i) }, 0.9f), contentAlignment = Alignment.Center) {
                        Icon(if (esta && player.isPlaying) IconosRepro.pausa else IconosRepro.play, if (esta && player.isPlaying) "Pausar" else "Escuchar",
                            tint = Color(0xFF151417), modifier = Modifier.size(24.dp))
                    }
                }
            }
            }
        }
        // La tira de las 10: dónde vas, y tocar una lleva a ella.
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (extra == 1) {
                val elegida = estado.currentPage == 0
                Box(
                    Modifier.weight(1f).aspectRatio(1f).graphicsLayer { alpha = if (elegida) 1f else 0.55f }
                        .clip(RoundedCornerShape(6.dp))
                        .then(if (elegida) Modifier.border(2.dp, e.texto, RoundedCornerShape(6.dp)) else Modifier)
                        .clickableSinOnda { alcance.launch { estado.animateScrollToPage(0) } },
                ) { dev.moros.onix.grimorio.MiniaturaGrimorio(Modifier.fillMaxSize()) }
            }
            hoy.forEachIndexed { i, d ->
                val elegida = estado.currentPage == i + extra
                val mini = rememberImagenRemota(d.rec.portada)
                Box(
                    Modifier.weight(1f).aspectRatio(1f).graphicsLayer { alpha = if (elegida) 1f else 0.45f }
                        .clip(RoundedCornerShape(6.dp)).background(e.tarjeta)
                        .then(if (elegida) Modifier.border(2.dp, e.texto, RoundedCornerShape(6.dp)) else Modifier)
                        .clickableSinOnda { alcance.launch { estado.animateScrollToPage(i + extra) } },
                ) { ImagenSuave(mini, Modifier.fillMaxSize()) }
            }
        }
    }
}

/** Qué tan clara es la franja de abajo de una portada (el 45 % de abajo, donde va el texto): 0 = negra, 1 = blanca. */
private fun claridadAbajo(img: androidx.compose.ui.graphics.ImageBitmap): Float = runCatching {
    val original = img.asAndroidBitmap()
    val suave = if (original.config == android.graphics.Bitmap.Config.HARDWARE) original.copy(android.graphics.Bitmap.Config.ARGB_8888, false) else original
    val chico = android.graphics.Bitmap.createScaledBitmap(suave, 16, 16, true)
    val px = IntArray(16 * 7)
    chico.getPixels(px, 0, 16, 0, 9, 16, 7)
    px.map { c ->
        val r = (c shr 16) and 0xFF
        val g = (c shr 8) and 0xFF
        val b = c and 0xFF
        (0.2126f * r + 0.7152f * g + 0.0722f * b) / 255f
    }.average().toFloat()
}.getOrDefault(0f)

/** La luz de ambiente a partir del color de una portada: su tono, poca saturación; tenue en oscuro, aún más en claro. */
internal fun luzDe(c: Color, oscuro: Boolean): Color {
    val hsv = FloatArray(3)
    android.graphics.Color.colorToHSV(android.graphics.Color.rgb((c.red * 255).toInt(), (c.green * 255).toInt(), (c.blue * 255).toInt()), hsv)
    return if (oscuro) Color.hsl(hsv[0], 0.3f, 0.3f, alpha = 0.28f) else Color.hsl(hsv[0], 0.35f, 0.72f, alpha = 0.22f)
}

/**
 * Un mix con portada "Franja": las portadas de sus canciones y, abajo, una franja de
 * color (su propio tono, sacado del nombre) con el nombre en letra antigua y "Mix de Foster". Debajo, la descripción.
 */
@Composable
private fun TarjetaMixFranja(m: Mix, onClick: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val forma = RoundedCornerShape(16.dp)
    val tono = remember(m.id) { ((m.id.hashCode() % 360) + 360) % 360 }.toFloat()
    Column(Modifier.width(152.dp).tocableHundido(onClick, hundir = 0.96f)) {
        Box(Modifier.size(152.dp).clip(forma)) {
            PlaylistCover(m.comoPlaylist(), m.canciones, size = 152.dp, plana = true)
            Column(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().height(56.dp)
                    .background(Color.hsl(tono, 0.3f, 0.2f, alpha = 0.92f)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.Center,
            ) {
                OnixText(m.nombre, size = 20.sp, color = Color(0xFFF6F1EA), fontOverride = CormorantGaramond, weight = FontWeight.SemiBold,
                    align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                OnixText("Mix de Foster", size = o.text(11), color = Color(0xA8F6F1EA), align = TextAlign.Start, modifier = Modifier.fillMaxWidth())
            }
        }
        Spacer(Modifier.height(8.dp))
        OnixText(m.descripcion, size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
    }
}

/** Volver a escuchar: 3 filas que se deslizan a los lados; cada columna mide casi el ancho (se asoma la siguiente). */
@Composable
private fun VolverAEscuchar(canciones: List<Song>, player: PlayerState, onPlay: (List<Song>, Int) -> Unit, onMenu: (Song) -> Unit) {
    val ancho = (LocalConfiguration.current.screenWidthDp - 64).dp
    LazyHorizontalGrid(
        rows = GridCells.Fixed(3),
        modifier = Modifier.fillMaxWidth().height(64.dp * 3),
        contentPadding = PaddingValues(horizontal = 16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        itemsIndexed(canciones, key = { _, s -> "v-" + s.id }) { i, s ->
            Box(Modifier.width(ancho)) {
                FilaInicio(s, s.artist, sonando = player.song?.id == s.id, conMargen = false, onClick = { onPlay(canciones, i) }, onMantener = { onMenu(s) })
            }
        }
    }
}

/** Una canción en fila de 64: portada de 48, título y una línea tenue. La que suena, en negritas. */
@Composable
private fun FilaInicio(s: Song, linea: String, sonando: Boolean, conMargen: Boolean = true, onClick: () -> Unit, onMantener: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    Row(
        Modifier.fillMaxWidth().height(64.dp).toqueSinOnda(onClick, onMantener).then(if (conMargen) Modifier.padding(horizontal = 16.dp) else Modifier),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ArtThumb(s, 48.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            OnixText(s.title, size = o.text(15), color = e.texto, weight = if (sonando) FontWeight.ExtraBold else FontWeight.SemiBold,
                align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(2.dp))
            OnixText(linea, size = o.text(13), color = e.tenue, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
    }
}

/** Tres números: horas en 7 días, tu artista de la semana y tu racha de días seguidos. */
@Composable
private fun TuSemana(s: Semana) {
    val o = Onix.current
    val e = Onix.inicio
    val forma = RoundedCornerShape(16.dp)
    val horas = if (s.horas < 1f) "${(s.horas * 60).toInt()} min" else "${s.horas.toInt()} h"
    Column(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(forma).background(e.tarjeta).border(1.dp, e.linea, forma).padding(vertical = 16.dp)) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        listOf(horas to "escuchadas", (s.artista ?: "—") to "tu artista", "${s.racha} ${if (s.racha == 1) "día" else "días"}" to "de racha").forEachIndexed { i, (valor, que) ->
            if (i > 0) Box(Modifier.width(1.dp).height(40.dp).background(e.linea))
            Column(Modifier.weight(1f).padding(horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                OnixText(valor, size = o.text(20), color = e.texto, weight = FontWeight.ExtraBold, letterSpacing = (-0.4).sp, numerosFijos = false, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(2.dp))
                OnixText(que, size = o.text(12), color = e.tenue, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            }
        }
    }
    // Los 7 días en barritas (hoy, la última, resaltada).
    if (s.dias.isNotEmpty()) {
        val max = s.dias.maxOf { it.second }.coerceAtLeast(1L)
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 16.dp).fillMaxWidth().height(72.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            s.dias.forEachIndexed { i, (inicial, ms) ->
                val hoy = i == s.dias.lastIndex
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                    Box(
                        Modifier.fillMaxWidth().height((52f * ms / max).coerceAtLeast(4f).dp).clip(RoundedCornerShape(4.dp))
                            .background(if (hoy) e.principal else e.texto.copy(alpha = 0.16f)),
                    )
                    Spacer(Modifier.height(4.dp))
                    OnixText(inicial, size = o.text(11), color = if (hoy) e.texto else e.tenue, weight = FontWeight.Bold)
                }
            }
        }
    }
    }
}

/** Un estreno en tarjeta ancha (280 × 160): portada, "NUEVO", título en letra antigua y artista · año. */
@Composable
private fun TarjetaEstreno(es: Estrenos.Estreno, onClick: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val forma = RoundedCornerShape(16.dp)
    val portada = rememberImagenRemota(es.lista.portada, grande = true)
    Box(Modifier.size(280.dp, 160.dp).clip(forma).background(e.tarjeta).tocableHundido(onClick, 0.97f)) {
        ImagenSuave(portada, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Color.Black.copy(alpha = 0.7f), 0.75f to Color.Transparent)))
        Column(Modifier.align(Alignment.BottomStart).padding(16.dp)) {
            Box(Modifier.clip(RoundedCornerShape(6.dp)).background(e.sobreFoto).padding(horizontal = 8.dp, vertical = 2.dp)) {
                OnixText("NUEVO", size = o.text(11), color = Color(0xFF151417), weight = FontWeight.ExtraBold, letterSpacing = 1.sp)
            }
            Spacer(Modifier.height(6.dp))
            OnixText(es.lista.titulo, size = 26.sp, color = e.sobreFoto, fontOverride = CormorantGaramond, weight = FontWeight.SemiBold,
                align = TextAlign.Start, numerosFijos = false, modifier = Modifier.width(248.dp))
            OnixText(listOfNotNull(es.artista, es.lista.anio).joinToString(" · "), size = o.text(13), color = e.sobreFotoTenue, align = TextAlign.Start, numerosFijos = false)
        }
    }
}

/** Lo que escuchabas este mismo día hace un año: tres portadas encimadas y la fecha. Tocar = suenan. */
@Composable
private fun HaceUnAnio(canciones: List<Song>, onClick: () -> Unit) {
    val o = Onix.current
    val e = Onix.inicio
    val forma = RoundedCornerShape(16.dp)
    val fecha = remember {
        SimpleDateFormat("d 'de' MMMM 'de' yyyy", Locale("es", "MX")).format(Date(System.currentTimeMillis() - 365 * DIA_MS))
    }
    Row(
        Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(forma).background(e.tarjeta).border(1.dp, e.linea, forma)
            .tocableHundido(onClick, 0.98f).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(88.dp)) {
            canciones.take(3).forEachIndexed { i, s ->
                Box(Modifier.offset((i * 12).dp, (i * 10).dp).graphicsLayer { rotationZ = (i - 1) * 8f }.border(3.dp, e.texto, RoundedCornerShape(8.dp)).padding(3.dp)) {
                    ArtThumb(s, 56.dp)
                }
            }
        }
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            OnixText(fecha, size = 22.sp, color = e.texto, fontOverride = CormorantGaramond, weight = FontWeight.SemiBold, align = TextAlign.Start,
                maxLines = 2, numerosFijos = false, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            val primera = canciones.first()
            OnixText("Ese día escuchabas ${canciones.size} ${if (canciones.size == 1) "canción" else "canciones"}; la que más, «${primera.title}».",
                size = o.text(13), color = e.tenue, align = TextAlign.Start, maxLines = 3, numerosFijos = false, modifier = Modifier.fillMaxWidth())
        }
    }
}

private fun haceCuanto(ms: Long, ahora: Long = System.currentTimeMillis()): String {
    val dias = ((ahora - ms) / DIA_MS).coerceAtLeast(0)
    return when {
        ms <= 0 -> "hace mucho"
        dias < 60 -> "hace $dias días"
        dias < 365 -> "hace ${dias / 30} meses"
        dias < 730 -> "hace un año"
        else -> "hace ${dias / 365} años"
    }
}
