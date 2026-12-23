package dev.moros.onix.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/** Colores del Modo DJ de una playlist: la burbuja que sale del botón y la lista unida en la que se convierte. */
@Immutable
data class EstiloModoDj(
    val burbuja: Color,
    val lista: Color,
    val texto: Color,
    val suave: Color,
    val tenue: Color,
    val boton: Color,
    val principal: Color,
    val sobrePrincipal: Color,
    val linea: Color,
    /** Unión de portadas sin color propio (blanco y negro). */
    val sinColor: Color,
    /** Lo de atrás solo se apaga un poco: se tiene que seguir viendo en qué playlist estás. */
    val velo: Color,
)

val Onix.modoDj: EstiloModoDj
    @Composable get() {
        val e = inicio
        return if (e.oscuro) EstiloModoDj(
            burbuja = Color(0xFF313036), lista = Color(0xFF19171B), texto = e.texto, suave = Color(0xFFCFCCD4), tenue = Color(0xFFA8A5AE),
            boton = Color(0x1FFFFFFF), principal = e.texto, sobrePrincipal = e.fondo, linea = Color(0x17FFFFFF),
            sinColor = Color(0xFFCCCACF), velo = Color(0x66000000),
        ) else EstiloModoDj(
            burbuja = e.tarjeta, lista = e.fondo, texto = e.texto, suave = e.texto.copy(alpha = .8f), tenue = e.tenue,
            boton = e.texto.copy(alpha = .08f), principal = e.principal, sobrePrincipal = e.sobrePrincipal, linea = e.linea,
            sinColor = e.tenue, velo = Color(0x4D000000),
        )
    }
