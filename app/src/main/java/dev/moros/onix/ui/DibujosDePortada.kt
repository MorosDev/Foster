package dev.moros.onix.ui

/**
 * Las portadas que dibuja Foster y las formas de mover una foto. No son GIF ni video: el celular las pinta cuadro por cuadro con el
 * programa de cada una (AGSL), así que no pesan, toman el color de la canción, siguen su golpe y no se nota dónde se repiten.
 *
 * Cada programa define `ver(p, uv)`: el color de un punto. `p` va de −1 a 1 desde el centro y `uv` de 0 a 1, los dos hacia arriba.
 * Recibe el tamaño (R), los segundos (T), el golpe (B: 1 al caer, y se apaga), la fuerza (K), los tres colores (C0 oscuro, C1 color,
 * C2 luz) y, los que mueven una foto, `foto(uv)` y hacia dónde se inclina el celular (M).
 */
internal enum class Escena(val clave: String, val nombre: String, val colores: List<Int>, val codigo: String) {
    CIUDAD(
        "ciudad", "Tren de noche", listOf(0x0B1030, 0x3B3F8F, 0xFFD98A),
        """
        vec3 ver(vec2 p, vec2 uv) {
            vec3 c = mix(mix(C1, C2, .3), C0, smoothstep(-.7, .9, p.y));
            vec2 g = p*22.; float s = h2(floor(g));
            c += C2*step(.95, s)*smoothstep(.13, .0, length(fract(g)-.5))*(.55+.45*sin(T*2.+s*90.))*smoothstep(-.1, .6, p.y);
            float m = length(p-vec2(.42, .52)); c += C2*(.2+.2*B*K)*ex(-m*3.2);
            c = mix(c, mix(C2, vec3(1), .25)-.1*ns(p*9.), smoothstep(.2, .19, m));
            for (int i = 0; i<3; i++) {
                float f = float(i), v = .035+f*f*.07, dn = 5.6-f*1.5, x = (p.x+T*v+f*7.3+20.)*dn, id = floor(x), fx = fract(x);
                float top = -.02-f*.27+(h1(id+f*31.)-.35)*(.62-f*.08); float in1 = step(p.y, top)*step(.03, fx);
                vec3 k = mix(mix(C1, C2, .12), C0*.42, .45+f*.27); k *= 1.-.25*step(.78, fx);
                float nw = 3.+f, wy = (top-p.y)*(17.-f*4.); vec2 w = vec2(fx*nw, wy); vec2 cw = floor(w), fw = fract(w);
                float on = step(.62, h2(cw+id*3.7+f+floor(T*.07+h2(cw+id)*5.)));
                float win = step(.28, fw.x)*step(fw.x, .72)*step(.3, fw.y)*step(fw.y, .74)*step(1., cw.y+.5);
                k = mix(k, mix(C2, vec3(1.), .15), win*on*(.45+f*.25+.3*B*K)); k += C2*win*(1.-on)*.03;
                c = mix(c, k, in1);
                c = mix(c, mix(C1, C2, .2), .12*(1.-f*.5)*smoothstep(.2, -.9, p.y));
            }
            float px = mod(p.x+T*1.5, 5.2)-2.6; float wire = .62-.1*cos(px/2.6*3.1416);
            c = mix(c, C0*.2, smoothstep(.012, .004, abs(p.y-wire))*.9); c = mix(c, C0*.2, smoothstep(.012, .004, abs(p.y-wire+.1))*.9);
            float po = smoothstep(.09, .02, abs(abs(px)-2.6)); c = mix(c, C0*.18, po*.92);
            c = mix(c, C0*.15, smoothstep(-.86, -.9, p.y)); return c;
        }
        """,
    ),
    LLUVIA(
        "lluvia", "Lluvia", listOf(0x0A1420, 0x2F6F8F, 0xFFB45E),
        """
        vec3 luces(vec2 p) {
            vec3 c = mix(C0*.45, mix(C0, C1, .5), smoothstep(1.1, -1., p.y));
            for (int i = 0; i<18; i++) {
                float f = float(i); vec2 q = vec2(h1(f*1.7)*2.8-1.4+sin(T*.07+f)*.12, h1(f*3.1)*1.5-1.15);
                float r = .09+.17*h1(f*5.3), d = length(p-q);
                vec3 k = h1(f*7.7)<.5 ? C2 : (h1(f*9.1)<.55 ? C1*1.5 : mix(C1, C2, .55));
                c += k*(.24+.42*h1(f*2.3))*(1.+.7*B*K)*smoothstep(r, r*.84, d)*(.7+.35*smoothstep(r*.55, r*.9, d));
            }
            return c;
        }
        vec4 cae(vec2 p, float n, float v, float s) {
            vec2 a = vec2(n, n*.3), g = p*a; float col = floor(g.x); g.y += T*v*(.55+h1(col+s))+h1(col*3.3+s)*9.;
            vec2 id = vec2(col, floor(g.y)), f = fract(g); float r = h2(id+s); if (r<.35) return vec4(0);
            vec2 k = vec2(.3+.4*h1(r*77.), .32+.16*sin(T*(.5+r)+r*40.)); float R0 = .16*(.5+.6*r)/n*3.;
            vec2 d = (f-k)/a; d.y *= .86; float l = length(d); float m = smoothstep(R0, R0*.72, l); vec2 no = d/R0*m;
            float up = f.y-k.y; if (up>0.) {
                float by = fract(g.y*7.)-.5; vec2 e = vec2((f.x-k.x)/a.x, by/7./a.y); float r2 = R0*.42*(1.-up*1.4)*h2(vec2(col, floor(g.y*7.)));
                float m2 = smoothstep(r2, r2*.6, length(e))*step(.004, r2); no += e/max(r2, .004)*m2; m = max(m, m2);
            }
            return vec4(no, m, 0);
        }
        vec3 ver(vec2 p, vec2 uv) {
            vec4 a = cae(p, 3.6, .32, 1.), b = cae(p*1.0+vec2(.37, .2), 6.2, .22, 5.);
            vec2 g = p*13.; vec2 id = floor(g); float r = h2(id); vec2 q = fract(g)-.5-(vec2(h1(r*51.), h1(r*97.))-.5)*.6;
            float rr = (.12+.2*r)*smoothstep(0., .2, fract(T*.08+r))*smoothstep(1., .7, fract(T*.08+r));
            float ms = smoothstep(rr, rr*.6, length(q))*step(.35, h1(r*13.));
            vec2 no = a.xy+b.xy*(1.-a.z)+q/max(rr, .05)*ms*(1.-a.z)*(1.-b.z); float m = max(a.z, max(b.z, ms));
            vec3 fo = luces(p)*.82+mix(C0, C1, .4)*.08; vec3 go = luces(p*.35-no*.95);
            go = go*1.25+C2*.5*smoothstep(.45, .0, length(no-vec2(-.42, .46)))-.22*smoothstep(.55, 1., length(no));
            return mix(fo, go, m);
        }
        """,
    ),
    MAR(
        "mar", "Mar abierto", listOf(0x062035, 0x1D7F97, 0xFFB27A),
        """
        vec3 ver(vec2 p, vec2 uv) {
            vec3 c = mix(mix(C1, C2, .72), mix(C0, C1, .6), smoothstep(-.05, 1.15, p.y));
            float cl = fbm(vec2(p.x*1.1+T*.03, p.y*4.5)); c = mix(c, mix(C2, vec3(1), .3), .4*smoothstep(.52, .75, cl)*smoothstep(0., .4, p.y));
            float s = length(p-vec2(0., .3)); c += C2*.28*ex(-s*2.4); c = mix(c, mix(C2, vec3(1), .35), smoothstep(.3, .292, s));
            for (int i = 0; i<9; i++) {
                float f = float(i)/8.; float y0 = .06-pw(f, 1.5)*1.12, am = .008+.07*f, fr = 11.-8.2*f, sp = .55+.5*f;
                float w = y0+am*(sin(p.x*fr+T*sp+f*19.)+.5*sin(p.x*fr*1.7-T*sp*.8+f*7.)+.8*B*K*f*sin(p.x*fr*.5+f*4.));
                float in1 = smoothstep(.006, -.004, p.y-w); float hondo = (w-p.y)/(.05+.24*f);
                vec3 k = mix(mix(C1, C2, .34*(1.-f)), C0*.7, f*.86); k = mix(k*1.32+C2*.05, k*.72, smoothstep(0., 1.1, hondo));
                k = mix(k, mix(C2, vec3(1.), .45), smoothstep(.014+.012*f, .0, w-p.y)*(.22+.4*f)*smoothstep(.3, .75, ns(vec2(p.x*6.+f*30.,
                    T*.6))));
                float an = .24+.4*f; float br = step(.62-.12*B*K, ns(vec2(p.x*(16.-8.*f)+f*40., p.y*46.+T*1.7)))*smoothstep(an, .0, abs(p.x));
                k = mix(k, mix(C2, vec3(1), .3), br*.75*(1.-f*.75)); c = mix(c, k, in1);
            }
            return c;
        }
        """,
    ),
    LAVA(
        "lava", "Lámpara", listOf(0x2B0A2E, 0xC8304F, 0xFFB03B),
        """
        float un(float a, float b, float k) {
            float h = clamp(.5+.5*(b-a)/k, 0., 1.); return mix(b, a, h)-k*h*(1.-h);
        }
        float cera(vec2 p) {
            float d = un(p.y+1.12+.05*sin(p.x*2.+T*.4), 1.2-p.y+.04*sin(p.x*3.-T*.3), .1);
            for (int i = 0; i<11; i++) {
                float k = float(i); vec2 q = vec2((h1(k*5.1+2.)-.5)*1.45+.14*sin(T*.23+k*2.), 1.35*sin(T*(.12+.13*h1(k*3.7))+k*2.4));
                float r = .13+.2*h1(k*9.3)+.02*B*K; vec2 e = (p-q)*vec2(1., .86+.12*sin(T*.5+k)); d = un(d, length(e)-r, .24);
            }
            return d;
        }
        float bulto(vec2 p) {
            float a = clamp(-cera(p)/.26, 0., 1.); return sqrt(1.-(1.-a)*(1.-a))*.26;
        }
        vec3 ver(vec2 p, vec2 uv) {
            vec3 c = mix(mix(C0, C1, .55), C0*.6, smoothstep(-1.1, 1., p.y)); c += C1*.4*ex(-length(p-vec2(0., -1.1))*1.4);
            float d = cera(p), e = .02, h = bulto(p); vec3 n = normalize(vec3(h-bulto(p+vec2(e, 0)), h-bulto(p+vec2(0, e)), e*.9));
            float l = max(dot(n, normalize(vec3(-.45, .6, .7))), 0.); vec3 k = mix(C1, C2, smoothstep(1.1, -1.1, p.y)*.9+.08);
            k = k*(.42+.72*l)+mix(C2, vec3(1), .5)*pw(l, 40.)*.6+C2*.16*(1.-n.z);
            c += C1*.4*ex(-max(d, 0.)*7.); return mix(c, k, smoothstep(.006, -.006, d));
        }
        """,
    ),
    SEDA(
        "seda", "Seda", listOf(0x1A0F2E, 0xA8324A, 0xF6D9B8),
        """
        float tela(vec2 p) {
            p = rot(.5)*p*1.15; for (int i = 1; i<5; i++) {
                float f = float(i); p.x += .62/f*sin(f*1.7*p.y+T*.17+f*2.1); p.y += .5/f*cos(f*1.5*p.x-T*.13+f*4.3);
            }
            return sin(p.x*2.1+p.y*1.4)+.35*sin(p.y*4.6-p.x*2.3+T*.2);
        }
        vec3 ver(vec2 p, vec2 uv) {
            float a = tela(p), e = .012; vec2 g = vec2(tela(p+vec2(e, 0))-a, tela(p+vec2(0, e))-a)/e; vec3 n = normalize(vec3(-g*.34, 1.));
            float l = max(dot(n, normalize(vec3(-.5, .65, .6))), 0.); vec3 c = mix(C0, C1, smoothstep(-1.2, 1., a)*.75+.12); c *= .22+1.15*l;
            c += mix(C1, C2, .75)*pw(l, 9.)*(.55+.35*B*K)+C2*pw(l, 60.)*.35; return c;
        }
        """,
    ),
    PICADO(
        "picado", "Papel picado", listOf(0x7A1147, 0xE8488A, 0xFFCF33),
        """
        float aro(vec2 q, float r, float g) {
            return smoothstep(.006, -.006, abs(length(q)-r)-g);
        }
        float disco(vec2 q, float r) {
            return smoothstep(.006, -.006, length(q)-r);
        }
        float rombo(vec2 q, vec2 r) {
            return smoothstep(.05, -.05, (abs(q.x)/r.x+abs(q.y)/r.y)-1.);
        }
        vec4 fila(vec2 p, float j) {
            float an = .5, x = p.x+j*.23+10.*an, id = floor(x/an), lx = (fract(x/an)-.5)*an;
            float hx = p.x*.9; float hilo = .98-j*.62-.16+.13*hx*hx+.015*sin(T*.9+j+p.x*2.); float d = hilo-p.y;
            float ai = sin(T*1.25+id*.8+j*1.7)*.5+sin(T*.63+id*.31+j)*.5+B*K*.5*sin(id*2.+j); float in1 = smoothstep(-.004, .004, d);
            lx += d*ai*.14; float y = d*(1.+.05*ai); float cy = y-.23; vec2 q = vec2(lx, cy);
            float bor = .44+.028*cos(lx/an*31.4159); float m = in1*smoothstep(.006, -.006, abs(lx)-an*.455)*smoothstep(.006, -.006, y-bor);
            float t = atan(q.y, q.x), l = length(q); float pe = smoothstep(.007, -.007, l-(.078+.034*cos(t*6.)))*(1.-disco(q, .04));
            float ho = pe+aro(q, .15, .011)*step(.35, abs(fract(t/6.2832*12.)-.5)*2.);
            ho += rombo(vec2(abs(q.x)-.165, abs(q.y)-.125), vec2(.03, .042));
            ho += disco(vec2((fract(lx/an*9.)-.5)*an/9., y-.045), .014)*step(abs(lx), an*.4);
            ho += disco(vec2((fract(lx/an*5.)-.5)*an/5., y-.395), .022)*step(abs(lx), an*.41);
            m *= 1.-clamp(ho, 0., 1.); float w = mod(id+j*2., 4.);
            vec3 k = w<.5 ? C2 : (w<1.5 ? mix(C1, vec3(1.), .86) : (w<2.5 ? mix(C1, C2, .5) : mix(C1, vec3(1.), .3))); k *= 1.+ai*.13-.1*y/.44;
            float cu = smoothstep(.009, .003, abs(d)); k = mix(k, C0*.5, cu); return vec4(k, max(m, cu));
        }
        vec3 ver(vec2 p, vec2 uv) {
            vec3 c = mix(mix(C0, C1, .38), C0, smoothstep(-1.2, 1.2, p.y)); c += C1*.12*fbm(p*1.5+T*.05);
            for (int i = 0; i<4; i++) {
                float j = 3.-float(i); vec4 s = fila(p+vec2(-.035, .055), j); c = mix(c, c*.6, s.a*.75); vec4 f = fila(p, j);
                c = mix(c, f.rgb, f.a);
            }
            return c;
        }
        """,
    ),
    CARRETERA(
        "carretera", "Carretera", listOf(0x1A1030, 0xB2456E, 0xFFC46B),
        """
        vec3 ver(vec2 p, vec2 uv) {
            float hz = -.02; float cu = .35*sin(T*.13);
            vec3 c = mix(mix(C1, C2, .62), mix(C0, C1, .25), smoothstep(hz, 1.05, p.y)); float s = length(p-vec2(.0+cu*.35, hz+.16));
            c += C2*(.3+.3*B*K)*ex(-s*2.2); c = mix(c, mix(C2, vec3(1), .3), smoothstep(.34, .332, s));
            float nu = fbm(vec2(p.x*.9+T*.02, p.y*5.)); c = mix(c, mix(C1, C2, .35), .5*smoothstep(.5, .72, nu)*smoothstep(.0, .5, p.y));
            for (int i = 0; i<3; i++) {
                float f = float(i); float mx = p.x+cu*(.35+f*.25)+f*4.;
                float a = hz+.02+(.36-f*.11)*pw(ns(vec2(mx*(1.5+f*.9), f*9.)), 1.2)+.03*ns(vec2(mx*9., f));
                c = mix(c, mix(mix(C1, C2, .25), C0*.8, .35+f*.28), smoothstep(.004, -.004, p.y-a));
            }
            if (p.y<hz) {
                float y = hz-p.y; float z = .42/(y+.012); float x = (p.x+cu*.35*(1.-y*1.05)*(1.-y*.2)+cu*.0)*z*1.25; float m = z*1.7+T*3.4;
                vec3 ti = mix(C0*.75, C1*.6, .28+.16*step(.5, fract(m*.25))*smoothstep(9., 1., z)); ti += C1*.08*ns(vec2(x*3., m*2.));
                vec3 pi = mix(C0*.42, C0*.75, ns(vec2(x*9., m*5.))*.35+.1); float w = z*3./min(R.x, R.y)+.004;
                float ro = smoothstep(w, -w, abs(x)-1.); vec3 g = mix(ti, pi, ro);
                float ra = smoothstep(w, -w, abs(x)-.045)*step(.5, fract(m*.5)); float or = smoothstep(w, -w, abs(abs(x)-.9)-.03);
                g = mix(g, mix(C2, vec3(1), .35), max(ra, or*.75)*ro*smoothstep(22., 3., z));
                g += C2*.24*ex(-cua(p.x*1.2)*2.)*smoothstep(.15, .95, y)*ro; c = mix(g, mix(C1, C2, .5), smoothstep(3., 28., z)*.75);
            }
            for (int i = 0; i<12; i++) {
                float k = floor(float(i)/2.), la = mod(float(i), 2.)*2.-1.; float z = (1.-fract(k/6.+T*.333))*10.+.55; float y = hz-.42/z;
                float x = la*1.3/z/1.25*1.-cu*.35*(1.-(hz-y)*1.05)*(1.-(hz-y)*.2); float an = .02/z*1.6, al = .42/z;
                vec2 q = p-vec2(x, y); float po = step(abs(q.x), an)*step(0., q.y)*step(q.y, al);
                vec3 kk = step(al*.62, q.y)*step(q.y, al*.86)>.5 ? mix(C2, vec3(1.), .3) : mix(C0*.4, vec3(1), .62);
                c = mix(c, kk, po*smoothstep(10.5, 8., z));
            }
            return c;
        }
        """,
    ),
    BOCINA(
        "bocina", "Bocina", listOf(0x17181C, 0xD9583B, 0xF4DCB0),
        """
        vec3 ver(vec2 p, vec2 uv) {
            float gr = fbm(vec2(p.x*1.2, p.y*26.)); vec3 c = mix(C0*.55, mix(C0, C1, .3), gr*.7); c *= 1.-.25*length(p*.6);
            vec2 s = normalize(vec2(-.55, .83)); float r = length(p), t = atan(p.y, p.x); float lz = dot(p/max(r, .001), s);
            float so = length(p-vec2(.04, -.07)); c *= mix(.42, 1., smoothstep(.86, 1.06, so));
            float a = smoothstep(.945, .935, r); vec3 aro = mix(vec3(.13), vec3(.34), .5+.5*lz)+.18*smoothstep(.012, .0, abs(r-.93))*(.5+.5*lz);
            float an = t+.3927; float sg = 6.2832/8.; vec2 q = rot(floor(an/sg)*sg)*p-vec2(.88, 0.); float to = length(q);
            aro = mix(aro, vec3(.62)+.3*dot(q/.03, s), smoothstep(.032, .026, to));
            aro = mix(aro, vec3(.08), smoothstep(.006, .003, abs(q.y))*step(to, .02));
            c = mix(c, aro, a);
            float g = B*K; float ho = (r-.735)/.085; float gom = smoothstep(.82, .81, r);
            vec3 go = vec3(.07)+.3*max(0., lz*(ho)*-1.+.35*(1.-ho*ho))*mix(C1, vec3(1), .6); c = mix(c, go, gom);
            float r2 = r*(1.-.05*g); float co = smoothstep(.655, .645, r2); float pl = .5+.5*sin(r2*95.);
            vec3 k = C1*(.42+.62*pw(.5+.5*dot(-p/max(r, .001), s), 1.5)*smoothstep(.05, .62, r2)+.1*pl);
            k *= mix(.55, 1.05, smoothstep(.2, .65, r2)); k += C2*.12*g*smoothstep(.65, .2, r2); c = mix(c, k, co);
            float rc = .235*(1.+.07*g); float ca = smoothstep(rc, rc-.008, r);
            c *= mix(1., .6, smoothstep(rc+.09, rc, length(p-vec2(.015, -.03)))*(1.-ca));
            vec3 n = vec3(p/rc, sqrt(max(0., 1.-r*r/rc/rc))); float l = max(dot(n, normalize(vec3(s, .8))), 0.);
            c = mix(c, C2*(.3+.8*l)+pw(l, 26.)*.6, ca); return c;
        }
        """,
    ),
    ;

