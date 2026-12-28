package dev.moros.onix.ui

import dev.moros.onix.data.ModoDeLuz
import dev.moros.onix.data.Pieza
import dev.moros.onix.data.RecetaDePortada
import dev.moros.onix.data.TipoPieza
import dev.moros.onix.data.ZonasDePortada
import java.util.Locale
import kotlin.math.abs

/**
 * El programa de una portada hecha a mano ([RecetaDePortada]). La receta nada más pone números en los huecos de unas funciones que ya vienen aquí, así que por
 * más que diga no puede hacer otra cosa que mover su portada. Aquí los lugares van hacia abajo, como en la receta.
 */
internal fun programaDePiezas(r: RecetaDePortada): String {
    val orden = r.nombresDeZonas
    val sueltas = r.sueltas.isNotEmpty()
    fun de(p: Pieza): Pair<Int, String>? = orden.indexOf(p.zona).takeIf { it >= 0 }?.let { it / 3 to "rgb"[it % 3].toString() }
    fun zona(p: Pieza): String = de(p)?.let { (t, c) -> "m$t.$c" } ?: "1."
    /** Las que se leen a sí mismas en el lugar de donde vienen, no en el punto que se pinta. */
    fun seLlevaSuZona(p: Pieza) = TipoPieza.de(p.tipo)?.let { it.despega || it == TipoPieza.FUELLE } == true
    fun leer(piezas: List<Pieza>, en: String, ya: MutableSet<Int>) = piezas.mapNotNull { de(it)?.first }.distinct().joinToString("") { t -> "${if (ya.add(t)) "vec3 " else ""}m$t = zona($en, $t.); " }
    val (acomodan, pintan) = r.piezas.partition { TipoPieza.de(it.tipo)?.acomoda == true }
    val ya = mutableSetOf<Int>()
    return buildString {
        append(CABEZA_DE_DIBUJO).append(CABEZA_DE_PIEZAS)
        append(if (sueltas) "uniform shader F;\nvec3 atr(vec2 v) { return F.eval(aPuntos(dentro(v))).rgb; }\n" else "vec3 atr(vec2 v) { return foo(v); }\n")
        append(LO_QUE_CORRE).append(cabezaDeEstilos(r)).append(funcionesDeEstilo(r))
        append("vec4 ver(vec2 u) {\nvec2 v = vec2(u.x, 1. - u.y), s = v; float P = B + .42*ex(-cua((fract(X) - .3)*9.));\n")
        append(antesDeLasPiezas(r)).append(leer(acomodan, "v", ya)).append('\n')
        acomodan.forEach { append(soloAhi(zona(it), acomoda(it, zona(it)).ifEmpty { acomodaEstilo(it, zona(it)) })).append('\n') }
        // Mientras se escribe casi no se mueve: la pluma y su trazo se irían cada quien por su lado.
        if (r.seEscribe) append("s = mix(v, s, .25 + .75*smoothstep(${n(r.segundosDeEscribir - 2f)}, ${n(r.segundosDeEscribir + 3f)}, E));\n")
        // Ya acomodado: la luz de algo que se movió va con él.
        append(leer(pintan.filterNot(::seLlevaSuZona), "s", ya)).append("\nvec3 c = atr(s);\n")
        pintan.forEach { p ->
            val hace = pinta(p, zona(p), de(p)).ifEmpty { pintaEstilo(r, r.piezas.indexOf(p), p, zona(p), de(p)) }
            append(if (seLlevaSuZona(p)) hace else soloAhi(zona(p), hace)).append('\n')
        }
        append("return vec4(c, 1.);\n}\n").append(PIE_DE_FIGURA)
    }
}

/** Fuera de su zona ni se calcula: casi todo el trabajo de una portada son puntos donde esa pieza no está. */
private fun soloAhi(m: String, hace: String) = if (m == "1.") hace else "if ($m > .004) { $hace }"
internal fun n(x: Float): String = String.format(Locale.US, "%.5f", x)
internal fun par(x: Float, y: Float) = "vec2(${n(x)}, ${n(y)})"
internal fun tinta(c: List<Float>) = "vec3(${n(c[0] / 255f)}, ${n(c[1] / 255f)}, ${n(c[2] / 255f)})"

