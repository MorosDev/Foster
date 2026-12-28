package dev.moros.onix.ui

import dev.moros.onix.data.Escritura
import dev.moros.onix.data.Pieza
import dev.moros.onix.data.RecetaDePortada
import dev.moros.onix.data.TipoPieza
import dev.moros.onix.data.Zona
import dev.moros.onix.data.ZonasDePortada
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/*
 * Las piezas con que una portada completa cambia de estilo: la cámara que entra, el papel recortado, la que se escribe sola y la caricatura de pocos dibujos. Siguen las
 * mismas reglas que las demás ([programaDePiezas]): la receta solo mete números. Aquí `C` es la cámara, `W` a qué hora se escribe cada punto, `E` cuántos segundos lleva escribiendo,
 * `N` dónde va la pluma y `G` su polvito.
 */

/** Lo que hay que declarar antes: nada más lo que esta portada usa. */
internal fun cabezaDeEstilos(r: RecetaDePortada): String = buildString {
    val tipos = r.piezas.mapNotNull { TipoPieza.de(it.tipo) }.toSet()
    if (TipoPieza.CAMARA in tipos || TipoPieza.CAPA in tipos) append(CON_CAMARA)
    if (TipoPieza.RUEDA in tipos) append(QUE_RUEDA)
    if (TipoPieza.PAPEL in tipos) append(CON_PAPEL)
    if (r.seEscribe) append(QUE_SE_ESCRIBE)
    if (tipos.any { it in DE_CARICATURA }) append(CON_TICS)
}

private val DE_CARICATURA = setOf(
    TipoPieza.CALCA, TipoPieza.APLASTA, TipoPieza.REBOTA, TipoPieza.BISAGRA, TipoPieza.LETRAS, TipoPieza.MANECILLA, TipoPieza.RAYITAS, TipoPieza.TINTA,
)

/** Lo que se calcula una vez por punto, antes de las piezas. */
internal fun antesDeLasPiezas(r: RecetaDePortada): String = buildString {
    r.piezas.firstOrNull { it.tipo == TipoPieza.CAMARA.clave }?.let {
        append("vec3 C = camara(T/${n(it.ritmo.coerceAtLeast(1f))} + ${n(it.fase)}, ${n(it.cuanto)}, ${par(it.dx, it.dy)}); ")
    }
    if (r.piezas.any { TipoPieza.de(it.tipo) in DE_CARICATURA }) append("float n = floor(T*8. + .5), j = mod(n, 8.), tic = floor(mod(n, 96.)/8.), J = brinco(j), H = asienta(j), A = aire(n); ")
}

/** Las que acomodan. [m] = su zona; el lugar va en `s`. */
internal fun acomodaEstilo(p: Pieza, m: String): String = when (TipoPieza.de(p.tipo)) {
    TipoPieza.RUEDA -> "s = rueda(s, ${par(p.x, p.y)}, ${par(p.radio, if (p.alto > 0f) p.alto else p.radio)}, K*${n(p.giro)}*sin(T*${n(p.ritmo)} + ${n(p.fase)}));"
    TipoPieza.CAMARA -> "s = plano(v, C, ${n(p.kx)}, ${n(p.ky)}, 0.);"
    TipoPieza.CALCA -> "s += $m*K*${n(p.cuanto)}*tiembla(v, n, ${n(p.kx)});"
    TipoPieza.APLASTA -> "s = mix(s, ${par(p.x, p.y)} + (s - ${par(p.x, p.y)})/(1. + K*${n(p.cuanto)}*vec2(1.45*A - .7*H, H + 1.9*A)) + vec2(.0022*A*step(mod(tic, 12.), 10.5)*sign(mod(n, 2.) - .5), 0.), $m);"
    TipoPieza.REBOTA -> "s -= $m*K*(J - .6*A*sin(n*2.1))*${par(p.dx, p.dy)}*cua(cos(clamp((v.x - ${n(p.x)})/${n(max(p.radio, 0.01f))}, -1., 1.)*1.5708));"
    else -> ""
}

