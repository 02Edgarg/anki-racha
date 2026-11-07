"""Genera el ícono de la app (Fase 7) según "Anki Racha — Diseño", página 1.

Uso: python3 gen_icon.py <res> <carpeta_svg>

Escribe en <res>/drawable:
  ic_launcher_background.xml   fondo liso #1E1F24
  ic_launcher_foreground.xml   tarjeta + cubito + flama con contorno oscuro
  ic_launcher_monochrome.xml   versión de un color para los íconos temáticos (Android 13+, One UI)
y en <carpeta_svg> los mismos dibujos en SVG más dos vistas previas (normal y temática).

Las coordenadas se escriben en "px del diseño" (el ícono de la página 1 mide 890 px) y un
grupo las lleva al lienzo de 108 dp del ícono adaptativo. Todo queda dentro de la zona segura
(círculo de 66 dp al centro); el script lo comprueba.
"""
import math
import os
import sys

RES, SVG = sys.argv[1], sys.argv[2]
DRAWABLE = os.path.join(RES, "drawable")
os.makedirs(DRAWABLE, exist_ok=True)
os.makedirs(SVG, exist_ok=True)

FONDO = "#1E1F24"
CONTORNO = "#18191E"
TARJETA = "#F3EFE7"
RENGLON = "#CBC4B6"
HIELO = "#8FD3FF"
HIELO_BRILLO = "#E3F4FF"
FLAMA = "#FF5A36"
BRASA = "#FFB23F"

# px del diseño -> dp del lienzo de 108: dp = px * S + T
S = 0.077
TX = 54 - 445 * S
TY = 54 - 480 * S


def f(x):
    s = f"{x:.2f}".rstrip("0").rstrip(".")
    return "0" if s in ("-0", "") else s


def pt(p):
    return f"{f(p[0])},{f(p[1])}"


def rot(p, c, deg):
    a = math.radians(deg)
    x, y = p[0] - c[0], p[1] - c[1]
    return (c[0] + x * math.cos(a) - y * math.sin(a), c[1] + x * math.sin(a) + y * math.cos(a))


# ---------------------------------------------------------------- rectángulo redondeado girado

class RRect:
    """Rectángulo de esquinas redondas, centrado en c, girado deg grados (positivo = horario)."""

    def __init__(self, c, w, h, r, deg):
        self.c, self.w, self.h, self.r, self.deg = c, w, h, r, deg

    def p(self, x, y):  # local -> px
        return rot((self.c[0] + x, self.c[1] + y), self.c, self.deg)

    def segments(self):
        """Contorno en sentido horario como lista de ("L", a, b) y ("A", a, b)."""
        w, h, r = self.w / 2, self.h / 2, self.r
        P = self.p
        return [
            ("L", P(-w + r, -h), P(w - r, -h)),
            ("A", P(w - r, -h), P(w, -h + r)),
            ("L", P(w, -h + r), P(w, h - r)),
            ("A", P(w, h - r), P(w - r, h)),
            ("L", P(w - r, h), P(-w + r, h)),
            ("A", P(-w + r, h), P(-w, h - r)),
            ("L", P(-w, h - r), P(-w, -h + r)),
            ("A", P(-w, -h + r), P(-w + r, -h)),
        ]

    def arc(self, b):
        return f"A{f(self.r)},{f(self.r)} 0,0 1,{pt(b)}"

    def path(self):
        segs = self.segments()
        d = f"M{pt(segs[0][1])}"
        for kind, _, b in segs:
            d += f"L{pt(b)}" if kind == "L" else self.arc(b)
        return d + "Z"

    def open_path(self, hidden):
        """Contorno sin la parte donde hidden(p) es verdadero (un solo tramo, sobre rectas)."""
        segs = self.segments()
        n = len(segs)
        steps = 400
        # Para cada segmento, qué fracciones quedan ocultas.
        cut = None
        for i, (kind, a, b) in enumerate(segs):
            if kind != "L":
                continue
            ts = [k / steps for k in range(steps + 1)]
            inside = [hidden((a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t)) for t in ts]
            if any(inside):
                lo = ts[inside.index(True)]
                hi = ts[len(inside) - 1 - inside[::-1].index(True)]
                cut = (cut or []) + [(i, lo, hi)]
        assert cut and len(cut) == 2, f"se esperaban dos rectas cortadas, hay {cut}"
        (i0, _, end0), (i1, start1, _) = cut
        # La parte oculta va del final de la recta i0 (desde 'lo') al inicio de i1 (hasta 'hi').
        (_, a0, b0), (_, a1, b1) = segs[i0], segs[i1]
        lo0 = cut[0][1]
        hi1 = cut[1][2]
        # Para que los arcos intermedios queden ocultos, i0 debe cortarse hasta su final y i1
        # desde su inicio.
        assert abs(end0 - 1) < 1e-9 and abs(start1) < 1e-9, cut
        start = (a1[0] + (b1[0] - a1[0]) * hi1, a1[1] + (b1[1] - a1[1]) * hi1)
        stop = (a0[0] + (b0[0] - a0[0]) * lo0, a0[1] + (b0[1] - a0[1]) * lo0)
        d = f"M{pt(start)}L{pt(b1)}"
        i = (i1 + 1) % n
        while i != i0:
            kind, _, b = segs[i]
            d += f"L{pt(b)}" if kind == "L" else self.arc(b)
            i = (i + 1) % n
        return d + f"L{pt(stop)}"


