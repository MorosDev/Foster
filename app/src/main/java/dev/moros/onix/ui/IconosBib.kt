package dev.moros.onix.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** Íconos de línea fina de la Biblioteca (en una caja de 24). */
internal object IconosBib {
    private fun linea(d: String, grosor: Float = 1.8f): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = grosor,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()

    private fun relleno(d: String): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(pathData = addPathNodes(d), fill = SolidColor(Color.White)).build()

    val atras = linea("M15 5l-7 7 7 7", 2f)
    val adelante = linea("M9 5l7 7-7 7")
    val play = relleno("M7 4.5v15l13-7.5z")
    val pausa = relleno("M7 5h3v14h-3zM14 5h3v14h-3z")
    val aleatorio = linea("M3 7h3c4 0 5 10 9 10h6M3 17h3c1.5 0 2.6-1.4 3.5-3M15 7h6M18 4l3 3-3 3M18 14l3 3-3 3")
    val corazon = relleno(
        "M12 20.5s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 8.8 6c1.3 0 2.5 0.6 3.2 1.7C12.7 6.6 13.9 6 15.2 6a4.3 4.3 0 0 1 4.3 4.3c0 5.6-7.5 10.2-7.5 10.2z",
    )
    val mas = linea("M12 5v14M5 12h14", 2.2f)
    val masFino = linea("M12 5v14M5 12h14", 1.6f)
    val check = linea("M5 12.5l4.5 4.5L19 7.5", 2.2f)
    /** Persona con un "+": seguir a un artista. */
    val personaMas = linea("M13.6 8.2a3.9 3.9 0 1 1-7.8 0a3.9 3.9 0 1 1 7.8 0zM2.7 20.2c.9-3.9 3.8-6 7-6s6.1 2.1 7 6M18.8 6.8v6M15.8 9.8h6", 2f)
    val listo = linea("M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0zM8 12.5l3 3 5-6", 2f)
    val carpeta = linea("M3 7a2 2 0 0 1 2-2h4l2 2h8a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2z", 1.6f)
    val pin = relleno("M14 3l7 7-2 1-3 3 1 5-1 1-4-4-5 5-1-1 5-5-4-4 1-1 5 1 3-3z")
    val orden = linea("M4 7h16M4 12h10M4 17h5")
    /** Un reloj que va hacia atrás: el historial. */
    val historial = linea("M3.5 5v4.2h4.2M3.9 9.2A8.5 8.5 0 1 1 3.6 13.6M12 7.8v4.6l3.2 1.9")
}

/**
 * Íconos del reproductor nuevo, de la misma familia que los de la Biblioteca (línea fina y redondeada en una caja de
 * 24; los de tocar canción, rellenos y con esquinas suaves).
 */
internal object IconosRepro {
    // Pestañas: línea fina; la elegida va más gruesa sobre la píldora clara.
    val inicio = linea("M4 11l8-6.5 8 6.5v8a1 1 0 0 1-1 1h-4.5v-5h-5v5H5a1 1 0 0 1-1-1z", 1.7f)
    val inicioGrueso = linea("M4 11l8-6.5 8 6.5v8a1 1 0 0 1-1 1h-4.5v-5h-5v5H5a1 1 0 0 1-1-1z", 2.2f)
    val explorar = linea("M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17zM15.5 8.5l-2 5-5 2 2-5z", 1.7f)
    val explorarGrueso = linea("M12 3.5a8.5 8.5 0 1 0 0 17a8.5 8.5 0 1 0 0-17zM15.5 8.5l-2 5-5 2 2-5z", 2.2f)
    val biblioteca = linea("M5 4.5v15M9.5 4.5v15M14 5l4.5 14", 1.7f)
    val bibliotecaGrueso = linea("M5 4.5v15M9.5 4.5v15M14 5l4.5 14", 2.4f)

    /** Renglones escritos en dos columnas: los nombres sobre las portadas del muro. */
    val nombres = linea("M4 6h7M4 12h7M4 18h7M15 6h5M15 12h5M15 18h5")

    private fun linea(d: String, grosor: Float = 1.8f): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(
                pathData = addPathNodes(d),
                fill = null,
                stroke = SolidColor(Color.White),
                strokeLineWidth = grosor,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            ).build()

    private fun relleno(d: String): ImageVector =
        ImageVector.Builder(defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f)
            .addPath(pathData = addPathNodes(d), fill = SolidColor(Color.White)).build()

    private const val CORAZON =
        "M12 20.5s-7.5-4.6-7.5-10.2A4.3 4.3 0 0 1 8.8 6c1.3 0 2.5 0.6 3.2 1.7C12.7 6.6 13.9 6 15.2 6a4.3 4.3 0 0 1 4.3 4.3c0 5.6-7.5 10.2-7.5 10.2z"
    private const val REPETIR = "M4 11.5V10a3 3 0 0 1 3-3h12M16 4l3 3-3 3M20 12.5V14a3 3 0 0 1-3 3H5M8 20l-3-3 3-3"

