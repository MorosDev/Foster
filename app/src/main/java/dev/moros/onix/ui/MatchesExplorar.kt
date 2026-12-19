package dev.moros.onix.ui

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.moros.onix.data.Categorias
import dev.moros.onix.data.EtiquetasMb
import dev.moros.onix.data.FilaDescubrir
import dev.moros.onix.data.ListasYt
import dev.moros.onix.data.Playlist
import dev.moros.onix.data.PlaylistStore
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.Remotas
import dev.moros.onix.data.Song
import dev.moros.onix.data.normalTexto
import dev.moros.onix.theme.CormorantGaramond
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.serialization.Serializable
import kotlinx.serialization.decodeFromString
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

internal const val MIS_MATCHES = "onix-matches"
internal const val MATCH_FAVORITAS = "match-favoritas"
internal const val MATCH_DESCARGAS = "match-descargas"

/** Una ronda no se reordena cuando guardar una canción modifica el perfil en segundo plano. */
internal fun rondaMatches(canciones: List<Recomendacion>, vistas: Set<String>, guardadas: Set<String>): List<Recomendacion> {
    val candidatas = canciones.distinctBy { it.clave }.filter { it.ytId != null && it.clave !in guardadas }
        .sortedBy { it.clave in vistas }
    val distintas = candidatas.distinctBy { artistaPrincipal(it.artista).lowercase() }
    return (distintas + candidatas).distinctBy { it.clave }.take(10)
}

@Serializable
internal data class Hallazgo(val pista: Recomendacion, val destino: String, val nombre: String)

internal fun conHallazgo(historial: List<Hallazgo>, nuevo: Hallazgo) =
    (listOf(nuevo) + historial.filterNot { it.pista.clave == nuevo.pista.clave }).take(500)

internal data class LugarMatch(val id: String, val nombre: String, val icono: ImageVector, val lista: Playlist? = null)