# ---------------------------------------------------------------- flama (la misma del widget)

# Unidades de la flama del widget (lienzo de 48) -> px del diseño.
FS = 11.6


def fpt(x, y):
    return (400 + (x - 10) * FS, 325 + (y - 3.6) * FS)


FLAME_OUTER = [  # flame_outer(25.6, 3.6, 1.0) de gen_drawables.py
    (25.6, 3.6),
    ((32.6, 10.6), (38.4, 18), (38.2, 30)),
    ((38, 38.5), (31.5, 44.5), (24, 44.5)),
    ((16.5, 44.5), (10, 38.5), (10, 30)),
    ((10, 24.5), (12.1, 20.6), (15.4, 17.4)),
    ((15.6, 22), (17.4, 25), (20.6, 26.6)),
    ((18.7, 18), (22.6, 9.6), (25.6, 3.6)),
]
FLAME_INNER = [  # flame_inner(24.6, 24.2)
    (24.6, 24.2),
    ((27.6, 28.2), (31, 31), (31, 35.6)),
    ((31, 39.6), (28, 42.2), (24, 42.2)),
    ((20, 42.2), (17, 39.6), (17, 35.6)),
    ((17, 31), (21.6, 28.2), (24.6, 24.2)),
]


def bez_path(spec):
    start = fpt(*spec[0])
    d = f"M{pt(start)}"
    for c1, c2, e in spec[1:]:
        d += f"C{pt(fpt(*c1))} {pt(fpt(*c2))} {pt(fpt(*e))}"
    return d + "Z"


def bez_points(spec, n=40):
    pts = [fpt(*spec[0])]
    p0 = spec[0]
    for c1, c2, e in spec[1:]:
        for k in range(1, n + 1):
            t = k / n
            u = 1 - t
            x = u ** 3 * p0[0] + 3 * u * u * t * c1[0] + 3 * u * t * t * c2[0] + t ** 3 * e[0]
            y = u ** 3 * p0[1] + 3 * u * u * t * c1[1] + 3 * u * t * t * c2[1] + t ** 3 * e[1]
            pts.append(fpt(x, y))
        p0 = e
    return pts


FLAME_POLY = bez_points(FLAME_OUTER)


def inside(poly, p):
    x, y = p
    res = False
    for (x1, y1), (x2, y2) in zip(poly, poly[1:] + poly[:1]):
        if (y1 > y) != (y2 > y) and x < x1 + (y - y1) * (x2 - x1) / (y2 - y1):
            res = not res
    return res


def dist_poly(poly, p):
    best = 1e9
    for a, b in zip(poly, poly[1:] + poly[:1]):
        dx, dy = b[0] - a[0], b[1] - a[1]
        t = max(0, min(1, ((p[0] - a[0]) * dx + (p[1] - a[1]) * dy) / (dx * dx + dy * dy or 1)))
        best = min(best, math.hypot(p[0] - a[0] - t * dx, p[1] - a[1] - t * dy))
    return best


def near_flame(margin):
    return lambda p: inside(FLAME_POLY, p) or dist_poly(FLAME_POLY, p) < margin


# ---------------------------------------------------------------- piezas

CARD = RRect((374, 421), 358, 468, 46, -8)
LINES = [((240, 294), (386, 270)), ((253, 356), (470, 320))]
CUBE = RRect((252, 672), 148, 148, 32, 11)
CUBE_SHINE = ((212, 634), (262, 642))

OUTLINE = 22  # px de contorno oscuro alrededor de flama y cubito
MONO_STROKE = 34


def P(d, fill=None, stroke=None, width=None, cap=None, join=None, evenodd=False):
    return dict(d=d, fill=fill, stroke=stroke, width=width, cap=cap, join=join, evenodd=evenodd)


def line(a, b):
    return f"M{pt(a)}L{pt(b)}"


FOREGROUND = [
    P(CARD.path(), fill=TARJETA),
    *[P(line(a, b), stroke=RENGLON, width=30, cap="round") for a, b in LINES],
    P(CUBE.path(), stroke=CONTORNO, width=OUTLINE * 2, join="round"),
    P(CUBE.path(), fill=HIELO),
    P(line(*CUBE_SHINE), stroke=HIELO_BRILLO, width=16, cap="round"),
    P(bez_path(FLAME_OUTER), stroke=CONTORNO, width=OUTLINE * 2, join="round"),
    P(bez_path(FLAME_OUTER), fill=FLAMA),
    P(bez_path(FLAME_INNER), fill=BRASA),
]

MONOCHROME = [
    P(CARD.open_path(near_flame(MONO_STROKE / 2 + 22)), stroke="#FFFFFFFF", width=MONO_STROKE,
      cap="round", join="round"),
    P(bez_path(FLAME_OUTER) + bez_path(FLAME_INNER), fill="#FFFFFFFF", evenodd=True),
]