    companion object { fun de(clave: String?): Escena? = entries.firstOrNull { it.clave == clave } }
}

/** Qué necesita un movimiento de la portada. */
internal enum class TipoMovimiento {
    /** Mueve la foto completa. */
    COMPLETA,
    /** También puede mover nada más lo de atrás y dejar quieta a la persona. */
    TAMBIEN_ATRAS,
    /** Separa a quien sale de lo que tiene atrás: sin un recorte no hay qué separar. */
    CON_FIGURA,
    /** Necesita saber qué brilla ([dev.moros.onix.data.Brillos]): qué es letra, qué refleja y dónde hay luces. */
    CON_BRILLO,
}

/**
 * Cómo se mueve una portada quieta (la original o una foto). Los que son [TipoMovimiento.CON_FIGURA] definen `ver(u)`, con `u` de 0 a 1 en la portada, y
 * regresan también cuánto tapa cada punto; además de lo de siempre reciben lo que dice [CABEZA_DE_FIGURA]. Los [TipoMovimiento.CON_BRILLO] también definen
 * `ver(u)` y reciben lo de [CABEZA_DE_BRILLO].
 */
internal enum class Movimiento(
    val clave: String, val nombre: String, val detalle: String, val codigo: String, val tipo: TipoMovimiento = TipoMovimiento.COMPLETA,
    /** Lado con que se pinta: los que leen la foto muchas veces por punto van con menos. */
    val puntos: Int = PUNTOS_FOTO,
) {
    PROFUNDIDAD(
        "profundidad", "Profundidad", "Lo de atrás queda lejos, y se nota más al inclinar el celular.",
        """
        vec4 ver(vec2 u) {
            vec2 m = M*1.3+vec2(sin(T*.6), .7*cos(T*.43))*.8; vec3 c = tras((u-.5)/(1.09+.04*B*K)+.5+m*.02*K); float z = 1.05+.022*B*K;
            vec2 f = vec2((u.x-.5)/z+.5-m.x*.013*K, u.y/z+.014*K-m.y*.007*K); c *= 1.-.4*smoothstep(.03, -.03, lejos(f+m*vec2(.012, .008)+vec2(0., .01)));
            return vec4(pon(c, quien(f)), 1.);
        }
        """,
        TipoMovimiento.CON_FIGURA,
    ),
    SE_SALE(
        "se-sale", "Se sale", "El marco se hace más chico y la persona se sale de él.",
        """
        vec4 ver(vec2 u) {
            float s = mix(1., .84, E), z = mix(1., Z*(1.+.022*B*K), E); vec2 m = (M+vec2(sin(T*.5), cos(T*.37))*.7)*E;
            float ma = caja(u-vec2(.5, s*.5), vec2(s*.5), .045*E), d = mix(1., smoothstep(px(), -px(), ma), smoothstep(0., .05, E));
            vec3 c = tras((vec2((u.x-.5)/s+.5, u.y/s)-.5)/(1.+.1*E)+.5+m*.026*K); vec2 f = vec2((u.x-.5)/z+.5-m.x*.005*K, u.y/z);
            c *= 1.-.55*E*smoothstep(.07, -.03, lejos(f+vec2(-.012, .026))); float o = (1.-s)*.5, la = u.x<.5 ? F.x : F.y;
            float pa = max(max(d, la), step(s-.05, u.y)*step(o, u.x)*step(u.x, 1.-o));
            vec4 p = quien(f)*pa*step(0., f.x)*step(f.x, 1.)*step(f.y, 1.); float so = .4*E*smoothstep(.05, -.02, ma+.012)*(1.-d);
            float a = d+so*(1.-d); return vec4(c*d*(1.-p.a)+p.rgb, a*(1.-p.a)+p.a);
        }
        """,
        TipoMovimiento.CON_FIGURA,
    ),
    CONTRALUZ(
        "contraluz", "Contraluz", "Se prende una luz detrás y sus rayos rodean la silueta.",
        """
        vec4 ver(vec2 u) {
            float z = 1.02+.012*B*K; vec2 f = vec2((u.x-.5)/z+.5, u.y/z), l = L+vec2(.02*sin(T*.5), 0.); vec4 p = quien(f);
            float a = 0., j = h2(u*911.+fract(T)), k = .4+.6*K;
            for (int i = 0; i<12; i++) a += 1.-quien(mix(f, l, (float(i)+j)/12.)).a;
            a /= 12.; vec2 v = f-l; float r = length(v), an = atan(v.y, v.x);
            float ra = .35+.75*ns(vec2(an*5.+T*.12, T*.25))+.45*ns(vec2(an*17.-T*.2, 3.)); float di = lejos(f);
            float q = pw(a, 1.3)*ra*ex(-r*2.1)*(1.05+1.3*B)*k+.5*ex(-max(di, 0.)*16.)*ex(-r*2.6)*(.75+1.1*B)*k;
            vec3 fo = tras(u), c = fo*(.16+.12*B)+mix(vec3(0), C1, smoothstep(.0, .62, q))*.8; c = mix(c, C2, smoothstep(.3, 1., q));
            c = mix(c, vec3(1., .99, .96), .75*smoothstep(.85, 1.8, q)); c *= .8+.5*luz(fo);
            float h = .012; vec2 g = vec2(lejos(f+vec2(h, 0.))-di, lejos(f+vec2(0., h))-di)/h;
            float bo = smoothstep(-.026, .0, di)*ex(-r*1.7)*clamp(.4+dot(g, vec2(0., .8)), 0., 1.);
            p.rgb *= mix(1., .55+.2*B, min(K, 1.)); p.rgb += mix(C2, vec3(1), .35)*bo*p.a*(.6+.9*B)*k; return vec4(pon(c, p), 1.);
        }
        """,
        TipoMovimiento.CON_FIGURA, puntos = 600,
    ),
    ECO(
        "eco", "Eco", "De la silueta salen ondas con los colores de la portada.",
        """
        vec3 tinta(float i) {
            i = mod(i, 4.); return i<.5 ? C1 : (i<1.5 ? C0 : (i<2.5 ? C2 : mix(C0, C1, .45)));
        }
        vec4 ver(vec2 u) {
            float z = 1.+.018*B*K; vec2 f = vec2((u.x-.5)/z+.5, u.y/z); float d = lejos(f), g = fract(X), x = floor(X)+1.-cua(1.-g)*(1.-g), n = 8.-2.5*K;
            float w = d*n-x+400., i = floor(w), q = w-i, aa = n*px()*1.4; vec3 c = mix(tinta(i), tinta(i+1.), smoothstep(1.-aa, 1., q));
            c *= .82+.5*(luz(tras(u))-.25); c *= 1.-.35*smoothstep(.0, .55, d); c *= 1.-.45*smoothstep(.045, -.02, lejos(f+vec2(-.006, .012)));
            return vec4(pon(c, quien(f)), 1.);
        }
        """,
        TipoMovimiento.CON_FIGURA,
    ),
    DE_PASO(
        "de-paso", "De paso", "Lo de atrás pasa corriendo, como por la ventana de un coche.",
        """
        vec4 ver(vec2 u) {
            float v = T*.3+X*.05; vec3 c = vec3(0); float j = h2(u*911.+fract(T));
            for (int i = 0; i<10; i++) c += tras(vec2(u.x*.8+v+((float(i)+j)/10.-.5)*(.12+.3*K), (u.y-.5)*.96+.5+.004*sin(X*3.14)));
            c /= 10.; float l = ns(vec2(u.x*1.1+T*(2.2+K), u.y*46.))*ns(vec2(u.x*.6+T*1.7, u.y*13.+7.));
            c += c*smoothstep(.42, .8, l)*1.2*K+C2*smoothstep(.5, .9, l)*.18*K; float s = abs(sin(X*3.1416));
            vec2 f = rot(.006*sin(X*1.5708)*K)*(u-vec2(.5, 0.))/1.04+vec2(.5, .012-.009*s*K); f.x += .004*sin(T*.9)*K;
            c *= 1.-.45*smoothstep(.05, -.03, lejos(f+vec2(-.014, .008))); return vec4(pon(c, quien(f)), 1.);
        }
        """,
        TipoMovimiento.CON_FIGURA, puntos = 600,
    ),
    PAPEL(
        "papel", "Papel", "Recortada y pegada sobre puntitos de imprenta.",
        """
        vec4 ver(vec2 u) {
            float s = floor(X*2.), t = floor(X); vec3 pa = mix(C2, vec3(.95, .93, .89), .5);
            vec2 b = rot(.35)*(u+.02*K*vec2(h1(t)-.5, h1(t+9.)-.5))*52., ce = floor(b)+.5; vec2 ub = (rot(-.35)*ce)/52.; vec3 k = tras(ub);
            float o = 1.-luz(k), r = length(b-ce), w = 52.*px(); vec3 c = mix(pa, mix(C1, k, .35), smoothstep(w, -w, r-.74*sqrt(o)));
            c = mix(c, C0, smoothstep(w, -w, r-.7*sqrt(max(0., o*1.7-.95))));
            vec2 f = rot((h1(s)-.5)*.05*K)*(u-vec2(.5, .02))/(1.+.02*B*K)+vec2(.5, .02)+vec2(h1(s+4.)-.5, h1(s+7.)-.5)*.014*K;
            float d = lejos(f), g = .02+.016*(ns(f*8.+s*5.)-.35); c *= 1.-.45*smoothstep(.03, -.01, lejos(f+vec2(-.012, .018))-g);
            c = mix(c, vec3(.97, .965, .95)-.05*ns(f*150.), smoothstep(px(), -px(), d-g)); c = pon(c, quien(f)); return vec4(c*(.97+.05*ns(u*230.)), 1.);
        }
        """,
        TipoMovimiento.CON_FIGURA,
    ),
    BRILLOS(
        "brillos", "Brillos", "Una luz pasa por las letras, los lentes, los focos y lo que refleja.",
        """
        vec4 ver(vec2 u) {
            float c = mod(T, 7.5), x = c/5.6, va = smoothstep(0., .9, c)*smoothstep(6.6, 5., c), k = .45+.55*K, pa = -.4+1.9*x;
            vec3 q = brilla(u); float t = q.g+.3*(u.y-.5)-pa; vec3 z = cerca(u);
            vec2 s = u-O*V.x*z.x*K*vec2(.0016*sin(T*.9+q.g*7.), .003*sin(T*1.25-q.g*9.)+.008*ex(-t*t*40.)+.003*B); if (O>0.) q = brilla(s); q.r *= V.x;
            float b = max(ex(-t*t*50.), .3*step(t, 0.)*ex(t*3.2))*va; vec3 l = tras(s); float w = luz(l), os = smoothstep(.32, .1, w);
            vec3 r = l*(1.-.17*va*min(k, 1.)*q.r*smoothstep(.55, .9, w)*(1.-b));
            vec3 vivo = mix(l*1.25+.1, vec3(1.), .5*smoothstep(.2, .75, w));
            r = mix(r, vivo, min(1., q.r*b*.85*k*(1.-os))); r += mix(C1, C2, .3)*q.r*os*ex(-t*t*170.)*va*.5*k;
            t = z.y-pa; vec3 h = resplandor(u)*V.x*ex(-t*t*16.)*va*(.42+.25*B)*k;
            float d = u.x+(1.-u.y)*.45-(-.3+2.05*x), le = step(.5, z.b), re = clamp(q.b*2., 0., 1.)*(1.-le)*V.w, br = ns(u*30.+vec2(T*.55, -T*.4));
            float e = min(1.3, ex(-d*d*42.)*va+smoothstep(.48, .8, br)*(.8+.5*B));
            r *= 1.-.4*re*min(k, 1.)*(1.-min(e, 1.)); r = mix(r, mix(C2, vec3(1.), .75), min(1., re*k*e*.85)); h += chispas(u)*V.w*e*k;
            r += (r*.3+.05)*(1.-.45*luz(r))*(1.-A)*ex(-d*d*22.)*va*k;
            vec4 cr = cristal(u, c); r = mix(r, vec3(1.), min(1., cr.x*smoothstep(.45, 1., q.b)*V.y*k*(.55+.4*smoothstep(.45, .1, w)))); h += vec3(cr.y*V.y*k);
            vec4 f = focos(u, x, va); r *= 1.-f.a*V.z*min(k, 1.); h += f.rgb*V.z*k;
            r = 1.-(1.-clamp(r, 0., 1.))*(1.-clamp(h, 0., 1.)); return vec4(r, 1.);
        }
        """,
        TipoMovimiento.CON_BRILLO,
    ),
    RESPIRA(
        "respira", "Respira", "Se acerca y se aleja, con un empujón en cada golpe.",
        """
        vec3 ver(vec2 p, vec2 uv) {
            float z = 1.+(.05+.03*sin(T*.7)+.05*B)*(.4+K); vec2 u = (uv-.5)/z+.5+vec2(sin(T*.31), cos(T*.27))*.012*K; vec3 c = foto(u);
            float b = uv.x+uv.y*.5-mod(T*.42, 3.2)+.5; c += c*.5*K*ex(-b*b*26.); return c*(1.+.08*B*K);
        }
        """,
        TipoMovimiento.TAMBIEN_ATRAS,
    ),
    AGUA(
        "agua", "Agua", "Le caen gotas y la imagen se mueve como en un charco.",
        """
        float al(vec2 u) {
            float s = .35*sin(u.x*9.+T*1.1)*sin(u.y*8.-T*.9); for (int i = 0; i<4; i++) {
                float f = float(i), e = T*.42+f*.25, n = floor(e), a = fract(e); vec2 q = vec2(h1(n*3.1+f*7.), h1(n*5.7+f*11.))*.8+.1;
                float d = length(u-q); s += sin((d-a*.75)*46.)*ex(-cua((d-a*.75)*7.))*(1.-a)*2.4;
            }
            return s;
        }
        vec3 ver(vec2 p, vec2 uv) {
            float e = .006; float a = al(uv); vec2 g = vec2(al(uv+vec2(e, 0))-a, al(uv+vec2(0, e))-a)/e;
            vec3 c = foto(uv+g*.00024*(.4+K)*(1.+.9*B)); float l = dot(g, normalize(vec2(-.6, .8))); return c*(1.+l*.0042*K)+max(l, 0.)*.0011*K;
        }
        """,
        TipoMovimiento.TAMBIEN_ATRAS,
    ),
    LUCES(
        "luces", "Luces", "Luces de fiesta con los colores de la portada.",
        """
        vec3 ver(vec2 p, vec2 uv) {
            vec3 c = foto(uv)*(1.-.5*min(K, 1.)); float s = 0.; for (int i = 0; i<4; i++) {
                float f = float(i); float a = -1.57+.75*sin(T*(.5+.13*f)+f*1.9); vec2 o = vec2(-.9+.6*f, 1.25); vec2 d = p-o;
                float an = atan(d.y, d.x)-a; float ha = ex(-an*an*60.)*smoothstep(3.2, .2, length(d));
                vec3 k = mod(f, 2.)<.5 ? C2 : mix(C1, vec3(1), .25); c += (k*.34+foto(uv)*k*1.25)*ha*(.55+.75*B)*(.4+K*.8);
            }
            return c;
        }
        """,
        TipoMovimiento.TAMBIEN_ATRAS,
    ),
    CINTA(
        "cinta", "Cinta", "Como un video grabado de la tele.",
        """
        vec3 ver(vec2 p, vec2 uv) {
            float li = floor(uv.y*150.); float ba = fract(uv.y*.7+T*.11); float tr = smoothstep(.1, .0, abs(ba-.5));
            float j = (h2(vec2(li, floor(T*15.)))-.5)*(.004+.05*tr*tr)*K+.004*K*sin(uv.y*30.+T*3.);
            float g = step(.93, h1(floor(T*4.)))*(h2(vec2(floor(uv.y*9.), floor(T*12.)))-.5)*.1*K; vec2 u = uv+vec2(j+g, 0.);
            float d = (.007+.012*B)*K;
            vec3 c = vec3(foto(u+vec2(d, 0)).r, foto(u).g, foto(u-vec2(d, 0)).b); c = mix(c, vec3(dot(c, vec3(.3, .6, .1))), .12*K);
            c *= 1.-.16*K*step(.5, fract(uv.y*110.));
            c += (h2(vec2(floor(uv.x*170.), li)+floor(T*20.))-.5)*(.1+.5*tr)*K; return c+.03*K;
        }
        """,
        TipoMovimiento.TAMBIEN_ATRAS,
    ),
    REBANADAS(
        "rebanadas", "Rebanadas", "Se corta en tiras que suben y bajan.",
        """
        vec3 ver(vec2 p, vec2 uv) {
            float n = 9., i = floor(uv.x*n), f = fract(uv.x*n); float s = mod(i, 2.)*2.-1.; float o = (.05*sin(T*.9+i*.75)+.045*B*s)*(.3+K);
            vec3 c = foto(uv*.92+.04+vec2(0., o)); c *= 1.-.3*K*smoothstep(.1, .0, f)+.12*K*smoothstep(.9, 1., f); return c;
        }
        """,
        TipoMovimiento.TAMBIEN_ATRAS,
    ),
    ESPEJO(
        "espejo", "Espejos", "Un caleidoscopio: la portada se vuelve un dibujo que gira despacio.",
        """
        vec3 ver(vec2 p, vec2 uv) {
            float r = length(p)*(1.-.06*B*K), t = atan(p.y, p.x)+T*.12; float s = 3.14159/4.; t = abs(mod(t, 2.*s)-s);
            vec2 q = vec2(cos(t), sin(t))*r*.55; q = rot(T*.17)*q; return foto(.5+q+.1*vec2(sin(T*.2), cos(T*.23)));
        }
        """,
    ),
    PELICULA(
        "pelicula", "Película", "Grano, rayitas y parpadeo de cine viejo.",
        """
        vec3 ver(vec2 p, vec2 uv) {
            float q = floor(T*14.); vec2 u = (uv-.5)*.965+.5+(vec2(h1(q), h1(q+3.))-.5)*.007*K; vec3 c = foto(u);
            float l = dot(c, vec3(.3, .59, .11)); c = mix(c, mix(vec3(l), l*vec3(1.12, .98, .76)+.03, .7), .55*K);
            c *= 1.+(h1(q*1.7)-.5)*.13*K+.16*B*K; c += (h2(floor(uv*320.)+q*13.)+h2(floor(uv*170.)+q*7.)-1.)*.085*K;
            for (int i = 0; i<3; i++) {
                float f = float(i); float x = h1(floor(q/7.)+f*9.)+.002*sin(uv.y*20.+q);
                c += .3*K*smoothstep(.0025, .0, abs(uv.x-x))*step(.45, h1(q+f*5.))*ns(vec2(uv.y*9., q));
            }
            vec2 pv = vec2(h1(q*2.3), h1(q*4.1));
            c = mix(c, vec3(.05), K*.8*step(.55, h1(q*.7))*smoothstep(.013, .006, length((uv-pv)*vec2(1., .6+h1(q)))));
            return c*(1.-.42*K*dot(uv-.5, uv-.5)*2.);
        }
        """,
        TipoMovimiento.TAMBIEN_ATRAS,
    ),
    RELIEVE(
        "relieve", "Relieve", "Se inclina cuando mueves el celular.",
        """
        vec3 ver(vec2 p, vec2 uv) {
            vec2 m = M*K; vec2 q = p*1.1; float w = 1.+dot(q, m)*.22; q /= w; vec2 u = q*.5+.5; float fu = max(abs(q.x), abs(q.y));
            vec3 at = mix(C0*.45, C0, .4+.3*uv.y); float so = smoothstep(1.3, .8, max(abs(q.x-m.x*.12), abs(q.y+.06-m.y*.12))); at *= 1.-.55*so;
            vec3 c = foto(u); float b = dot(q, normalize(vec2(1., .55)))+m.x*1.5-m.y*1.1; c += (.24+.24*B)*ex(-b*b*7.)+.1*ex(-cua(b-.55)*60.);
            return mix(c, at, smoothstep(.992, 1., fu));
        }
        """,
    ),
    ;

    companion object { fun de(clave: String?): Movimiento? = entries.firstOrNull { it.clave == clave } }
}