@Composable
internal fun MatchesExplorar(
    sugeridas: List<Recomendacion>, momento: MomentoExplorar, momentos: List<MomentoExplorar>, delMix: List<Recomendacion>,
    filas: List<FilaDescubrir>, onCola: (Recomendacion) -> Unit, onGuardar: (Recomendacion, String) -> Unit,
    contenido: (String) -> List<Song>, onPlay: (List<Song>, Int, String) -> Unit,
    sonando: Boolean, pausar: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = rememberPreferenciasMix()
    val store = remember(context) { PlaylistStore.get(context) }
    val playlists by store.playlists.collectAsState()
    val destinos = remember(playlists) {
        listOf(LugarMatch(MIS_MATCHES, "Mis matches", Icons.Outlined.Style),
            LugarMatch(MATCH_FAVORITAS, "Favoritos", Icons.Filled.Favorite),
            LugarMatch(MATCH_DESCARGAS, "Descargas", Icons.Outlined.FileDownload)) +
            playlists.filterNot { it.soloLectura || it.id == MIS_MATCHES }.map { LugarMatch(it.id, it.nombre, Icons.Outlined.MusicNote, it) }
    }
    var destino by remember { mutableStateOf(prefs.getString("destino", MIS_MATCHES) ?: MIS_MATCHES) }
    val activo = destinos.firstOrNull { it.id == destino } ?: destinos.first()
    var vistas by remember { mutableStateOf(prefs.getStringSet("vistas", null).orEmpty().toSet()) }
    var guardadas by remember { mutableStateOf(prefs.getStringSet("matches", null).orEmpty().toSet()) }
    var historial by remember { mutableStateOf(runCatching {
        Json.decodeFromString<List<Hallazgo>>(prefs.getString("historial_v1", "[]") ?: "[]")
    }.getOrDefault(emptyList())) }
    var ronda by remember { mutableStateOf<List<Recomendacion>>(emptyList()) }
    var fuente by remember { mutableStateOf<List<Recomendacion>>(emptyList()) }
    var indice by remember { mutableIntStateOf(0) }
    var abierta by remember { mutableStateOf(false) }
    var panel by remember { mutableStateOf("") }
    var filtro by remember { mutableStateOf("") }
    var genero by remember { mutableStateOf(false) }
    var regresar by remember { mutableStateOf(false) }
    var pendiente by remember { mutableStateOf<String?>(null) }
    var seleccion by remember { mutableStateOf<LugarMatch?>(null) }
    val c = ronda.getOrNull(indice)
    fun persistir() {
        prefs.edit().putStringSet("vistas", vistas).putStringSet("matches", guardadas)
            .putString("historial_v1", Json.encodeToString(historial)).apply()
    }
    // Recupera datos disponibles de la versión que solo guardaba claves, sin consultar proveedores.
    LaunchedEffect(playlists, sugeridas, delMix) {
        if (prefs.contains("historial_v1") || guardadas.isEmpty()) return@LaunchedEffect
        val previas = playlists.firstOrNull { it.id == MIS_MATCHES }?.remotas.orEmpty().map { it.comoRecomendacion() }
        historial = (previas + sugeridas + delMix).filter { it.clave in guardadas && it.ytId != null }
            .distinctBy { it.clave }.map { Hallazgo(it, "", "Anterior") }
    }
    fun iniciar(cs: List<Recomendacion>, titulo: String = "", esGenero: Boolean = false) {
        filtro = titulo
        genero = esGenero
        fuente = cs
        ronda = rondaMatches(cs, vistas, guardadas)
        indice = 0
        regresar = false
        panel = ""
        abierta = true
    }
    fun decidir(guardar: Boolean, donde: LugarMatch = activo) {
        val pista = c ?: return
        if (guardar) {
            onGuardar(pista, donde.id)
            historial = conHallazgo(historial, Hallazgo(pista, donde.id, donde.nombre))
            guardadas = (guardadas + pista.clave).toList().takeLast(500).toSet()
            Toast.makeText(context, "Match · " + donde.nombre, Toast.LENGTH_SHORT).show()
        }
        vistas = ((vistas - pista.clave) + pista.clave).toList().takeLast(500).toSet()
        persistir()
        regresar = !guardar
        indice++
    }
    fun elegir(d: LugarMatch) {
        if (panel == "una") decidir(true, d) else {
            destino = d.id
            prefs.edit().putString("destino", destino).apply()
        }
        panel = ""
    }
    fun cerrar() { panel = ""; pendiente = null; abierta = false }
    LaunchedEffect(pendiente, destinos) {
        val creada = destinos.firstOrNull { it.id == pendiente } ?: return@LaunchedEffect
        pendiente = null
        elegir(creada)
    }
    InvitacionMatches(sugeridas, activo.nombre, activo.icono,
        { if (c != null) abierta = true else iniciar(sugeridas) }, { panel = "destino" })

    @Composable
    fun panelDestino() {
        if (panel == "destino" || panel == "una") {
            DestinosMatches(destinos, activo, if (panel == "una") c else null, contenido, ::elegir,
                crear = { nombre ->
                    if (pendiente == null) {
                        val pl = Playlist(nombre = nombre)
                        pendiente = pl.id
                        store.crear(pl)
                    }
                },
                ver = { seleccion = it; panel = "coleccion" },
                cerrar = { pendiente = null; panel = "" })
        } else if (panel == "coleccion") seleccion?.let { d ->
            val temas = contenido(d.id)
            ListaExplorar(d.nombre, "${temas.size} canciones", temas.map {
                Remotas.recomendacion(it) ?: Recomendacion("local:" + it.id, it.title, it.artist)
            }, { panel = "destino" }, { cerrar(); onPlay(temas, it, d.nombre) },
                { rec ->
                    onCola(rec)
                    Toast.makeText(context, "Añadida a la cola", Toast.LENGTH_SHORT).show()
                }, agregar = true)
        }
    }
    if (!abierta) { panelDestino(); return }
    // Las barras del sistema se miden aquí, en la ventana de la app: dentro del diálogo algunos teléfonos (Samsung con
    // botones) las reportan en cero y la fila del destino quedaba escondida bajo los botones de Android.
    val barrasApp = WindowInsets.systemBars.asPaddingValues()
    val barras = WindowInsets(top = barrasApp.calculateTopPadding(), bottom = barrasApp.calculateBottomPadding())
    Dialog(onDismissRequest = ::cerrar, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val muestra = rememberMuestraMatch()
        DisposableEffect(c?.clave) { onDispose { muestra.detener() } }
        fun escuchar(repetir: Boolean = false) {
            if (c == null) return
            if (sonando && (!muestra.activa || repetir)) pausar()
            muestra.alternar(c, repetir)
        }
        fun cola() {
            if (c != null) {
                onCola(c)
                Toast.makeText(context, "Añadida a la cola", Toast.LENGTH_SHORT).show()
            }
            panel = ""
        }
        val motivo = remember(filas, c, filtro) {
            val semilla = filas.firstOrNull { f -> !f.delMismo && f.canciones.any { it.clave == c?.clave } }?.artistaSemilla
            when {
                filtro.isNotEmpty() -> if (genero) "Explorando $filtro" else "Para tu momento «$filtro»"
                semilla != null -> "Si te gusta $semilla"
                else -> "Por lo que escuchas"
            }
        }
        PantallaMatches(c, indice + 1, ronda.size, historial.size, filtro, genero, motivo,
            activo.nombre, activo.icono, muestra, ::cerrar, { panel = it }, barras = barras,
            paraTi = { if (filtro.isNotBlank() || c == null) iniciar(sugeridas) },
            otraRonda = { iniciar(fuente, filtro, genero) },
            atras = if (!regresar || indice < 1) null else ({
                indice--
                vistas = vistas - ronda[indice].clave
                persistir()
                regresar = false
            }), escuchar = { escuchar() }, cola = ::cola, confirmar = { decidir(it) })
        panelDestino()
        when (panel) {
            "Género", "Momento" -> FiltrosMatches(panel == "Género", momentos, momento, delMix, sugeridas, filas,
                { panel = "" }, { nombre, temas -> iniciar(temas, nombre, panel == "Género") })
            "opciones" -> if (c != null) OpcionesMatch(c, { panel = "" }, { panel = "una" },
                ::cola, { panel = ""; escuchar(true) }, { panel = "historial" })
            "historial" -> HistorialMatches(historial, { panel = "" }, { panel = "destino" },
                tocar = { i ->
                    cerrar()
                    onPlay(historial.map { Remotas.registrar(it.pista) }, i, "Mis matches")
                },
                quitar = { h ->
                    historial = historial - h
                    guardadas = guardadas - h.pista.clave
                    persistir()
                })
        }
    }
}