# ---------------------------------------------------------------- comprobar zona segura


def check_safe():
    pts = list(FLAME_POLY)
    for rr in (CARD, CUBE):
        for _, a, b in rr.segments():
            pts += [a, b]
    worst = 0
    for x, y in pts:
        worst = max(worst, math.hypot(x * S + TX - 54, y * S + TY - 54))
    # El contorno y las esquinas redondas suman un poco; 31 deja margen dentro de 33.
    assert worst < 31.5, f"se sale de la zona segura: {worst:.1f} dp"
    return worst


# ---------------------------------------------------------------- salida

HEADER = "<!-- Generado por tools/gen_icon.py; edita el script, no este archivo. -->"


def vector(name, nodes, comment):
    out = ['<?xml version="1.0" encoding="utf-8"?>', HEADER, f"<!-- {comment} -->",
           '<vector xmlns:android="http://schemas.android.com/apk/res/android"',
           '    android:width="108dp"', '    android:height="108dp"',
           '    android:viewportWidth="108"', '    android:viewportHeight="108">']
    if nodes == "background":
        out += ['    <path', '        android:pathData="M0,0h108v108h-108z"',
                f'        android:fillColor="{FONDO}" />']
    else:
        out += ['    <group', f'        android:scaleX="{S}"', f'        android:scaleY="{S}"',
                f'        android:translateX="{f(TX)}"', f'        android:translateY="{f(TY)}">']
        for n in nodes:
            out.append("        <path")
            out.append(f'            android:pathData="{n["d"]}"')
            if n["fill"]:
                out.append(f'            android:fillColor="{n["fill"]}"')
            if n["evenodd"]:
                out.append('            android:fillType="evenOdd"')
            if n["stroke"]:
                out.append(f'            android:strokeColor="{n["stroke"]}"')
                out.append(f'            android:strokeWidth="{n["width"]}"')
            if n["cap"]:
                out.append(f'            android:strokeLineCap="{n["cap"]}"')
            if n["join"]:
                out.append(f'            android:strokeLineJoin="{n["join"]}"')
            out[-1] += " />"
        out.append("    </group>")
    out.append("</vector>")
    with open(os.path.join(DRAWABLE, name + ".xml"), "w") as fh:
        fh.write("\n".join(out) + "\n")


def svg_nodes(nodes, color=None):
    s = []
    for n in nodes:
        attrs = [f'd="{n["d"]}"']
        fill = n["fill"]
        stroke = n["stroke"]
        if color:
            fill = color if fill else None
            stroke = color if stroke else None
        attrs.append(f'fill="{fill or "none"}"')
        if n["evenodd"]:
            attrs.append('fill-rule="evenodd"')
        if stroke:
            attrs.append(f'stroke="{stroke}" stroke-width="{n["width"]}"')
        if n["cap"]:
            attrs.append(f'stroke-linecap="{n["cap"]}"')
        if n["join"]:
            attrs.append(f'stroke-linejoin="{n["join"]}"')
        s.append(f'<path {" ".join(attrs)}/>')
    return f'<g transform="translate({f(TX)} {f(TY)}) scale({S})">' + "".join(s) + "</g>"


def svg(name, body, size=108, view="0 0 108 108"):
    with open(os.path.join(SVG, name + ".svg"), "w") as fh:
        fh.write(f'<svg xmlns="http://www.w3.org/2000/svg" width="{size}" height="{size}" '
                 f'viewBox="{view}">{body}</svg>\n')


def squircle_clip():
    # Recorte de muestra: la zona visible de 72 dp con esquinas como One UI.
    return ('<clipPath id="m"><rect x="18" y="18" width="72" height="72" rx="22"/></clipPath>')


worst = check_safe()
vector("ic_launcher_background", "background", "Fondo del ícono: #1E1F24 (Fondo de la paleta).")
vector("ic_launcher_foreground", FOREGROUND,
       "Tarjeta de Anki, cubito de hielo (congelador) y flama, como en el diseño.")
vector("ic_launcher_monochrome", MONOCHROME,
       "Ícono temático: contorno de la tarjeta y flama con la brasa hueca. Android lo tiñe.")

svg("icono_frente", svg_nodes(FOREGROUND))
svg("icono_monocromo", svg_nodes(MONOCHROME, "#000"))
svg("icono_vista", squircle_clip() + f'<g clip-path="url(#m)"><rect width="108" height="108" '
    f'fill="{FONDO}"/>{svg_nodes(FOREGROUND)}</g>', size=512, view="18 18 72 72")
svg("icono_tematico", '<circle cx="54" cy="54" r="36" fill="#2B2E36"/>'
    + svg_nodes(MONOCHROME, "#C9CEDA") + "", size=256, view="18 18 72 72")
svg("icono_tematico_claro", '<circle cx="54" cy="54" r="36" fill="#DCE3F2"/>'
    + svg_nodes(MONOCHROME, "#2A3654"), size=256, view="18 18 72 72")
print(f"ok: lo más lejano del centro está a {worst:.1f} dp (zona segura: 33)")
