package dev.moros.onix.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import dev.moros.onix.ui.fuerzaDeBorrosa
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Que ningún tema deje letras que no se lean: ni en las pantallas ni en el reproductor, suene lo que suene. */
class TemasSeLeenTest {
    private fun contraste(encima: Color, abajo: Color): Float {
        val a = encima.compositeOver(abajo).luminance() + 0.05f
        val b = abajo.luminance() + 0.05f
        return if (a > b) a / b else b / a
    }

    private fun revisa(tema: String, que: String, encima: Color, abajo: Color, minimo: Float) {
        val c = contraste(encima, abajo)
        assertTrue("$tema · $que: $c (mínimo $minimo)", c >= minimo)
    }

    @Test fun lasPantallasSeLeen() = BuiltInThemes.all.forEach(::laPantallaSeLee)

    /** Disco toma sus colores de la portada: tiene que leerse con cualquiera, también una blanca. */
    @Test fun discoSeLeeConCualquierPortada() = (portadas + null).forEach { p ->
        val t = temaDisco(p)
        laPantallaSeLee(t.copy(name = "Disco con $p"))
        val r = t.base().reproductor()
        listOf("fondo" to r.base, "cola" to r.tonoDe(p).cola, "selector" to r.cola, "mini" to r.miniDe(p).fondo).forEach { (donde, fondo) ->
            revisa("Disco con $p", "título sobre $donde", r.tinta, fondo, 7f)
            revisa("Disco con $p", "tenue sobre $donde", r.tenue, fondo, 4.5f)
        }
        revisa("Disco con $p", "apagado", r.apagado, r.base, 3f)
    }

    @Test fun discoCambiaConLaCancion() {
        val fondos = listOf(Color.Red, Color.Blue, Color(0xFF1B8A3A), Color(0xFFE8A317), Color.White, null).map { temaDisco(it).base().colores.background }
        assertEquals(fondos.size, fondos.distinct().size)
    }

    private fun laPantallaSeLee(t: OnixTheme) {
        val e = t.base().inicio()
        listOf("pantalla" to e.fondo, "tarjeta" to e.tarjeta, "alzada" to e.alzada, "hoja" to e.hoja, "grupo de la hoja" to e.grupoHoja).forEach { (donde, fondo) ->
            revisa(t.name, "texto sobre $donde", e.texto, fondo, 7f)
            revisa(t.name, "tenue sobre $donde", e.tenue, fondo, 4.5f)
            revisa(t.name, "acento sobre $donde", e.acento, fondo, 3f)
            revisa(t.name, "peligro sobre $donde", e.peligro, fondo, 3f)
        }
        revisa(t.name, "lo de adentro del botón principal", e.sobrePrincipal, e.principal, 4.5f)
        revisa(t.name, "lo de adentro del acento", e.sobreAcento, e.acento, 3f)
    }

    /** Portadas de todos los colores: del negro al blanco y toda la rueda, apagadas y vivas. */
    private val portadas: List<Color> = buildList {
        for (gris in 0..10) add(Color(gris / 10f, gris / 10f, gris / 10f))
        for (tono in 0 until 360 step 15) for (s in listOf(0.3f, 0.7f, 1f)) for (l in listOf(0.1f, 0.3f, 0.5f, 0.7f, 0.9f)) add(Color.hsl(tono.toFloat(), s, l))
    }

    /** Una portada en puntos: de un solo color, y con lo negro y lo blanco que casi todas traen. */
    private fun puntosDe(c: Color): List<IntArray> {
        val n = 16
        return listOf(
            IntArray(n * n) { c.toArgb() },
            IntArray(n * n) { if (it / n < n / 2) c.toArgb() else Color.Black.toArgb() },
            IntArray(n * n) { if (it % n < n / 2) c.toArgb() else Color.White.toArgb() },
        )
    }

    @Test fun elReproductorSeLeeConCualquierPortada() = BuiltInThemes.all.forEach { t ->
        val r = t.base().reproductor()
        portadas.forEach { p ->
            for (px in puntosDe(p)) {
                val f = r.fondoDe(px)
                // Lo claro de la foto queda donde está: se mide contra el punto más claro que tiene letras encima.
                val peor = f.puntos.map { Color(it) }.maxBy { it.luminance() }
                revisa(t.name, "título sobre el fondo de $p", r.tinta, peor, 4.5f)
                revisa(t.name, "artista sobre el fondo de $p", r.tenue.sobreFondo(f), peor, 4.5f)
                val tono = r.tonoDe(p, f)
                revisa(t.name, "título sobre la cola de $p", r.tinta, tono.cola, 4.5f)
                revisa(t.name, "artista sobre la cola de $p", r.tenue, tono.cola, 3f)
            }
            val mini = r.miniDe(p)
            listOf("mini" to mini.fondo, "luz del mini" to mini.luz).forEach { (donde, fondo) ->
                revisa(t.name, "título sobre $donde de $p", r.tinta, fondo, 4.5f)
                revisa(t.name, "artista sobre $donde de $p", r.tenue, fondo, 3f)
            }
        }
    }

