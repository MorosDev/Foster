package dev.moros.onix.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupPositionProvider
import androidx.compose.ui.window.PopupProperties
import dev.moros.onix.data.Perfil
import dev.moros.onix.theme.ConLetraElegida
import dev.moros.onix.theme.Onix
import dev.moros.onix.theme.inicio
import kotlinx.coroutines.launch

/** A dónde lleva cada renglón del menú de tu foto. Lo pone OnixApp para toda la app. */
class AccionesFoto(val onPerfil: () -> Unit, val onEstadisticas: () -> Unit, val onAjustes: () -> Unit)

val LocalAccionesFoto = staticCompositionLocalOf { AccionesFoto({}, {}, {}) }

/** El menú sale en otra ventana: se acomoda con los mismos números de la pantalla (no se mueve por su cuenta). */
private object PantallaCompleta : PopupPositionProvider {
    override fun calculatePosition(anchorBounds: IntRect, windowSize: IntSize, layoutDirection: LayoutDirection, popupContentSize: IntSize) = IntOffset.Zero
}

private val CURVA_GIRO = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)
// Llega un poco de más y se asienta: se siente que "salió" de la foto.
private val CURVA_MENU = CubicBezierEasing(0.2f, 0.9f, 0.3f, 1.2f)
private const val GIRO_MS = 480
private const val MENU_RETRASO_MS = 140L
private const val MENU_MS = 260

/**
 * Tu foto en las cabeceras (Inicio, Explorar, Biblioteca). Al tocarla gira una vuelta y de su esquina sale un menú chico
 * con Perfil, Tus estadísticas y Ajustes. La vuelta dura casi medio segundo: rápida, pero se alcanza a ver.
 * [area] es lo que se puede tocar alrededor de la foto.
 */
@Composable
fun FotoConMenu(perfil: Perfil, lado: Dp, modifier: Modifier = Modifier, area: Dp = 48.dp) {
    val acciones = LocalAccionesFoto.current
    var abierto by remember { mutableStateOf(false) }
    var donde by remember { mutableStateOf(Rect.Zero) }
    val haptico = LocalHapticFeedback.current
    Box(
        modifier.size(area).clickableSinOnda {
            haptico.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            abierto = true
        },
        contentAlignment = Alignment.Center,
    ) {
        // Mientras el menú está abierto, la foto que gira es la de arriba (encima del velo): esta se esconde.
        Box(
            Modifier.onGloballyPositioned { donde = it.boundsInWindow() }.graphicsLayer { alpha = if (abierto) 0f else 1f },
        ) { Avatar(perfil, lado) }
    }
    if (abierto) {
        MenuDeFoto(perfil, lado, donde, onCerrar = { abierto = false }, acciones)
    }
}

@Composable
private fun MenuDeFoto(perfil: Perfil, lado: Dp, foto: Rect, onCerrar: () -> Unit, acciones: AccionesFoto) {
    val densidad = LocalDensity.current
    val scope = rememberCoroutineScope()
    val giro = remember { Animatable(0f) }
    val menu = remember { Animatable(0f) }
    val velo = remember { Animatable(0f) }
    var cerrando by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        launch { velo.animateTo(1f, tween(200)) }
        launch { giro.animateTo(360f, tween(GIRO_MS, easing = CURVA_GIRO)) }
        kotlinx.coroutines.delay(MENU_RETRASO_MS)
        menu.animateTo(1f, tween(MENU_MS, easing = CURVA_MENU))
    }
    // Se cierra al revés y más rápido; [luego] corre cuando ya no se ve (abrir el Perfil encima del menú se veía encimado).
    fun cerrar(luego: (() -> Unit)? = null) {
        if (cerrando) return
        cerrando = true
        scope.launch {
            launch { menu.animateTo(0f, tween(140)) }
            launch { velo.animateTo(0f, tween(180)) }
            giro.animateTo(0f, tween(260, easing = CURVA_GIRO))
            onCerrar()
            luego?.invoke()
        }
    }

    Popup(popupPositionProvider = PantallaCompleta, onDismissRequest = { cerrar() }, properties = PopupProperties(focusable = true, clippingEnabled = false)) {
        ConLetraElegida {
            val pantalla = LocalConfiguration.current
            Box(
                Modifier.fillMaxSize()
                    .graphicsLayer { alpha = velo.value }.background(Color(0x99080709)).clickableSinOnda { cerrar() },
            )
            with(densidad) {
                // La foto, en el mismo lugar, girando.
                Box(
                    Modifier.offset { IntOffset(foto.left.toInt(), foto.top.toInt()) }.size(foto.width.toDp(), foto.height.toDp())
                        .graphicsLayer { rotationZ = giro.value }.clickableSinOnda { cerrar() },
                    contentAlignment = Alignment.Center,
                ) { Avatar(perfil, lado) }

                // El menú: su esquina de arriba sale de la foto. Del lado de la pantalla donde está la foto.
                val anchoMenu = 232.dp
                val anchoPantalla = pantalla.screenWidthDp.dp.toPx()
                val aLaDerecha = foto.center.x > anchoPantalla / 2
                val x = if (aLaDerecha) (foto.right - anchoMenu.toPx()).coerceAtLeast(16.dp.toPx()) else foto.left.coerceAtMost(anchoPantalla - anchoMenu.toPx() - 16.dp.toPx())
                val y = foto.bottom + 8.dp.toPx()
                Column(
                    Modifier.offset { IntOffset(x.toInt(), y.toInt()) }.width(anchoMenu)
                        .graphicsLayer {
                            val v = menu.value
                            alpha = v.coerceIn(0f, 1f)
                            scaleX = 0.6f + 0.4f * v
                            scaleY = 0.6f + 0.4f * v
                            transformOrigin = TransformOrigin(if (aLaDerecha) 1f else 0f, 0f)
                        }
                        .shadow(24.dp, RoundedCornerShape(16.dp), clip = false)
                        .clip(RoundedCornerShape(16.dp)).background(Color(0xFF26252A)).clickableSinOnda {},
                ) {
                    RenglonFoto(IconosAjustes.artista, "Perfil", perfil.nombre.ifBlank { null }) { cerrar(acciones.onPerfil) }
                    LineaFoto()
                    RenglonFoto(IconosAjustes.stats, "Tus estadísticas", null) { cerrar(acciones.onEstadisticas) }
                    LineaFoto()
                    RenglonFoto(IconosAjustes.ajustes, "Ajustes", null) { cerrar(acciones.onAjustes) }
                }
            }
        }
    }
}

@Composable
private fun RenglonFoto(icono: ImageVector, texto: String, sub: String?, onClick: () -> Unit) {
    val e = Onix.inicio
    val o = Onix.current
    Row(Modifier.fillMaxWidth().height(if (sub != null) 56.dp else 48.dp).clickableSinOnda(onClick).padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(icono, null, tint = e.texto, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            OnixText(texto, size = o.text(14), color = e.texto, weight = FontWeight.SemiBold, align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth())
            sub?.let { OnixText(it, size = o.text(12), color = e.tenue, align = TextAlign.Start, maxLines = 1, modifier = Modifier.fillMaxWidth()) }
        }
    }
}

@Composable
private fun LineaFoto() = Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(1.dp).background(Color.White.copy(alpha = 0.06f)))
