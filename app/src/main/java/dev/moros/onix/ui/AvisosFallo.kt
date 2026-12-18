package dev.moros.onix.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.Block
import androidx.compose.material.icons.outlined.Check
import androidx.compose.material.icons.outlined.CheckBox
import androidx.compose.material.icons.outlined.CheckBoxOutlineBlank
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.InsertDriveFile
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MusicOff
import androidx.compose.material.icons.outlined.ReportProblem
import androidx.compose.material.icons.outlined.Timer
import androidx.compose.material.icons.outlined.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.moros.onix.data.AvisoFallo
import dev.moros.onix.data.Avisos
import dev.moros.onix.data.CausaFallo
import dev.moros.onix.data.Fallos
import dev.moros.onix.data.Reportes
import kotlinx.coroutines.launch
import dev.moros.onix.theme.AVISOS
import dev.moros.onix.theme.Onix
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

// ─────────────────────────── Cada fallo: color, ícono y guía ───────────────────────────────────────────────

internal fun colorDe(c: CausaFallo): Color = when (c) {
    CausaFallo.BLOQUEO, CausaFallo.NO_DISPONIBLE, CausaFallo.SIN_FUENTE -> AVISOS.ambar
    CausaFallo.SIN_RED -> AVISOS.azul
    CausaFallo.FUENTE_RETIRADA, CausaFallo.SERVICIO_APAGADO, CausaFallo.ARCHIVO -> AVISOS.gris
    CausaFallo.DESCARGA, CausaFallo.CIERRE, CausaFallo.REPRODUCCION -> AVISOS.rojo
}

internal fun iconoDe(c: CausaFallo): ImageVector = when (c) {
    CausaFallo.BLOQUEO -> Icons.Outlined.Lock
    CausaFallo.SIN_RED -> Icons.Outlined.WifiOff
    CausaFallo.NO_DISPONIBLE -> Icons.Outlined.Block
    CausaFallo.SIN_FUENTE -> Icons.Outlined.MusicOff
    CausaFallo.FUENTE_RETIRADA -> Icons.Outlined.Timer
    CausaFallo.SERVICIO_APAGADO -> Icons.Outlined.MusicOff
    CausaFallo.ARCHIVO -> Icons.Outlined.InsertDriveFile
    CausaFallo.DESCARGA -> Icons.Outlined.Download
    CausaFallo.CIERRE, CausaFallo.REPRODUCCION -> Icons.Outlined.ReportProblem
}

/** Lo que un botón de la guía sabe hacer (solo cosas que Foster sí puede hacer, nada que prometa arreglarlo). */
enum class AccionGuia(val etiqueta: String) {
    RED("Abrir ajustes de red"),
    AJUSTES_ONIX("Abrir ajustes de Foster"),
    OTRA_VERSION("Buscar otra versión"),
    EN_YOUTUBE("Buscar en YouTube"),
    ACTUALIZACION("Buscar actualización"),
    COPIAR("Copiar detalles"),
    COPIAR_REPORTE("Copiar reporte"),
    /** La pregunta ya escrita para Google o una IA (lo que la persona sí puede arreglar en su celular). */
    AYUDA("Pedir ayuda"),
    /** Lo que es culpa de Foster: le llega a quien la hace (data/Reportes.kt). */
    REPORTE("Mandar reporte"),
    RELEER("Volver a leer la música"),
    ALMACENAMIENTO("Ver almacenamiento"),
    ENCENDER_YOUTUBE("Encender YouTube"),
}

private class PasoGuia(val texto: String, val accion: AccionGuia? = null)

/** Una guía: los textos van con **negritas** marcadas así. */
private class Guia(
    val titulo: String,
    val sub: String,
    val viene: String,
    val paso: String,
    val porque: List<String>,
    val hizo: List<String>,
    val intentar: List<PasoGuia>,
    val honesto: String,
)

