package dev.moros.onix.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import android.view.Window
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.theme.OnixTheme
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

internal object CambioDeTema {
    /** true con el reproductor encima: él ya cambia de color a su paso, y una foto dejaría dos brazos y dos portadas un momento. */
    var porSuCuenta = false
}

/**
 * En un tema que toma sus colores de la portada, la app entera cambia con cada canción. En vez de animar los colores (serían
 * decenas de veces rehacer todas las pantallas), se cambia una sola vez y encima se desvanece una foto de cómo estaba.
 */
@Composable
fun FundidoDeTema(tema: OnixTheme, window: Window, contenido: @Composable (OnixTheme) -> Unit) {
    var puesto by remember { mutableStateOf(tema) }
    var foto by remember { mutableStateOf<ImageBitmap?>(null) }
    val alfa = remember { Animatable(0f) }
    // La foto es de toda la ventana; esto puede no empezar en su esquina.
    val esquina = remember { arrayOf(Offset.Zero) }
    LaunchedEffect(tema) {
        if (tema != puesto) {
            val seFunde = tema.caracter.deLaPortada && puesto.caracter.deLaPortada && !CambioDeTema.porSuCuenta && !ModoLigero.activo
            val antes = if (seFunde) fotoDe(window) else null
            foto = antes
            alfa.snapTo(if (antes == null) 0f else 1f)
            puesto = tema
        }
        // También si otra canción cortó el fundido a la mitad: la foto no se debe quedar puesta.
        if (foto != null) {
            alfa.animateTo(0f, tween(450))
            foto = null
        }
    }
    Box(
        Modifier.onGloballyPositioned { esquina[0] = it.positionInWindow() }.drawWithContent {
            drawContent()
            foto?.let { drawImage(it, topLeft = -esquina[0], alpha = alfa.value) }
        },
    ) { contenido(puesto) }
}

/** Lo que se ve ahorita en la pantalla. null si la app no se está viendo o el celular no contesta a tiempo: se cambia sin fundido. */
private suspend fun fotoDe(window: Window): ImageBitmap? {
    val v = window.decorView
    if (v.width <= 0 || v.height <= 0) return null
    return withTimeoutOrNull(250) {
        suspendCancellableCoroutine { espera ->
            val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
            try {
                PixelCopy.request(window, b, { r -> if (espera.isActive) espera.resume(if (r == PixelCopy.SUCCESS) b.asImageBitmap() else null) }, Handler(Looper.getMainLooper()))
            } catch (_: IllegalArgumentException) {
                // La ventana ya no tiene dónde dibujar (la app se acaba de ir al fondo).
                espera.resume(null)
            }
        }
    }
}