/**
 * Lo que comparten todos. `ex` y `pw` son `exp` y `pow` con tope: con números muy chicos algunas tarjetas gráficas devuelven basura (se
 * ven manchas negras). `h1` da la vuelta cada mil para que el azar no se acabe con los segundos muy altos.
 */
internal const val CABEZA_DE_DIBUJO = """
uniform float2 R;
uniform float T;
uniform float B;
uniform float K;
uniform float3 C0;
uniform float3 C1;
uniform float3 C2;
uniform float2 M;
uniform shader I;
float ex(float x) { return exp(max(x, -30.)); }
float pw(float x, float n) { return x <= 0. ? 0. : ex(log(x) * n); }
float cua(float x) { return x * x; }
float h1(float n) { return fract(sin(mod(n, 1000.) * 127.1) * 43758.5453); }
float h2(vec2 p) {
    p = fract(p*vec2(123.34, 456.21)); p += dot(p, p+45.32); return fract(p.x*p.y);
}
float ns(vec2 p) {
    vec2 i = floor(p), f = fract(p); f = f*f*(3.-2.*f);
    return mix(mix(h2(i), h2(i+vec2(1, 0)), f.x), mix(h2(i+vec2(0, 1)), h2(i+vec2(1, 1)), f.x), f.y);
}
float fbm(vec2 p) {
    float a = .5, s = 0.; for (int i = 0; i<4; i++) {
        s += a*ns(p); p = p*2.03+17.; a *= .5;
    }
    return s;
}
mat2 rot(float a) {
    float c = cos(a), s = sin(a); return mat2(c, -s, s, c);
}
vec3 foto(vec2 u) { vec2 q = abs(mod(u + 1., 2.) - 1.); return I.eval(vec2(q.x, 1. - q.y) * R).rgb; }
"""