@Composable
private fun DestinosMatches(
    destinos: List<LugarMatch>, activo: LugarMatch, soloUna: Recomendacion?, contenido: (String) -> List<Song>,
    elegir: (LugarMatch) -> Unit, crear: (String) -> Unit, ver: (LugarMatch) -> Unit, cerrar: () -> Unit,
) {
    val e = Onix.inicio
    val o = Onix.current
    val rosa = if (e.oscuro) rosaMatch else Color(0xff8a3055)
    var nueva by remember { mutableStateOf(false) }
    var nombre by remember { mutableStateOf("") }
    HojaExplorar(if (soloUna == null) "Guardar matches en…" else "Guardar esta canción en…", cerrar) {
        if (nueva) {
            OnixField(nombre, { nombre = it.take(80) }, "Nombre de la playlist", Modifier.fillMaxWidth())
            Row(Modifier.padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                AccionExplorar("Volver", Icons.Outlined.ArrowBack) { nueva = false }
                if (nombre.isNotBlank()) AccionExplorar("Crear", Icons.Outlined.Add, true) { crear(nombre.trim()) }
            }
        } else LazyColumn(contentPadding = PaddingValues(bottom = 18.dp)) {
            item {
                OnixText(if (soloUna == null) "Elige dónde guardar al deslizar a la derecha. Puedes cambiarlo en cualquier momento."
                    else "Solo para ${soloUna.titulo}. Los próximos matches irán a ${activo.nombre}.", o.text(14), e.tenue,
                    Modifier.padding(bottom = 10.dp), align = TextAlign.Start, maxLines = 4, numerosFijos = false)
            }
            items(destinos.size + 1) { i ->
                if (i == 3) {
                    Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                        OnixText("Tus playlists", o.text(17), e.texto, Modifier.weight(1f), align = TextAlign.Start, weight = FontWeight.Bold)
                        OnixText("＋ Nueva", o.text(14), rosa, Modifier.clickableSinOnda { nueva = true }.padding(vertical = 12.dp),
                            weight = FontWeight.Bold)
                    }
                } else {
                    val d = destinos[if (i > 3) i - 1 else i]
                    val cs = contenido(d.id)
                    val seleccionada = soloUna == null && d.id == activo.id
                    val tonos = when (d.id) {
                        MATCH_FAVORITAS -> listOf(Color(0xff845ce8), Color(0xff3f306a))
                        MATCH_DESCARGAS -> listOf(Color(0xff409681), Color(0xff164341))
                        else -> listOf(Color(0xffed917e), Color(0xff802754))
                    }
                    Row(Modifier.fillMaxWidth().heightIn(min = 62.dp), verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).clickableSinOnda { elegir(d) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (d.lista != null) PlaylistCover(d.lista, cs, 44.dp)
                            else Box(Modifier.size(44.dp).background(Brush.linearGradient(tonos), RoundedCornerShape(11.dp)),
                                contentAlignment = Alignment.Center) { Icon(d.icono, null, tint = Color.White) }
                            Column(Modifier.weight(1f)) {
                                OnixText(d.nombre, o.text(15), if (seleccionada) rosa else e.texto,
                                    weight = if (seleccionada) FontWeight.Bold else FontWeight.Medium, numerosFijos = false)
                                OnixText(if (cs.size == 1) "1 canción" else "${cs.size} canciones", o.text(12), e.tenue)
                            }
                            if (seleccionada) Icon(Icons.Outlined.CheckCircle, "Destino actual", tint = rosa)
                            else Box(Modifier.size(20.dp).border(1.dp, e.tenue.copy(alpha = .45f), CircleShape))
                        }
                        if (soloUna == null) ControlSlot(size = 36, onClick = { ver(d) }) {
                            Icon(Icons.Outlined.ChevronRight, "Ver " + d.nombre, Modifier.size(18.dp), tint = e.tenue)
                        }
                    }
                }
            }
            item {
                OnixText("En Descargas, cada match inicia una descarga al dispositivo.", o.text(12), e.tenue,
                    Modifier.padding(top = 12.dp), maxLines = 2, align = TextAlign.Start)
            }
        }
    }
}

