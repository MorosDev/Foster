package dev.moros.onix.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ArtistasDeTest {
    @Test fun separaColaboraciones() {
        assertEquals(listOf("Rey Quinto", "Peso Pluma"), artistasDe("Rey Quinto, Peso Pluma"))
        assertEquals(listOf("Sech", "Ozuna", "Anuel AA", "Darell", "Nicky Jam"), artistasDe("Sech, Ozuna, Anuel AA, Darell, Nicky Jam"))
        assertEquals(listOf("Bad Bunny", "Jhay Cortez"), artistasDe("Bad Bunny & Jhay Cortez"))
        assertEquals(listOf("Junior H", "Peso Pluma"), artistasDe("Junior H x Peso Pluma"))
        assertEquals(listOf("Drake", "Rihanna"), artistasDe("Drake feat. Rihanna"))
        assertEquals(listOf("Drake", "Rihanna"), artistasDe("Drake ft Rihanna"))
    }

    @Test fun noParteNombresConY() {
        assertEquals(listOf("Cornelio Vega y Su Dinastía"), artistasDe("Cornelio Vega y Su Dinastía"))
        assertEquals(listOf("Alex Turner"), artistasDe("Alex Turner"))
    }
}