private fun guiaDe(c: CausaFallo): Guia = when (c) {
    CausaFallo.BLOQUEO -> Guia(
        "YouTube bloqueó tu conexión", "“No eres un bot”, nada suena", "YouTube (a tu red, no a ti)",
        "YouTube dejó de entregar canciones a la red en la que estás, por un rato. No es solo Foster: en esa red también le " +
            "pasa a NewPipe, a yt-dlp y a cualquier app que no sea la oficial.",
        listOf(
            "YouTube marca direcciones de internet (IP) que le piden canciones sin una cuenta iniciada.",
            "Muchas veces esa IP la comparten muchas personas (datos móviles, Wi-Fi de escuela o trabajo, VPN) y alguien más ya la “quemó”.",
            "No es por usar mucho Foster: pide poco (lo puedes ver en Ajustes avanzados → Pedidas).",
        ),
        listOf(
            "Probó sus caminos y YouTube les dio el mismo aviso.",
            "Por 5 minutos, en esta red, deja de pedir cosas de fondo para no empeorarlo.",
            "Si cambias de red, vuelve a probar solo.",
        ),
        listOf(
            PasoGuia("**Cambia de red**: de Wi-Fi a datos o al revés. Es lo que más rápido funciona.", AccionGuia.RED),
            PasoGuia("Si usas **VPN**, apágala o cambia de servidor."),
            PasoGuia("**Reinicia el módem**: a veces te da otra IP."),
            PasoGuia("**Espera**: el bloqueo se quita solo, en minutos u horas."),
            PasoGuia("Mientras, **tus descargadas suenan normal**."),
            PasoGuia("¿Quieres entenderlo mejor? Foster escribe la pregunta por ti para **Google o una IA**.", AccionGuia.AYUDA),
        ),
        "Nadie puede “desbloquear” una IP desde una app: lo decide YouTube. Lo que sí sirve es cambiar de red o esperar.",
    )
    CausaFallo.SIN_RED -> Guia(
        "Sin conexión", "Canciones de internet sin red", "Tu conexión",
        "La canción no está en tu celular y Foster no encuentra internet (o la red no deja pasar nada).",
        listOf(
            "Wi-Fi conectado pero sin internet: el módem se cayó o es una red que pide iniciar sesión (como la de un café).",
            "Datos apagados, sin saldo o en modo avión.",
            "El ahorro de datos de Android no deja a Foster usar internet en segundo plano.",
        ),
        listOf(
            "Si en la cola había otra que sí puede sonar (tuya o guardada), pasó a esa.",
            "Si no, se queda esperando y retoma sola cuando vuelve la red.",
        ),
        listOf(
            PasoGuia("Abre una página en el navegador para ver si de verdad hay internet."),
            PasoGuia("Si es Wi-Fi de un lugar público, quizá pide **iniciar sesión** en el navegador.", AccionGuia.RED),
            PasoGuia("Revisa que Foster pueda usar **datos en segundo plano**.", AccionGuia.AJUSTES_ONIX),
            PasoGuia("**Descarga** las que más escuchas para que suenen sin red."),
            PasoGuia("Si no sabes qué le pasa a tu internet, **pide ayuda** con la pregunta ya escrita.", AccionGuia.AYUDA),
        ),
        "Sin internet no hay forma de sacar una canción que no está en tu celular. Lo descargado sí suena siempre.",
    )
    CausaFallo.NO_DISPONIBLE -> Guia(
        "Una canción ya no está disponible", "YouTube la quitó o la bloqueó", "YouTube (esa canción)",
        "YouTube dice que esta canción (ese video en específico) ya no se puede escuchar.",
        listOf(
            "La borraron o la hicieron privada.",
            "Está bloqueada en tu país.",
            "Es para mayores de edad y YouTube pide iniciar sesión.",
        ),
        listOf(
            "Preguntó por todos sus caminos y YouTube dijo lo mismo.",
            "Si sonaba en la cola, la quitó y siguió con la siguiente.",
        ),
        listOf(
            PasoGuia("Busca **otra versión**: casi siempre alguien más la subió.", AccionGuia.OTRA_VERSION),
            PasoGuia("Si está en una playlist, quítala o cámbiala por la versión que sí suena."),
        ),
        "Si YouTube la quitó, ninguna app la puede sacar de ahí. Solo queda buscar otra versión.",
    )
    CausaFallo.SIN_FUENTE -> Guia(
        "No se pudo sacar el audio", "La canción existe pero no suena", "YouTube cambió algo",
        "La canción existe, pero ninguno de los caminos que usa Foster para leer el audio de YouTube funcionó esta vez.",
        listOf(
            "YouTube cambia cosas seguido y a veces rompe la forma en que las apps no oficiales leen el audio.",
            "Puede ser solo esta canción (algo raro en ese video).",
            "Si pasa con todas, es general y suele arreglarse con una actualización.",
        ),
        listOf(
            "Probó todos sus caminos (visionOS, iOS, NewPipe y yt-dlp).",
            "Reintentó 3 veces antes de pasar a la siguiente.",
            "Los caminos que fallan seguido descansan unas horas; usa primero el que funcionó la última vez.",
        ),
        listOf(
            PasoGuia("Prueba **otra canción**: si ninguna suena, es general."),
            PasoGuia("Busca si hay **actualización de Foster**.", AccionGuia.ACTUALIZACION),
            PasoGuia("**Espera un rato**: los caminos que fallaron se vuelven a probar solos."),
            PasoGuia("**Manda un reporte**: le llega a quien hace Foster, con lo que hace falta para arreglarlo.", AccionGuia.REPORTE),
        ),
        "Esto lo arregla una actualización, no algo que tú hagas. Mandar el reporte ayuda a que salga antes.",
    )
    CausaFallo.FUENTE_RETIRADA -> Guia(
        "Fuente retirada", "Esta canción se conserva en tu lista", "SoundCloud",
        "Foster ya no reproduce enlaces de SoundCloud.",
        listOf("Es una referencia guardada en una versión anterior."),
        listOf("Los archivos que ya tienes en el celular se conservan."),
        listOf(PasoGuia("Busca otra versión en **YouTube**.", AccionGuia.EN_YOUTUBE)),
        "Puedes reemplazar la pista cuando encuentres otra versión.",
    )
    CausaFallo.SERVICIO_APAGADO -> Guia(
        "YouTube está apagado", "La canción se conserva en tu cola", "Ajustes",
        "Lo apagaste en **Ajustes → Servicios de internet**.",
        listOf("Con YouTube apagado, Foster no se conecta a él: las canciones de internet no suenan."),
        listOf("Pausó la música sin quitar nada de la cola.", "Tu música del celular sigue sonando normal."),
        listOf(PasoGuia("**Enciende YouTube** y vuelve a darle play.", AccionGuia.ENCENDER_YOUTUBE)),
        "Si lo quieres apagado, toca una canción de tu celular.",
    )
    CausaFallo.REPRODUCCION -> Guia(
        "Falló la reproducción", "La canción sigue en la cola", "Reproductor",
        "Foster no pudo reproducir el audio. Este aviso por sí solo no indica que el archivo esté dañado.",
        listOf("Puede fallar el procesamiento del audio, la salida de sonido o el acceso a la canción."),
        listOf("Foster pausó la cola en la misma canción para evitar saltos seguidos."),
        listOf(
            PasoGuia("Toca **Reproducir** para reintentar la misma canción."),
            PasoGuia("Si te pasa con varias, revisa si hay una **actualización**.", AccionGuia.ACTUALIZACION),
            PasoGuia("Si persiste, comparte los **detalles técnicos**.", AccionGuia.COPIAR),
        ),
        "Conserva tus archivos y los datos de la aplicación.",
    )
    CausaFallo.ARCHIVO -> Guia(
        "Una canción tuya no abre", "Comprueba si Foster puede encontrarla", "Biblioteca",
        "Foster no pudo acceder a una canción de tu biblioteca.",
        listOf("Pudo cambiar de carpeta, estar en una tarjeta desconectada o faltar el permiso de música."),
        listOf("La reproducción quedó en pausa."),
        listOf(
            PasoGuia("Comprueba el permiso de **música y audio**.", AccionGuia.AJUSTES_ONIX),
            PasoGuia("Si está en una tarjeta SD, comprueba que esté conectada."),
            PasoGuia("**Vuelve a leer la música** del celular.", AccionGuia.RELEER),
        ),
        "Antes de borrar o descargar algo, comprueba si la canción abre en otro reproductor.",
    )
    CausaFallo.DESCARGA -> Guia(
        "Una descarga falló", "Espacio, red o bloqueo", "Tu celular o tu red",
        "La descarga se detuvo y no se guardó nada.",
        listOf(
            "**Sin espacio** en el celular.",
            "**Se cortó la red** a media descarga.",
            "**Bloqueo de YouTube** (tiene su propia guía).",
            "YouTube cambió algo y yt-dlp aún no se pone al día.",
        ),
        listOf(
            "Reintentó antes de rendirse.",
            "yt-dlp se actualiza solo cuando sale una versión nueva.",
        ),
        listOf(
            PasoGuia("**Libera espacio**: fotos, videos o apps que ya no uses.", AccionGuia.ALMACENAMIENTO),
            PasoGuia("Si se cortó la red, vuelve a tocar **Descargar** con buena señal."),
            PasoGuia("Si falla con todas, busca **actualización de Foster**.", AccionGuia.ACTUALIZACION),
            PasoGuia("Si es de tu celular (espacio, señal), **pide ayuda** con la pregunta ya escrita.", AccionGuia.AYUDA),
            PasoGuia("Si sigue fallando con todas, **manda un reporte**.", AccionGuia.REPORTE),
        ),
        "Foster no puede hacer espacio por ti ni arreglar la señal; lo demás lo reintenta solo.",
    )
    CausaFallo.CIERRE -> Guia(
        "Foster se cerró solo", "Qué hacer con el reporte", "Foster (culpa nuestra)",
        "Foster se cerró de golpe por un error suyo. Antes de cerrarse guardó un reporte con lo que estaba haciendo.",
        listOf("Un error en el código de Foster: no es por algo que hiciste."),
        listOf("Guardó el reporte en tu celular. Solo se manda si tú lo mandas (o si prendiste mandar los cierres solos)."),
        listOf(
            PasoGuia("**Manda el reporte**: le llega a quien hace Foster, y con eso se encuentra la causa.", AccionGuia.REPORTE),
            PasoGuia("Busca si hay **actualización**: quizá ya está arreglado.", AccionGuia.ACTUALIZACION),
        ),
        "Este sí es de Foster: no tienes que arreglar nada. El reporte es lo que más ayuda.",
    )
}

