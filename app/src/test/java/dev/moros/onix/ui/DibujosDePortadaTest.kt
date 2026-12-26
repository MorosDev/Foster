package dev.moros.onix.ui

import dev.moros.onix.data.BrillosDePortada
import dev.moros.onix.data.CuentasDeBrillos
import dev.moros.onix.data.Dibujo
import dev.moros.onix.playback.RitmoDeCancion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Un programa mal escrito no falla al compilar la app: simplemente no se dibuja en el celular. Aquí se cuida lo que sí se puede ver sin uno. */
class DibujosDePortadaTest {
    private val escenas = Escena.entries.map { it.clave to it.codigo }
    private val movimientos = Movimiento.entries.map { it.clave to it.codigo }
    private val enCapas = Movimiento.entries.filter { it.tipo == TipoMovimiento.CON_FIGURA }
    private val conBrillo = Movimiento.entries.filter { it.tipo == TipoMovimiento.CON_BRILLO }
    private val completos = Movimiento.entries - enCapas.toSet() - conBrillo.toSet()

    @Test fun `cada uno se encuentra por su clave y ninguna se repite`() {
        val claves = (escenas + movimientos).map { it.first }
        assertEquals(claves.size, claves.toSet().size)
        Escena.entries.forEach { assertEquals(it, Escena.de(it.clave)); assertEquals(3, it.colores.size) }
        Movimiento.entries.forEach { assertEquals(it, Movimiento.de(it.clave)) }
    }

    @Test fun `todos traen su dibujo completo`() {
        for ((clave, codigo) in escenas + movimientos) {
            assertTrue(clave, (if ((enCapas + conBrillo).any { it.clave == clave }) "vec4 ver(vec2 u)" else "vec3 ver(vec2 p, vec2 uv)") in codigo)
            for ((abre, cierra) in listOf('(' to ')', '{' to '}')) assertEquals(clave, codigo.count { it == abre }, codigo.count { it == cierra })
        }
    }

    @Test fun `solo los movimientos leen la foto`() {
        assertTrue(escenas.none { "foto(" in it.second })
        assertTrue(completos.all { "foto(" in it.codigo })
    }

    @Test fun `los que separan a la persona usan las tres capas`() {
        for (m in enCapas) for (capa in listOf("tras(", "quien(", "lejos(")) assertTrue("${m.clave} $capa", capa in m.codigo)
        for ((clave, codigo) in escenas + completos.map { it.clave to it.codigo }) assertTrue(clave, "quien(" !in codigo)
    }

    @Test fun `la luz lee todo lo que se busco en la portada`() {
        assertEquals(listOf(Movimiento.BRILLOS), conBrillo)
        for (lee in listOf("brilla(", "resplandor(", "cerca(", "chispas(", "cristal(", "focos(", "tras(")) assertTrue(lee, lee in Movimiento.BRILLOS.codigo)
        val codigo = Pincel.programa(null, Papel.de(Dibujo(Movimiento.BRILLOS.clave), hayCapas = false, puedeSalir = false)!!)
        // El programa lleva los tamaños escritos: si cambian allá y aquí no, la luz sale corrida.
        assertTrue("*${CuentasDeBrillos.LADO}." in codigo && "*${BrillosDePortada.HALO}." in codigo && "float3 S[${CuentasDeBrillos.LUCES}]" in codigo && "float4 N[${CuentasDeBrillos.CRISTALES}]" in codigo)
        assertTrue("i<${CuentasDeBrillos.LUCES}; i++" in codigo && "i<${CuentasDeBrillos.CRISTALES}; i++" in codigo)
        assertEquals(conBrillo, Movimiento.entries.filter { Dibujo(it.clave).pideBrillos })
    }

    @Test fun `cada programa trae nada mas lo que ocupa`() {
        for (m in Movimiento.entries) for (capas in listOf(false, true)) for (atras in listOf(false, true)) {
            val papel = Papel.de(Dibujo(m.clave, atras = atras), hayCapas = capas, puedeSalir = capas)!!
            val codigo = Pincel.programa(null, papel)
            assertEquals("${m.clave} $capas $atras", papel.conCapas, "uniform shader P;" in codigo)
            assertEquals("${m.clave} $capas $atras", papel.conBrillos, "uniform shader Q;" in codigo)
            assertEquals("${m.clave} $capas $atras", 1, Regex("""vec3 tras\(vec2""").findAll(codigo).count() + if (papel.conCapas || papel.conBrillos) 0 else 1)
            assertEquals("${m.clave} $capas $atras", 1, Regex("""half4 main\(""").findAll(codigo).count())
        }
    }

