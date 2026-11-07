"""Genera los vectores del widget (Android VectorDrawable + SVG de revisión).

Uso: python3 gen_drawables.py <res/drawable> <carpeta_svg>
Cada dibujo es una lista de nodos: ("path", d, attrs) o ("group", attrs, hijos).
"""
import os
import sys

RES, SVG = sys.argv[1], sys.argv[2]
os.makedirs(RES, exist_ok=True)
os.makedirs(SVG, exist_ok=True)

FLAMA, BRASA, ORO, HIELO, CENIZA = "#FF5A36", "#FFB23F", "#FFD45C", "#8FD3FF", "#4A4D57"
CENIZA_OSC = "#2B2D34"


def f(x):
    s = f"{x:.2f}".rstrip("0").rstrip(".")
    return s if s != "-0" else "0"


def P(d, fill=None, stroke=None, width=None, alpha=None, salpha=None, cap=None, join=None):
    return ("path", d, dict(fill=fill, stroke=stroke, width=width, alpha=alpha, salpha=salpha, cap=cap, join=join))


def G(children, scale=1.0, pivot=(24, 24), translate=(0, 0), clip=None):
    return ("group", dict(scale=scale, pivot=pivot, translate=translate, clip=clip), children)


def circle(cx, cy, r):
    return f"M{f(cx - r)},{f(cy)}a{f(r)},{f(r)} 0,1 0,{f(2 * r)},0a{f(r)},{f(r)} 0,1 0,{f(-2 * r)},0Z"


def rrect(x0, y0, x1, y1, r):
    return (f"M{f(x0 + r)},{f(y0)}H{f(x1 - r)}Q{f(x1)},{f(y0)} {f(x1)},{f(y0 + r)}V{f(y1 - r)}"
            f"Q{f(x1)},{f(y1)} {f(x1 - r)},{f(y1)}H{f(x0 + r)}Q{f(x0)},{f(y1)} {f(x0)},{f(y1 - r)}"
            f"V{f(y0 + r)}Q{f(x0)},{f(y0)} {f(x0 + r)},{f(y0)}Z")


def star(x, y, r):
    return (f"M{f(x)},{f(y - r)}Q{f(x)},{f(y)} {f(x + r)},{f(y)}Q{f(x)},{f(y)} {f(x)},{f(y + r)}"
            f"Q{f(x)},{f(y)} {f(x - r)},{f(y)}Q{f(x)},{f(y)} {f(x)},{f(y - r)}Z")


def flame_outer(tx, ty, sway):
    """Flama con lóbulo izquierdo y muesca, como el ícono. sway mueve el lado derecho."""
    return (f"M{f(tx)},{f(ty)}"
            f"C{f(tx + 6 + sway)},{f(ty + 7)} {f(38 + sway * 0.4)},18 {f(38 + sway * 0.2)},30"
            f"C38,38.5 31.5,44.5 24,44.5"
            f"C16.5,44.5 10,38.5 10,30"
            f"C10,24.5 {f(12.4 - sway * 0.3)},20.6 {f(15.8 - sway * 0.4)},17.4"
            f"C15.6,22 17.4,25 20.6,26.6"
            f"C{f(19 - sway * 0.3)},18 {f(tx - 3)},{f(ty + 6)} {f(tx)},{f(ty)}Z")


def flame_inner(ix, iy):
    return (f"M{f(ix)},{f(iy)}C{f(ix + 3)},{f(iy + 4)} 31,31 31,35.6"
            f"C31,39.6 28,42.2 24,42.2C20,42.2 17,39.6 17,35.6"
            f"C17,31 {f(ix - 3)},{f(iy + 4)} {f(ix)},{f(iy)}Z")


SWAY = [  # (tx, ty, sway, ix, iy) por cuadro: la punta va y viene
    (25.6, 3.6, 1.0, 24.6, 24.2),
    (24.4, 4.0, 0.2, 24.0, 23.2),
    (22.8, 4.6, -0.8, 23.4, 24.4),
    (24.2, 4.0, 0.0, 24.1, 23.6),
]


def flame(i, outer=FLAMA, inner=BRASA):
    tx, ty, sw, ix, iy = SWAY[i]
    return [P(flame_outer(tx, ty, sw), fill=outer), P(flame_inner(ix, iy), fill=inner)]


DRAW = {}