    /** Una portada negra no se pierde en su fondo: siempre queda algo de luz detrás de ella. */
    @Test fun unaPortadaNegraNoSePierde() = BuiltInThemes.all.forEach { t ->
        val r = t.base().reproductor()
        val f = r.fondoDe(IntArray(256) { Color.Black.toArgb() })
        assertEquals("${t.name}: le falta toda la luz", 1f, f.falta, 0.01f)
        val claro = f.puntos.map { Tinte.de(it).luz }
        assertTrue("${t.name}: el fondo queda en ${claro.max()}", claro.max() > r.luzMinima.luz * 0.95f)
        assertTrue("${t.name}: las orillas quedan en ${claro.min()}", claro.min() > r.luzMinima.luz * 0.6f)
        assertTrue(f.orilla > 0f && f.halo.alpha > 0f)
    }

    /** Las que ya se ven bien se quedan como estaban: solo llevan el velo de siempre. */
    @Test fun unaPortadaQueSeVeBienCasiNoCambia() {
        val r = BuiltInThemes.Carbon.base().reproductor()
        for (c in listOf(Color(0xFFC0392B), Color(0xFF2E86C1), Color(0xFF7D3C98), Color(0xFF1E8449))) {
            val f = r.fondoDe(IntArray(256) { c.toArgb() })
            assertEquals("$c", 0f, f.falta, 0.2f)
            val medio = Tinte.de(f.puntos[256 / 2]).luz
            val antes = Tinte.de(Color(c.red * 0.7f, c.green * 0.7f, c.blue * 0.7f).toArgb()).luz
            assertEquals("$c", antes, medio, 0.07f)
        }
    }

    /** Con la app clara el reproductor sigue oscuro: solo Galería es de papel. */
    @Test fun conLaAppClaraElReproductorEsOscuro() = BuiltInThemes.all.forEach { t ->
        val r = t.base().reproductor()
        assertTrue(t.name, !r.claro && r.base.luminance() < 0.05f)
        assertEquals("${t.name}: el mini lleva más luz sobre una pantalla clara", !t.dark, r.sobreClaro)
    }

    /** La luz de color de las pantallas claras tiene que dejar leer lo que va encima, y no quedar gris. */
    @Test fun laLuzClaraDejaLeer() = BuiltInThemes.all.filter { !it.dark }.forEach { t ->
        val e = t.base().sobreLuzClara().inicio()
        portadas.forEach { p ->
            for (px in puntosDe(p)) for (nivel in LuzClara.entries) luzClara(px, nivel, e.fondo).map { Color(it) }.distinct().forEach { luz ->
                revisa(t.name, "texto sobre la luz $nivel de $p", e.texto, luz, 7f)
                revisa(t.name, "tenue sobre la luz $nivel de $p", e.tenue, luz, if (nivel == LuzClara.PANTALLA) 4.5f else 3f)
            }
        }
    }

    /** Los Inicios que toman el color de la portada: lo escrito y las tarjetas tienen que leerse encima de cualquiera. */
    @Test fun elInicioSeLeeSobreCualquierPortada() = BuiltInThemes.all.forEach { t ->
        val e = t.base().sobreLaLuz().inicio()
        (portadas.flatMap { listOf(aLaLuz(it, e.oscuro), paredDe(it, e.oscuro)) } + paredDe(null, e.oscuro)).forEach { fondo ->
            listOf("fondo" to fondo, "tarjeta" to e.tarjeta.compositeOver(fondo), "acceso" to e.texto.copy(alpha = 0.15f).compositeOver(fondo)).forEach { (donde, f) ->
                revisa(t.name, "texto sobre $donde $fondo", e.texto, f, if (donde == "acceso") 4.5f else 7f)
                if (donde != "acceso") revisa(t.name, "tenue sobre $donde $fondo", e.tenue, f, 4.5f)
            }
            revisa(t.name, "lo de adentro del botón", e.sobrePrincipal, e.principal, 7f)
        }
    }