/** "**así**" → negritas en `fuerte`. */
private fun negritas(texto: String, fuerte: Color): AnnotatedString = buildAnnotatedString {
    texto.split("**").forEachIndexed { i, parte ->
        if (i % 2 == 1) withStyle(SpanStyle(fontWeight = FontWeight.Bold, color = fuerte)) { append(parte) } else append(parte)
    }
}

// ─────────────────────────── Las tarjetas ───────────────────────────

/** Círculo con el ícono del fallo, sobre su color al 20 %. */
@Composable
private fun IconoFallo(causa: CausaFallo, lado: Dp = 40.dp) {
    val c = colorDe(causa)
    Box(Modifier.size(lado).clip(CircleShape).background(c.copy(alpha = .2f)), contentAlignment = Alignment.Center) {
        Icon(iconoDe(causa), null, tint = c, modifier = Modifier.size(lado * 0.55f))
    }
}

/**
 * La tarjeta sobre la portada del reproductor, donde estás viendo. La portada se oscurece
 * detrás. Se queda hasta que cambia la canción, la cierras o pasan [Avisos.DURA_MS].
 */
@Composable
internal fun TarjetaAvisoPortada(
    aviso: AvisoFallo,
    radio: Dp,
    onReintentar: (() -> Unit)?,
    onGuia: () -> Unit,
    onCerrar: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val o = Onix.current
    val e = AVISOS
    Box(modifier.fillMaxSize().clip(RoundedCornerShape(radio)).background(e.veloPortada), contentAlignment = Alignment.BottomCenter) {
        Column(
            Modifier.padding(8.dp).fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(e.vidrio)
                .border(1.dp, e.borde, RoundedCornerShape(16.dp)).clickableSinOnda {}
                .padding(start = 16.dp, top = 16.dp, end = 8.dp, bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                IconoFallo(aviso.causa)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f).padding(top = 2.dp)) {
                    OnixText(aviso.titulo, size = o.text(15), color = e.tinta, weight = FontWeight.ExtraBold, align = TextAlign.Start,
                        maxLines = 2, numerosFijos = false)
                    Spacer(Modifier.height(4.dp))
                    OnixText(aviso.linea, size = o.text(13), color = e.tenue, weight = FontWeight.SemiBold, align = TextAlign.Start,
                        maxLines = 3, numerosFijos = false)
                }
                Box(Modifier.size(40.dp).clickableSinOnda(onCerrar), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Close, "Cerrar aviso", tint = e.tenue, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (onReintentar != null) {
                    Box(Modifier.size(40.dp).clip(CircleShape).background(e.boton).clickableSinOnda(onReintentar), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Refresh, "Reintentar", tint = e.tinta, modifier = Modifier.size(20.dp))
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Box(
                    Modifier.weight(1f).height(40.dp).clip(RoundedCornerShape(20.dp)).background(e.tinta).clickableSinOnda(onGuia),
                    contentAlignment = Alignment.Center,
                ) {
                    OnixText("¿Cómo lo soluciono?", size = o.text(14), color = e.sobreTinta, weight = FontWeight.Bold, numerosFijos = false)
                }
            }
        }
    }
}

