package dev.moros.onix.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import dev.moros.onix.theme.BuiltInThemes
import dev.moros.onix.theme.CoverFrame
import dev.moros.onix.theme.CoverSize
import dev.moros.onix.theme.RellenoMini
import dev.moros.onix.theme.VueltaDisco
import dev.moros.onix.theme.FontChoice
import dev.moros.onix.theme.family
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.OnixTheme
import dev.moros.onix.theme.resolve

enum class Pantalla { BIBLIOTECA, REPRODUCTOR }

/** Todo lo que el menú puede cambiar. */
class MenuActions(
    val onSelectTheme: (String) -> Unit,
    val onSelectHeading: (FontChoice) -> Unit,
    val onSelectCoverFrame: (CoverFrame) -> Unit,
    val onSelectCoverSize: (CoverSize) -> Unit,
    val onMiniGirar: (Boolean) -> Unit,
    val onMiniVuelta: (VueltaDisco) -> Unit,
    val onMiniRelleno: (RellenoMini) -> Unit,
    val onDisenoReproductor: (dev.moros.onix.theme.DisenoReproductor) -> Unit = {},
    val onFondoPortada: (Boolean) -> Unit = {},
    val onIncluirWhatsApp: (Boolean) -> Unit,
    val onDetenerAlCerrar: (Boolean) -> Unit,
)