/** Android cuenta los puntos de arriba hacia abajo; el granito esconde las franjas de los degradados. */
internal const val PIE_DE_DIBUJO = """
half4 main(float2 f) {
    vec2 x = vec2(f.x, R.y - f.y);
    vec2 uv = x / R;
    vec2 p = (x * 2. - R) / min(R.x, R.y);
    vec3 c = ver(p, uv) + (h2(x + fract(T) * 91.) - .5) * .02;
    return half4(half3(clamp(c, 0., 1.)), 1.);
}
"""

/** El lugar en partes de la portada (de 0 a 1, hacia arriba) aunque lo que se pinte no sea cuadrado; `tras(u)` lee ahí. */
internal const val LUGAR_EN_LA_FOTO = """
float lado() { return max(R.x, R.y); }
float px() { return 1. / lado(); }
float luz(vec3 c) { return dot(c, vec3(.3, .59, .11)); }
vec2 enFoto(vec2 x) { return (x - .5*(R - vec2(lado())))/lado(); }
vec2 aPuntos(vec2 u) { return vec2(u.x, 1. - u.y)*lado() + .5*(R - vec2(lado())); }
vec3 tras(vec2 u) { return I.eval(aPuntos(abs(mod(u + 1., 2.) - 1.))).rgb; }
"""