/** Las que pintan. [m] = su zona ya leída en `s`; [donde] = en qué cuadro y color de Q está, para las que la leen en otro lado. */
internal fun pintaEstilo(r: RecetaDePortada, indice: Int, p: Pieza, m: String, donde: Pair<Int, String>?): String {
    val lee = if (p.queda) "atr" else "foo"
    fun suya(q: String) = donde?.let { (t, canal) -> "zona($q, $t.).$canal" } ?: "1."
    return when (TipoPieza.de(p.tipo)) {
        TipoPieza.CAPA -> "{ vec2 q = plano(v, C, ${n(mira(r))}, ${n(p.alto)}, ${n(p.ky)}); float k = ${suya("q")}; if (k > .004) { c = mix(c, $lee(q), k); } }"
        TipoPieza.PAPEL -> {
            val caja = cajaDe(r.zonas[p.zona])
            val sube = alturaDe(p)
            // Con su sombra, que cae hacia abajo y a la derecha, y lo que alcance a ladearse.
            val aire = 0.012f + sube * 0.6f + abs(p.giro) * 0.5f * max(caja[2] - caja[0], caja[3] - caja[1])
            val dentro = "all(lessThan(abs(v - ${par((caja[0] + caja[2] + sube) / 2, (caja[1] + caja[3] + sube) / 2)}), ${par((caja[2] - caja[0] + sube) / 2 + aire, (caja[3] - caja[1] + sube) / 2 + aire)}))"
            "if ($dentro) { vec3 b = baja$indice(v, P); vec4 h = vec4(b, 1.); float g = .0011 + .13*h.z, o = ${suya("h.xy")}*2.; " +
                "o += ${suya("h.xy + vec2(g, 0.)")} + ${suya("h.xy - vec2(g, 0.)")} + ${suya("h.xy + vec2(0., g)")} + ${suya("h.xy - vec2(0., g)")}; g *= .7; " +
                "o += ${suya("h.xy + vec2(g, g)")} + ${suya("h.xy - vec2(g, g)")} + ${suya("h.xy + vec2(-g, g)")} + ${suya("h.xy + vec2(g, -g)")}; " +
                "c *= 1. - o*.1*min(1., h.z*160.)*vec3(.46, .55, .55); h = papel$indice(v, P); float k = ${suya("h.xy")}*cabe(h.xy); " +
                "if (k > .004) { vec3 l = $lee(h.xy)*h.w; l += max(k - ${suya("h.xy - .0014")}, 0.)*.42*vec3(1., .93, .8); l *= 1. - max(k - ${suya("h.xy + .0014")}, 0.)*.45; c = mix(c, l, k); } }"
        }
        TipoPieza.ESCRIBE -> "c = escribe(c, s, v, ${suya("s")});"
        TipoPieza.BISAGRA -> "{ float g = ${n(p.cuanto)}*cierra(tic, j, n, J, A)*K; vec2 q = bisagra(v, ${par(p.x, p.y)}, ${n(p.giro)}, g); q += s - v; float k = ${suya("q")}*cabe(q); c = mix(c, foo(q)*(1. - .25*max(g, 0.)), k); }"
        TipoPieza.LETRAS -> p.lugares.chunked(4).mapIndexed { i, (x, y, ancho, alto) ->
            val aire = abs(p.dy) + 0.006f
            "if (all(lessThan(abs(v - ${par(x, y)}), ${par(ancho + aire, alto + aire)}))) { vec2 q = letra(v, ${par(x, y)}, $i., n, j, tic, ${n(p.giro)}, ${n(p.dy)}); " +
                "c = mix(c, foo(q), ${suya("q")}*cabe((q - ${par(x, y)})/${par(ancho * 2, alto * 2)} + .5)); }"
        }.joinToString(" ")
        TipoPieza.REMIENDA -> "c = mix(c, foo(s + ${par(p.dx, p.dy)}), $m);"
        TipoPieza.MANECILLA -> "c = mix(c, ${tinta(p.color)}, manecilla(s - ${par(p.x, p.y)}, ${par(p.radio, if (p.alto > 0f) p.alto else p.radio)}, ${n(p.giro)}, ${n(p.cuanto)}, n, j, tic, J, A));"
        TipoPieza.RAYITAS -> "c = mix(c, ${tinta(p.color)}, rayitas(s - ${par(p.x, p.y)}, ${n(p.radio)}, ${n(p.alto)}, ${n(p.giro)}, n, j, tic));"
        TipoPieza.TINTA -> "c = engorda(c, s, n, $m*${n(p.cuanto)}*K);"
        else -> ""
    }
}

