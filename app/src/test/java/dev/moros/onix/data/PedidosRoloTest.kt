package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PedidosRoloTest {
    @Test fun tituloConArtistaYTildes() {
        val q = PedidosRolo.consulta("Rolo, ponme Vía Láctea de Zoé, por favor.")
        assertEquals("via lactea de zoe", q)
        assertEquals(5, PedidosRolo.coincidencia(q, "Via Lactea", "Zoe"))
        assertEquals(0, PedidosRolo.coincidencia(q, "Vía Láctea", "Otro"))
    }

    @Test fun conservaArticuloYPrefiereLaVersionExacta() {
        val q = PedidosRolo.consulta("Quiero escuchar La Incondicional")
        assertEquals("la incondicional", q)
        val exacta = PedidosRolo.coincidencia(q, "La Incondicional", "Luis Miguel")
        val vivo = PedidosRolo.coincidencia(q, "La Incondicional (En vivo)", "Luis Miguel")
        assertTrue(exacta > vivo && vivo > 0)
        assertEquals(0, PedidosRolo.coincidencia("", "La Incondicional", "Luis Miguel"))
    }

    @Test fun distingueUnaMezclaDeUnTituloAusente() {
        val artistas = listOf("Peso", "Peso Pluma")
        assertEquals("Peso Pluma", PedidosRolo.entender("Ponme algo de Peso Pluma", artistas).artista)
        assertEquals("otro", PedidosRolo.entender("Pon Inexistente de Peso Pluma", artistas).tipo)
        assertEquals("otro", PedidosRolo.entender("Pon Inexistente", emptyList()).tipo)
    }

    @Test fun atiendeGustosYActividadesSinServicios() {
        assertEquals("energia", PedidosRolo.entender("Estoy en el gym", emptyList()).tipo)
        assertEquals(TemaRolo.OLVIDADAS, PedidosRolo.entender("De las de antes", emptyList()).tema)
        assertTrue(PedidosRolo.pideFavoritas("Pon mis favoritas"))
        assertFalse(PedidosRolo.pideFavoritas("Lo de siempre"))
    }

    @Test fun usaSoloEtiquetasGuardadasParaGeneros() {
        val pedido = PedidosRolo.entender("Puro corrido", emptyList())
        assertEquals("genero", pedido.tipo)
        assertTrue(PedidosRolo.encaje(pedido, listOf("corridos tumbados")) > 0.0)
        assertEquals(0.0, PedidosRolo.encaje(pedido, emptyList()), 0.0)
        assertEquals("k-pop", PedidosRolo.entender("Pon K-pop", emptyList()).dicho)
        assertEquals(0.0, PedidosRolo.encaje(PedidosRolo.entender("Pon trap", emptyList()), listOf("rap")), 0.0)
    }

    @Test fun sorpresaDaPrioridadALoPocoEscuchado() {
        assertEquals(TemaRolo.NUEVAS, PedidosRolo.entender("Sorpréndeme", emptyList()).tema)
        assertTrue(PedidosRolo.redescubrir(0, 0.0) > PedidosRolo.redescubrir(1, 1.2))
        assertTrue(PedidosRolo.redescubrir(1, 0.0) > PedidosRolo.redescubrir(40, 1.2))
    }
}