/**
 * Fuera del reproductor (o si lo que falló ya no es lo que suena): tarjeta arriba, como una notificación. Se queda
 * hasta que la tocas (abre la guía), la cierras, la deslizas hacia arriba o pasan [Avisos.DURA_MS].
 */
@Composable
internal fun NotificacionAviso(aviso: AvisoFallo?, onGuia: (AvisoFallo) -> Unit, onCerrar: (AvisoFallo) -> Unit, modifier: Modifier = Modifier) {
    val o = Onix.current
    val e = AVISOS
    val densidad = LocalDensity.current
    val alcance = rememberCoroutineScope()
    var ultimo by remember { mutableStateOf(aviso) }
    if (aviso != null) ultimo = aviso
    AnimatedVisibility(
        visible = aviso != null,
        modifier = modifier,
        enter = slideInVertically(tween(320)) { -it } + fadeIn(tween(200)),
        exit = slideOutVertically(tween(240)) { -it } + fadeOut(tween(200)),
    ) {
        val a = ultimo ?: return@AnimatedVisibility
        val jalon = remember(a) { Animatable(0f) }
        val forma = RoundedCornerShape(16.dp)
        val color = colorDe(a.causa)
        Row(
            Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .padding(horizontal = 8.dp, vertical = 8.dp)
                .fillMaxWidth()
                .graphicsLayer {
                    translationY = jalon.value
                    alpha = (1f + jalon.value / (size.height.coerceAtLeast(1f))).coerceIn(0f, 1f)
                }
                .pointerInput(a) {
                    // Deslizar hacia arriba la quita (como una notificación).
                    val umbral = with(densidad) { 48.dp.toPx() }
                    detectVerticalDragGestures(
                        onDragEnd = {
                            alcance.launch {
                                if (jalon.value < -umbral) onCerrar(a) else jalon.animateTo(0f, tween(200))
                            }
                        },
                    ) { cambio, dy ->
                        cambio.consume()
                        alcance.launch { jalon.snapTo((jalon.value + dy).coerceAtMost(0f)) }
                    }
                }
                .shadow(8.dp, forma)
                .clip(forma)
                .background(e.tarjeta)
                .border(1.dp, e.borde, forma)
                .drawBehind { drawRect(color, size = size.copy(width = 4.dp.toPx())) }
                .clickableSinOnda { onGuia(a) }
                .padding(start = 16.dp, top = 12.dp, bottom = 12.dp, end = 0.dp),
            verticalAlignment = Alignment.Top,
        ) {
            IconoFallo(a.causa)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f).padding(top = 2.dp)) {
                OnixText(a.titulo, size = o.text(15), color = e.tinta, weight = FontWeight.ExtraBold, align = TextAlign.Start,
                    maxLines = 2, numerosFijos = false)
                if (a.cancion.isNotBlank()) {
                    Spacer(Modifier.height(2.dp))
                    OnixText(a.cancion, size = o.text(12), color = e.tinta.copy(alpha = .72f), weight = FontWeight.SemiBold,
                        align = TextAlign.Start, numerosFijos = false)
                }
                Spacer(Modifier.height(2.dp))
                OnixText(a.linea, size = o.text(13), color = e.tenue, weight = FontWeight.SemiBold, align = TextAlign.Start,
                    maxLines = 2, numerosFijos = false)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    OnixText("¿Cómo lo soluciono?", size = o.text(13), color = e.tinta, weight = FontWeight.ExtraBold, numerosFijos = false)
                    Icon(Icons.Filled.KeyboardArrowRight, null, tint = e.tinta, modifier = Modifier.size(18.dp))
                }
            }
            Box(Modifier.size(40.dp).clickableSinOnda { onCerrar(a) }, contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Close, "Cerrar aviso", tint = e.tenue, modifier = Modifier.size(20.dp))
            }
        }
    }
}

// ─────────────────────────── La guía ───────────────────────────

/**
 * "¿Cómo lo soluciono?": qué pasó, por qué pasa, qué ya hizo Foster, qué puedes intentar, que no hay un botón mágico y
 * los detalles técnicos doblados. Los botones que necesitan algo de afuera solo salen si se pasa cómo hacerlo.
 */