/**
 * Lo de más cuando la portada va en capas ([dev.moros.onix.data.Capas]): `tras(u)` es lo de atrás, `quien(u)` la persona y `lejos(u)` a qué distancia
 * queda su silueta (menos por dentro). L es su cabeza; F, los lados donde la foto no la corta; X, los golpes que van; E, qué tanto entró (0..1) y Z,
 * cuánto puede crecer. El lugar va en partes de la portada aunque lo que se pinte no sea cuadrado.
 */
internal const val CABEZA_DE_FIGURA = """
uniform shader P;
uniform shader D;
uniform float2 L;
uniform float2 F;
uniform float X;
uniform float E;
uniform float Z;
$LUGAR_EN_LA_FOTO
vec4 quien(vec2 u) { return P.eval(aPuntos(u)); }
float unaDistancia(vec2 i) {
    vec2 g = floor(vec2(D.eval(clamp(i, 0., 255.) + .5).rg)*255. + .5); return (g.x*256. + g.y)/65535. - .5;
}
float lejos(vec2 u) {
    vec2 w = clamp(u, 0., 1.), q = vec2(w.x, 1. - w.y)*256. - .5, i = floor(q), f = q - i;
    return mix(mix(unaDistancia(i), unaDistancia(i+vec2(1, 0)), f.x), mix(unaDistancia(i+vec2(0, 1)), unaDistancia(i+vec2(1, 1)), f.x), f.y) + length(u - w);
}
float caja(vec2 p, vec2 b, float r) { vec2 q = abs(p) - b + r; return length(max(q, 0.)) + min(max(q.x, q.y), 0.) - r; }
vec3 pon(vec3 c, vec4 p) { return c*(1. - p.a) + p.rgb; }
"""