    /** El Tocadiscos se pinta con la portada del disco: lo escrito tiene que leerse en cada parte, y nunca queda negro ni gris. */
    @Test fun elTocadiscosSeLeeConCualquierPortada() = BuiltInThemes.all.forEach { t ->
        val e = t.base().sobreLaLuz().inicio()
        (portadas + null).forEach { p ->
            val c = tintasDeInicio(p, e.oscuro)
            listOf("cabeza" to c.cabeza, "hoja" to c.hoja, "hoja abajo" to c.hojaAbajo, "tarjeta" to c.tarjeta, "botón" to c.boton).forEach { (donde, f) ->
                revisa(t.name, "texto sobre $donde con $p", e.texto, f, 7f)
                if (donde != "botón") revisa(t.name, "tenue sobre $donde con $p", e.tenue, f, 4.5f)
                assertTrue("${t.name} · $donde con $p quedó gris: $f", maxOf(f.red, f.green, f.blue) - minOf(f.red, f.green, f.blue) > if (e.oscuro) 0.015f else 0.008f)
            }
            revisa(t.name, "una barra con $p", c.barra, c.tarjeta, 1.4f)
        }
        val otras = listOf(Color.Red, Color.Blue, Color(0xFF1B8A3A), Color(0xFFE8A317)).map { tintasDeInicio(it, e.oscuro).cabeza }
        assertEquals(otras.size, otras.distinct().size)
    }

    /** Los Inicios con escenario llevan arriba el color encendido de la portada: tiene que leerse con cualquiera, igual que la hoja y sus tarjetas. */
    @Test fun losEscenariosSeLeenConCualquierPortada() = BuiltInThemes.all.forEach { t ->
        val e = t.base().sobreLaLuz().inicio()
        val giro = (0 until 36).map { Color.hsv(it * 10f, 0.9f, 0.9f) }
        (portadas + giro + null).forEach { p ->
            val c = tintasDeInicio(p, e.oscuro, viva = true)
            listOf("cabeza" to c.cabeza, "hoja" to c.hoja, "hoja abajo" to c.hojaAbajo, "tarjeta" to c.tarjeta, "botón" to c.boton).forEach { (donde, f) ->
                revisa(t.name, "texto sobre $donde con $p", e.texto, f, if (donde == "cabeza") 5.5f else 7f)
                if (donde != "botón") revisa(t.name, "tenue sobre $donde con $p", e.tenue, f, if (donde == "cabeza") 3.5f else 4.5f)
            }
        }
    }

    /** Con la portada borrosa encima del color también se lee, aunque sea blanca. */
    @Test fun loBorrosoDejaLeer() = BuiltInThemes.all.forEach { t ->
        val e = t.base().sobreLaLuz().inicio()
        val peor = HashMap<String, Pair<Float, String>>()
        portadas.forEach { p ->
            val luz = 0.2126f * p.red + 0.7152f * p.green + 0.0722f * p.blue
            // Al frente pinta parejo; en El grupo, de noche, a la altura de las letras el color todavía va más oscuro.
            for ((fuerza, sombra) in listOf(0.285f to 0f, 0.42f to if (e.oscuro) 0.14f else 0f)) {
                val cabeza = Color.Black.copy(alpha = sombra).compositeOver(tintasDeInicio(p, e.oscuro, viva = true).cabeza)
                val f = p.copy(alpha = fuerza * fuerzaDeBorrosa(luz, e.oscuro)).compositeOver(cabeza)
                for ((que, color) in listOf("título" to e.texto, "tenue" to e.tenue)) {
                    val c = contraste(color, f)
                    if (c < (peor[que]?.first ?: 99f)) peor[que] = c to "$que con $p a $fuerza"
                }
            }
        }
        // El título va grande y grueso; lo de abajo, a su tamaño de siempre.
        assertTrue("${t.name}: $peor", peor["título"]!!.first >= 4.2f && peor["tenue"]!!.first >= 3f)
    }

    /** Manda lo que se recuerda de una portada, no lo que más ocupa; y sin color no hay color que valga. */
    @Test fun elColorVivoEsElQueSeRecuerda() {
        val coche = IntArray(1000) { if (it < 120) 0xFF1530D0.toInt() else if (it < 200) 0xFFB07850.toInt() else 0xFF0C0C10.toInt() }
        val azul = colorVivo(coche)!!
        assertTrue("salió $azul", azul.blue > azul.red && azul.blue > azul.green)
        listOf(0xFF000000, 0xFFFFFFFF, 0xFF808080).forEach { gris -> assertNull(colorVivo(IntArray(200) { gris.toInt() })) }
    }

