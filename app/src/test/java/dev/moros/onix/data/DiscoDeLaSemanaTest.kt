package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DiscoDeLaSemanaTest {
    private fun disco(n: Int, titulo: String = "Orilla", album: String? = "MPRE$titulo") =
        ListaYt("l$titulo", titulo, "Los Ejemplos", canciones = (1..n).map { Recomendacion("yt:$titulo$it", "Pista $it", "Los Ejemplos", 200, null, ytId = "$titulo$it") }, album = album)
    private fun oi(titulo: String, artista: String = "Los Ejemplos", ms: Long = 60_000, ytId: String? = null) = Escucha(1, titulo, artista, 0, ms, 200_000, false, ytId)

    @Test fun cuentaLoOidoAunqueTuArchivoSeLlameUnPocoDistinto() {
        val l = disco(6)
        val o = CuentasDeDisco.oidas(l, listOf(oi("Pista 1 (Remasterizado)"), oi("pista 3", "Los Ejemplos, Otro"), oi("otra cosa", "Nadie", ytId = "Orilla5"), oi("Pista 2", "Otro Grupo"), oi("Pista 4", ms = 5_000)))
        assertEquals(listOf(true, false, true, false, true, false), o)
        assertEquals("Te faltan 3 de 6", CuentasDeDisco.cuanto(o))
        assertEquals("6 canciones que no has oído", CuentasDeDisco.cuanto(List(6) { false }))
        assertEquals("Te falta 1 de 6", CuentasDeDisco.cuanto(List(6) { it > 0 }))
        assertEquals("Ya lo oíste completo", CuentasDeDisco.cuanto(List(6) { true }))
    }

    @Test fun soloDiscosDeVerdadYSinTerminar() {
        assertTrue(CuentasDeDisco.sirve(disco(10), emptyList()))
        assertFalse("un sencillo", CuentasDeDisco.sirve(disco(3), emptyList()))
        assertFalse("una caja", CuentasDeDisco.sirve(disco(60), emptyList()))
        assertFalse("ya casi lo acaba", CuentasDeDisco.sirve(disco(6), (1..5).map { oi("Pista $it") }))
    }

    @Test fun primeroLosQueYaEmpezaste() {
        val todos = listOf(disco(8, "Grandes Éxitos"), disco(8, "Norte"), disco(8, "Sur (Deluxe)"), disco(8, "Visto"), disco(8, "Sin página", album = null))
        repeat(10) { n ->
            val o = CuentasDeDisco.enOrden(todos, setOf("MPREVisto"), CuentasDeDisco.nombres(listOf("Sur", "")), Random(n)).map { it.titulo }
            assertEquals(listOf("Sur (Deluxe)", "Norte", "Grandes Éxitos"), o)
        }
    }

    @Test fun laSemanaEmpiezaElLunes() {
        assertEquals("2026-12-28", CuentasDeDisco.semana("2027-01-02"))
        assertEquals("2026-12-28", CuentasDeDisco.semana("2026-12-28"))
        assertEquals("2027-01-04", CuentasDeDisco.semana("2027-01-04"))
    }
}