/**
 * Lo de más para la luz que pasa ([dev.moros.onix.data.Brillos]): `brilla(u)` = qué es letra, en qué momento le toca y qué refleja; `resplandor(u)`, la luz de las
 * letras alrededor, y `cerca(u)`, qué tanto se mueve ese punto con ellas, en qué momento les toca y si ahí hay unos lentes. O = las letras se mueven; A = qué tanto hay
 * que brille (1 = letras; 0 = nada, y entonces la luz pasa por toda la portada); `chispas(u)` = lo que alumbra alrededor lo que refleja; V = qué quiere ver brillar la persona: letras, lentes, focos y reflejos.
 *
 * `cristal(u, c)`: la franja que cruza cada lente (N: su centro, la mitad de su ancho y qué tan chueco va) y la estrellita con que termina. Pasa cuando le toca con la
 * luz grande y otra vez a media vuelta: con una sola, en unos lentes chicos se iba sin verse. `focos(u, x, va)`: el resplandor de cada foco (S: dónde y de qué tamaño;
 * H: su color) y, en el cuarto número, cuánto se oscurece lo de junto cuando baja; en una foto el foco ya está prendido y nada más sumarle luz no se nota.
 */
internal const val CABEZA_DE_BRILLO = """
uniform shader Q;
uniform shader G;
uniform float O;
uniform float A;
uniform float4 V;
uniform float3 S[8];
uniform float3 H[8];
uniform float4 N[6];
$LUGAR_EN_LA_FOTO
vec3 brilla(vec2 u) { vec2 w = clamp(u, 0., 1.); return Q.eval(vec2(w.x, 1. - w.y)*480.).rgb; }
vec2 enHalo(vec2 u) { return clamp(vec2(u.x, 1. - u.y)*120., .5, 119.5); }
vec3 resplandor(vec2 u) { return G.eval(enHalo(u)).rgb; }
vec3 cerca(vec2 u) { return G.eval(enHalo(u) + vec2(120., 0.)).rgb; }
vec3 chispas(vec2 u) { return G.eval(enHalo(u) + vec2(240., 0.)).rgb; }
float estrella(vec2 d) { d = abs(d); return ex(-dot(d, d)*9.)*.6 + ex(-d.x*1.6 - d.y*14.) + ex(-d.y*1.6 - d.x*14.); }
vec4 cristal(vec2 u, float c) {
    vec4 o = vec4(0.); for (int i = 0; i<6; i++) {
        if (N[i].z <= 0.) { break; }
        vec2 d = rot(N[i].w)*(u - N[i].xy)/N[i].z; if (dot(d, d) > 9.) { continue; }
        float a = mod(c - (N[i].x + (1. - N[i].y)*.45 + .3)*2.732 + .55, 3.75), w = d.x*.86 + d.y*.5 + 1.7 - a*3.1;
        o.x += ex(-w*w*16.) + .55*ex(-cua(w + .5)*90.); o.y += estrella((d - vec2(.55, .42))*1.5)*ex(-cua((a - .86)*4.2));
    }
    return o;
}
vec4 focos(vec2 u, float x, float va) {
    vec4 o = vec4(0.); for (int i = 0; i<8; i++) {
        float r = S[i].z; if (r <= 0.) { break; }
        float f = float(i), s = S[i].x + (1. - S[i].y)*.45 - (-.3 + 2.05*x), p = .5 + .5*sin(T*(.9 + .19*f) + f*2.4); p = clamp(p + ex(-s*s*30.)*va, 0., 1.4);
        vec2 d = (u - S[i].xy)/r; float l = dot(d, d), g = 1./cua(1. + l*.22), n = 1./cua(1. + l*.05);
        o.rgb += H[i]*(g*(.5*p*p + .3*B) + n*.16*p + estrella(d*.42)*.34*p*p*p); o.a = max(o.a, .42*n*(1. - min(p, 1.)));
    }
    return o;
}
"""

/** Para los que definen `ver(u)`. */
internal const val PIE_DE_FIGURA = """
half4 main(float2 f) {
    vec2 x = vec2(f.x, R.y - f.y); vec4 c = ver(enFoto(x)); c.rgb += (h2(x + fract(T) * 91.) - .5) * .015 * c.a;
    return half4(half3(clamp(c.rgb, 0., c.a)), half(c.a));
}
"""

/** Un movimiento de foto completa puesto nada más en lo de atrás, con la persona quieta encima. */
internal const val PIE_DE_ATRAS = """
half4 main(float2 f) {
    vec2 x = vec2(f.x, R.y - f.y);
    vec2 uv = x / R;
    vec2 p = (x * 2. - R) / min(R.x, R.y);
    vec2 u = enFoto(x);
    vec3 c = ver(p, uv);
    c *= 1. - .4 * smoothstep(.05, -.02, lejos(u + vec2(-.008, .012)));
    c = pon(c, quien(u)) + (h2(x + fract(T) * 91.) - .5) * .02;
    return half4(half3(clamp(c, 0., 1.)), 1.);
}
"""
