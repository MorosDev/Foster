package dev.moros.onix.theme

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Las pantallas piden sus colores al tema (`Onix.inicio`, `Onix.reproductor`…). Uno escrito a mano se ve bien en el tema en
 * que se probó y deja letras invisibles en los demás, y eso no lo avisa el compilador.
 *
 * Los de esta lista van encima de una foto, son dibujos o son pantallas con su propia escena. Si agregas uno con esa razón,
 * sube su número; si no, usa el tema.
 */
class ColoresAManoTest {
    private val conRazon = mapOf(
        "Arranque" to 2, "BarajaExplorar" to 1, "BibliotecaNueva" to 5, "BibliotecaTodoJunto" to 2, "Bienvenida" to 4, "BusquedaNueva" to 3,
        "CartasMatches" to 20, "CompartirViews" to 2, "Comunidad" to 3, "DescubrirScreen" to 7, "Deslizar" to 1, "GalaxiaListo" to 18,
        "ImagenOpcional" to 2, "InicioSecciones" to 1, "LibraryScreen" to 1, "MatchesExplorar" to 7, "MenuCancion" to 1, "MenuFoto" to 1,
        "MiniNuevo" to 1, "MixPorDentro" to 1, "OnixApp" to 3, "Permiso" to 1, "PlaylistViews" to 1, "RoloVistas" to 8, "VideoViews" to 1,
    )

    @Test fun nadieEscribeColoresAMano() {
        val carpeta = listOf("src/main/java", "app/src/main/java").map { File(it, "dev/moros/onix/ui") }.first { it.isDirectory }
        val archivos = carpeta.listFiles { f -> f.extension == "kt" }!!
        assertTrue(archivos.size > 40)
        val deMas = archivos.mapNotNull { f ->
            val hay = Regex("""\bColor\(0x""").findAll(f.readText()).count()
            val puede = conRazon[f.nameWithoutExtension] ?: 0
            if (hay > puede) "${f.name}: $hay colores a mano (puede $puede)" else null
        }
        assertEquals(emptyList<String>(), deMas)
    }
}
