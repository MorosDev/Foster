package dev.moros.onix.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

/**
 * De qué color van la hora, la batería y los botones del sistema: negros en un tema claro, salvo que esté abierta una
 * pantalla con sus propios colores (las que son oscuras en cualquier tema, o la muestra de otro tema en Ajustes).
 */
object BarrasDelSistema {
    /** null = de eso no opina: lo decide la de más abajo o el tema. */
    internal class Pantalla(val clara: Boolean?, val abajo: Boolean? = clara)

    private var temaClaro = false

    /** Las abiertas, en el orden en que se abrieron: pueden ir una encima de otra (el Grimorio y su reproductor) y manda la última. */
    private val pantallas = mutableListOf<Pantalla>()

    fun alCambiarDeTema(ventana: Window, claro: Boolean) {
        temaClaro = claro
        aplicar(ventana)
    }

    internal fun abre(ventana: Window, p: Pantalla) { pantallas += p; aplicar(ventana) }

    internal fun cierra(ventana: Window, p: Pantalla) { pantallas -= p; aplicar(ventana) }

    private fun aplicar(ventana: Window) = WindowCompat.getInsetsController(ventana, ventana.decorView).run {
        isAppearanceLightStatusBars = pantallas.lastOrNull { it.clara != null }?.clara ?: temaClaro
        isAppearanceLightNavigationBars = pantallas.lastOrNull { it.abajo != null }?.abajo ?: temaClaro
    }
}

private fun ventanaDe(context: Context): Window? =
    generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()?.window

/** Va en una pantalla que no usa los colores del tema: mientras está abierta, los íconos del sistema van como ella ([clara]) los necesita. */
@Composable
fun IconosDelSistema(clara: Boolean) = Iconos(clara, clara)

/** Algo oscuro que llega hasta la orilla de abajo de una pantalla clara: solo cambia los botones del celular, no la hora. */
@Composable
fun BotonesDelSistemaClaros() = Iconos(null, false)

@Composable
private fun Iconos(clara: Boolean?, abajo: Boolean?) {
    val vista = LocalView.current
    DisposableEffect(vista, clara, abajo) {
        val ventana = ventanaDe(vista.context)
        val yo = BarrasDelSistema.Pantalla(clara, abajo)
        if (ventana != null) BarrasDelSistema.abre(ventana, yo)
        onDispose { if (ventana != null) BarrasDelSistema.cierra(ventana, yo) }
    }
}

/** Para lo que es oscuro en cualquier tema (Rolo, el Grimorio, el arranque). */
@Composable
fun IconosDelSistemaClaros() = IconosDelSistema(clara = false)
