package dev.moros.onix.data

import kotlinx.coroutines.flow.last
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class BusquedaLocalTest {
    private val tema = Recomendacion("yt:a", "Hola", "Miranda!")
    private val artista = InnerTube.ArtistaYt("Hola", "UCuno", null)
    private val resultados = ResultadosBusqueda(canciones = listOf(tema), artistas = listOf(artista))

    @Test fun laMemoriaReutilizaSoloResultadosCompletosYRecientes() {
        var ahora = 0L
        val memoria = MemoriaBusqueda { ahora }
        memoria.guardar("Hola", resultados)
        memoria.guardar("parcial", resultados.copy(fallo = true))
        memoria.guardar("nada", ResultadosBusqueda())
        assertSame(resultados, memoria.leer(" HOLA "))
        assertNull(memoria.leer("parcial"))
        assertNull(memoria.leer("nada"))
        ahora = 120_000L
        assertNull(memoria.leer("hola"))
        repeat(7) { memoria.guardar("consulta$it", resultados) }
        assertNull(memoria.leer("consulta0"))
        assertSame(resultados, memoria.leer("consulta1"))
    }

    @Test fun sugerenciasAcotadasYUnicas() {
        assertEquals(emptyList<String>(), sugerenciasLocales("h", sequenceOf("Hola")))
        val s = sugerenciasLocales("ho", sequenceOf("ho", "Hola", "hola", "Hoy") + (1..12).asSequence().map { "Hora $it" })
        assertEquals(listOf("Hola", "Hoy", "Hora 1", "Hora 2", "Hora 3", "Hora 4"), s)
    }

    @Test fun losFiltrosYElOrdenSoloUsanLosDatosRecibidos() {
        val grupos = listOf(GrupoBusqueda.ARTISTAS, GrupoBusqueda.CANCIONES)
        assertEquals(GrupoBusqueda.ARTISTAS, resultados.destacado("hola", grupos)?.grupo)
        assertEquals(GrupoBusqueda.CANCIONES, resultados.destacado("Hola Miranda!", grupos)?.grupo)
        assertNull(resultados.destacado("Miranda! Hola", listOf(GrupoBusqueda.ALBUMES)))
        assertEquals(0, resultados.cantidad(GrupoBusqueda.VIDEOS))
    }

    @Test fun conservaOtrosArtistasYVersionesSinRepetirLaMismaPista() = runBlocking {
        val otro = tema.copy(clave = "yt:b", artista = "Otro")
        val vivo = tema.copy(clave = "yt:c", titulo = "Hola (En vivo)")
        val final = reunirSecciones(
            { resultados },
            { ResultadosBusqueda(otros = listOf(tema, tema.copy(clave = "yt:d"), otro, vivo)) },
        ).last()
        assertEquals(listOf(otro, vivo), final.otros)
    }

    @Test fun etiquetasSoloConIndiciosEnElTitulo() {
        assertEquals("Remix", versionBusqueda("Hola (Remix)"))
        assertEquals("En vivo", versionBusqueda("Hola [Live]"))
        assertEquals("Cover", versionBusqueda("Hola - cover"))
        assertNull(versionBusqueda("Live Forever"))
    }

    @Test fun ordenaPorPalabrasSinAlterarIdentidadNiOrdenDeEmpates() {
        val original = tema.copy(titulo = "Cómo estás", artista = "Música")
        val otra = original.copy(clave = "yt:b", artista = "Otra")
        val r = ResultadosBusqueda(canciones = listOf(otra, original))
        assertEquals(original, r.ordenar("musica como estas").canciones.first())
        assertEquals(r, r.ordenar("como estas"))
        assertEquals(0, puntuacionBusqueda("música", "Hola", "Música"))
        assertTrue(puntuacionBusqueda("mirnda", "Miranda!", "") > 0)
        assertTrue(puntuacionBusqueda("hola", "Hola", "") > puntuacionBusqueda("hola", "Hola mi amor", ""))
    }

    @Test fun etiquetasCombinadasYVariantes() {
        assertEquals("En vivo · Acústico", versionBusqueda("Hola (acústico en vivo)"))
        assertEquals("Instrumental", versionBusqueda("Hola - Instrumental"))
        assertEquals("Remaster", versionBusqueda("Hola (Remastered 2024)"))
        assertEquals("Sped up", versionBusqueda("Hola (Sped Up)"))
        assertEquals("Slowed", versionBusqueda("Hola - Slowed + Reverb"))
        assertNull(versionBusqueda("Discover"))
    }

    @Test fun primeroMuestraLaReservaYDespuesSoloPideUnaPagina() = runBlocking {
        val g = GrupoBusqueda.CANCIONES
        val pistas = (1..14).map { tema.copy(clave = "yt:$it", titulo = "Tema $it") }
        val paso = PasoBusqueda("siguiente")
        val inicial = PaginasBusqueda(ResultadosBusqueda(canciones = pistas, paginas = mapOf(g to paso)))
        assertEquals(10, inicial.datos.visibles(inicial.limites).canciones.size)
        val local = inicial.ampliar(g) { error("Ya había resultados en memoria") }!!
        assertEquals(14, local.datos.visibles(local.limites).canciones.size)
        assertNull(local.ampliar(g) { null })
        var llamadas = 0
        val fin = local.ampliar(g) {
            llamadas++
            assertEquals(paso, it)
            ResultadosBusqueda(canciones = listOf(pistas.last(), tema), paginas = mapOf(g to paso))
        }!!
        assertEquals(1, llamadas)
        assertEquals(15, fin.datos.canciones.size)
        assertFalse(fin.hayMas(g))
    }

    @Test fun unaSeccionNoConsumeElCursorDeOtra() = runBlocking {
        val a = GrupoBusqueda.ARTISTAS
        val b = GrupoBusqueda.ALBUMES
        val inicial = PaginasBusqueda(resultados.copy(paginas = mapOf(a to PasoBusqueda(), b to PasoBusqueda())))
        val siguiente = inicial.ampliar(a) { ResultadosBusqueda(artistas = listOf(artista)) }!!
        assertFalse(siguiente.hayMas(a))
        assertTrue(siguiente.hayMas(b))
        assertEquals(resultados.artistas, siguiente.datos.artistas)
    }

    @Test fun sugerenciasConMinimoCachePausaYPresupuesto() = runBlocking {
        var ahora = 0L
        val memoria = SugerenciasRed { ahora }
        var llamadas = 0
        suspend fun pedir(q: String): List<String> { llamadas++; return listOf(q) }
        assertTrue(memoria.obtener("ho", ::pedir).isEmpty())
        assertEquals(listOf("hol"), memoria.obtener("hol", ::pedir))
        assertEquals(listOf("hol"), memoria.obtener(" HOL ", ::pedir))
        assertTrue(memoria.obtener("hola", ::pedir).isEmpty())
        assertEquals(1, llamadas)
        repeat(4) { ahora += 4000; memoria.obtener("tema$it", ::pedir) }
        assertEquals(4, llamadas)
        ahora = 61_000
        memoria.obtener("fallo") { null }
        ahora += 5000
        assertTrue(memoria.obtener("prueba", ::pedir).isEmpty())
        ahora += 60_000
        assertEquals(listOf("prueba"), memoria.obtener("prueba", ::pedir))
    }

    @Test fun leeAmbosTiposDeContinuacionSoloEnLaSeccionPedida() {
        val g = GrupoBusqueda.CANCIONES
        val respuesta = kotlinx.serialization.json.Json.parseToJsonElement("""{
            "musicShelfRenderer":{"contents":[{"continuationItemRenderer":{
                "continuationEndpoint":{"continuationCommand":{"token":"p2"}}}}]},
            "fuera":{"continuationCommand":{"token":"otro"}}
        }""") as kotlinx.serialization.json.JsonObject
        assertEquals(mapOf(g to PasoBusqueda("p2")), InnerTube.leerPaginaBusqueda(respuesta, g).paginas)
        val antigua = kotlinx.serialization.json.Json.parseToJsonElement("""{
            "musicShelfContinuation":{"continuations":[{"nextContinuationData":{"continuation":"p3"}}]}
        }""") as kotlinx.serialization.json.JsonObject
        assertEquals(mapOf(g to PasoBusqueda("p3", true)), InnerTube.leerPaginaBusqueda(antigua, g).paginas)
    }
}