/** Las dos funciones de cada papel. `papel` = en qué lugar de su dibujo cae un punto, a qué altura está y cuánta luz le da; `baja` = qué parte de él le hace sombra a ese punto. */
internal fun funcionesDeEstilo(r: RecetaDePortada): String = r.piezas.mapIndexed { i, p ->
    if (p.tipo != TipoPieza.PAPEL.clave) return@mapIndexed ""
    val dobleces = p.lugares.chunked(9).map { d ->
        "${par(d[0], d[1])}, normalize(${par(d[2], d[3])}), min(K, 1.3)*(${n(d[4])} + ${n(d[5])}*pw(.5 + .5*sin(T*${n(d[6])} + ${n(d[7])}), 1.3) + ${n(p.golpe)}*P), ${n(max(p.radio, 0.01f))}, ${n(max(d[8], 0.01f))}"
    }
    buildString {
        append("vec4 papel$i(vec2 v, float P) { vec2 q = v - ${par(p.x, p.y)}; float z = K*(${n(p.alto)} + ${n(p.golpe)}*P*.02), l = 1.; ")
        append("q = ${par(p.x, p.y)} + rot(${n(p.giro)}*K*sin(T*${n(p.ritmo)} + ${n(p.fase)}))*q/(1. + .6*z); ")
        dobleces.forEach { append("dobla(q, z, l, $it); ") }
        if (p.cuanto > 0f) append("ola(q, z, l, K*${n(p.cuanto)}, ${n(p.ky)}, T*${n(p.kx)}); ")
        append("return vec4(q, z, l); }\n")
        append("vec3 baja$i(vec2 v, float P) { float z = K*(${n(p.alto + p.cuanto / 2)} + ${n(p.golpe)}*P*.02); ")
        append("vec2 q = ${par(p.x, p.y)} + rot(${n(p.giro)}*K*sin(T*${n(p.ritmo)} + ${n(p.fase)}))*(v - CAE*z - ${par(p.x, p.y)}); ")
        dobleces.forEach { append("baja(q, z, $it); ") }
        append("return vec3(q, z); }\n")
    }
}.joinToString("")

/** Lo más alto que llega un papel, con sus dobleces: de eso depende qué tan lejos cae su sombra. */
private fun alturaDe(p: Pieza): Float = p.alto + p.cuanto + (p.lugares.chunked(9).maxOfOrNull { it[8] * sin((it[4] + it[5]).coerceIn(0f, 1.57f)) } ?: 0f)

private fun mira(r: RecetaDePortada) = r.piezas.firstOrNull { it.tipo == TipoPieza.CAMARA.clave }?.kx ?: 0f

/** El cuadro que ocupa una zona según sus figuras: fuera de él ni se calcula. */
internal fun cajaDe(z: Zona?): FloatArray {
    if (z == null || z.figuras.isEmpty()) return floatArrayOf(0f, 0f, 1f, 1f)
    val o = floatArrayOf(1f, 1f, 0f, 0f)
    for (f in z.figuras) {
        val xs: List<Float>
        val ys: List<Float>
        if (f.size == 5) {
            val r = max(f[2], f[3])
            xs = listOf(f[0] - r, f[0] + r); ys = listOf(f[1] - r, f[1] + r)
        } else {
            xs = f.filterIndexed { i, _ -> i % 2 == 0 }; ys = f.filterIndexed { i, _ -> i % 2 == 1 }
        }
        o[0] = min(o[0], xs.minOrNull() ?: 0f); o[1] = min(o[1], ys.minOrNull() ?: 0f)
        o[2] = max(o[2], xs.maxOrNull() ?: 1f); o[3] = max(o[3], ys.maxOrNull() ?: 1f)
    }
    val mas = (max(0, z.crece) + z.suave * 2) / 1000f
    return floatArrayOf(o[0] - mas, o[1] - mas, o[2] + mas, o[3] + mas)
}

/**
 * La cámara entra despacio, se asoma a un lado y al otro y regresa. `plano` dice qué punto de la portada se ve en `v` si está a la distancia `a` (y `b` más cerca mientras más
 * abajo). Va mirando a la distancia `m`: lo que está ahí casi no se mueve, y por eso el título no se sale.
 */
private const val CON_CAMARA = """
vec3 camara(float t, float z, vec2 d) {
    float u = fract(t), k = z*min(K, 1.25)*cua(sin(3.14159*u)); return vec3(d.x*k*sin(8.1681*u + .25), k*(d.y*sin(6.28318*u + 2.2) - .05), k);
}
vec2 plano(vec2 v, vec3 C, float m, float a, float b) {
    vec2 q = v - .5 - vec2(m*C.x, -.24*C.z); float y = (q.y*(1. - a*C.z) + a*C.y)/(1. + b*(q.y*C.z - C.y)), z = a + b*y;
    return vec2(q.x*(1. - z*C.z) + z*C.x, y) + .5;
}
"""

