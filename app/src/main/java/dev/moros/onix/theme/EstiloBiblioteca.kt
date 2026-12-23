package dev.moros.onix.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/** Colores y medidas propios de la Biblioteca, sacados de la ficha del tema. Lo demás lo toma de [Onix.inicio]. */
@Immutable
data class EstiloBiblioteca(
    val oscuro: Boolean,
    /** Velo de la fila que suena (o la elegida) en las listas de canciones. */
    val filaSonando: Color,
    val tarjeta: Color,
    /** Línea marcada (botones, pastillas) y línea suave (tarjetas, separadores). */
    val linea: Color,
    val lineaSuave: Color,
    /** Relleno semitransparente de botones sobre el fondo. */
    val velo: Color,
    /** Botón principal (play, "Reproducir"). */
    val principal: Color,
    /** Íconos y texto sobre [principal]. */
    val sobrePrincipal: Color,
    /** Fijada, y el avance de lo que dejaste a medias. */
    val acento: Color,
    /** Verde de lo que ya está sin conexión. */
    val verde: Color,
) {
    // Tipografía (sp) y espaciado de letras.
    val tituloPantalla: Int get() = 32
    val tituloHero: Int get() = 28
    val etiqueta: Int get() = 12
    val etiquetaEspaciado: TextUnit get() = 1.9.sp
    val tituloEspaciado: TextUnit get() = (-0.6).sp
}

fun BaseDeTema.biblioteca(): EstiloBiblioteca {
    val i = inicio()
    return EstiloBiblioteca(
        oscuro = oscuro,
        filaSonando = i.texto.copy(alpha = if (oscuro) 0.12f else 0.09f),
        tarjeta = i.tarjeta,
        linea = i.lineaFuerte,
        lineaSuave = i.linea,
        velo = i.fondo.copy(alpha = 0.55f),
        principal = i.principal,
        sobrePrincipal = i.sobrePrincipal,
        acento = i.acento,
        verde = i.bien,
    )
}

val Onix.biblioteca: EstiloBiblioteca
    @Composable get() = current.biblioteca

/** Lo mismo desde el tema ya leído (`val o = Onix.current; o.biblioteca`). */
val ResolvedTheme.biblioteca: EstiloBiblioteca
    @Composable get() = remember(base) { base.biblioteca() }

/** La Biblioteca con las letras que eligió la persona. Los colores ya son los del tema. */
@Composable
fun ConEstiloDeBiblioteca(content: @Composable () -> Unit) {
    val actual = Onix.current
    val letras = LetraFoster.elegidas
    val tema = remember(actual, letras) { conLetras(actual, letras) }
    ConTema(tema, content)
}