@Composable
internal fun GuiaFallo(
    causa: CausaFallo,
    aviso: AvisoFallo?,
    onCerrar: () -> Unit,
    alBuscar: ((String) -> Unit)? = null,
    alReleer: (() -> Unit)? = null,
    alActualizar: (() -> Unit)? = null,
) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val g = remember(causa) { guiaDe(causa) }
    val color = colorDe(causa)
    val reporte = remember(causa) { if (causa == CausaFallo.CIERRE) Fallos.ultimo(context) else null }
    val tecnico = aviso?.tecnico?.takeIf { it.isNotBlank() } ?: reporte?.lineSequence()?.take(8)?.joinToString("\n")
    // Lo que se manda en un reporte: en un cierre, la traza completa.
    val tecnicoReporte = if (causa == CausaFallo.CIERRE) reporte ?: tecnico else tecnico
    // La guía, "Pedir ayuda" o "Mandar reporte", dentro de la misma hoja.
    var pantalla by remember { mutableStateOf(PantallaGuia.GUIA) }
    var mandado by remember {
        mutableStateOf(
            if (causa == CausaFallo.CIERRE) Reportes.cierreMandado(context)
            else Reportes.yaMandado(context, Reportes.armar(context, causa, aviso, tecnicoReporte).firma),
        )
    }
    fun puede(a: AccionGuia): Boolean = when (a) {
        AccionGuia.OTRA_VERSION, AccionGuia.EN_YOUTUBE -> alBuscar != null && !aviso?.busqueda.isNullOrBlank()
        AccionGuia.RELEER -> alReleer != null
        AccionGuia.ACTUALIZACION -> alActualizar != null
        AccionGuia.COPIAR -> tecnico != null
        AccionGuia.COPIAR_REPORTE -> reporte != null
        else -> true
    }
    fun hacer(a: AccionGuia) {
        when (a) {
            AccionGuia.RED -> abrirAjuste(
                context,
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) Intent(Settings.Panel.ACTION_INTERNET_CONNECTIVITY)
                else Intent(Settings.ACTION_WIRELESS_SETTINGS),
            )
            AccionGuia.AJUSTES_ONIX -> abrirAjuste(
                context, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
            AccionGuia.ALMACENAMIENTO -> abrirAjuste(context, Intent(Settings.ACTION_INTERNAL_STORAGE_SETTINGS))
            AccionGuia.OTRA_VERSION, AccionGuia.EN_YOUTUBE -> aviso?.busqueda?.let { q -> onCerrar(); alBuscar?.invoke(q) }
            AccionGuia.RELEER -> { alReleer?.invoke(); Toast.makeText(context, "Leyendo tu música otra vez", Toast.LENGTH_SHORT).show() }
            AccionGuia.ACTUALIZACION -> alActualizar?.invoke()
            AccionGuia.COPIAR -> copiar(context, listOfNotNull(aviso?.titulo, aviso?.cancion?.takeIf { it.isNotBlank() }, tecnico).joinToString("\n"))
            AccionGuia.COPIAR_REPORTE -> reporte?.let { copiar(context, it) }
            AccionGuia.AYUDA -> pantalla = PantallaGuia.AYUDA
            AccionGuia.REPORTE -> if (!mandado) pantalla = PantallaGuia.REPORTE
            AccionGuia.ENCENDER_YOUTUBE -> {
                dev.moros.onix.data.Servicios.poner(context, dev.moros.onix.data.Servicio.YOUTUBE, true)
                Toast.makeText(context, "YouTube encendido", Toast.LENGTH_SHORT).show()
                onCerrar()
            }
        }
    }

    OnixSheet(onDismiss = onCerrar) {
        if (pantalla == PantallaGuia.AYUDA) {
            BackHandler { pantalla = PantallaGuia.GUIA }
            PedirAyuda(causa, aviso, tecnico, onVolver = { pantalla = PantallaGuia.GUIA })
            return@OnixSheet
        }
        if (pantalla == PantallaGuia.REPORTE) {
            BackHandler { pantalla = PantallaGuia.GUIA }
            FormReporte(
                causa, aviso, tecnicoReporte,
                onVolver = { pantalla = PantallaGuia.GUIA },
                onMandado = { mandado = true },
            )
            return@OnixSheet
        }
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconoFallo(causa, 48.dp)
                Spacer(Modifier.width(16.dp))
                OnixText(aviso?.titulo ?: g.titulo, size = o.text(22), color = p.textPrimary, weight = FontWeight.ExtraBold,
                    align = TextAlign.Start, maxLines = 3, numerosFijos = false, modifier = Modifier.weight(1f))
            }
            if (!aviso?.cancion.isNullOrBlank()) {
                Spacer(Modifier.height(8.dp))
                OnixText(aviso!!.cancion, size = o.text(13), color = p.textSecondary, weight = FontWeight.SemiBold,
                    align = TextAlign.Start, numerosFijos = false)
            }
            Spacer(Modifier.height(16.dp))
            Row(
                Modifier.height(32.dp).clip(RoundedCornerShape(16.dp)).background(p.textPrimary.copy(alpha = .06f)).padding(horizontal = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OnixText("Viene de: ", size = o.text(12), color = p.textSecondary, weight = FontWeight.SemiBold, numerosFijos = false)
                OnixText(g.viene, size = o.text(12), color = p.textPrimary, weight = FontWeight.Bold, numerosFijos = false)
            }

            TituloGuia("QUÉ PASÓ")
            OnixText(AnnotatedString(g.paso), size = o.text(14), color = p.textPrimary.copy(alpha = .9f))

            TituloGuia("POR QUÉ PASA")
            g.porque.forEach { t ->
                Row(Modifier.padding(bottom = 8.dp)) {
                    OnixText("•", size = o.text(14), color = p.textSecondary, modifier = Modifier.width(16.dp), align = TextAlign.Start)
                    OnixText(negritas(t, p.textPrimary), size = o.text(14), color = p.textPrimary.copy(alpha = .9f), modifier = Modifier.weight(1f))
                }
            }

            TituloGuia("LO QUE FOSTER YA HIZO")
            g.hizo.forEach { t ->
                Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.Top) {
                    Icon(Icons.Outlined.Check, null, tint = AVISOS.bien, modifier = Modifier.padding(top = 2.dp).size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    OnixText(AnnotatedString(t), size = o.text(14), color = p.textPrimary.copy(alpha = .9f), modifier = Modifier.weight(1f))
                }
            }

            TituloGuia("LO QUE PUEDES INTENTAR")
            g.intentar.forEachIndexed { i, paso ->
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.Top) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(p.textPrimary.copy(alpha = .08f)), contentAlignment = Alignment.Center) {
                        OnixText("${i + 1}", size = o.text(12), color = p.textPrimary, weight = FontWeight.ExtraBold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        OnixText(negritas(paso.texto, p.textPrimary), size = o.text(14), color = p.textPrimary.copy(alpha = .9f))
                        paso.accion?.takeIf { puede(it) }?.let { a ->
                            Spacer(Modifier.height(8.dp))
                            val hecho = a == AccionGuia.REPORTE && mandado
                            Box(
                                Modifier.height(40.dp).clip(RoundedCornerShape(20.dp))
                                    .background(p.textPrimary.copy(alpha = if (hecho) .04f else .1f))
                                    .clickableSinOnda { hacer(a) }.padding(horizontal = 16.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                OnixText(
                                    if (hecho) "Reporte enviado ✓" else a.etiqueta, size = o.text(13),
                                    color = if (hecho) p.textSecondary else p.textPrimary, weight = FontWeight.Bold, numerosFijos = false,
                                )
                            }
                        }
                    }
                }
            }

            // Lo honesto: cuando es así, no hay un botón que lo arregle.
            Spacer(Modifier.height(24.dp))
            val borde = p.textPrimary.copy(alpha = .24f)
            Column(
                Modifier.fillMaxWidth()
                    .drawBehind {
                        drawRoundRect(
                            borde, cornerRadius = CornerRadius(16.dp.toPx()),
                            style = Stroke(1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx()))),
                        )
                    }
                    .padding(16.dp),
            ) {
                OnixText("No hay un botón que lo arregle", size = o.text(14), color = p.textPrimary, weight = FontWeight.Bold,
                    align = TextAlign.Start, numerosFijos = false)
                Spacer(Modifier.height(4.dp))
                OnixText(AnnotatedString(g.honesto), size = o.text(13), color = p.textSecondary)
            }

            if (tecnico != null) {
                Spacer(Modifier.height(16.dp))
                var abierto by remember { mutableStateOf(false) }
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.textPrimary.copy(alpha = .05f))) {
                    Row(
                        Modifier.fillMaxWidth().height(48.dp).clickableSinOnda { abierto = !abierto }.padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        OnixText("Detalles técnicos", size = o.text(13), color = p.textSecondary, weight = FontWeight.Bold,
                            align = TextAlign.Start, numerosFijos = false, modifier = Modifier.weight(1f))
                        Icon(Icons.Filled.KeyboardArrowDown, null, tint = p.textSecondary,
                            modifier = Modifier.size(20.dp).graphicsLayer { rotationZ = if (abierto) 180f else 0f })
                    }
                    if (abierto) {
                        androidx.compose.material3.Text(
                            tecnico,
                            modifier = Modifier.padding(horizontal = 16.dp),
                            style = androidx.compose.ui.text.TextStyle(fontFamily = FontFamily.Monospace, fontSize = 12.sp, color = p.textSecondary, lineHeight = 18.sp),
                        )
                        Row(
                            Modifier.padding(16.dp).height(40.dp).clip(RoundedCornerShape(20.dp)).background(p.textPrimary.copy(alpha = .1f))
                                .clickableSinOnda { hacer(if (causa == CausaFallo.CIERRE && reporte != null) AccionGuia.COPIAR_REPORTE else AccionGuia.COPIAR) }
                                .padding(horizontal = 16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Outlined.ContentCopy, null, tint = p.textPrimary, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            OnixText("Copiar", size = o.text(13), color = p.textPrimary, weight = FontWeight.Bold, numerosFijos = false)
                        }
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Box(
                Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp)).background(p.textPrimary.copy(alpha = .1f))
                    .clickableSinOnda(onCerrar),
                contentAlignment = Alignment.Center,
            ) {
                OnixText("Entendido", size = o.text(15), color = p.textPrimary, weight = FontWeight.Bold, numerosFijos = false)
            }
            Spacer(Modifier.height(8.dp))
        }
    }
}

