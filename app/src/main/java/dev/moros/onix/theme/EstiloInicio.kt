package dev.moros.onix.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Los colores de las pantallas (Inicio, Explorar, Ajustes, playlists…), sacados de la ficha del tema. Lo que va ENCIMA de
 * una foto siempre es claro, en cualquier tema.
 */
@Immutable
data class EstiloInicio(
    val oscuro: Boolean,
    val fondo: Color,
    val tarjeta: Color,
    /** Lo que va encima de todo: hojas, menús, avisos. */
    val alzada: Color,
    val linea: Color,
    val lineaFuerte: Color,
    val texto: Color,
    val tenue: Color,
    /** Botón principal (play) y etiquetas que resaltan ("NUEVO"). */
    val principal: Color,
    val sobrePrincipal: Color,
    /** Lo prendido, el avance y "aquí estás". */
    val acento: Color,
    val sobreAcento: Color,
    /** Todo bien, descargada. */
    val bien: Color,
    /** Una hoja que sube desde abajo, y los grupos de renglones dentro de ella. */
    val hoja: Color,
    val grupoHoja: Color,
    /** Borrar, quitar. */
    val peligro: Color,
    /** El corazón lleno: rojo en todos los temas, más hondo sobre claro. */
    val corazon: Color,
    val caracter: CaracterTema,
    /** Texto encima de una foto. */
    val sobreFoto: Color,
    val sobreFotoTenue: Color,
    /** Botón claro encima de una foto y su ícono. */
    val botonFoto: Color,
    val sobreBotonFoto: Color,
    /** Velo arriba de la portada a sangre (para que se lean la firma y la hora). */
    val veloArriba: Color,
)

fun BaseDeTema.inicio() = EstiloInicio(
    oscuro = oscuro,
    fondo = colores.background,
    tarjeta = colores.surface,
    alzada = colores.raised,
    linea = colores.border,
    lineaFuerte = colores.borderStrong,
    texto = colores.textPrimary,
    tenue = colores.textSecondary,
    principal = colores.principal,
    sobrePrincipal = colores.onPrincipal,
    acento = colores.accent,
    sobreAcento = colores.onAccent,
    bien = if (oscuro) Color(0xFF7BC47F) else Color(0xFF256B2C),
    // Un tema que separa por relleno ya usa lo alzado para los grupos: con la hoja del mismo tono no se verían.
    hoja = if (caracter.separacion == Separacion.RELLENO) colores.surface else colores.raised,
    grupoHoja = if (caracter.separacion == Separacion.RELLENO) colores.raised else colores.background,
    peligro = if (oscuro) Color(0xFFFF6B7F) else Color(0xFFA50F2B),
    corazon = corazonDe(this),
    caracter = caracter,
    sobreFoto = Color(0xFFF6F4F7),
    sobreFotoTenue = Color(0xC8F6F4F7),
    botonFoto = Color(0xFFF2F1F4),
    sobreBotonFoto = Color(0xFF151417),
    veloArriba = if (oscuro) Color(0x73000000) else Color(0x59000000),
)

/** El rojo del corazón baja de brillo sobre fondos claros: el de siempre vibra contra el gris. */
internal fun corazonDe(b: BaseDeTema): Color = when {
    b.oscuro -> Color(0xFFF0213F)
    b.colores.background.red < 0.85f -> Color(0xFFB80F2E)
    else -> Color(0xFFD3143A)
}

val Onix.inicio: EstiloInicio
    @Composable get() = current.base.inicio()