/**
 * Menú de los tres puntos. Cambia según la pantalla:
 * - Pestañas: solo el tema (lo rápido) y "Todos los ajustes".
 * - Reproductor: tema, reproducción, dónde van las herramientas y la canción que suena.
 * El tema está en las dos porque cambia toda la app y se ve al instante.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MenuSheet(
    pantalla: Pantalla,
    current: OnixTheme,
    acciones: MenuActions,
    incluirWhatsApp: Boolean,
    detenerAlCerrar: Boolean,
    onSongAddToPlaylist: (() -> Unit)?,
    /** La radio de lo que suena (canciones parecidas, como "Comenzar mix" de YouTube Music). */
    onSongRadio: (() -> Unit)? = null,
    onSongCompartir: (() -> Unit)? = null,
    onSongInfo: (() -> Unit)?,
    onSongDelete: (() -> Unit)?,
    onDismiss: () -> Unit,
    /** Solo para canciones de internet que suenan sin descargar. */
    onSongDescargar: (() -> Unit)? = null,
    /** Volver a ver las pantallas de bienvenida. */
    onVerBienvenida: (() -> Unit)? = null,
    /** Abrir la pantalla de Ajustes. */
    onAjustes: (() -> Unit)? = null,
    onEstadisticas: (() -> Unit)? = null,
    // ── Reproductor ──
    onTemporizador: (() -> Unit)? = null,
    onVelocidad: (() -> Unit)? = null,
    onEcualizador: (() -> Unit)? = null,
    velocidad: Float = 1f,
    onSongEditar: (() -> Unit)? = null,
    onSongVolumen: (() -> Unit)? = null,
    onSongArtista: (() -> Unit)? = null,
    onDuplicados: (() -> Unit)? = null,
    /** Reproductor predeterminado: elegir Abajo/Lateral para las herramientas. */
    herramientasReproductor: Boolean = false,
) {
    val o = Onix.current
    val p = o.palette
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = p.surface,
        scrimColor = androidx.compose.ui.graphics.Color.Black.copy(alpha = 0.6f),
        shape = RoundedCornerShape(topStart = o.cardRadius * 2, topEnd = o.cardRadius * 2),
        dragHandle = {
            Box(
                Modifier
                    .padding(vertical = o.space(1))
                    .size(width = 36.dp, height = 3.dp)
                    .background(p.borderStrong, RoundedCornerShape(2.dp)),
            )
        },
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = o.space(3))
                .padding(bottom = o.space(3)),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            OnixText("Foster", size = o.text(24), color = p.textPrimary, letterSpacing = 4.sp, title = true, weight = FontWeight.SemiBold)
            Ornament(Modifier.width(140.dp).padding(vertical = o.space(1)))
            Spacer(Modifier.height(o.space(1)))

            Seccion("TEMA")
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(o.space(1))) {
                BuiltInThemes.all.forEach { theme ->
                    ThemeCard(
                        theme = theme,
                        selected = theme.id == current.id,
                        onClick = { acciones.onSelectTheme(theme.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            when (pantalla) {
                Pantalla.BIBLIOTECA -> {
                    onDuplicados?.let {
                        Spacer(Modifier.height(o.space(2)))
                        Accion("Buscar canciones duplicadas", it)
                    }
                    onEstadisticas?.let {
                        Spacer(Modifier.height(o.space(2)))
                        Accion("Tus estadísticas", it)
                    }
                    onAjustes?.let {
                        Spacer(Modifier.height(o.space(2)))
                        Accion("Todos los ajustes", it)
                    }
                }

                Pantalla.REPRODUCTOR -> {
                    if (onTemporizador != null || onVelocidad != null) {
                        Spacer(Modifier.height(o.space(3)))
                        Seccion("REPRODUCCIÓN")
                        onTemporizador?.let { Accion(textoTemporizador()?.let { t -> "Temporizador · $t" } ?: "Temporizador", it) }
                        onVelocidad?.let { Accion(if (velocidad == 1f) "Velocidad · Normal" else "Velocidad · ${velocidad}×", it) }
                        onEcualizador?.let { Accion(textoEcualizador(), it) }
                    }
                    if (herramientasReproductor) {
                        // El reproductor nuevo: dónde van las herramientas (también se cambia jalando la portada).
                        val context = androidx.compose.ui.platform.LocalContext.current
                        Spacer(Modifier.height(o.space(3)))
                        Seccion("HERRAMIENTAS")
                        Opciones(
                            listOf(true to "Abajo", false to "Lateral"),
                            HerramientasReproductor.abajo.value,
                        ) { HerramientasReproductor.poner(context, it) }
                        Spacer(Modifier.height(o.space(3)))
                        Seccion("LETRA")
                        Opciones(
                            EstiloLetraRepro.entries.map { it to it.nombre },
                            LetraReproductor.estilo.value,
                        ) { LetraReproductor.ponerEstilo(context, it) }
                        Spacer(Modifier.height(o.space(2)))
                        Opciones(
                            LetraReproductor.TAMANOS.indices.map { it to LetraReproductor.TAMANOS[it] },
                            LetraReproductor.tamano.intValue,
                        ) { LetraReproductor.ponerTamano(context, it) }
                    }

                    if (onSongInfo != null || onSongDelete != null || onSongAddToPlaylist != null || onSongDescargar != null) {
                        Spacer(Modifier.height(o.space(3)))
                        Seccion("CANCIÓN ACTUAL")
                        onSongArtista?.let { Accion("Ir al artista", it) }
                        onSongDescargar?.let { Accion("Descargar", it) }
                        onSongRadio?.let { Accion("Comenzar radio", it) }
                        onSongCompartir?.let { Accion("Compartir", it) }
                        onSongAddToPlaylist?.let { Accion("Agregar a playlist", it) }
                        onSongEditar?.let { Accion("Editar información", it) }
                        onSongVolumen?.let { Accion("Volumen de esta canción", it) }
                        onSongInfo?.let { Accion("Información del archivo", it) }
                        onSongDelete?.let { Accion("Eliminar", it) }
                    }
                }
            }

            Spacer(Modifier.height(o.space(3)))
            OnixText(VERSION_ONIX, size = o.text(12), color = p.textSecondary)
        }
    }
}

@Composable
internal fun Seccion(titulo: String) {
    val o = Onix.current
    OnixText(
        titulo,
        size = o.text(11),
        color = o.palette.textSecondary,
        letterSpacing = 3.sp,
        title = true,
        modifier = Modifier.fillMaxWidth().padding(bottom = o.space(1)),
        align = androidx.compose.ui.text.style.TextAlign.Start,
    )
}

@Composable
internal fun Etiqueta(texto: String) {
    val o = Onix.current
    OnixText(
        texto,
        size = o.text(12),
        color = o.palette.textSecondary,
        align = androidx.compose.ui.text.style.TextAlign.Start,
        modifier = Modifier.fillMaxWidth().padding(top = o.space(2), bottom = o.space(1)),
    )
}

/** Fila de opciones de texto, una elegida. */
@Composable
internal fun <T> Opciones(opciones: List<Pair<T, String>>, elegido: T, onPick: (T) -> Unit) {
    val o = Onix.current
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(o.space(1))) {
        opciones.forEach { (valor, nombre) ->
            Opcion(elegido = valor == elegido, onClick = { onPick(valor) }, modifier = Modifier.weight(1f), alto = 48) {
                OnixText(
                    nombre,
                    size = o.text(13),
                    color = if (valor == elegido) o.palette.textPrimary else o.palette.textSecondary,
                    weight = FontWeight.Medium,
                )
            }
        }
    }
}

@Composable
internal fun Opcion(
    elegido: Boolean,
    onClick: () -> Unit,
    modifier: Modifier,
    alto: Int = 56,
    content: @Composable () -> Unit,
) {
    val o = Onix.current
    val p = o.palette
    Box(
        modifier
            .height(alto.dp)
            .border(
                if (elegido) 2.dp else 1.dp,
                if (elegido) p.textPrimary else p.border,
                RoundedCornerShape(o.cardRadius),
            )
            .clickableSinOnda(onClick),
        contentAlignment = Alignment.Center,
    ) { content() }
}

@Composable
internal fun Accion(texto: String, onClick: () -> Unit) {
    val o = Onix.current
    Box(
        Modifier.fillMaxWidth().clickableSinOnda(onClick).padding(vertical = 14.dp),
    ) {
        OnixText(
            texto,
            size = o.text(15),
            color = o.palette.textPrimary,
            weight = FontWeight.Medium,
            align = androidx.compose.ui.text.style.TextAlign.Start,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** Tarjeta que muestra un tema con sus propios colores, para elegirlo. */
@Composable
internal fun ThemeCard(
    theme: OnixTheme,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val o = Onix.current
    val t = theme.resolve().palette
    val shape = RoundedCornerShape(o.cardRadius)
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(64.dp)
                .border(
                    width = if (selected) 2.dp else 1.dp,
                    color = if (selected) o.palette.textPrimary else o.palette.border,
                    shape = shape,
                )
                .padding(4.dp)
                .background(t.background, RoundedCornerShape(o.cardRadius - 4.dp))
                .clickableSinOnda(onClick),
            contentAlignment = Alignment.Center,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(width = 18.dp, height = 2.dp).background(t.textPrimary))
                Box(Modifier.size(8.dp).background(t.accent, CircleShape))
                Box(Modifier.size(width = 18.dp, height = 2.dp).background(t.textSecondary))
            }
        }
        Spacer(Modifier.height(6.dp))
        OnixText(theme.name, size = o.text(14), color = o.palette.textPrimary)
    }
}
