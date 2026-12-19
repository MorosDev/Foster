package dev.moros.onix.ui

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import dev.moros.onix.data.EstiloLetra
import dev.moros.onix.data.LibraryPrefs
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.media3.common.util.UnstableApi
import dev.moros.onix.data.AlTerminar
import dev.moros.onix.data.Letras
import dev.moros.onix.playback.Fuentes
import dev.moros.onix.theme.BuiltInThemes
import dev.moros.onix.theme.CoverFrame
import dev.moros.onix.theme.CoverSize
import dev.moros.onix.theme.FontChoice
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.OnixTheme
import dev.moros.onix.theme.RellenoMini
import dev.moros.onix.theme.VueltaDisco
import dev.moros.onix.theme.family
import java.util.Locale

/**
 * Pantalla de Ajustes (se abre desde el perfil o desde ⋮). Dos niveles:
 * - Lo de siempre: tema, encabezado, qué pasa al terminar la cola y al cerrar, respaldo y caché.
 * - Avanzado (se despliega): mini reproductor, portada, audios de WhatsApp, bienvenida.
 */
@androidx.annotation.OptIn(UnstableApi::class)
@Composable
fun AjustesScreen(
    current: OnixTheme,
    acciones: MenuActions,
    alTerminar: AlTerminar,
    onAlTerminar: (AlTerminar) -> Unit,
    /** Fundido entre canciones, en segundos (0 = sin fundido). */
    fundido: Int = 0,
    onFundido: (Int) -> Unit = {},
    incluirWhatsApp: Boolean,
    detenerAlCerrar: Boolean,
    respaldoAuto: Boolean,
    onPerfilYRespaldo: () -> Unit,
    onVerBienvenida: () -> Unit,
    onBack: () -> Unit,
    onEcualizador: () -> Unit = {},
    onBuscarActualizacion: () -> Unit = {},
    /** Volver a leer la música del celular (botón de la guía "Una canción tuya no abre"). */
    onReleerMusica: () -> Unit = {},
) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val preferencias = remember(context) { LibraryPrefs(context) }
    val estiloLetra by preferencias.estiloLetra.collectAsState(initial = EstiloLetra.PULSO)
    val scope = rememberCoroutineScope()
    var avanzado by rememberSaveable { mutableStateOf(false) }
    var verProblemas by rememberSaveable { mutableStateOf(false) }
    var verLicencias by rememberSaveable { mutableStateOf(false) }
    var cache by remember { mutableLongStateOf(-1L) }
    var borrada by remember { mutableStateOf(false) }
    LaunchedEffect(borrada) {
        cache = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            Fuentes.ocupado(context) + dev.moros.onix.data.ImagenRemota.ocupadoDisco()
        }
    }
    BackHandler(onBack = onBack)

    Box(Modifier.fillMaxSize().background(p.background).clickableSinOnda {}) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = o.space(1), vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                ControlSlot(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = p.textPrimary) }
                Spacer(Modifier.padding(start = 8.dp))
                OnixText("Ajustes", size = o.text(20), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start)
            }
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = o.space(2))
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(top = o.space(2), bottom = o.space(4)),
            ) {
                Seccion("TEMA")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(o.space(1))) {
                    BuiltInThemes.all.forEach { theme ->
                        ThemeCard(theme, theme.id == current.id, { acciones.onSelectTheme(theme.id) }, Modifier.weight(1f))
                    }
                }

                Espacio()
                Seccion("ENCABEZADO")
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(o.space(1))) {
                    listOf(FontChoice.GOTICA, FontChoice.MANROPE).forEach { font ->
                        Opcion(current.type.headingFont == font, { acciones.onSelectHeading(font) }, Modifier.weight(1f)) {
                            OnixText(
                                "Mi música",
                                size = o.text(20),
                                color = p.textPrimary,
                                fontOverride = font.family(),
                                weight = if (font == FontChoice.GOTICA) FontWeight.Normal else FontWeight.SemiBold,
                            )
                        }
                    }
                }

                Espacio()
                Seccion("REPRODUCTOR")
                Opciones(dev.moros.onix.theme.DisenoReproductor.entries.map { it to it.nombre }, current.reproductor.diseno, acciones.onDisenoReproductor)
                Spacer(Modifier.height(Onix.current.space(1)))
                Opciones(listOf(true to "Fondo de portada", false to "Fondo liso"), current.reproductor.fondo, acciones.onFondoPortada)
                Espacio()
                Seccion("ANIMACIÓN DE LETRAS")
                Opciones(EstiloLetra.entries.map { it to it.etiqueta }, estiloLetra) { estilo ->
                    scope.launch { preferencias.setEstiloLetra(estilo) }
                }
                Espacio()
                Seccion("LETRAS")
                var guardarLetras by remember { mutableStateOf(Letras.guardarLocal(context)) }
                val cambioLetras by Letras.intento.collectAsState()
                var espacioLetras by remember { mutableLongStateOf(-1L) }
                var confirmar by remember { mutableStateOf(false) }
                var limpiando by remember { mutableStateOf(false) }
                LaunchedEffect(cambioLetras) { espacioLetras = Letras.espacio(context) }
                Etiqueta("Guardar letras sin conexión")
                Opciones(listOf(true to "Guardar", false to "Solo en memoria"), guardarLetras) {
                    guardarLetras = it
                    Letras.permitirGuardado(context, it)
                }
                Nota("Apagar el guardado conserva las copias anteriores. Para renovar una, abre las opciones de la letra en el reproductor.")
                val tam = if (espacioLetras < 0) "…" else android.text.format.Formatter.formatShortFileSize(context, espacioLetras)
                Accion(if (limpiando) "Borrando…" else "Borrar letras guardadas · $tam") {
                    if (!limpiando) confirmar = true
                }
                if (confirmar) {
                    androidx.compose.material3.AlertDialog(
                        onDismissRequest = { confirmar = false },
                        title = { androidx.compose.material3.Text("¿Borrar todas las letras?") },
                        text = { androidx.compose.material3.Text("Se eliminarán las copias de este dispositivo. Tu música y tus listas se conservarán.") },
                        confirmButton = { androidx.compose.material3.TextButton(onClick = {
                            confirmar = false
                            limpiando = true
                            scope.launch {
                                val ok = Letras.borrar(context)
                                espacioLetras = Letras.espacio(context)
                                limpiando = false
                                android.widget.Toast.makeText(context, if (ok) "Letras borradas" else "Quedaron letras sin borrar",
                                    android.widget.Toast.LENGTH_SHORT).show()
                            }
                        }) { androidx.compose.material3.Text("Borrar") } },
                        dismissButton = { androidx.compose.material3.TextButton(onClick = { confirmar = false }) {
                            androidx.compose.material3.Text("Cancelar")
                        } },
                    )
                }
                Espacio()
                Seccion("AL TERMINAR LA COLA")
                Opciones(AlTerminar.entries.map { it to it.corto }, alTerminar, onAlTerminar)
                Nota(
                    when (alTerminar) {
                        AlTerminar.SEGUIR -> "Sigue sola con canciones parecidas (de internet o tuyas), sin tocar tus playlists."
                        AlTerminar.REPETIR -> "Vuelve a empezar la cola."
                        AlTerminar.REPETIR_UNA -> "Repite la canción que suena."
                        AlTerminar.DETENER -> "Se detiene al acabar."
                    },
                )

                Espacio()
                Seccion("SONIDO")
                Accion(textoEcualizador(), onEcualizador)

                Espacio()
                Seccion("ENTRE CANCIONES")
                Opciones(listOf(0 to "Sin fundido", 3 to "3 s", 6 to "6 s", 10 to "10 s"), fundido, onFundido)
                Nota(
                    if (fundido == 0) "Una canción termina y la siguiente empieza tal cual."
                    else "Los últimos $fundido s de cada canción bajan suave y la siguiente entra subiendo. Si cambias tú de canción, suena de inmediato.",
                )

                Espacio()
                Seccion("AL QUITAR FOSTER DE RECIENTES")
                Opciones(listOf(false to "Seguir sonando", true to "Detener música"), detenerAlCerrar, acciones.onDetenerAlCerrar)

                Espacio()
                Seccion("RESPALDO")
                Nota(
                    if (respaldoAuto) {
                        "Tus playlists y favoritas se guardan solas en Documentos/Foster. Si reinstalas, ábrelo desde Perfil → Importar."
                    } else {
                        "Aún no hay respaldo automático (se hace en cuanto tengas playlists o favoritas)."
                    },
                )
                Accion("Perfil, exportar e importar", onPerfilYRespaldo)

                Espacio()
                Seccion("CANCIONES DE INTERNET")
                Nota(
                    "Lo que escuchas sin descargar y las fotos de internet se guardan un rato para no gastar datos si " +
                        "las repites. Ocupa ${megas(cache)} de ${(Fuentes.LIMITE + dev.moros.onix.data.ImagenRemota.LIMITE_DISCO) / (1024 * 1024)} MB; lo más viejo se borra solo.",
                )
                Accion(if (cache == 0L) "Caché vacía" else "Borrar caché") {
                    if (cache != 0L) {
                        Fuentes.borrar(context)
                        scope.launch(kotlinx.coroutines.Dispatchers.IO) {
                            dev.moros.onix.data.ImagenRemota.borrarDisco()
                            borrada = !borrada
                        }
                    }
                }

                Espacio()
                Seccion("SERVICIOS DE INTERNET")
                Nota("A dónde se conecta Foster y qué recibe cada servicio. Sin anuncios ni estadísticas de uso: tus escuchas, gustos y playlists se quedan en tu celular.")
                dev.moros.onix.data.INFO_SERVICIOS.forEach { (nombre, texto) ->
                    Etiqueta(nombre)
                    Nota(texto)
                }

                Espacio()
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .border(1.dp, p.border, RoundedCornerShape(o.cardRadius))
                        .clickableSinOnda { avanzado = !avanzado },
                    contentAlignment = Alignment.Center,
                ) {
                    OnixText(
                        if (avanzado) "Ocultar ajustes avanzados" else "Ajustes avanzados",
                        size = o.text(14),
                        color = p.textPrimary,
                        weight = FontWeight.Medium,
                    )
                }

                if (avanzado) {
                    val mini = current.mini
                    Espacio()
                    Seccion("MINI REPRODUCTOR")
                    Opciones(listOf(true to "Disco gira", false to "Disco quieto"), mini.girar, acciones.onMiniGirar)
                    if (mini.girar) {
                        Etiqueta("Velocidad de giro")
                        Opciones(VueltaDisco.entries.map { it to it.nombre }, mini.vuelta, acciones.onMiniVuelta)
                    }
                    Etiqueta("Relleno al avanzar")
                    Opciones(
                        RellenoMini.entries.map { it to if (it == RellenoMini.NINGUNO) "Sin relleno" else it.nombre },
                        mini.relleno,
                        acciones.onMiniRelleno,
                    )

                    Espacio()
                    Seccion("PORTADA DEL REPRODUCTOR")
                    Opciones(
                        listOf(CoverFrame.DOBLE_LINEA to "Doble", CoverFrame.SIMPLE to "Simple", CoverFrame.NINGUNO to "Sin marco"),
                        current.shape.coverFrame,
                        acciones.onSelectCoverFrame,
                    )
                    Etiqueta("Tamaño")
                    Opciones(CoverSize.entries.map { it to it.nombre }, current.shape.coverSize, acciones.onSelectCoverSize)

                    Espacio()
                    Seccion("AUDIOS DE WHATSAPP")
                    Opciones(listOf(false to "Ocultar", true to "Mostrar"), incluirWhatsApp, acciones.onIncluirWhatsApp)

                    Espacio()
                    Seccion("BIENVENIDA")
                    Accion("Ver la bienvenida otra vez", onVerBienvenida)

                    Espacio()
                    Seccion("ESTADO DE LAS FUENTES")
                    // Cuándo respondió y cuándo falló cada fuente de internet, por tarea (se guarda entre sesiones).
                    // Si algo se siente lento o no carga, una captura de esto dice qué arreglar.
                    val marcadores by dev.moros.onix.data.EstadoFuentes.estado.collectAsState()
                    dev.moros.onix.data.EstadoFuentes.Fuente.entries.forEach { f ->
                        val lineas = dev.moros.onix.data.EstadoFuentes.Tarea.entries.mapNotNull { t ->
                            val m = marcadores[dev.moros.onix.data.EstadoFuentes.clave(f, t)] ?: return@mapNotNull null
                            when {
                                m.seguidas > 0 && dev.moros.onix.data.EstadoFuentes.descansando(f, t) ->
                                    "${t.nombre}: descansando (${m.seguidas} fallas seguidas) · ${m.porque}"
                                m.seguidas > 0 -> "${t.nombre}: falló ${hace(m.ultimoMal)} · ${m.porque}"
                                // Perdonada tras un bloqueo pero nunca le ha salido una: no es "bien".
                                m.ultimoBien == 0L -> "${t.nombre}: lista para volver a probar (0 de ${m.mal}; falló ${hace(m.ultimoMal)})"
                                else -> "${t.nombre}: bien ${hace(m.ultimoBien)} (${m.bien} de ${m.bien + m.mal})"
                            }
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            OnixText(f.nombre, size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.width(96.dp))
                            OnixText(lineas.joinToString("\n").ifBlank { "Sin usar todavía" }, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = 8, modifier = Modifier.weight(1f))
                        }
                    }
                    dev.moros.onix.data.YtDlp.ultimoRegreso(context)?.let { (porque, cuando) ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            OnixText("yt-dlp", size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.width(96.dp))
                            OnixText("Regresó a la versión anterior ${hace(cuando)} · $porque", size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = 3, modifier = Modifier.weight(1f))
                        }
                    }
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        OnixText("Video", size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.width(96.dp))
                        OnixText(dev.moros.onix.data.Videos.diagnostico, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = 2, modifier = Modifier.weight(1f))
                    }
                    run {
                        // Cuánto le pide Foster a YouTube (para ver si se pide de más; YouTube bloquea por exceso).
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            OnixText("Pedidas", size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.width(96.dp))
                            OnixText(dev.moros.onix.data.ContadorYt.resumen() ?: "Ninguna en la última hora", size = o.text(13), color = p.textSecondary,
                                align = TextAlign.Start, maxLines = 6, modifier = Modifier.weight(1f))
                        }
                    }
                    run {
                        // El algoritmo por dentro: núcleos (grupos de gustos) con etiquetas de MusicBrainz. Provisional.
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            OnixText("Tu ADN (beta)", size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.width(96.dp))
                            OnixText(dev.moros.onix.data.Nucleos.diagnostico(), size = o.text(13), color = p.textSecondary,
                                align = TextAlign.Start, maxLines = 40, modifier = Modifier.weight(1f))
                        }
                    }
                    run {
                        // "¿Le atina Foster?": qué pasó con lo que recomendó, por sección y por qué tan lejos se fue. Provisional.
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            OnixText("¿Le atina? (beta)", size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.width(96.dp))
                            OnixText(dev.moros.onix.data.Aciertos.diagnostico(), size = o.text(13), color = p.textSecondary,
                                align = TextAlign.Start, maxLines = 40, modifier = Modifier.weight(1f))
                        }
                    }
                    dev.moros.onix.data.BloqueoYt.aviso(context)?.let { aviso ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            OnixText("Bloqueo", size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.width(96.dp))
                            OnixText(aviso, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = 4, modifier = Modifier.weight(1f))
                        }
                    }
                    run {
                        // La reserva sin conexión (Colchon): cuántas de las siguientes de internet ya están completas.
                        val c = dev.moros.onix.playback.EstadoColchon.estado
                        val linea = buildString {
                            append(
                                when {
                                    c.pedidas == 0 -> "Sin canciones de internet en la cola"
                                    else -> "${c.listas} de ${c.pedidas} listas sin internet" + (c.cuando?.let { " · ${hace(it)}" } ?: "")
                                },
                            )
                            if (c.fallo != null && c.falloCuando != null) append("\nFalló ${hace(c.falloCuando)} · ${c.fallo}")
                        }
                        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                            OnixText("Reserva", size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.width(96.dp))
                            OnixText(linea, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = 3, modifier = Modifier.weight(1f))
                        }
                    }
                    Nota("Para escuchar, Foster prueba su cliente propio, luego NewPipe y al final yt-dlp, empezando por la que funcionó la última vez. Una fuente que falla 3 veces seguidas descansa 3 horas.")

                    Espacio()
                    Seccion("ROLO · DJ LOCAL")
                    Nota("Rolo elige canciones de tu celular a partir de tus gustos, favoritos e historial. Los pedidos se interpretan en el dispositivo.")
                    var vozRolo by remember { mutableStateOf(dev.moros.onix.playback.VozRolo.activa(context)) }
                    Opciones(listOf(false to "Solo escrito", true to "Con voz"), vozRolo) { si ->
                        vozRolo = si
                        dev.moros.onix.playback.VozRolo.activar(context, si)
                    }
                    Nota("Con voz usa una voz en español instalada en el teléfono. Si no hay una disponible sin conexión, Rolo sigue por escrito.")

                    // Por qué se pausó la música las últimas veces (para saber si fue otra app, los audífonos, Android…).
                    Espacio()
                    Seccion("ÚLTIMAS PAUSAS")
                    val pausas = remember { dev.moros.onix.playback.Pausas.lista(context).take(8) }
                    if (pausas.isEmpty()) {
                        Nota("Aún no hay pausas anotadas.")
                    } else {
                        // Tocar una la abre completa (los errores largos se cortaban justo en lo importante).
                        var abiertas by remember { mutableStateOf(setOf<Long>()) }
                        pausas.forEach { pa ->
                            val abierta = pa.cuando in abiertas
                            Row(
                                Modifier.fillMaxWidth()
                                    .clickableSinOnda { abiertas = if (abierta) abiertas - pa.cuando else abiertas + pa.cuando }
                                    .padding(vertical = 4.dp),
                            ) {
                                OnixText(cuandoPausa(pa.cuando), size = o.text(13), color = p.textPrimary, weight = FontWeight.Medium, align = TextAlign.Start, modifier = Modifier.width(96.dp))
                                OnixText(pa.motivo, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, maxLines = if (abierta) Int.MAX_VALUE else 2, modifier = Modifier.weight(1f))
                            }
                        }
                        Accion("Copiar las pausas") {
                            val texto = pausas.joinToString("\n") { "${cuandoPausa(it.cuando)} · ${it.motivo}" }
                            context.getSystemService(android.content.ClipboardManager::class.java)
                                ?.setPrimaryClip(android.content.ClipData.newPlainText("Foster", texto))
                            android.widget.Toast.makeText(context, "Copiado", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        Nota("Si la música se pausa sola, una captura de esto dice por qué. Toca una para verla completa.")
                    }

                    // Si Foster se cerró sola: qué pasó (para mandárselo a Claude).
                    var fallo by remember { mutableStateOf(dev.moros.onix.data.Fallos.ultimo(context)) }
                    Espacio()
                    Seccion("ÚLTIMO CIERRE INESPERADO")
                    val f = fallo
                    if (f == null) {
                        Nota("Ninguno. Si Foster se cierra sola, aquí aparece qué pasó.")
                    } else {
                        OnixText(f.lines().take(8).joinToString("\n"), size = o.text(11), color = p.textSecondary, align = TextAlign.Start, maxLines = 8, modifier = Modifier.fillMaxWidth())
                        Spacer(Modifier.height(8.dp))
                        Accion("Copiar para mandárselo a Claude") {
                            val cm = context.getSystemService(android.content.ClipboardManager::class.java)
                            cm?.setPrimaryClip(android.content.ClipData.newPlainText("Fallo de Foster", f))
                            android.widget.Toast.makeText(context, "Copiado", android.widget.Toast.LENGTH_SHORT).show()
                        }
                        Accion("Borrar") { dev.moros.onix.data.Fallos.borrar(context); fallo = null }
                    }
                }

                Espacio()
                Seccion("GÉNEROS Y RADIOS")
                Nota("Géneros y etiquetas de MusicBrainz, filtrados y normalizados por Foster · CC BY-NC-SA 3.0. Directorio de Radio Browser. Cada emisora ofrece su propia transmisión.")
                Accion("Ver licencia de los datos de MusicBrainz") {
                    runCatching { context.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW,
                        android.net.Uri.parse("https://creativecommons.org/licenses/by-nc-sa/3.0/"))) }
                }
                Espacio()
                Seccion("SI ALGO FALLA")
                Accion("Problemas comunes") { verProblemas = true }
                Nota("Qué hacer cuando algo no suena o no se descarga, y lo último que pasó.")
                Etiqueta("Si Foster se cierra solo")
                var cierresSolos by remember { mutableStateOf(dev.moros.onix.data.Reportes.cierresSolos(context)) }
                Opciones(listOf(false to "Yo decido", true to "Mandar reporte solo"), cierresSolos) { v ->
                    cierresSolos = v
                    dev.moros.onix.data.Reportes.setCierresSolos(context, v)
                }
                Nota("Si lo activas, Foster envía a GitHub la fecha, versión, Android, modelo del celular y un diagnóstico filtrado del cierre al volver a abrir la app.")

                Espacio()
                Seccion("ACTUALIZACIONES")
                Accion("Buscar actualización", onBuscarActualizacion)
                Nota("Foster también revisa sola una vez al día al abrirla.")

                Espacio()
                Seccion("ACERCA DE FOSTER")
                Accion("Licencias") { verLicencias = true }
                Nota("Foster es software libre (GPLv3). Aquí están las piezas de otras personas que usa y sus licencias.")

                Espacio()
                OnixText(VERSION_ONIX, size = o.text(12), color = p.textSecondary, modifier = Modifier.fillMaxWidth())
            }
        }
        if (verLicencias) Licencias(onBack = { verLicencias = false })
        if (verProblemas) ProblemasComunes(onBack = { verProblemas = false }, alReleer = onReleerMusica, alActualizar = onBuscarActualizacion)
    }
}