# Encendida: flama ondulando.
for i in range(4):
    DRAW[f"flame_lit_{i + 1}"] = flame(i)

# Completa: halo oscuro + flama + destellos dorados que titilan.
SPARK = [(2.6, 1.6), (3.4, 1.0), (2.2, 2.0), (1.6, 1.4)]
for i in range(4):
    a, b = SPARK[i]
    DRAW[f"flame_complete_{i + 1}"] = [
        P(circle(24, 27, 19.5), fill="#33291F"),
        G(flame(i), scale=0.84, pivot=(24, 44.5), translate=(0, -1.5)),
        P(star(8.5, 11, a), fill=ORO),
        P(star(41, 8.5, b + 0.6), fill=ORO),
        P(circle(42.5, 40, 0.9), fill=ORO, alpha=0.35 + 0.15 * i),
    ]

# Apagada: flama gris pequeña, brasas que parpadean y humo que sube.
EMBERS = [  # alfa de cada brasa por cuadro
    (1.0, 0.45, 0.8),
    (0.6, 1.0, 0.35),
    (0.3, 0.7, 1.0),
    (0.8, 0.3, 0.6),
]
for i in range(4):
    e = EMBERS[i]
    dy = -1.1 * i
    smoke_a = 0.75 - 0.15 * i
    DRAW[f"flame_out_{i + 1}"] = [
        G([P(flame_outer(24.2, 4.0, 0.0), fill=CENIZA), P(flame_inner(24.0, 23.6), fill=CENIZA_OSC),
           P(circle(21.2, 37.6, 1.3), fill=FLAMA, alpha=e[0]),
           P(circle(25.6, 39.2, 1.1), fill=FLAMA, alpha=e[1]),
           P(circle(23.6, 35.2, 0.9), fill=BRASA, alpha=e[2])],
          scale=0.78, pivot=(24, 44.5)),
        P(f"M21.4,{f(13 + dy)}c-1.6,-1.6 1.6,-2.6 0,-4.2", stroke="#6E7280", width=1.4, salpha=smoke_a, cap="round"),
        P(f"M26.2,{f(12 + dy + 0.6 * (i % 2))}c-1.6,-1.6 1.6,-2.6 0,-4.2", stroke="#6E7280", width=1.4,
          salpha=max(0.2, smoke_a - 0.2), cap="round"),
    ]

# Congelada: flama azul dentro de un cubo de hielo, con un brillo que lo recorre.
CUBE = rrect(7, 7, 41, 41, 7)
for i in range(4):
    x = -6 + 18 * i  # posición de la franja de escarcha
    DRAW[f"flame_frozen_{i + 1}"] = [
        P(CUBE, fill="#173041"),
        G([P(flame_outer(24.2, 4.0, 0.0), fill="#4FB0F5"), P(flame_inner(24.0, 23.6), fill="#E8F7FF")],
          scale=0.62, pivot=(24, 44.5), translate=(0, -6.5)),
        G([P(f"M{f(x)},44L{f(x + 7)},44L{f(x + 19)},4L{f(x + 12)},4Z", fill="#FFFFFF", alpha=0.16)], clip=CUBE),
        P(CUBE, stroke=HIELO, width=2.2),
        P("M11.6,17.5V12.4", stroke="#FFFFFF", width=2, salpha=0.85, cap="round"),
        P("M14.6,10.8H18.6", stroke="#FFFFFF", width=2, salpha=0.85, cap="round"),
    ]

# Sin racha: flama gris pequeña y estática.
DRAW["flame_none"] = [G([P(flame_outer(24.2, 4.0, 0.0), fill=CENIZA), P(flame_inner(24.0, 23.6), fill=CENIZA_OSC)],
                        scale=0.66, pivot=(24, 44.5))]

# Error: triángulo de alerta.
DRAW["ic_widget_alert"] = [
    P("M24,8.5L41.5,39.5H6.5Z", stroke=BRASA, width=3, join="round"),
    P("M24,20V29", stroke=BRASA, width=3, cap="round"),
    P(circle(24, 34.2, 1.9), fill=BRASA),
]