    val otroOrden = linea("M20 11a8 8 0 0 0-14.5-3.5L4 9M4 4.5V9h4.5M4 13a8 8 0 0 0 14.5 3.5L20 15M20 19.5V15h-4.5")
    val ordenOriginal = linea("M9 6L4.5 10.5 9 15M4.5 10.5H14.5a4.5 4.5 0 0 1 0 9H12")
    val minimizar = linea("M6 9.5l6 6 6-6", 2f)
    val menu = relleno(
        "M10.4 5.5a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0-3.2 0zM10.4 12a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0-3.2 0z" +
            "M10.4 18.5a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0-3.2 0z",
    )
    val corazon = relleno(CORAZON)
    val corazonLinea = linea(CORAZON, 1.8f)
    val corazonGrueso = linea(CORAZON, 2.4f)
    val aPlaylist = linea("M4 6.5h11M4 11.5h11M4 16.5h7M18 13v8M14 17h8")
    val letra = linea("M5.5 5h13A1.5 1.5 0 0 1 20 6.5v9a1.5 1.5 0 0 1-1.5 1.5H11l-4.5 3.5V17h-1A1.5 1.5 0 0 1 4 15.5v-9A1.5 1.5 0 0 1 5.5 5zM8 9.5h8M8 13h5")
    val cola = linea("M4 7h16M4 12h16M4 17h10")
    val comentarios = linea("M5.5 5h13A1.5 1.5 0 0 1 20 6.5v9a1.5 1.5 0 0 1-1.5 1.5H11l-4.5 3.5V17h-1A1.5 1.5 0 0 1 4 15.5v-9A1.5 1.5 0 0 1 5.5 5z")
    val descargar = linea("M12 4v11M7.5 10.5L12 15l4.5-4.5M5 19.5h14")
    val descargada = linea("M21 12a9 9 0 1 1-18 0a9 9 0 1 1 18 0zM8 12.5l3 3 5-6")
    val compartir = linea("M12 14.5V3.5M8 7.5l4-4 4 4M8 11H6.5A1.5 1.5 0 0 0 5 12.5v6A1.5 1.5 0 0 0 6.5 20h11a1.5 1.5 0 0 0 1.5-1.5v-6a1.5 1.5 0 0 0-1.5-1.5H16")
    val velocidad = linea("M4.5 17a7.5 7.5 0 1 1 15 0M12 17l3.5-5")
    val temporizador = linea("M19 13a7 7 0 1 1-14 0a7 7 0 1 1 14 0zM12 9.5V13l2.5 2M10 3h4")
    val ecualizador = linea("M6 4v4M6 12v8M12 4v10M12 18v2M18 4v1M18 9v11M4 10h4M10 16h4M16 7h4")
    val video = linea("M4 7.5a2 2 0 0 1 2-2h12a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2zM10.5 9.5v5l4-2.5z")
    val cancion = linea("M9 18V6l10-2v12M9 18a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0zM19 16a2.5 2.5 0 1 1-5 0a2.5 2.5 0 1 1 5 0z")
    val aleatorio = linea("M3 7h3c4 0 5 10 9 10h6M3 17h3c1.5 0 2.6-1.4 3.5-3M15 7h6M18 4l3 3-3 3M18 14l3 3-3 3")
    val repetir = linea(REPETIR)
    val repetirUna = linea("$REPETIR M11 10.8l1.2-0.8v4.2", 1.8f)
    val anterior = relleno(
        "M6.5 5.5a1 1 0 0 1 1 1v11a1 1 0 0 1-2 0v-11a1 1 0 0 1 1-1zM18.5 6.9v10.2a1.2 1.2 0 0 1-1.86 1L9.3 13a1.2 1.2 0 0 1 0-2l7.34-5.1a1.2 1.2 0 0 1 1.86 1z",
    )
    val siguiente = relleno(
        "M17.5 5.5a1 1 0 0 0-1 1v11a1 1 0 0 0 2 0v-11a1 1 0 0 0-1-1zM5.5 6.9v10.2a1.2 1.2 0 0 0 1.86 1L14.7 13a1.2 1.2 0 0 0 0-2L7.36 5.9a1.2 1.2 0 0 0-1.86 1z",
    )
    val play = relleno("M8 5.6v12.8a1.2 1.2 0 0 0 1.8 1l10-6.4a1.2 1.2 0 0 0 0-2l-10-6.4A1.2 1.2 0 0 0 8 5.6z")
    val pausa = relleno("M7.5 5h2a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-2a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1zM14.5 5h2a1 1 0 0 1 1 1v12a1 1 0 0 1-1 1h-2a1 1 0 0 1-1-1V6a1 1 0 0 1 1-1z")
    val subir = linea("M6 14.5l6-6 6 6", 2f)
    val asa = linea("M5 9h14M5 15h14", 2f)
    val quitar = linea("M6.5 6.5l11 11M17.5 6.5l-11 11", 2f)
    // Rolo (el DJ): callar / callado, pedirle algo y regresar a lo de antes.
    val hablar = linea("M3 9.5h3.5L11 6v12l-4.5-3.5H3zM15 9a4 4 0 0 1 0 6M17.5 6.5a7.5 7.5 0 0 1 0 11")
    val callado = linea("M3 9.5h3.5L11 6v12l-4.5-3.5H3zM15.5 9.5l5 5M20.5 9.5l-5 5")
    val microfono = linea("M8.7 6a3.3 3.3 0 0 1 6.6 0v5.3a3.3 3.3 0 0 1-6.6 0zM4.7 11.3a7.3 7.3 0 0 0 14.6 0M12 18.7v2.6", 1.7f)
    val regresar = linea("M9 14L4 9l5-5M4 9h10.5a5.5 5.5 0 0 1 0 11H11")
}
