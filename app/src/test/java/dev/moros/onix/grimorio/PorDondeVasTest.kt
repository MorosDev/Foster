package dev.moros.onix.grimorio

import org.junit.Assert.assertEquals
import org.junit.Test

/** Desde qué verso sigue la página al ponerla desde el Inicio. */
class PorDondeVasTest {
    private fun pagina(vararg oidas: Int) = PaginaGrimorio(
        "2026-12-26", (0 until 5).map { EntradaGrimorio(local = it.toLong(), tipo = "gusto", titulo = "c$it", artista = "a$it") }, escuchadas = oidas.map { it.toString() }.toSet(),
    )

    @Test fun `sigue en el primero que falta`() {
        assertEquals(0, Grimorio.porDondeVas(pagina()))
        assertEquals(2, Grimorio.porDondeVas(pagina(0, 1)))
        assertEquals("el que te brincaste no se pierde", 1, Grimorio.porDondeVas(pagina(0, 2, 3)))
    }

    @Test fun `una pagina ya escuchada empieza de nuevo`() = assertEquals(0, Grimorio.porDondeVas(pagina(0, 1, 2, 3, 4)))

    @Test fun `sin internet se brinca las que no pueden sonar`() {
        assertEquals(3, Grimorio.porDondeVas(pagina(0)) { it >= 3 })
        assertEquals("si las que faltan no pueden, una que sí", 0, Grimorio.porDondeVas(pagina(0)) { it == 0 })
        assertEquals("sin ninguna no truena", 0, Grimorio.porDondeVas(pagina()) { false })
    }
}
