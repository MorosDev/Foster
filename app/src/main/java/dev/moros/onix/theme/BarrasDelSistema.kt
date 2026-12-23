package dev.moros.onix.theme

import android.app.Activity
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * De qué color van la hora, la batería y los botones del sistema: negros en un tema claro, salvo que esté abierta una
 * pantalla que es oscura en cualquier tema.
 */
object BarrasDelSistema {
    private var temaClaro = false

    /** Las pantallas siempre oscuras abiertas; pueden ir una encima de otra (el Grimorio y su reproductor). */
    private var oscuras = 0

    fun alCambiarDeTema(ventana: Window, claro: Boolean) {
        temaClaro = claro
        aplicar(ventana)
    }

    internal fun abre(ventana: Window) { oscuras++; aplicar(ventana) }

    internal fun cierra(ventana: Window) { oscuras--; aplicar(ventana) }

    private fun aplicar(ventana: Window) = WindowCompat.getInsetsController(ventana, ventana.decorView).run {
        val negros = temaClaro && oscuras == 0
        isAppearanceLightStatusBars = negros
        isAppearanceLightNavigationBars = negros
    }
}

/** Va en lo que es oscuro en cualquier tema (Rolo, el Grimorio, el arranque): mientras está abierto, los íconos del sistema van en claro. */
@Composable
fun IconosDelSistemaClaros() {
    val vista = LocalView.current
    DisposableEffect(vista) {
        val ventana = generateSequence(vista.context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()?.window
        if (ventana != null) BarrasDelSistema.abre(ventana)
        onDispose { if (ventana != null) BarrasDelSistema.cierra(ventana) }
    }
}