@Composable
private fun HistorialMatches(
    historial: List<Hallazgo>, cerrar: () -> Unit, destino: () -> Unit, tocar: (Int) -> Unit, quitar: (Hallazgo) -> Unit,
) {
    val e = Onix.inicio
    val o = Onix.current
    HojaExplorar("Historial de matches", cerrar) {
        LazyColumn(contentPadding = PaddingValues(bottom = 14.dp)) {
            item {
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(17.dp)) {
                    Box(Modifier.size(100.dp).clip(RoundedCornerShape(15.dp)).background(e.tarjeta), contentAlignment = Alignment.Center) {
                        if (historial.isEmpty()) Icon(Icons.Filled.Favorite, null, Modifier.size(38.dp), tint = rosaMatch)
                        else Column { repeat(2) { fila ->
                            Row { repeat(2) { j ->
                                val c = historial[(fila * 2 + j) % historial.size].pista
                                Box(Modifier.size(50.dp)) { ImagenSuave(rememberPortadaMix(c), Modifier.fillMaxSize()) }
                            } }
                        } }
                    }
                    Column(Modifier.weight(1f)) {
                        OnixText("Tus matches", o.text(28), e.texto, fontOverride = CormorantGaramond, weight = FontWeight.SemiBold)
                        OnixText("${historial.size} canciones", o.text(13), e.tenue, Modifier.padding(bottom = 9.dp))
                        if (historial.isNotEmpty()) AccionExplorar("Escuchar", Icons.Filled.PlayArrow, true) { tocar(0) }
                    }
                }
                AccionExplorar("Cambiar destino", Icons.Outlined.Tune, pulsar = destino)
                Spacer(Modifier.height(10.dp))
            }
            items(historial.size, key = { historial[it].pista.clave }) { i ->
                val h = historial[i]
                FilaHoja(h.pista, { tocar(i) }, { quitar(h) }, h.nombre, Icons.Outlined.RemoveCircleOutline, "Quitar del historial ")
            }
            item {
                OnixText("Quitar del historial conserva la canción en su destino. Escuchar esta selección sustituye la cola de Explorar.",
                    o.text(12), e.tenue, Modifier.padding(top = 12.dp), align = TextAlign.Start, maxLines = 4)
            }
        }
    }
}