private enum class PantallaGuia { GUIA, AYUDA, REPORTE }

/** Encabezado de "Pedir ayuda" y "Mandar reporte": ← y el título. */
@Composable
private fun EncabezadoGuia(titulo: String, onVolver: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(40.dp).clip(CircleShape).clickableSinOnda(onVolver), contentAlignment = Alignment.Center) {
            Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver a la guía", tint = p.textPrimary, modifier = Modifier.size(24.dp))
        }
        Spacer(Modifier.width(8.dp))
        OnixText(titulo, size = o.text(20), color = p.textPrimary, weight = FontWeight.ExtraBold, align = TextAlign.Start,
            numerosFijos = false, modifier = Modifier.weight(1f))
    }
}

/** Botón ancho de la guía: claro (el principal) o gris. */
@Composable
private fun BotonGuia(texto: String, principal: Boolean, activo: Boolean = true, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Box(
        Modifier.fillMaxWidth().height(48.dp).clip(RoundedCornerShape(24.dp))
            .background(if (principal) p.textPrimary.copy(alpha = if (activo) 1f else .4f) else p.textPrimary.copy(alpha = .1f))
            .clickableSinOnda { if (activo) onClick() },
        contentAlignment = Alignment.Center,
    ) {
        OnixText(texto, size = o.text(15), color = if (principal) p.background else p.textPrimary, weight = FontWeight.Bold, numerosFijos = false)
    }
}

/**
 * "Pedir ayuda": para lo que la persona sí puede arreglar en su celular. Foster escribe la pregunta y la manda a Google
 * o a la IA que la persona use (el "Compartir con…" de Android: ChatGPT, Gemini, Claude…), sin amarrarse a ninguna.
 */