private const val QUE_RUEDA = """
vec2 rueda(vec2 s, vec2 p, vec2 r, float g) { vec2 q = rot(g)*(s - p), d = abs(q)/r; return p + q/max(max(d.x, d.y), 1.); }
"""

/**
 * El papel se dobla en curva y no en filo: `w` es lo que tarda la curva. Lo doblado se ve más angosto, sube (`z`) y la luz le pega distinto (`l`); la luz viene de arriba a la izquierda
 * y la sombra cae al otro lado. La sombra de lo doblado se despeja (`baja`): un papel muy parado la echa más lejos de lo que mide, y buscándola a tientas no se encuentra.
 */
private const val CON_PAPEL = """
const vec3 LUZ = vec3(-.5015, -.6219, .6018);
const vec2 CAE = vec2(.62, .86);
void dobla(inout vec2 q, inout float z, inout float l, vec2 p, vec2 d, float a, float w, float m) {
    float s = dot(q - p, d); if (s <= 0. || a < .01) { return; }
    float e = w*(1. - a*a/6.), o = s < e ? s*(1. + a*a/6.*cua(s/w)) : w + (s - e)/max(cos(a), .2), f = a*min(o/w, 1.);
    float h = o < w ? .5*w*a*cua(o/w) : .5*w*a + (min(o, m) - w)*sin(a); vec2 t = vec2(-d.y, d.x);
    q = p + o*d + dot(q - p, t)/(1. + .5*h)*t; z += h; l *= 1. + .62*((cos(f)*LUZ.z - sin(f)*dot(d, LUZ.xy))/LUZ.z - 1.);
}
void baja(inout vec2 q, inout float z, vec2 p, vec2 d, float a, float w, float m) {
    if (a < .01) { return; } vec2 t = vec2(-d.y, d.x), u = q - p - .5*w*d; float k = cos(a) + dot(CAE, d)*sin(a), o = dot(u, d)/(abs(k) < .1 ? .1*sign(k + .001) : k);
    if (o <= 0. || o > m) { return; } float h = o*sin(a); q = p + (.5*w + o)*d + (dot(u, t) - h*dot(CAE, t))*t; z += h;
}
void ola(inout vec2 q, inout float z, inout float l, float a, float k, float t) {
    float h = a*(.5 + .5*sin(q.x*k - t)), d = a*.5*k*cos(q.x*k - t); z += h; l *= 1. + .95*((LUZ.z - d*LUZ.x)/LUZ.z/sqrt(1. + d*d) - 1.); q += h*vec2(.1, .42);
}
"""

/** `hora` da qué tanto apareció ya un punto y qué tan fresca está su tinta. Entre punto y punto se mezcla lo que ya apareció, no las horas: van en dos pedazos y mezcladas no dicen nada. */
private const val QUE_SE_ESCRIBE = """
uniform shader W;
uniform float E;
uniform float3 N;
uniform float3 G[${Escritura.CHISPAS}];
vec2 hora(vec2 i) {
    vec3 g = floor(W.eval(i + .5).rgb*255. + .5); float t = (g.x*256. + g.y)*${Escritura.TOPE}/65535., d = g.z*${Escritura.TARDA}/255., p = smoothstep(0., d, E - t);
    return vec2(p, p*ex(-max(E - t, 0.)/.9)*smoothstep(.5, .1, d));
}
vec3 escribe(vec3 c, vec2 s, vec2 v, float m) {
    vec3 l = foo(s); if (E > 90.) { return mix(c, l, m); }
    vec2 w = clamp(s*${ZonasDePortada.N}., .5, ${ZonasDePortada.N}. - .5) - .5, i = floor(w), f = w - i;
    vec2 h = mix(mix(hora(i), hora(i + vec2(1., 0.)), f.x), mix(hora(i + vec2(0., 1.)), hora(i + vec2(1., 1.)), f.x), f.y);
    float r = max(h.x, smoothstep(.55, 0., E)); vec3 a = vec3(1., .95, .88), o = c + (l - c)*m*r*(1. + .7*h.y) + max(l - c, 0.)*m*h.y*.25;
    vec2 d = (v - N.xy)*900.; float q = dot(d, d); o += N.z*(.85*ex(-q/22.) + .3*ex(-q/300.) + .1*ex(-q/3200.))*a;
    if (q < 60000.) { for (int k = 0; k<${Escritura.CHISPAS}; k++) { vec2 e = (v - G[k].xy)*900.; o += G[k].z*ex(-dot(e, e)/1.8)*a; } }
    return o;
}
"""