    @Test fun `lo que no se puede en una portada se cambia por algo que si`() {
        fun toca(m: Movimiento, capas: Boolean, sale: Boolean, atras: Boolean = false) = Papel.de(Dibujo(m.clave, atras = atras), capas, sale)!!
        assertEquals("sin nadie que separar", Movimiento.RESPIRA, toca(Movimiento.CONTRALUZ, capas = false, sale = false).movimiento)
        assertEquals("no hay marco del que salir", Movimiento.PROFUNDIDAD, toca(Movimiento.SE_SALE, capas = true, sale = false).movimiento)
        assertEquals(Movimiento.SE_SALE, toca(Movimiento.SE_SALE, capas = true, sale = true).movimiento)
        assertTrue(toca(Movimiento.AGUA, capas = true, sale = false, atras = true).atras)
        assertFalse("sin recorte se mueve toda", toca(Movimiento.AGUA, capas = false, sale = false, atras = true).atras)
        assertFalse("estos no saben mover nada más lo de atrás", toca(Movimiento.RELIEVE, capas = true, sale = false, atras = true).atras)
        assertNull(Papel.de(Dibujo("de una versión que todavía no existe"), hayCapas = true, puedeSalir = true))
    }

    @Test fun `solo se busca el recorte cuando hace falta`() {
        assertTrue(enCapas.all { Dibujo(it.clave).pideCapas })
        assertTrue((completos + conBrillo).none { Dibujo(it.clave).pideCapas })
        assertEquals(completos.filter { it.tipo == TipoMovimiento.TAMBIEN_ATRAS }, completos.filter { Dibujo(it.clave, atras = true).pideCapas })
        assertTrue(Escena.entries.none { Dibujo(it.clave, atras = true).pideCapas })
    }

    /** A un golpe cada medio segundo, 30 cuadros por segundo. */
    private fun CuentaDeGolpes.suena(desde: Float, hasta: Float, corre: Float = 0f) {
        var t = desde
        while (t < hasta) { val van = t * 2 + corre; paso(RitmoDeCancion.empuje(van.toDouble()), 1 / 30f); t += 1 / 30f }
    }

    @Test fun `los golpes se cuentan sin brincos`() {
        val c = CuentaDeGolpes()
        var antes = c.van
        for (k in 0 until 300) {
            c.suena(k / 30f, (k + 0.5f) / 30f)
            assertTrue("$antes -> ${c.van}", c.van >= antes && c.van - antes < 0.4f)
            antes = c.van
        }
        assertEquals(20f, c.van, 0.6f)
    }

    @Test fun `corregir tantito la hora no cuenta un golpe de mas`() {
        val c = CuentaDeGolpes()
        c.suena(0f, 1.2f)
        val antes = c.van
        c.suena(1.2f, 1.22f, corre = -0.12f)
        assertEquals(antes, c.van, 0.1f)
    }

    @Test fun `sin ritmo la cuenta sigue tranquila y nunca se hace enorme`() {
        val c = CuentaDeGolpes()
        repeat(30) { c.paso(0f, 1 / 30f) }
        assertEquals(1.1f, c.van, 0.05f)
        repeat(300_000) { c.paso(0f, 1 / 30f) }
        assertTrue("${c.van}", c.van < 4_002f)
    }

    @Test fun `todos siguen el golpe`() {
        for ((clave, codigo) in escenas + movimientos) assertTrue(clave, Regex("""\b[BX]\b""").containsMatchIn(codigo))
    }

    /** `pow` de un número negativo y `exp` de uno muy chico dan basura en algunas tarjetas gráficas (salen manchas negras). */
    @Test fun `nadie usa las potencias sin tope`() {
        val sinTope = Regex("""\b(pow|exp)\(""")
        for ((clave, codigo) in escenas + movimientos) assertTrue(clave, sinTope.find(codigo) == null)
        assertNotNull(sinTope.find(CABEZA_DE_DIBUJO))
        assertNull(sinTope.find(CABEZA_DE_FIGURA + CABEZA_DE_BRILLO + PIE_DE_FIGURA + PIE_DE_ATRAS))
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