@Composable
private fun PedirAyuda(causa: CausaFallo, aviso: AvisoFallo?, tecnico: String?, onVolver: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val pregunta = remember(causa, aviso) { Reportes.preguntaIA(causa, aviso, tecnico) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        EncabezadoGuia("Pedir ayuda", onVolver)
        Spacer(Modifier.height(8.dp))
        OnixText(
            AnnotatedString("Foster ya escribió la pregunta por ti. Búscala en Google o pégala en una inteligencia artificial " +
                "(ChatGPT, Gemini, Claude…): te explica qué pasa y qué puedes hacer en tu celular."),
            size = o.text(14), color = p.textPrimary.copy(alpha = .9f),
        )
        TituloGuia("LA PREGUNTA")
        OnixText(
            AnnotatedString(pregunta), size = o.text(13), color = p.textSecondary,
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(p.textPrimary.copy(alpha = .05f)).padding(16.dp),
        )
        Spacer(Modifier.height(24.dp))
        BotonGuia("Preguntarle a una IA", principal = true) {
            val envio = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_TEXT, pregunta) }
            runCatching { context.startActivity(Intent.createChooser(envio, "Preguntarle a…").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        Spacer(Modifier.height(8.dp))
        BotonGuia("Buscar en Google", principal = false) {
            val q = java.net.URLEncoder.encode(Reportes.busquedaGoogle(causa, aviso), "UTF-8")
            runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://www.google.com/search?q=$q")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
        }
        Spacer(Modifier.height(8.dp))
        BotonGuia("Copiar la pregunta", principal = false) { copiar(context, pregunta) }
        Spacer(Modifier.height(16.dp))
        OnixText(
            AnnotatedString("Una IA puede explicarte el problema y lo que tú puedes hacer, pero no arreglar Foster por dentro. " +
                "Si el fallo es de Foster, lo que sirve es mandar un reporte."),
            size = o.text(12), color = p.textSecondary,
        )
        Spacer(Modifier.height(8.dp))
    }
}

private sealed interface Envio {
    data object Editando : Envio
    data object Mandando : Envio
    data class Listo(val numero: Int) : Envio
    data class Fallo(val motivo: String) : Envio
}

/**
 * "Mandar reporte": Foster escribe el mensaje y la persona lo puede cambiar; abajo se ve TODO lo que se manda (y los
 * detalles técnicos se pueden quitar). Le llega a quien hace Foster como un Issue de GitHub (data/Reportes.kt).
 */
@Composable
private fun FormReporte(causa: CausaFallo, aviso: AvisoFallo?, tecnico: String?, onVolver: () -> Unit, onMandado: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val base = remember(causa, aviso) { Reportes.armar(context, causa, aviso, tecnico) }
    var mensaje by remember { mutableStateOf(base.mensaje) }
    var conTecnico by remember { mutableStateOf(false) }
    var solos by remember { mutableStateOf(Reportes.cierresSolos(context)) }
    var envio by remember { mutableStateOf<Envio>(Envio.Editando) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState())) {
        EncabezadoGuia("Mandar reporte", onVolver)
        Spacer(Modifier.height(8.dp))
        OnixText(
            AnnotatedString("Le llega a quien hace Foster para arreglarlo en una próxima versión. Tú no tienes que hacer nada más."),
            size = o.text(14), color = p.textPrimary.copy(alpha = .9f),
        )
        if (envio is Envio.Listo) {
            Spacer(Modifier.height(24.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Outlined.Check, null, tint = AVISOS.bien, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(8.dp))
                OnixText("¡Listo! Llegó como reporte #${(envio as Envio.Listo).numero}. Gracias.", size = o.text(15),
                    color = p.textPrimary, weight = FontWeight.Bold, align = TextAlign.Start, maxLines = 2, modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(24.dp))
            BotonGuia("Volver a la guía", principal = true, onClick = onVolver)
            Spacer(Modifier.height(8.dp))
            return@Column
        }

        TituloGuia("TU MENSAJE")
        Box(
            Modifier.fillMaxWidth().heightIn(min = 120.dp).clip(RoundedCornerShape(16.dp))
                .background(p.textPrimary.copy(alpha = .05f)).border(1.dp, p.textPrimary.copy(alpha = .12f), RoundedCornerShape(16.dp))
                .padding(16.dp),
        ) {
            BasicTextField(
                mensaje, { mensaje = it.take(2000) },
                textStyle = TextStyle(color = p.textPrimary, fontSize = o.text(14), lineHeight = 20.sp),
                cursorBrush = SolidColor(p.textPrimary),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        Spacer(Modifier.height(8.dp))
        OnixText("Foster lo escribió por ti: cámbialo o agrega qué estabas haciendo y si te pasa seguido.", size = o.text(12),
            color = p.textSecondary, align = TextAlign.Start, maxLines = 2, numerosFijos = false)

        TituloGuia("TAMBIÉN SE MANDA")
        listOf(
            "Qué pasó" to base.titulo,
            "Grupo" to base.firma,
            "Versión" to base.version,
            "Celular" to "${base.celular} · ${base.android}",
            "Cuándo" to base.cuando,
        ).filter { it.second.isNotBlank() }.forEach { (k, v) ->
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp)) {
                OnixText(k, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false, modifier = Modifier.width(88.dp))
                OnixText(v, size = o.text(13), color = p.textPrimary, align = TextAlign.Start, maxLines = 2, numerosFijos = false, modifier = Modifier.weight(1f))
            }
        }
        if (!base.tecnico.isBlank()) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).clickableSinOnda { conTecnico = !conTecnico },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (conTecnico) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank, null, tint = p.textPrimary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                OnixText("Incluir los detalles técnicos", size = o.text(14), color = p.textPrimary, align = TextAlign.Start,
                    numerosFijos = false, modifier = Modifier.weight(1f))
            }
        }
        if (conTecnico) {
            OnixText(base.tecnico, size = o.text(12), color = p.textSecondary, maxLines = Int.MAX_VALUE,
                align = TextAlign.Start, numerosFijos = false)
        }
        if (causa == CausaFallo.CIERRE) {
            Row(
                Modifier.fillMaxWidth().height(48.dp).clickableSinOnda { solos = !solos; Reportes.setCierresSolos(context, solos) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (solos) Icons.Outlined.CheckBox else Icons.Outlined.CheckBoxOutlineBlank, null, tint = p.textPrimary, modifier = Modifier.size(24.dp))
                Spacer(Modifier.width(12.dp))
                OnixText("De ahora en adelante, mandar los cierres solos", size = o.text(14), color = p.textPrimary,
                    align = TextAlign.Start, maxLines = 2, numerosFijos = false, modifier = Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(8.dp))
        OnixText("El reporte va a GitHub. Evita escribir datos personales. Los cierres automáticos incluyen el diagnóstico filtrado.", size = o.text(12), color = p.textSecondary,
            align = TextAlign.Start, numerosFijos = false)

        (envio as? Envio.Fallo)?.let { f ->
            Spacer(Modifier.height(16.dp))
            OnixText(AnnotatedString(f.motivo), size = o.text(13), color = AVISOS.ambar)
        }
        Spacer(Modifier.height(24.dp))
        BotonGuia(
            when (envio) { Envio.Mandando -> "Mandando…"; is Envio.Fallo -> "Intentar otra vez"; else -> "Mandar" },
            principal = true, activo = envio != Envio.Mandando,
        ) {
            envio = Envio.Mandando
            val r = Reportes.preparar(base, mensaje, conTecnico)
            scope.launch {
                envio = Reportes.mandar(context, r).fold(
                    onSuccess = { n -> onMandado(); Envio.Listo(n) },
                    onFailure = { e -> Envio.Fallo(e.message ?: "No se pudo mandar. Inténtalo más tarde.") },
                )
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun TituloGuia(texto: String) {
    val o = Onix.current
    Spacer(Modifier.height(24.dp))
    OnixText(texto, size = o.text(12), color = o.palette.textSecondary, weight = FontWeight.ExtraBold, letterSpacing = 1.sp,
        align = TextAlign.Start, numerosFijos = false)
    Spacer(Modifier.height(8.dp))
}

private fun abrirAjuste(context: Context, intent: Intent) {
    val ok = runCatching { context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess
    if (!ok) runCatching { context.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
}

private fun copiar(context: Context, texto: String) {
    runCatching {
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Foster", texto))
        Toast.makeText(context, "Copiado", Toast.LENGTH_SHORT).show()
    }
}

// ─────────────────────────── Ajustes → Problemas comunes ───────────────────────────

/** Todas las guías juntas y lo último que pasó (por si cerraste el aviso y luego quieres saber). */
@Composable
internal fun ProblemasComunes(
    onBack: () -> Unit,
    alReleer: (() -> Unit)? = null,
    alActualizar: (() -> Unit)? = null,
) {
    val o = Onix.current
    val p = o.palette
    val historial by Avisos.historial.collectAsState()
    var guia by remember { mutableStateOf<Pair<CausaFallo, AvisoFallo?>?>(null) }
    BackHandler(onBack = onBack)
    Box(Modifier.fillMaxSize().background(p.background).clickableSinOnda {}) {
        Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                ControlSlot(onClick = onBack) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Volver", tint = p.textPrimary) }
                Spacer(Modifier.width(8.dp))
                OnixText("Problemas comunes", size = o.text(20), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start)
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(bottom = 32.dp),
            ) {
                OnixText("Si algo falla, aquí está qué hacer.", size = o.text(13), color = p.textSecondary, weight = FontWeight.SemiBold,
                    align = TextAlign.Start, numerosFijos = false, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                EtiquetaProblemas("LO ÚLTIMO QUE PASÓ")
                if (historial.isEmpty()) {
                    OnixText("Nada ha fallado últimamente.", size = o.text(14), color = p.textSecondary, align = TextAlign.Start,
                        numerosFijos = false, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
                historial.take(5).forEach { a ->
                    FilaProblema(a.causa, a.titulo, listOf(cuandoFue(a.cuando), a.cancion).filter { it.isNotBlank() }.joinToString(" · ")) {
                        guia = a.causa to a
                    }
                }
                EtiquetaProblemas("GUÍAS")
                // "YouTube está apagado" solo existe si se cierra su puerta desde el código: no va en la lista.
                CausaFallo.entries.filter { it != CausaFallo.SERVICIO_APAGADO }.forEach { c ->
                    val g = remember(c) { guiaDe(c) }
                    FilaProblema(c, g.titulo, g.sub) { guia = c to null }
                }
            }
        }
    }
    guia?.let { (c, a) ->
        GuiaFallo(c, a, onCerrar = { guia = null }, alReleer = alReleer, alActualizar = alActualizar)
    }
}

@Composable
private fun EtiquetaProblemas(texto: String) {
    val o = Onix.current
    OnixText(texto, size = o.text(12), color = o.palette.textSecondary, weight = FontWeight.ExtraBold, letterSpacing = 1.sp,
        align = TextAlign.Start, numerosFijos = false, modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 24.dp, bottom = 8.dp))
}

@Composable
private fun FilaProblema(causa: CausaFallo, titulo: String, sub: String, onClick: () -> Unit) {
    val o = Onix.current
    val p = o.palette
    Row(
        Modifier.fillMaxWidth().clickableSinOnda(onClick).padding(horizontal = 16.dp, vertical = 8.dp).height(48.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        IconoFallo(causa)
        Column(Modifier.weight(1f)) {
            OnixText(titulo, size = o.text(15), color = p.textPrimary, weight = FontWeight.SemiBold, align = TextAlign.Start, numerosFijos = false)
            if (sub.isNotBlank()) OnixText(sub, size = o.text(13), color = p.textSecondary, align = TextAlign.Start, numerosFijos = false)
        }
        Icon(Icons.Filled.KeyboardArrowRight, null, tint = p.textSecondary, modifier = Modifier.size(20.dp))
    }
}

private fun cuandoFue(ms: Long): String {
    val zona = ZoneId.systemDefault()
    val momento = Instant.ofEpochMilli(ms).atZone(zona)
    val hora = momento.format(DateTimeFormatter.ofPattern("HH:mm"))
    val hoy = LocalDate.now(zona)
    return when (momento.toLocalDate()) {
        hoy -> "Hoy, $hora"
        hoy.minusDays(1) -> "Ayer, $hora"
        else -> momento.format(DateTimeFormatter.ofPattern("d MMM, HH:mm", Locale("es", "MX")))
    }
}

/** Cierra sola la tarjeta cuando se cumplen [Avisos.DURA_MS] desde que pasó. */
@Composable
internal fun CaducarAviso(aviso: AvisoFallo?) {
    LaunchedEffect(aviso) {
        val a = aviso ?: return@LaunchedEffect
        delay((a.cuando + Avisos.DURA_MS - System.currentTimeMillis()).coerceAtLeast(0L))
        Avisos.cerrar(a)
    }
}
