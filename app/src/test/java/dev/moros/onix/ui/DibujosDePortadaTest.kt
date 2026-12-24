package dev.moros.onix.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Un programa mal escrito no falla al compilar la app: simplemente no se dibuja en el celular. Aquí se cuida lo que sí se puede ver sin uno. */
class DibujosDePortadaTest {
    private val escenas = Escena.entries.map { it.clave to it.codigo }
    private val movimientos = Movimiento.entries.map { it.clave to it.codigo }

    @Test fun `cada uno se encuentra por su clave y ninguna se repite`() {
        val claves = (escenas + movimientos).map { it.first }
        assertEquals(claves.size, claves.toSet().size)
        Escena.entries.forEach { assertEquals(it, Escena.de(it.clave)); assertEquals(3, it.colores.size) }
        Movimiento.entries.forEach { assertEquals(it, Movimiento.de(it.clave)) }
    }

    @Test fun `todos traen su dibujo completo`() {
        for ((clave, codigo) in escenas + movimientos) {
            assertTrue(clave, "vec3 ver(vec2 p, vec2 uv)" in codigo)
            for ((abre, cierra) in listOf('(' to ')', '{' to '}')) assertEquals(clave, codigo.count { it == abre }, codigo.count { it == cierra })
        }
    }

    @Test fun `solo los movimientos leen la foto`() {
        assertTrue(escenas.none { "foto(" in it.second })
        assertTrue(movimientos.all { "foto(" in it.second })
    }

    @Test fun `todos siguen el golpe`() {
        for ((clave, codigo) in escenas + movimientos) assertTrue(clave, Regex("""\bB\b""").containsMatchIn(codigo))
    }

    /** `pow` de un número negativo y `exp` de uno muy chico dan basura en algunas tarjetas gráficas (salen manchas negras). */
    @Test fun `nadie usa las potencias sin tope`() {
        val sinTope = Regex("""\b(pow|exp)\(""")
        for ((clave, codigo) in escenas + movimientos) assertTrue(clave, sinTope.find(codigo) == null)
        assertNotNull(sinTope.find(CABEZA_DE_DIBUJO))
    }

    @Test fun `sin sensor se mece y con el se endereza solo`() {
        val sola = Inclinacion(conSensor = false)
        val vio = (0 until 300).map { sola.paso(0.033f); sola.x }
        assertTrue(vio.max() > 0.5f && vio.min() < -0.5f)
        val tuya = Inclinacion(conSensor = true)
        tuya.leer(0f, 5f)
        repeat(5) { tuya.leer(3f, 5f); repeat(2) { tuya.paso(0.033f) } }
        assertTrue(tuya.x > 0.3f)
        repeat(400) { tuya.leer(3f, 5f); tuya.paso(0.066f) }
        assertEquals(0f, tuya.x, 0.05f)
    }
}