private fun acomoda(p: Pieza, m: String): String = when (TipoPieza.de(p.tipo)) {
    TipoPieza.MECE -> "s = mece(s, v, $m, ${par(p.x, p.y)}, ${n(p.cuanto)}*(1. + ${n(p.golpe)}*B), ${n(p.ritmo)}, ${n(p.fase)}, ${n(p.kx)}, ${n(p.alto)});"
    TipoPieza.LATE -> "s = late(s, $m, ${par(p.x, p.y)}, ${n(p.cuanto)}*(.5+.5*sin(T*${n(p.ritmo)}+${n(p.fase)})) + ${n(p.golpe)}*P);"
    TipoPieza.ONDULA -> "s = ondula(s, v, $m, ${par(p.dx, p.dy)}*(1. + ${n(p.golpe)}*B), ${par(p.kx, p.ky)}, ${n(p.ritmo)}, ${n(p.fase)});"
    TipoPieza.BRINCA -> "s -= $m*K*B*${par(p.dx, p.dy)};"
    TipoPieza.ESTIRA -> "s.y = mix(s.y, ${n(p.y)} + (s.y - ${n(p.y)})/(1. + K*(${n(p.cuanto)}*sin(v.x*${n(p.kx)} - T*${n(p.ritmo)} + ${n(p.fase)}) + ${n(p.golpe)}*P*(.65 + .35*sin(v.x*${n(p.kx * 1.7f)} + X*2.4)))), $m);"
    else -> ""
}

private fun nivel(p: Pieza): String {
    val sube = when (ModoDeLuz.de(p.modo)) {
        ModoDeLuz.LUMBRE -> "lumbre(${n(p.ritmo)}, ${n(p.fase)})"
        ModoDeLuz.RAYO -> "rayo(${n(p.ritmo)}, ${n(p.fase)})"
        ModoDeLuz.GOLPE -> "P"
        ModoDeLuz.FIJA -> "1."
        else -> "(.5+.5*sin(T*${n(p.ritmo)}+${n(p.fase)}))"
    }
    return "(${n(p.cuanto)}*$sube + ${n(p.golpe)}*B)*min(K, 1.3)"
}