const val VERSION_ONIX = "v4.2.0 · Foster"

@Composable
private fun Espacio() = Spacer(Modifier.height(Onix.current.space(3)))

@Composable
private fun Nota(texto: String) {
    val o = Onix.current
    OnixText(
        texto,
        size = o.text(12),
        color = o.palette.textSecondary,
        align = TextAlign.Start,
        maxLines = 4,
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
    )
}

/** "hace 3 min", "hace 2 h"… */
private fun hace(cuando: Long): String {
    val s = (System.currentTimeMillis() - cuando) / 1000
    return when {
        s < 60 -> "hace un momento"
        s < 3600 -> "hace ${s / 60} min"
        else -> "hace ${s / 3600} h"
    }
}

private fun megas(bytes: Long): String = when {
    bytes < 0 -> "…"
    bytes == 0L -> "0 MB"
    else -> String.format(Locale.US, "%.0f MB", (bytes / (1024.0 * 1024.0)).coerceAtLeast(1.0))
}

/** "hoy 21:40", "ayer 08:12", "26 nov 23:05". */
private fun cuandoPausa(t: Long): String {
    val c = java.util.Calendar.getInstance().apply { timeInMillis = t }
    val hoy = java.util.Calendar.getInstance()
    val hora = "%02d:%02d".format(c.get(java.util.Calendar.HOUR_OF_DAY), c.get(java.util.Calendar.MINUTE))
    val dias = ((hoy.timeInMillis - t) / 86_400_000L)
    return when {
        c.get(java.util.Calendar.DAY_OF_YEAR) == hoy.get(java.util.Calendar.DAY_OF_YEAR) && dias < 1 -> "hoy $hora"
        dias < 2 -> "ayer $hora"
        else -> java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale("es", "MX")).format(java.util.Date(t))
    }
}