/**
 * Ocho dibujos por segundo y un tic cada ocho: `n` = cuál dibujo va, `j` = cuál del tic. Con cada tic las cosas se pasan y se acomodan (`J` seco, `H` más blando); dos tics de cada doce
 * junta aire (`A`) y luego lo suelta.
 */
private const val CON_TICS = """
float brinco(float j) { return j < .5 ? -.2 : ex(-(j - 1.)*.4)*cos((j - 1.)*3.14159)*step(j, 6.5); }
float asienta(float j) { return j < .5 ? -.58 : ex(-(j - 1.)*.75)*cos((j - 1.)*.95); }
float aire(float n) { float m = mod(n, 96.); return m < 72. ? 0. : m < 88. ? smoothstep(72., 87., m) : m < 88.5 ? .35 : -.45*ex(-(m - 89.)*.7)*cos((m - 89.)*3.14159); }
vec2 tiembla(vec2 v, float n, float k) {
    float e = mod(n, 8.)*17.3; return 1.5*(vec2(ns(v*k + e), ns(v*k + e + 57.)) - .5) + 1.1*(vec2(ns(v*k*.3 + e + 9.), ns(v*k*.3 + e + 31.)) - .5);
}
float cierra(float tic, float j, float n, float J, float A) {
    if (tic > 10.5) { return A*.5; } if (tic > 8.5) { return .26*A + .1*mod(n, 2.)*A; }
    float t = mod(tic, 3.); return t < .5 ? 0. : t < 1.5 ? smoothstep(0., 5., j) : 1. - smoothstep(-1., 2.6, j) - .2*J*step(1.5, j);
}
vec2 bisagra(vec2 v, vec2 p, float g, float c) { vec2 q = rot(g)*(rot(-.3*c)*(v - p)); return p + rot(-g)*(q/vec2(1. - .78*c, 1. + .06*c)); }
vec2 letra(vec2 v, vec2 p, float i, float n, float j, float tic, float g, float h) {
    float e = mod(floor(n*.5), 4.)*40. + i, k = mod(j - mod(i, 6.) + 8., 8.), b = mod(tic, 4.) > 2.5 ? (k < .5 ? 0. : k < 1.5 ? 1. : k < 2.5 ? .6 : k < 3.5 ? .1 : 0.) : 0.;
    return p + rot(g*K*2.*(h1(e*1.7 + 3.) - .5))*(v - p - K*(.0028*(vec2(h1(e + .3), h1(e + 71.)) - .5) + vec2(0., h*b)));
}
float raya(vec2 q, float a, float b, float w) { float k = clamp((q.x - a)/(b - a), 0., 1.); return smoothstep(1.2, .5, length(q - vec2(mix(a, b, k), 0.))/w); }
float manecilla(vec2 s, vec2 r, float g, float a, float n, float j, float tic, float J, float A) {
    vec2 e = rot(g)*s/r; float q = a + .5236*(tic + (j < .5 ? -.1 : 1. + .28*J) - 1.) + .1*mod(n, 2.)*A*step(tic, 10.5), w = r.y/r.x; e = rot(q)*e;
    float x = clamp((e.x + .34)/1.26, 0., 1.); return length(e) > 1.2 ? 0. : raya(e, -.34, .92, mix(.036, .013, x)*(1. + .25*(h1(mod(n, 4.) + 2.) - .5)));
}
float rayitas(vec2 s, float r, float l, float g, float n, float j, float tic) {
    if (j < .5 && tic < 10.5 || j > 2.5 || length(s) > r + l*2.) { return 0.; }
    float o = 0.; for (int i = 0; i<3; i++) {
        float k = float(i) - 1., a = r*(1. - .02*abs(k)) + .008*(j - 1.); vec2 q = rot(g + k*.384 + .03*(h1(mod(n, 4.)*3. + k) - .5))*s; o = max(o, raya(q, a, a + l*(k > .5 ? .5 : 1.), .0034*(j < 1.5 ? 1. : .6)));
    }
    return o;
}
vec3 engorda(vec3 c, vec2 s, float n, float k) {
    if (k < .004) { return c; } vec3 o = foo(s), a = foo(s + vec2(.0014, 0.)), b = foo(s - vec2(.0014, 0.)), d = foo(s + vec2(0., .0014)), e = foo(s - vec2(0., .0014));
    float g = (ns(s*70. + mod(n*3. + 1., 8.)*13.) - .5)*3.2; return c + k*(max(g, 0.)*(min(min(a, b), min(d, e)) - o) + max(-g, 0.)*(max(max(a, b), max(d, e)) - o));
}
"""