private fun pinta(p: Pieza, m: String, donde: Pair<Int, String>?): String = when (TipoPieza.de(p.tipo)) {
    TipoPieza.CORRE -> "c = corre(c, s, $m, ${par(p.dx, p.dy)}, ${n(p.ritmo)}, ${n(p.fase)});"
    TipoPieza.SUELTA -> donde?.let { (t, canal) ->
        val flota = "vec2 q = flota(v, ${par(p.x, p.y)}, ${par(p.dx, p.dy)}, ${n(p.giro)}, ${n(p.golpe)}*P, ${n(p.ritmo)}, ${n(p.fase)}, ${n(p.kx)});"
        if (p.alto <= 0f) "{ $flota c = mix(c, foo(q), zona(q, $t.).$canal*cabe(q)); }"
        // Lejos de ella ni se calcula: pueden ser diez en una portada.
        else "if (length(v - ${par(p.x, p.y)}) < ${n(p.alto + abs(p.dx) + abs(p.dy) + p.alto * abs(p.golpe) * 1.5f)}) { $flota " +
            "c = mix(c, foo(q), zona(q, $t.).$canal*cabe(q)*smoothstep(${n(p.alto)}, ${n(p.alto * 0.96f)}, length(q - ${par(p.x, p.y)}))); }"
    }.orEmpty()
    TipoPieza.FUELLE -> donde?.let { (t, canal) ->
        "{ vec2 q = fuelle(v, ${n(p.y)}, ${n(p.alto)}, ${n(p.dy)}*(.5 - .5*cos(T*${n(p.ritmo)} + ${n(p.fase)})) + ${n(p.golpe)}*P); c = mix(c, foo(q), zona(q, $t.).$canal*cabe(q)); }"
    }.orEmpty()
    TipoPieza.GIRA -> "c = gira(c, s, $m, ${par(p.x, p.y)}, ${par(p.radio, if (p.alto > 0f) p.alto else p.radio)}, ${n(p.giro)}, T*${n(p.ritmo)} + ${n(p.fase)});"
    TipoPieza.ENCIMA -> "c = mix(c, foo(s), $m);"
    TipoPieza.LUZ -> "c = alumbra(c, ${tinta(p.color)}*$m*${nivel(p)}*bola(v - ${par(p.x, p.y)}, ${par(p.radio, if (p.alto > 0f) p.alto else p.radio)}));"
    TipoPieza.PRENDE -> "c = prende(c, ${tinta(p.color)}, $m*(${nivel(p)} - ${n(p.cuanto * 0.35f)}));"
    TipoPieza.RELUCE -> "c = alumbra(c, ${tinta(p.color)}*$m*reluce(v, ${par(p.kx, p.ky)}, ${n(p.ritmo)})*(${n(p.cuanto)} + ${n(p.golpe)}*B)*min(K, 1.3));"
    TipoPieza.RECORRE -> "c = alumbra(c, (c*.5 + ${tinta(p.color)}*.5)*$m*pasa(v - ${par(p.x, p.y)}, ${par(p.dx, p.dy)}, ${n(p.ritmo)}, ${n(p.fase)}, ${n(p.radio)})*(${n(p.cuanto)} + ${n(p.golpe)}*B));"
    TipoPieza.FARO -> "c = alumbra(c, ${tinta(p.color)}*$m*faro(v - ${par(p.x, p.y)}, ${n(p.radio)}, T*${n(p.ritmo)} + ${n(p.fase)})*(${n(p.cuanto)} + ${n(p.golpe)}*B));"
    TipoPieza.RAYOS -> "c = alumbra(c, ${tinta(p.color)}*$m*rayos(v - ${par(p.x, p.y)}, ${n(p.kx)}, T*${n(p.ritmo)} + ${n(p.fase)})*(${n(p.cuanto)} + ${n(p.golpe)}*B)*min(K, 1.3));"
    TipoPieza.VUELA -> "c = alumbra(c, ${tinta(p.color)}*$m*vuela(v, ${par(p.dx, p.dy)}, ${n(p.kx)}, ${n(p.radio)}, ${n(p.ritmo)}, ${n(p.fase)})*(${n(p.cuanto)} + ${n(p.golpe)}*B));"
    TipoPieza.LLUEVE -> "c = alumbra(c, ${tinta(p.color)}*$m*llueve(v, ${par(p.dx, p.dy)}, ${n(p.kx)}, ${n(p.radio)}, ${n(p.ritmo)}, ${n(p.fase)})*(${n(p.cuanto)} + ${n(p.golpe)}*B));"
    TipoPieza.TITILA -> "c = alumbra(c, ${tinta(p.color)}*$m*titila(v, ${n(p.kx)}, ${n(p.radio)}, ${n(p.ritmo)}, ${n(p.fase)})*(${n(p.cuanto)} + ${n(p.golpe)}*B));"
    TipoPieza.PARPADEA -> "c = parpado(c, rot(${n(p.giro)})*(s - ${par(p.x, p.y)})/${par(p.radio, p.alto)}, mod(T + ${n(p.fase)}, ${n(p.ritmo.coerceAtLeast(1f))}), ${tinta(p.color)}, ${tinta(p.otro)});"
    else -> ""
}

/**
 * Lo que comparten: `foo(v)` lee la portada, `atr(v)` la portada sin lo que se despega y `zona(v, t)` tres zonas a la vez (van de tres en tres, una junto a otra, en Q). X = los golpes que
 * van. Las luces se suman con `alumbra`, que no quema lo que ya es claro.
 */