    /** Al bajar, el color de la portada se va perdiendo hacia el vino: a medio camino también se lee. */
    @Test fun elTocadiscosSeLeeAMedioPerder() = BuiltInThemes.all.forEach { t ->
        val e = t.base().sobreLaLuz().inicio()
        val vino = tintasDeInicio(null, e.oscuro)
        portadas.forEach { p ->
            for (k in listOf(0.25f, 0.5f, 0.75f)) {
                val c = lerp(tintasDeInicio(p, e.oscuro), vino, k)
                listOf("hoja" to c.hoja, "hoja abajo" to c.hojaAbajo, "tarjeta" to c.tarjeta).forEach { (donde, f) ->
                    revisa(t.name, "texto sobre $donde con $p a $k", e.texto, f, 7f)
                    revisa(t.name, "tenue sobre $donde con $p a $k", e.tenue, f, 4.5f)
                }
            }
        }
    }

    /** Explorar: detrás de las cartas va la portada borrosa, sea la que sea. */
    @Test fun loDeLasCartasSeLeeConCualquierPortada() = BuiltInThemes.all.forEach { t ->
        val base = t.base().sobreLaLuz()
        val e = base.inicio()
        portadas.forEach { p ->
            val px = IntArray(256) { p.toArgb() }
            val puntos = if (e.oscuro) base.reproductor().fondoDe(px).puntos else luzClara(px, LuzClara.PANTALLA, tintasDeInicio(null, false).cabeza)
            puntos.distinct().map { Color(it) }.forEach { f ->
                revisa(t.name, "texto con $p", e.texto, f, 4.5f)
                revisa(t.name, "tenue con $p", e.tenue, f, 3.5f)
            }
        }
    }

    @Test fun loQueVaSobreElVinoSeLee() = revisa("Foster", "botón de Rolo", SOBRE_VINO, VINO_DE_FOSTER, 4.5f)

    /** Una portada en blanco y negro no deja la pantalla gris: toma el vino de Foster. */
    @Test fun sinColorSeVaAlVino() = listOf(Color.Black, Color.White, Color.Gray, null).forEach { p ->
        assertEquals(tintasDeInicio(VINO_DE_FOSTER, true), tintasDeInicio(p, true))
    }

    @Test fun elReproductorCambiaConLaCancion() = BuiltInThemes.all.forEach { t ->
        val r = t.base().reproductor()
        val fondos = listOf(Color.Red, Color.Blue, Color(0xFF1B8A3A), Color(0xFFE8A317)).map { c -> r.fondoDe(IntArray(64) { c.toArgb() }).puntos[32] }
        assertEquals("${t.name}: cada canción da su propio fondo", fondos.size, fondos.distinct().size)
    }

    /** Galería se ve clara en cualquier tema: su papel y su tinta salen de la portada. */
    @Test fun galeriaSeLeeConCualquierPortada() = (portadas + null).forEach { p ->
        val r = baseDeGaleria(p).reproductor()
        val tono = r.tonoDe(null)
        listOf("papel" to r.base, "cola" to tono.cola, "píldora" to tono.pildora.compositeOver(r.base)).forEach { (donde, fondo) ->
            revisa("Galería con $p", "título sobre $donde", r.tinta, fondo, 7f)
            revisa("Galería con $p", "artista sobre $donde", r.tenue, fondo, 4.5f)
        }
        revisa("Galería con $p", "apagado", r.apagado, r.base, 3f)
        assertTrue("con $p el papel sigue claro", r.base.luminance() > 0.6f)
    }

    @Test fun elPapelCambiaConLaCancion() {
        val papeles = listOf(Color.Red, Color.Blue, Color(0xFF1B8A3A), Color(0xFFE8A317), Color.White).map { papelDe(it) }
        assertEquals(papeles.size, papeles.distinct().size)
    }

    @Test fun onixNoLlevaAcento() {
        val e = BuiltInThemes.Negro.base().inicio()
        assertEquals(e.texto, e.acento)
        assertEquals(Color.Black, e.fondo)
    }

    @Test fun unTemaDesconocidoNoDejaLaAppSinColores() {
        assertEquals(BuiltInThemes.Carbon, BuiltInThemes.byId("no-existe"))
        assertEquals(EstiloBarra.CAPSULA, EstiloBarra.de(null))
        assertEquals(EstiloBarra.CAPSULA, EstiloBarra.de("no-existe"))
    }
}
