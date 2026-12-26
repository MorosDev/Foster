package dev.moros.onix.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Las reproducciones de una canción no son su artista: ni al leerla de YouTube Music ni en lo que ya se había guardado. */
class ArtistasPerdidosTest {
    private val json = Json { ignoreUnknownKeys = true }

    @Test fun reconoceLasCifras() {
        listOf(
            "98 M reproducciones", "98 M de reproducciones", "98\u00A0M\u202Freproducciones", "1.2 mil M de reproducciones", "71 millones de reproducciones",
            "1 reproducción", "12,345 vistas", "3.4 K visualizaciones", "98M plays", "1.2B views", "5 mil reproducciones", "1.5 M de oyentes mensuales",
        ).forEach { assertTrue(it, esCifra(it)) }
    }

    @Test fun noTiraArtistasConNumeros() {
        listOf("50 Cent", "21 Savage", "2 Minutos", "3 Doors Down", "31 Minutos", "1000 mil", "98 Degrees", "071", "Los 2 de la S", "M", "Reproducciones", "24kGoldn", "10 Years", "Vista", "")
            .forEach { assertFalse(it, esCifra(it)) }
    }

    @Test fun loGuardadoSeLeeSinArtistaYLoDemasIgual() {
        val mala = json.decodeFromString<CancionGuardada>("""{"ytId":"a","titulo":"Olimpo","artista":"98 M reproducciones","duracion":190}""")
        assertEquals("", mala.artista)
        val buena = CancionGuardada("b", "Hoy", "21 Savage", 100, null)
        assertEquals(buena, json.decodeFromString<CancionGuardada>(json.encodeToString(CancionGuardada.serializer(), buena)))
        val escucha = json.decodeFromString<Escucha>("""{"id":-1,"titulo":"Olimpo","artista":"98 M reproducciones","inicio":1,"escuchadoMs":2,"duracionMs":3,"completa":true,"ytId":"a"}""")
        assertEquals("", escucha.artista)
        assertEquals("Olimpo", escucha.titulo)
    }

    private fun corrida(texto: String, canal: String? = null) =
        """{"text":"$texto"${canal?.let { ""","navigationEndpoint":{"browseEndpoint":{"browseId":"$it"}}""" }.orEmpty()}}"""

    private fun columna(vararg corridas: String) =
        """{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[${corridas.joinToString(",")}]}}}"""

    private fun pagina(vararg filas: String): JsonObject = json.parseToJsonElement(
        """{"contents":[${filas.joinToString(",") { """{"musicResponsiveListItemRenderer":{"playlistItemData":{"videoId":"v${filas.indexOf(it)}"},"flexColumns":[$it]}}""" }}]}""",
    ).jsonObject

    @Test fun enUnSencilloElArtistaEsElDeArriba() {
        val p = pagina(
            columna(corrida("Olimpo")) + "," + columna(corrida("98 M reproducciones")),
            columna(corrida("Otra")) + "," + columna(corrida("Invitado", "UCinvitado")) + "," + columna(corrida("71 M reproducciones")),
        )
        val sueltas = InnerTube.cancionesDe(p, "https://x/p.jpg")
        assertEquals(listOf("", "Invitado"), sueltas.map { it.artista })
        val arriba = json.parseToJsonElement(
            """{"straplineTextOne":{"runs":[${corrida("Neton Vega", "UCneton")},${corrida(" y ")},${corrida("Fuerza Regida", "UCfuerza")}]}}""",
        ).jsonObject
        val listas = InnerTube.conElArtistaDe(arriba, "Neton Vega y Fuerza Regida", sueltas)
        assertEquals("Neton Vega, Fuerza Regida", listas[0].artista)
        assertEquals("UCneton", listas[0].canal)
        assertEquals(listOf("UCneton", "UCfuerza"), listas[0].canales)
        assertEquals("Invitado", listas[1].artista)
        assertEquals("UCinvitado", listas[1].canal)
    }

    @Test fun sinCanalesArribaQuedaElNombre() {
        val sueltas = InnerTube.cancionesDe(pagina(columna(corrida("Olimpo")) + "," + columna(corrida("98 M reproducciones"))), null)
        val c = InnerTube.conElArtistaDe(JsonObject(emptyMap()), "Neton Vega", sueltas).single()
        assertEquals("Neton Vega", c.artista)
        assertEquals(null, c.canal)
        assertTrue(c.canales.isEmpty())
    }

    @Test fun primeroLoDeTusListasYLuegoLoUltimoQueOiste() {
        fun e(yt: String?, artista: String) = Escucha(1, "t", artista, 0, 0, 0, true, ytId = yt)
        val faltan = ArtistasPerdidos.faltan(
            listOf(CancionGuardada("lista", "t", "", 1, null), CancionGuardada("sabida", "t", "Alguien", 1, null)),
            listOf(e("vieja", ""), e(null, ""), e("ya", ""), e("nueva", ""), e("lista", ""), e("bien", "Alguien")),
            setOf("ya"),
        )
        assertEquals(listOf("lista", "nueva", "vieja"), faltan)
    }

    @Test fun laQueNadieSabeNoLeGanaElLugarALasDemas() {
        val canciones = listOf("nadie", "otra").map { CancionGuardada(it, "t", "", 1, null) }
        assertEquals(listOf("otra", "nadie"), ArtistasPerdidos.faltan(canciones, emptyList(), emptySet(), alFinal = setOf("nadie")))
    }
}