private const val CABEZA_DE_PIEZAS = """
uniform shader Q;
uniform float X;
$LUGAR_EN_LA_FOTO
vec2 dentro(vec2 v) { v = abs(mod(v + 1., 2.) - 1.); return vec2(v.x, 1. - v.y); }
vec3 foo(vec2 v) { return I.eval(aPuntos(dentro(v))).rgb; }
float cabe(vec2 v) { vec2 d = step(vec2(0.), v)*step(v, vec2(1.)); return d.x*d.y; }
vec3 zona(vec2 v, float t) { vec2 w = clamp(v*${ZonasDePortada.N}., .5, ${ZonasDePortada.N}. - .5); return Q.eval(vec2(w.x + t*${ZonasDePortada.N}., w.y)).rgb; }
vec3 alumbra(vec3 c, vec3 l) { return 1. - (1. - clamp(c, 0., 1.))*(1. - clamp(l, 0., 1.)); }
float lumbre(float w, float f) { float t = T*w + f*13.7; return .15 + .6*ns(vec2(t*2.1, f)) + .45*ns(vec2(t*5.3, f + 9.)); }
float rayo(float w, float f) {
    float t = T*w + f*3.7, i = floor(t), q = fract(t);
    return step(.45, h1(i*1.7 + f))*(ex(-q*13.) + .8*ex(-cua((q - .17)*26.)) + .5*step(.5, h1(i + f*3.))*ex(-cua((q - .34)*30.)));
}
vec2 mece(vec2 s, vec2 v, float m, vec2 c, float a, float w, float f, float l, float h) {
    vec2 q = v - c; float r = length(q), g = a*(sin(T*w + f - r*l) + .35*sin(T*w*2.27 + f*1.7 - r*l*2.1))*smoothstep(0., h > 0. ? h*.2 : .16, r);
    if (h > 0.) { g *= smoothstep(h, h*.72, r); } return s + m*K*g*vec2(-q.y, q.x);
}
vec2 late(vec2 s, float m, vec2 c, float a) { return mix(s, c + (s - c)/(1. + a*K), m); }
vec2 ondula(vec2 s, vec2 v, float m, vec2 d, vec2 k, float w, float f) {
    return s + m*K*d*(sin(dot(v, k) + T*w + f) + .5*sin(dot(v, k.yx*vec2(.7, -.6)) - T*w*.73 + f*2.));
}
vec2 flota(vec2 v, vec2 c, vec2 d, float g, float e, float w, float f, float k) {
    vec2 q = v - K*d*vec2(sin(T*w + f), sin(T*w*.83 + f + 1.3)) - c; q = rot(g*K*sin(T*w + f + .7))*q/(1. + e*K); float r = length(q);
    return c + q + k*K*r*sin(T*w*1.9 + f - r*9.)*vec2(-q.y, q.x);
}
vec2 fuelle(vec2 v, float b, float h, float a) { a *= K; return vec2(v.x, v.y < b - h - a ? v.y + a : v.y < b ? b - (b - v.y)*h/(h + a) : v.y); }
vec3 gira(vec3 c, vec2 s, float m, vec2 o, vec2 r, float g, float a) {
    vec2 e = rot(g)*(s - o)/r; float l = length(e); return l > 1. ? c : mix(c, foo(o + rot(-g)*(rot(a)*e*r)), m*smoothstep(1., .95, l));
}
float bola(vec2 d, vec2 r) { d /= r; float g = dot(d, d); return .78*ex(-g*3.) + .22/cua(1. + g*2.); }
vec3 prende(vec3 c, vec3 k, float x) { return x > 0. ? alumbra(c, c*k*x*1.5) : c*(1. + x); }
float reluce(vec2 v, vec2 k, float w) {
    float a = ns(vec2(v.x*k.x + sin(T*.7)*.8, v.y*k.y - T*w)), b = ns(vec2(v.x*k.x*1.9 + 3., v.y*k.y*1.7 + T*w*1.3)); return smoothstep(.62, .86, .55*a + .55*b);
}
float pasa(vec2 v, vec2 d, float w, float f, float r) { float q = dot(v, d)/dot(d, d) - mod(T*w + f, 1.7) + .15; return ex(-cua(q/r)) + .35*step(q, 0.)*ex(q/r*.6); }
float faro(vec2 d, float l, float a) {
    float b = cos(a), h = abs(b), x = d.x*sign(b); float e = .006 + .13*max(x, 0.); vec2 q = vec2(0.);
    return smoothstep(-.004, .02, x)*ex(-cua(d.y/e))*ex(-x/(l*(.25 + .75*h)))*smoothstep(.05, .55, h)*.85 + pw(max(sin(a), 0.), 14.)*bola(d, vec2(l*.42));
}
float rayos(vec2 d, float k, float a) { float g = atan(d.y, d.x)*k + a; g = .5 + .5*sin(g + .5*sin(g*.37 - a*.6)); return smoothstep(.1, .95, g)*smoothstep(.02, .12, length(d)); }
float vuela(vec2 v, vec2 d, float k, float r, float w, float f) {
    float o = 0.; for (int i = 0; i<2; i++) {
        float j = float(i), e = k*(1. + j*.7); vec2 p = (v - d*T*w*(1. - .3*j))*e + f + j*7.3, g = mod(floor(p), 289.), q = fract(p) - .5; float a = h2(g + .7), b = h2(g + 31.1);
        vec2 z = (vec2(a, h2(g + 5.3)) - .5)*.55 + .11*vec2(sin(T*2. + a*40.), cos(T*1.6 + b*40.)); float t = r*e*(.35 + .65*a);
        o += step(b, .5)*smoothstep(t, t*.25, length(q - z))*(.6 + .4*sin(T*(3. + 4.*a) + b*30.))*(1. - .35*j);
    }
    return o;
}
float llueve(vec2 v, vec2 d, float k, float l, float w, float f) {
    float o = 0., r = max(length(d), .001); vec2 n = d/r, z = vec2(v.x*n.y - v.y*n.x, dot(v, n)); for (int i = 0; i<3; i++) {
        float j = float(i), e = k*(1. + j*.6), x = z.x*e + j*3.3 + f, c = floor(x), a = h1(mod(c, 289.)*1.31 + j*17.), p = z.y - T*w*r*(.8 + .4*a)*(1. - .18*j) + a*9., q = fract(p);
        float b = h2(vec2(mod(c, 289.) + .5, mod(floor(p), 289.) + j*7.));
        o += step(.3, b)*smoothstep(.0011*e, .0002*e, abs(x - c - .5 - (b - .65)*.9))*smoothstep(0., l, q)*step(q, l)*(1. - .28*j);
    }
    return o;
}
float titila(vec2 v, float k, float r, float w, float f) {
    vec2 p = v*k + f, g = floor(p), q = fract(p) - .5; float a = h2(g + .7), b = h2(g + 31.1); q = abs(q - (vec2(a, h2(g + 5.3)) - .5)*.6)/(r*k*(.5 + .5*a));
    return step(b, .45)*pw(.5 + .5*sin(T*w*(.6 + a) + b*40.), 3.)*(ex(-dot(q, q)*3.) + .5*ex(-q.x*1.4 - q.y*9.) + .5*ex(-q.y*1.4 - q.x*9.));
}
vec3 parpado(vec3 c, vec2 e, float h, vec3 piel, vec3 raya) {
    float p = smoothstep(0., .1, h)*smoothstep(.36, .2, h); if (p < .01) { return c; }
    float y = mix(-1.35, .95, p) - .3*e.x*e.x*p, z = smoothstep(1.24, 1.17, length(e)); c = mix(c, piel, z*smoothstep(y + .03, y - .03, e.y));
    return mix(c, raya, z*smoothstep(.13, .08, abs(e.y - y)));
}
"""

/** Dos copias de lo mismo que avanzan y regresan a destiempo, y siempre se ve más la que va a media carrera: parece que fluye sin fin. El ruido evita que todo cambie a la vez. */
private const val LO_QUE_CORRE = """
vec3 corre(vec3 c, vec2 s, float m, vec2 d, float w, float f) {
    if (m < .004) { return c; }
    float a = fract(T*w + f + .45*ns(s*5.)), b = fract(a + .5); return mix(c, mix(atr(s - d*(a - .5)), atr(s - d*(b - .5)), abs(a*2. - 1.)), m);
}
"""
