package dev.moros.onix.ui

import dev.moros.onix.data.Categorias
import dev.moros.onix.data.Recomendacion
import dev.moros.onix.data.TopMexico
import dev.moros.onix.theme.TintasDisco
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExplorarDiscoTest {
    private val claves = listOf("ahorita", "energia", "manejar", "fiesta", "dormir")

    @Test fun ahoritaVaPrimeroYLuegoLosFijados() =
        assertEquals(listOf("ahorita", "dormir", "fiesta", "energia", "manejar"), ordenDeMomentos(claves, listOf("dormir", "fiesta")))

    @Test fun unMomentoFijadoQueYaNoExisteNoDejaHueco() {
        assertEquals(claves, ordenDeMomentos(claves, listOf("propio:rock", "")))
        assertEquals(claves, ordenDeMomentos(claves, listOf("ahorita")))
    }

    @Test fun losGenerosVecinosNoRepitenPapel() {
        val papeles = papelesDe(Categorias.GENEROS.map { it.first }, TintasDisco.papeles45.size)
        assertTrue(papeles.windowed(3).all { it.toSet().size == 3 })
    }

    /** El nombre de abajo del 45 sale de la misma canción que la portada del género. */
    @Test fun laMuestraDeUnGeneroEsUnaCancionDeEseGenero() {
        val canciones = listOf("A", "B", "C").map { a -> Recomendacion("yt:$a", a, "Artista $a", portada = "https://x/$a.jpg") }
        val puestos = mapOf("yt:A" to TopMexico.Puesto(1, null, "Metal"), "yt:B" to TopMexico.Puesto(2, null, "Cumbia"), "yt:C" to TopMexico.Puesto(3, null, "Cumbia"))
        val muestras = muestrasDeGenero(listOf("Cumbia", "Metal", "Banda"), canciones, puestos)
        assertEquals(mapOf("Metal" to "Artista A", "Cumbia" to "Artista B"), muestras.mapValues { it.value.artista })
        assertEquals(muestras.mapValues { it.value.portada }, portadasDeGenero(listOf("Cumbia", "Metal", "Banda"), canciones, puestos))
    }
}
