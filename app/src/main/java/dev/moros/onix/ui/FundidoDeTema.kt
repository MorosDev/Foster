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
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import dev.moros.onix.data.ModoLigero
import dev.moros.onix.theme.OnixTheme
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

internal object CambioDeTema {
    /** true con el reproductor encima: él ya cambia de color a su paso, y una foto dejaría dos brazos y dos portadas un momento. */
    var porSuCuenta = false

    internal val pendientes = MutableSharedFlow<() -> Unit>(extraBufferCapacity = 1)

    /**
     * Para cambiar la app entera (otro diseño): [hacer] corre con la foto de cómo estaba ya puesta. Pedirla después no
     * sirve: el diseño nuevo se alcanza a ver un instante con los colores del otro.
     */
    fun deGolpe(hacer: () -> Unit) {
        if (pendientes.subscriptionCount.value == 0 || !pendientes.tryEmit(hacer)) hacer()
    }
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
    // Mientras cambia el diseño, la foto es suya: una canción nueva solo pone sus colores, debajo.
    val ocupado = remember { booleanArrayOf(false) }
    LaunchedEffect(Unit) {
        CambioDeTema.pendientes.collect { hacer ->
            ocupado[0] = true
            foto = if (ModoLigero.activo) null else fotoDe(window)
            alfa.snapTo(1f)
            // La foto tiene que estar en pantalla antes de cambiar lo de abajo, y lo nuevo ya dibujado antes de quitarla.
            withFrameNanos { }
            hacer()
            repeat(3) { withFrameNanos { } }
            if (foto != null) alfa.animateTo(0f, tween(450))
            foto = null
            ocupado[0] = false
        }
    }
    LaunchedEffect(tema) {
        if (tema != puesto) {
            val seFunde = !ocupado[0] && tema.caracter.deLaPortada && puesto.caracter.deLaPortada && !CambioDeTema.porSuCuenta && !ModoLigero.activo
            val antes = if (seFunde) fotoDe(window) else null
            if (!ocupado[0]) {
                foto = antes
                alfa.snapTo(if (antes == null) 0f else 1f)
            }
            puesto = tema
        }
        if (ocupado[0]) return@LaunchedEffect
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