@Composable
private fun OpcionesMatch(
    c: Recomendacion, cerrar: () -> Unit, guardar: () -> Unit, cola: () -> Unit, repetir: () -> Unit, historial: () -> Unit,
) {
    val e = Onix.inicio
    val o = Onix.current
    HojaExplorar("Opciones", cerrar) {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Row(Modifier.padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ImagenSuave(rememberPortadaMix(c), Modifier.size(46.dp).clip(RoundedCornerShape(9.dp)))
                Column {
                    OnixText(c.titulo, o.text(15), e.texto, weight = FontWeight.Bold, numerosFijos = false)
                    OnixText(c.artista, o.text(13), e.tenue, numerosFijos = false)
                }
            }
            listOf(Triple(Icons.Outlined.FavoriteBorder, "Guardar esta canción en…", guardar),
                Triple(Icons.Outlined.PlaylistAdd, "Añadir a la cola", cola), Triple(Icons.Outlined.Replay, "Repetir muestra", repetir),
                Triple(Icons.Outlined.Style, "Ver mis matches", historial)).forEach { (icono, texto, accion) ->
                Row(Modifier.fillMaxWidth().heightIn(min = 50.dp).clickableSinOnda(accion),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(11.dp)) {
                    Icon(icono, null, tint = e.texto)
                    OnixText(texto, o.text(15), e.texto)
                }
                Spacer(Modifier.fillMaxWidth().height(1.dp).background(e.linea))
            }
            OnixText("Pasar solo salta esta canción por ahora.", o.text(13), e.tenue, Modifier.padding(vertical = 14.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FiltrosMatches(
    genero: Boolean, momentos: List<MomentoExplorar>, actual: MomentoExplorar, mix: List<Recomendacion>,
    sugeridas: List<Recomendacion>, filas: List<FilaDescubrir>, cerrar: () -> Unit, elegir: (String, List<Recomendacion>) -> Unit,
) {
    val e = Onix.inicio
    val context = LocalContext.current
    val o = Onix.current
    val nombres = if (genero) Categorias.GENEROS.map { it.first } else momentos.map { it.boton }
    var esperando by remember { mutableStateOf<String?>(null) }
    var error by remember { mutableStateOf(false) }
    fun disponibles(nombre: String): List<Recomendacion> {
        val m = if (genero) null else momentos.firstOrNull { it.boton == nombre }
        if (m == actual) return mix.filter { it.ytId != null }
        if (m != null && m.semillas.isNotEmpty()) return candidatasPropias(m.semillas, filas).filter { it.ytId != null }
        val cat = Categorias.deAnimo(m?.animo ?: nombre)
        val conocidas = ListasYt.estado[cat.clave] ?: ListasYt.guardadas(context, cat)
        val etiquetas = if (genero) sugeridas.filter { c ->
            EtiquetasMb.de(c.artista).any { normalTexto(EtiquetasMb.normalEtiqueta(it)) == normalTexto(EtiquetasMb.normalEtiqueta(nombre)) }
        } else emptyList()
        return (etiquetas + conocidas.orEmpty().flatMap { it.canciones }).filter { it.ytId != null && !esRelleno(it) }
    }
    // Solo al elegir un filtro sin material. Las pulsaciones repetidas comparten la petición de ListasYt.
    LaunchedEffect(esperando) {
        val nombre = esperando ?: return@LaunchedEffect
        val m = if (genero) null else momentos.firstOrNull { it.boton == nombre }
        var temas = disponibles(nombre)
        if (temas.isEmpty() && m != actual && m?.semillas.isNullOrEmpty()) {
            val cat = Categorias.deAnimo(m?.animo ?: nombre)
            kotlinx.coroutines.delay(450)
            ListasYt.pedir(context, cat)
            for (intento in 1..60) {
                if (!ListasYt.cargando(cat.clave) || temas.isNotEmpty()) break
                kotlinx.coroutines.delay(250)
                temas = disponibles(nombre)
            }
            temas = disponibles(nombre)
        }
        if (temas.isEmpty()) { error = true; esperando = null }
        else elegir(nombre, temas)
    }
    HojaExplorar(if (genero) "Elige un género" else "Elige un momento", cerrar) {
        Column(Modifier.verticalScroll(rememberScrollState()).padding(bottom = 14.dp)) {
            OnixText("Cambia la música de la próxima ronda. Tus matches se conservan.", o.text(14), e.tenue,
                align = TextAlign.Start, maxLines = 3)
            FlowRow(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)) {
                nombres.distinct().forEach { nombre ->
                    val elegido = esperando == nombre
                    OnixText(nombre, o.text(14), if (elegido) e.sobrePrincipal else e.texto,
                        Modifier.clip(CircleShape).background(if (elegido) e.principal else e.texto.copy(alpha = .09f))
                            .clickableSinOnda { if (esperando == null) { error = false; esperando = nombre } }.padding(14.dp, 10.dp))
                }
            }
            if (esperando != null || error) OnixText(if (error) "No hay canciones disponibles. Prueba otro filtro." else "Preparando la ronda…",
                o.text(14), e.tenue, maxLines = 2)
        }
    }
}
