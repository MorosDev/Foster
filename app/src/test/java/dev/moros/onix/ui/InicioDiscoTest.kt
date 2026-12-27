package dev.moros.onix.ui

import dev.moros.onix.data.Escucha
import dev.moros.onix.data.UltimasEscuchas
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class InicioDiscoTest {
    private val hora = 60 * 60 * 1000L
    private fun oida(id: Long, cuando: Long) = Escucha(id, "c$id", "a", cuando, 190_000, 200_000, true)
    private class Lista(val nombre: String, val ids: LongRange, val desde: Int)
    private fun dejadas(escuchas: List<Escucha>, vararg listas: Lista) =
        dejadasAMedias(listas.toList(), UltimasEscuchas(escuchas), 3, { it.ids.toList() }, { it.desde }).map { it.nombre }

    @Test fun una_cancion_suelta_no_deja_a_medias_todas_sus_listas() {
        // La 5 está en las dos listas, pero solo de la primera se oyeron varias seguidas.
        val escuchas = listOf(oida(3, 100 * hora), oida(4, 100 * hora + 1), oida(5, 100 * hora + 2))
        assertEquals(listOf("norte"), dejadas(escuchas, Lista("suelta", 4L..9L, 1), Lista("norte", 1L..10L, 4), Lista("sola", 5L..20L, 0)))
    }

    @Test fun las_que_ya_acabaron_o_van_en_la_primera_no_salen() {
        val escuchas = (1L..10L).map { oida(it, 100 * hora + it) }
        assertEquals(emptyList<String>(), dejadas(escuchas, Lista("fin", 1L..10L, 9), Lista("inicio", 1L..10L, 0)))
    }

    @Test fun los_nombres_largos_se_parten_parejo() {
        val mide = { t: String -> t.length.toFloat() }
        assertEquals("Mix de" to "Vicente Fernández", partirNombre("Mix de Vicente Fernández", mide))
        assertEquals("Encontradas" to "en internet", partirNombre("Encontradas en internet", mide))
        assertEquals("Rescate" to null, partirNombre("Rescate", mide))
    }

    @Test fun dos_mixes_que_se_ven_juntos_no_llevan_el_mismo_papel() {
        val ids = (1..40).map { "artista:$it" }
        val p = papelesDe(ids, 6)
        assertTrue(p.windowed(3).all { it.toSet().size == 3 })
        assertTrue(p.all { it in 0 until 6 })
    }
}
