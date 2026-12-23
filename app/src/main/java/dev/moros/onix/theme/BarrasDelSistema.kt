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
    internal class Pantalla(val clara: Boolean)

    private var temaClaro = false

    /** Las abiertas, en el orden en que se abrieron: pueden ir una encima de otra (el Grimorio y su reproductor) y manda la última. */
    private val pantallas = mutableListOf<Pantalla>()

    /** Lo que va pegado hasta arriba en toda la app (la tira de "Probando"): queda debajo de la hora, sea cual sea la pantalla. */
    private var tiraClara: Boolean? = null

    fun alCambiarDeTema(ventana: Window, claro: Boolean) {
        temaClaro = claro
        aplicar(ventana)
    }

    internal fun abre(ventana: Window, p: Pantalla) { pantallas += p; aplicar(ventana) }

    internal fun cierra(ventana: Window, p: Pantalla) { pantallas -= p; aplicar(ventana) }

    internal fun conTira(ventana: Window, clara: Boolean?) { tiraClara = clara; aplicar(ventana) }

    private fun aplicar(ventana: Window) = WindowCompat.getInsetsController(ventana, ventana.decorView).run {
        val negros = pantallas.lastOrNull()?.clara ?: temaClaro
        isAppearanceLightStatusBars = tiraClara ?: negros
        isAppearanceLightNavigationBars = negros
    }
}

private fun ventanaDe(context: Context): Window? =
    generateSequence(context) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()?.window

/** Va en una pantalla que no usa los colores del tema: mientras está abierta, los íconos del sistema van como ella ([clara]) los necesita. */
@Composable
fun IconosDelSistema(clara: Boolean) {
    val vista = LocalView.current
    DisposableEffect(vista, clara) {
        val ventana = ventanaDe(vista.context)
        val yo = BarrasDelSistema.Pantalla(clara)
        if (ventana != null) BarrasDelSistema.abre(ventana, yo)
        onDispose { if (ventana != null) BarrasDelSistema.cierra(ventana, yo) }
    }
}

/** Para lo que es oscuro en cualquier tema (Rolo, el Grimorio, el arranque). */
@Composable
fun IconosDelSistemaClaros() = IconosDelSistema(clara = false)

@Composable
internal fun IconosSobreLaTira(clara: Boolean) {
    val vista = LocalView.current
    DisposableEffect(vista, clara) {
        val ventana = ventanaDe(vista.context)
        if (ventana != null) BarrasDelSistema.conTira(ventana, clara)
        onDispose { if (ventana != null) BarrasDelSistema.conTira(ventana, null) }
    }
}
