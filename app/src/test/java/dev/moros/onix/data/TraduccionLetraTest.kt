package dev.moros.onix.data

import dev.moros.onix.data.Letras.Letra
import dev.moros.onix.data.Letras.Linea
import org.junit.Assert.*
import org.junit.Test
import java.nio.file.Files

class TraduccionLetraTest {
    @Test fun conservaTiemposYPermiteDistintosSentidos() {
        val l = Letra.Sincronizada(listOf(Linea(200, "Right"), Linea(800, ""), Linea(1300, "Right")))
        val grupos = TraduccionLetra.bloques(l)
        val cambios = TraduccionLetra.alinear(grupos[0], "Derecha")!! + TraduccionLetra.alinear(grupos[1], "Claro")!!
        assertEquals(Letra.Sincronizada(listOf(Linea(200, "Right\nDerecha"), Linea(800, ""), Linea(1300, "Right\nClaro"))),
            TraduccionLetra.intercalar(l, cambios))
        assertEquals("Right", l.lineas.first().texto)
    }

    @Test fun estrofasYSilencios() {
        val l = Letra.Simple("Hello\r\nAna\r\n\r\n♪\r\nBye")
        val grupos = TraduccionLetra.bloques(l)
        assertEquals(listOf(2, 1), grupos.map { it.size })
        assertNull(TraduccionLetra.alinear(grupos[0], "Hola Ana"))
        val m = TraduccionLetra.alinear(grupos[0], "Hola\nAna")!!
        assertEquals(Letra.Simple("Hello\nHola\nAna\n\n♪\nBye"), TraduccionLetra.intercalar(l, m))
    }

    @Test fun noPierdeVersosLargosSinPausas() {
        val l = Letra.Simple((1..25).joinToString("\n") { "Verso $it" })
        assertEquals(listOf(10,10,5), TraduccionLetra.bloques(l).map { it.size })
    }

    @Test fun actualizacionAtomicaMantieneLaCopiaAnteError() {
        val dir = Files.createTempDirectory("test-letra").toFile()
        try {
            val f = dir.resolve("letras/1.txt")
            val l = Letra.Sincronizada(listOf(Linea(1234, "A"), Linea(60000, "B")))
            Letras.escribir(f, l)
            assertEquals(l, Letras.leerGuardada(f.readText()))
            assertTrue(runCatching { Letras.escribir(f, Letra.NoSePudo) }.isFailure)
            assertEquals(l, Letras.leerGuardada(f.readText()))
            Letras.escribir(f, Letra.Simple("Nueva"))
            assertEquals(Letra.Simple("Nueva"), Letras.leerGuardada(f.readText()))
            assertEquals(1, f.parentFile!!.listFiles()!!.size)
        } finally { dir.deleteRecursively() }
    }

    @Test fun palabrasSoloSiCoincidenLosTiemposYElTexto() {
        val l = listOf(Linea(300, "Hola sol"), Linea(5000, "Otra"))
        val doc = """
            lines:
              - text: Hola sol
                words:
                  - text: "Hola "
                    start_ms: 303
                  - text: sol
                    start_ms: 610
                start_ms: 303
              - text: Otra
                start_ms: 5000
        """.trimIndent()
        val conMarcas = MarcasLetra.agregar(l, doc)
        assertEquals(listOf(Letras.Marca(303, 5), Letras.Marca(610, 8)), conMarcas.first().marcas)
        assertEquals(l.last(), conMarcas.last())
        assertEquals(l, MarcasLetra.agregar(l, doc.replace("sol", "luna")))
        assertEquals(l, MarcasLetra.agregar(l, doc.replace("610", "mal")))
        assertEquals(l, MarcasLetra.agregar(l, null))
    }
}
