package dev.moros.onix.ui

import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import dev.moros.onix.theme.Onix
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import dev.moros.onix.data.ResultadosBusqueda
import dev.moros.onix.data.YouTubeMusica
import dev.moros.onix.data.hayInternet
import androidx.compose.runtime.remember
import dev.moros.onix.data.Servicio
import dev.moros.onix.data.MemoriaBusqueda

import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import dev.moros.onix.data.ContadorYt
import dev.moros.onix.data.GrupoBusqueda
import dev.moros.onix.data.InnerTube
import dev.moros.onix.data.PaginasBusqueda
import dev.moros.onix.data.SugerenciasRed
import dev.moros.onix.data.cantidad
import dev.moros.onix.data.ordenar
import dev.moros.onix.data.sugerenciasLocales
import dev.moros.onix.data.visibles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal data class BusquedaExplorar(
    val resultados: ResultadosBusqueda,
    val terminada: Boolean,
    val conMas: Set<GrupoBusqueda>,
    val cargando: GrupoBusqueda?,
    val aviso: Pair<GrupoBusqueda, String>?,
    val ampliar: (GrupoBusqueda) -> Unit,
)

@Composable
internal fun recordarBusqueda(texto: String?, intento: Int): BusquedaExplorar {
    val context = LocalContext.current
    val activo = Servicio.YOUTUBE.activo
    val memoria = remember(activo, intento) { MemoriaBusqueda { android.os.SystemClock.elapsedRealtime() } }
    val consulta = texto.orEmpty().trim()
    return key(consulta, intento, activo) {
        var paginas by remember { mutableStateOf(PaginasBusqueda()) }
        var terminada by remember { mutableStateOf(false) }
        var cargando by remember { mutableStateOf<GrupoBusqueda?>(null) }
        var aviso by remember { mutableStateOf<Pair<GrupoBusqueda, String>?>(null) }
        val scope = rememberCoroutineScope()
        LaunchedEffect(Unit) {
            if (consulta.isNotEmpty() && activo) {
                val previo = memoria.leer(consulta)
                if (previo != null) paginas = PaginasBusqueda(previo)
                else if (hayInternet(context)) {
                    YouTubeMusica.buscarConPaginas(context, consulta).collect { paginas = PaginasBusqueda(it) }
                    val ordenado = withContext(Dispatchers.Default) { paginas.datos.ordenar(consulta) }
                    paginas = PaginasBusqueda(ordenado)
                    memoria.guardar(consulta, ordenado)
                }
            }
            terminada = true
        }
        val visibles = remember(paginas) { paginas.datos.visibles(paginas.limites) }
        val conMas = if (terminada) GrupoBusqueda.entries.filter { paginas.hayMas(it) }.toSet() else emptySet()
        BusquedaExplorar(visibles, terminada, conMas, cargando, aviso) { grupo ->
            if (cargando == null && grupo in conMas && activo) {
                cargando = grupo
                aviso = null
                scope.launch {
                    try {
                        val antes = paginas
                        val siguiente = antes.ampliar(grupo) { paso ->
                            if (!Servicio.YOUTUBE.activo || !hayInternet(context) || ContadorYt.pausaBusqueda()) null
                            else withContext(Dispatchers.IO) { InnerTube.paginaBusqueda(consulta, grupo, paso) }
                        }
                        if (siguiente == null) {
                            aviso = grupo to if (ContadorYt.pausaBusqueda()) "YouTube ha limitado las consultas. Inténtalo más tarde."
                                else "No se pudo cargar la página. Conservamos los resultados."
                        } else {
                            paginas = siguiente
                            if (siguiente.datos !== antes.datos) {
                                memoria.guardar(consulta, siguiente.datos)
                                if (siguiente.datos.cantidad(grupo) == antes.datos.cantidad(grupo)) {
                                    aviso = grupo to "Esta página no trajo resultados nuevos."
                                }
                            }
                        }
                    } finally {
                        cargando = null
                    }
                }
            }
        }
    }
}

// El presupuesto se comparte al cerrar y volver a abrir Explorar.
private val sugerenciasDeSesion = SugerenciasRed { android.os.SystemClock.elapsedRealtime() }

// Los textos parciales solo salen del teléfono si se activan las sugerencias de internet.
@Composable
internal fun recordarSugerencias(
    consulta: String, buscada: String?, recientes: List<String>,
    biblioteca: List<dev.moros.onix.data.Song>, opciones: OpcionesBusqueda, escribiendo: Boolean,
): List<String> {
    val context = LocalContext.current
    val activo = Servicio.YOUTUBE.activo && opciones.internet && escribiendo
    val t = consulta.trim()
    return key(t, buscada, opciones.sugerir, activo) {
        val lista by produceState(emptyList<String>(), recientes, biblioteca) {
            value = emptyList()
            if (t.length < 2 || t == buscada) return@produceState
            val locales = if (!opciones.sugerir) emptyList() else withContext(Dispatchers.Default) {
                sugerenciasLocales(t, recientes.asSequence() + biblioteca.asSequence().flatMap { sequenceOf(it.title, it.artist) })
            }
            value = locales
            if (!activo || t.length < 3) return@produceState
            kotlinx.coroutines.delay(750)
            if (!hayInternet(context) || !ContadorYt.admiteSugerencias()) return@produceState
            val nuevas = sugerenciasDeSesion.obtener(t) { q ->
                withContext(Dispatchers.IO) {
                    if (!Servicio.YOUTUBE.activo || !ContadorYt.admiteSugerencias()) null
                    else ContadorYt.comoFondo(true) { InnerTube.sugerencias(q) }
                }
            }.filterNot { it.equals(t, true) || it.isBlank() }
            value = (locales.take(3) + nuevas + locales.drop(3)).distinctBy { it.lowercase() }.take(6)
        }
        lista
    }
}

internal enum class RadioExplorar { EN_VIVO, DE_ARTISTAS }

internal fun LazyListScope.seccionRadio(tipo: RadioExplorar, contenido: @Composable () -> Unit) =
    itemSuave(key = tipo.name, contenido = contenido)

@Composable
internal fun MasDeBusqueda(busqueda: BusquedaExplorar, grupo: GrupoBusqueda) {
    val o = Onix.current
    val p = o.palette
    val aviso = busqueda.aviso?.takeIf { it.first == grupo }?.second
    Column(Modifier.fillMaxWidth()) {
        if (aviso != null) OnixText(aviso, size = o.text(13), color = p.textSecondary, maxLines = 3,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp))
        if (grupo in busqueda.conMas) {
            val accion = if (busqueda.cargando == null) Modifier.clickableSinOnda { busqueda.ampliar(grupo) } else Modifier
            val texto = when {
                busqueda.cargando == grupo -> "Cargando…"
                busqueda.resultados.cantidad(grupo) == 0 -> "Buscar en ${grupo.titulo}"
                grupo == GrupoBusqueda.OTROS -> "Ver más resultados"
                else -> "Ver más ${grupo.titulo.lowercase()}"
            }
            OnixText(texto, size = o.text(14), color = if (busqueda.cargando == null) p.textPrimary else p.textSecondary,
                modifier = Modifier.fillMaxWidth().then(accion).padding(16.dp))
        }
    }
}