# Cubitos de la fila (12×12).
SMALL = {
    "cube_full": [P(rrect(1, 1, 11, 11, 2.6), fill=HIELO), P("M3.6,3.6H5.8", stroke="#FFFFFF", width=1.3, salpha=0.9, cap="round")],
    "cube_new": [P(rrect(1, 1, 11, 11, 2.6), fill=HIELO), P(rrect(1, 1, 11, 11, 2.6), stroke=ORO, width=1.4),
                 P("M3.6,3.6H5.8", stroke="#FFFFFF", width=1.3, salpha=0.9, cap="round")],
    "cube_empty": [P(rrect(1.5, 1.5, 10.5, 10.5, 2.4), stroke=CENIZA, width=1)],
}


def svg_node(n):
    if n[0] == "path":
        _, d, a = n
        s = f'<path d="{d}" fill="{a["fill"] or "none"}"'
        if a["alpha"] is not None: s += f' fill-opacity="{a["alpha"]}"'
        if a["stroke"]: s += f' stroke="{a["stroke"]}" stroke-width="{a["width"]}"'
        if a["salpha"] is not None: s += f' stroke-opacity="{a["salpha"]}"'
        if a["cap"]: s += f' stroke-linecap="{a["cap"]}"'
        if a["join"]: s += f' stroke-linejoin="{a["join"]}"'
        return s + "/>"
    _, g, kids = n
    px, py = g["pivot"]; tx, ty = g["translate"]; sc = g["scale"]
    t = f'translate({tx + px},{ty + py}) scale({sc}) translate({-px},{-py})'
    inner = "".join(svg_node(k) for k in kids)
    if g["clip"]:
        cid = f"c{abs(hash(g['clip'] + inner)) % 10**8}"
        return (f'<g transform="{t}"><clipPath id="{cid}"><path d="{g["clip"]}"/></clipPath>'
                f'<g clip-path="url(#{cid})">{inner}</g></g>')
    return f'<g transform="{t}">{inner}</g>'


def xml_node(n, ind="    "):
    if n[0] == "path":
        _, d, a = n
        s = f'{ind}<path\n{ind}    android:pathData="{d}"'
        if a["fill"]: s += f'\n{ind}    android:fillColor="{a["fill"]}"'
        if a["alpha"] is not None: s += f'\n{ind}    android:fillAlpha="{a["alpha"]:.2f}"'
        if a["stroke"]:
            s += f'\n{ind}    android:strokeColor="{a["stroke"]}"\n{ind}    android:strokeWidth="{a["width"]}"'
        if a["salpha"] is not None: s += f'\n{ind}    android:strokeAlpha="{a["salpha"]:.2f}"'
        if a["cap"]: s += f'\n{ind}    android:strokeLineCap="{a["cap"]}"'
        if a["join"]: s += f'\n{ind}    android:strokeLineJoin="{a["join"]}"'
        return s + " />\n"
    _, g, kids = n
    px, py = g["pivot"]; tx, ty = g["translate"]; sc = g["scale"]
    s = f'{ind}<group\n{ind}    android:pivotX="{px}"\n{ind}    android:pivotY="{py}"\n'
    s += f'{ind}    android:scaleX="{sc}"\n{ind}    android:scaleY="{sc}"\n'
    s += f'{ind}    android:translateX="{tx}"\n{ind}    android:translateY="{ty}">\n'
    if g["clip"]:
        s += f'{ind}    <clip-path android:pathData="{g["clip"]}" />\n'
    s += "".join(xml_node(k, ind + "    ") for k in kids)
    return s + f"{ind}</group>\n"


def write(name, nodes, size):
    with open(f"{SVG}/{name}.svg", "w") as fh:
        fh.write(f'<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 {size} {size}" width="{size * 4}" height="{size * 4}">'
                 + "".join(svg_node(n) for n in nodes) + "</svg>")
    dp = 48 if size == 48 else 12
    with open(f"{RES}/{name}.xml", "w") as fh:
        fh.write("<?xml version=\"1.0\" encoding=\"utf-8\"?>\n"
                 "<!-- Generado por tools/gen_drawables.py; edita el script, no este archivo. -->\n"
                 f'<vector xmlns:android="http://schemas.android.com/apk/res/android"\n'
                 f'    android:width="{dp}dp"\n    android:height="{dp}dp"\n'
                 f'    android:viewportWidth="{size}"\n    android:viewportHeight="{size}">\n'
                 + "".join(xml_node(n) for n in nodes) + "</vector>\n")


for k, v in DRAW.items():
    write(k, v, 48)
for k, v in SMALL.items():
    write(k, v, 12)
print(len(DRAW) + len(SMALL), "dibujos")
