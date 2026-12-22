package dev.moros.onix.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class IdentidadArtistaTest {
    private fun fila(json: String) = Json.parseToJsonElement(json).jsonObject

    private fun enlace(id: String, tipo: String = "MUSIC_PAGE_TYPE_ARTIST") = """
        {"browseEndpoint":{"browseId":"$id","browseEndpointContextSupportedConfigs":{
            "browseEndpointContextMusicConfig":{"pageType":"$tipo"}}}}
    """.trimIndent()

    private val canal = enlace("UCblessd")
    private val hola = InnerTube.ArtistaYt("HOLA!", "UChola", null)

    @Test fun cancionNoHeredaCanalDelSubtitulo() {
        val cancion = fila("""{
            "title":{"runs":[{"text":"HOLA"}]},
            "navigationEndpoint":{"watchEndpoint":{"videoId":"video"}},
            "subtitle":{"runs":[{"text":"Blessd","navigationEndpoint":$canal}]}
        }""")
        assertNull(InnerTube.aArtista(cancion))
    }

    @Test fun descartaCanalesSinTipoYPerfilesDeUsuario() {
        for (destino in listOf("""{"browseEndpoint":{"browseId":"UCblessd"}}""", enlace("UCotro", "MUSIC_PAGE_TYPE_USER_CHANNEL"))) {
            assertNull(InnerTube.aArtista(fila("""{"title":{"simpleText":"Hola"},"navigationEndpoint":$destino}""")))
        }
    }

    @Test fun descartaVideoAunqueElTituloEnlaceAUnArtista() {
        val video = fila("""{"playlistItemData":{"videoId":"video"},
            "title":{"runs":[{"text":"HOLA","navigationEndpoint":$canal}]}}""")
        assertNull(InnerTube.aArtista(video))
    }

    @Test fun conservaArtistaRealYRechazaCanalesContradictorios() {
        val titulo = """{"runs":[{"text":"HOLA!","navigationEndpoint":${enlace("UChola")}}]}"""
        assertEquals(hola, InnerTube.aArtista(fila("""{"title":$titulo}""")))
        assertNull(InnerTube.aArtista(fila("""{"title":$titulo,"navigationEndpoint":$canal}""")))
    }

    @Test fun porNombreExigeCoincidenciaUnicaSinPerderPuntuacion() {
        fun resultado(id: String, nombre: String) = """{"musicResponsiveListItemRenderer":{
            "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$nombre"}]}}}],
            "navigationEndpoint":${enlace(id)}}}"""
        val uno = resultado("UChola", "HOLA!")
        val dos = resultado("UCotro", "HOLA!")
        val otro = resultado("UCblessd", "Blessd")
        val respuesta = fila("""{"items":[$otro,$uno,$uno]}""")
        assertEquals(hola, InnerTube.artistaPorNombre(respuesta, "hola!"))
        assertNull(InnerTube.artistaPorNombre(respuesta, "hola"))
        assertNull(InnerTube.artistaPorNombre(fila("""{"items":[$uno,$dos]}"""), "hola!"))
    }

    @Test fun losAcentosNoCambianAlArtista() {
        fun resultado(id: String, nombre: String) = """{"musicResponsiveListItemRenderer":{
            "flexColumns":[{"musicResponsiveListItemFlexColumnRenderer":{"text":{"runs":[{"text":"$nombre"}]}}}],
            "navigationEndpoint":${enlace(id)}}}"""
        val r = fila("""{"items":[${resultado("UCjj", "José José")},${resultado("UCpp", "Peso Pluma")}]}""")
        assertEquals("UCjj", InnerTube.artistaPorNombre(r, "jose jose")?.canal)
        assertNull(InnerTube.artistaPorNombre(r, "peso plu"))
        assertEquals("UCpp", InnerTube.artistaEscrito(r, "peso plu")?.canal)
        assertNull(InnerTube.artistaEscrito(r, "solitario"))
        val jj = pagina.copy(nombre = "José José", canal = "UCjj")
        assertEquals(jj, InnerTube.resolverPerfil(InnerTube.ArtistaYt("Jose Jose", "UCjj", null), { null }) { jj })
    }

    private val pagina = InnerTube.PaginaArtista("HOLA!", "UChola", null, emptyList(), null, emptyList(), emptyList(), emptyList(), null)

    @Test fun perfilVacioOFallidoNoCambiaDeCanal() {
        val sinBuscar: (String) -> InnerTube.ArtistaYt? = { error("Ya hay un canal seleccionado") }
        assertEquals(pagina, InnerTube.resolverPerfil(hola, sinBuscar) { assertEquals("UChola", it); pagina })
        assertNull(InnerTube.resolverPerfil(hola, sinBuscar) { null })
        assertNull(InnerTube.resolverPerfil(hola, sinBuscar) { pagina.copy(nombre = "Blessd") })
        assertNull(InnerTube.resolverPerfil(hola, sinBuscar) { pagina.copy(canal = "UCotro") })
    }

    @Test fun sinCanalPuedeResolverPorNombre() {
        assertEquals(pagina, InnerTube.resolverPerfil(hola.copy(canal = ""), { hola }) { pagina })
    }
}
