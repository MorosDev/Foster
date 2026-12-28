package dev.moros.onix.ui

import dev.moros.onix.data.BrillosElegidos
import dev.moros.onix.data.Dibujo
import dev.moros.onix.data.HechasAMano
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.io.File

/** Con qué empieza la foto en la página de cambiar portada, según lo que traía la canción. */
class PintadoTest {
    private val brillos = Movimiento.de(BrillosElegidos.CLAVE)

    @Test fun `al regresar de un GIF, un video o una escena la foto trae Brillos si los de todas estan prendidos`() {
        assertEquals("un GIF o un video no traen dibujo", brillos, Pintado(null, conBrillos = true).movimiento)
        val deEscena = Pintado(Dibujo(Escena.entries.first().clave), conBrillos = true)
        assertEquals(brillos, deEscena.movimiento)
        assertNull("y no se anota nada en esa canción", BrillosElegidos.paraGuardar(deEscena.movimiento(null), true, Dibujo(BrillosElegidos.CLAVE)))
    }

    @Test fun `quien la dejo sin movimiento la encuentra asi`() =
        assertNull(Pintado(Dibujo(BrillosElegidos.QUIETA), conBrillos = true).movimiento)

    @Test fun `con los de todas apagados empieza sin nada`() {
        assertNull(Pintado(null).movimiento)
        assertNull(Pintado(Dibujo(Escena.entries.first().clave)).movimiento)
    }

    @Test fun `la que ya se mueve a su modo se queda asi`() {
        val otro = Movimiento.entries.first { it.clave != BrillosElegidos.CLAVE }
        assertEquals(otro, Pintado(Dibujo(otro.clave), conBrillos = true).movimiento)
    }

    @Test fun `una portada hecha a mano no se anota, y dejarla quieta si`() {
        val receta = HechasAMano.leer(File("src/main/assets/portadas/hechas.json").readText()).portadas.first()
        val suya = HechasAMano.dibujo(receta)
        val p = Pintado(null).apply { elegir(receta) }
        assertNull("ya le toca sola", BrillosElegidos.paraGuardar(p.movimiento(null), suya = suya))
        assertEquals("con otra fuerza sí hay que decirlo", 1.6f, BrillosElegidos.paraGuardar(p.apply { fuerza = 1.6f }.movimiento(null), suya = suya)?.fuerza)
        p.elegir(null as Movimiento?)
        assertEquals(BrillosElegidos.QUIETA, BrillosElegidos.paraGuardar(p.movimiento(null), suya = suya)?.cual)
        p.elegir(Movimiento.BRILLOS)
        assertEquals("escoger otro la quita", BrillosElegidos.CLAVE, p.movimiento(null)?.cual)
    }
}
