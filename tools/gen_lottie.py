#!/usr/bin/env python3
"""
Genera las animaciones Lottie de la pantalla de toque (Fase 4).

Todo es arte propio, dibujado con formas vectoriales y la paleta del diseño
(Flama, Brasa, Oro, Hielo, Ceniza). No usa arte de Duolingo ni de terceros.

Uso:
    python3 tools/gen_lottie.py app/src/main/res/raw

Cada archivo se llama tap_<nombre>.json y coincide con TapAnim.rawName en TapModel.kt.
"""
import json
import math
import os
import sys

FPS = 30
W = H = 400

# ---------------------------------------------------------------- Paleta


def hexc(h, a=1.0):
    h = h.lstrip("#")
    return [int(h[i:i + 2], 16) / 255 for i in (0, 2, 4)] + [a]


FLAMA = hexc("FF5A36")
BRASA = hexc("FFB23F")
ORO = hexc("FFD45C")
HIELO = hexc("8FD3FF")
HIELO_OSC = hexc("6CC0F5")
HIELO_FLAMA = hexc("4FA8F0")
HIELO_CLARO = hexc("E6F6FF")
CENIZA = hexc("4A4D57")
CENIZA_OSC = hexc("2E3038")
HUMO = hexc("6B6E78")
BLANCO = hexc("FFFFFF")
HALO_FLAMA = hexc("2A1816")
HALO_HIELO = hexc("17222C")
HALO_CENIZA = hexc("1C1E23")
HALO_ORO = hexc("2B2414")

# ---------------------------------------------------------------- Valores animables

EASE = {"o": {"x": [0.42], "y": [0]}, "i": {"x": [0.58], "y": [1]}}
OUT_BACK = {"o": {"x": [0.3], "y": [0]}, "i": {"x": [0.6], "y": [1.6]}}
LINEAR = {"o": {"x": [0], "y": [0]}, "i": {"x": [1], "y": [1]}}
EASE_IN = {"o": {"x": [0.55], "y": [0]}, "i": {"x": [1], "y": [1]}}


def st(v):
    return {"a": 0, "k": v}


def an(keys):
    """keys: [(frame, valor, ease?)]; el último cuadro mantiene su valor."""
    out = []
    for n, key in enumerate(keys):
        t, v = key[0], key[1]
        ease = key[2] if len(key) > 2 else EASE
        k = {"t": t, "s": v if isinstance(v, list) else [v]}
        if n < len(keys) - 1:
            k.update(ease)
        out.append(k)
    return {"a": 1, "k": out}


def val(v):
    return v if isinstance(v, dict) else st(v)


# ---------------------------------------------------------------- Formas


def path_from(segments, sx=2.0, sy=2.0, ox=100.0, oy=95.0):
    """
    segments: [p0, (c1, c2, p1), (c1, c2, p2)...] en una caja de 100 x 100, cerrado
    (el último punto repite p0). Devuelve el objeto de forma Lottie en coordenadas del lienzo.
    """
    tr = lambda p: [ox + p[0] * sx, oy + p[1] * sy]
    p0 = segments[0]
    verts, ins, outs = [tr(p0)], [[0, 0]], [[0, 0]]
    for c1, c2, p in segments[1:]:
        c1, c2, p = tr(c1), tr(c2), tr(p)
        prev = verts[-1]
        outs[-1] = [c1[0] - prev[0], c1[1] - prev[1]]
        verts.append(p)
        ins.append([c2[0] - p[0], c2[1] - p[1]])
        outs.append([0, 0])
    # Cerrado: el último vértice es el primero.
    ins[0] = ins[-1]
    verts, ins, outs = verts[:-1], ins[:-1], outs[:-1]
    r = lambda pts: [[round(x, 2), round(y, 2)] for x, y in pts]
    return {"i": r(ins), "o": r(outs), "v": r(verts), "c": True}


def sh(shape):
    """Forma fija o animada (lista de (frame, forma, ease?))."""
    if isinstance(shape, list):
        ks = an([(k[0], [k[1]]) + tuple(k[2:]) for k in shape])
        for k in ks["k"]:
            pass
    else:
        ks = st(shape)
    return {"ty": "sh", "ks": ks, "nm": "path"}


def fill(color, opacity=100):
    return {"ty": "fl", "c": val(color), "o": val(opacity), "r": 1, "nm": "fill"}


def stroke(color, width, opacity=100):
    return {"ty": "st", "c": val(color), "o": val(opacity), "w": val(width), "lc": 2, "lj": 2, "nm": "stroke"}


def ellipse(cx, cy, w, h=None):
    return {"ty": "el", "p": val([cx, cy]), "s": val([w, h if h is not None else w]), "nm": "el"}


def rect(cx, cy, w, h, r):
    return {"ty": "rc", "p": val([cx, cy]), "s": val([w, h]), "r": val(r), "nm": "rc"}


def gtr(p=(0, 0), a=(0, 0), s=100, r=0, o=100):
    sv = s if isinstance(s, dict) else st([s, s])
    return {
        "ty": "tr", "p": val(list(p)) if not isinstance(p, dict) else p, "a": st(list(a)),
        "s": sv, "r": val(r), "o": val(o), "sk": st(0), "sa": st(0), "nm": "tr",
    }


def group(items, name="g", **tr):
    return {"ty": "gr", "it": items + [gtr(**tr)], "nm": name}


def layer(name, shapes, op, p=(200, 200), a=(200, 200), s=100, r=0, o=100, ind=1):
    sv = s if isinstance(s, dict) else st([s, s, 100])
    return {
        "ddd": 0, "ind": ind, "ty": 4, "nm": name, "sr": 1,
        "ks": {
            "o": val(o), "r": val(r),
            "p": p if isinstance(p, dict) else st(list(p) + [0]),
            "a": st(list(a) + [0]), "s": sv,
        },
        "ao": 0, "shapes": shapes, "ip": 0, "op": op, "st": 0, "bm": 0,
    }


def scale_keys(keys):
    """[(t, s)] → escala 2D animada."""
    return an([(k[0], [k[1], k[1], 100]) + tuple(k[2:]) for k in keys])


def pos_keys(keys):
    return an([(k[0], [k[1][0], k[1][1], 0]) + tuple(k[2:]) for k in keys])


def comp(name, op, layers):
    for i, l in enumerate(layers, start=1):
        l["ind"] = i
        l["op"] = op
    return {
        "v": "5.7.4", "fr": FPS, "ip": 0, "op": op, "w": W, "h": H, "nm": name,
        "ddd": 0, "assets": [], "layers": layers, "markers": [],
    }


# ---------------------------------------------------------------- Flama

def flame_outer(tip=(60, 5), lick=(28, 34), sway=0.0):
    tx, ty = tip
    lx, ly = lick
    return path_from([
        (50, 95),
        ((25, 95), (12, 78), (14, 60)),
        ((15, 48), (22, 40), (lx, ly)),
        ((lx + 1, ly + 10), (lx + 4, ly + 16), (38, 53)),
        ((37 + sway, 35), (45 + sway, 18), (tx, ty)),
        ((70 + sway, 22), (86, 38), (86, 62)),
        ((86, 82), (72, 95), (50, 95)),
    ])


def flame_inner(tip_y=46, tip_x=50):
    return path_from([
        (50, 92),
        ((38, 92), (33, 84), (33, 76)),
        ((33, 66), (42, 58), (tip_x, tip_y)),
        ((58, 58), (67, 66), (67, 76)),
        ((67, 84), (62, 92), (50, 92)),
    ])


# Cuatro cuadros de la flama ondulando (como los del widget, a 250 ms).
OUTER_FRAMES = [
    flame_outer((60, 5), (28, 34), 0),
    flame_outer((55, 7), (26, 36), -2),
    flame_outer((61, 4), (30, 32), 1),
    flame_outer((65, 7), (28, 35), 3),
]
INNER_FRAMES = [
    flame_inner(46, 50),
    flame_inner(44, 48),
    flame_inner(47, 51),
    flame_inner(45, 52),
]


def wave(frames, step):
    """Ciclo cerrado entre los cuadros: 0 → 1 → 2 → 3 → 0."""
    keys = [(i * step, f) for i, f in enumerate(frames)]
    keys.append((len(frames) * step, frames[0]))
    return keys


def flame_group(outer_color, inner_color, animate=True, step=8, name="flama"):
    if animate:
        outer, inner = sh(wave(OUTER_FRAMES, step)), sh(wave(INNER_FRAMES, step))
    else:
        outer, inner = sh(OUTER_FRAMES[0]), sh(INNER_FRAMES[0])
    return [
        group([inner, fill(inner_color)], name=name + "_centro"),
        group([outer, fill(outer_color)], name=name + "_cuerpo"),
    ]


PIVOT = (200, 285)  # base de la flama


def halo(color, op, size=300, s=100, o=100):
    return layer("halo", [group([ellipse(200, 205, size), fill(color)])], op, p=(200, 205), a=(200, 205), s=s, o=o)


def sparkle(cx, cy, r, color, t0, period, op, name="destello"):
    """Estrella de cuatro puntas que parpadea."""
    k = r * 0.28
    pts = path_from([
        (0, -1),
        ((0, -1), (k / r, -k / r), (1, 0)),
        ((1, 0), (k / r, k / r), (0, 1)),
        ((0, 1), (-k / r, k / r), (-1, 0)),
        ((-1, 0), (-k / r, -k / r), (0, -1)),
    ], sx=r, sy=r, ox=cx, oy=cy)
    keys = []
    t = t0
    while t < op + period:
        keys += [(t, 0), (t + period * 0.25, 100), (t + period * 0.5, 0)]
        t += period
    keys = [(max(0, a), b) for a, b in keys]
    keys = sorted({a: b for a, b in keys}.items())
    sc = []
    for a, b in keys:
        sc.append((a, 40 + 0.6 * b))
    return layer(name, [group([sh(pts), fill(color)])], op, p=(cx, cy), a=(cx, cy),
                 s=scale_keys(sc), o=an(keys))


def cube_group(color_top=HIELO, color_bottom=HIELO_OSC, size=180, cx=200, cy=200, name="cubo"):
    """Cubo de hielo del diseño: cuadro redondeado en dos tonos con brillos."""
    half = size / 2
    r = size * 0.24
    # Banda inferior más oscura (diagonal), recortada a mano dentro del cuadro.
    band = path_from([
        (0, 62),
        ((0, 62), (100, 42), (100, 42)),
        ((100, 42), (100, 76), (100, 76)),
        ((100, 90), (90, 100), (76, 100)),
        ((76, 100), (24, 100), (24, 100)),
        ((10, 100), (0, 90), (0, 76)),
        ((0, 76), (0, 62), (0, 62)),
    ], sx=size / 100, sy=size / 100, ox=cx - half, oy=cy - half)
    shine_v = rect(cx - half + size * 0.17, cy - half + size * 0.30, size * 0.07, size * 0.30, size * 0.035)
    shine_h = rect(cx - half + size * 0.37, cy - half + size * 0.15, size * 0.24, size * 0.07, size * 0.035)
    dot = ellipse(cx + half * 0.5, cy + half * 0.42, size * 0.1)
    return [
        group([shine_v, fill(hexc("F2FAFF", 1))], name=name + "_brillo_v"),
        group([shine_h, fill(hexc("F2FAFF", 1))], name=name + "_brillo_h"),
        group([dot, fill(hexc("BFE6FF", 1))], name=name + "_punto"),
        group([sh(band), fill(color_bottom)], name=name + "_banda"),
        group([rect(cx, cy, size, size, r), fill(color_top)], name=name + "_base"),
    ]


# ---------------------------------------------------------------- Animaciones


def flame_lit():
    op = 32
    return comp("flama encendida", op, [
        layer("flama", flame_group(FLAMA, BRASA), op, p=PIVOT, a=PIVOT,
              s=scale_keys([(0, 100), (16, 103), (32, 100)])),
        halo(HALO_FLAMA, op),
    ])


def smoke(x, t0, op, period=60, name="humo"):
    wisp = {
        "i": [[0, 0], [6, -6], [-6, -6]], "o": [[6, 6], [-6, 6], [0, 0]],
        "v": [[x, 100], [x, 82], [x, 64]], "c": False,
    }
    keys_o, keys_p = [], []
    t = t0 - period
    while t < op + period:
        keys_o += [(t, 0, LINEAR), (t + period * 0.3, 80, LINEAR), (t + period, 0, LINEAR)]
        keys_p += [(t, [x, 20], LINEAR), (t + period, [x, -25], LINEAR)]
        t += period
    clip = lambda ks: [k for k in ks if 0 <= k[0] <= op] or ks[:1]
    ko = clip(sorted({k[0]: k for k in keys_o}.values()))
    kp = clip(sorted({k[0]: k for k in keys_p}.values()))
    ko = [(0, interp_at(keys_o, 0))] + [k for k in ko if k[0] > 0]
    kp = [(0, interp_at(keys_p, 0))] + [k for k in kp if k[0] > 0]
    return layer(name, [group([sh(wisp), stroke(HUMO, 6)])], op,
                 p=pos_keys([(k[0], k[1]) + (LINEAR,) for k in kp]), a=(x, 0),
                 o=an([(k[0], k[1], LINEAR) for k in ko]))


def interp_at(keys, t):
    keys = sorted(keys, key=lambda k: k[0])
    for (t0, v0, *_), (t1, v1, *_) in zip(keys, keys[1:]):
        if t0 <= t <= t1:
            f = (t - t0) / (t1 - t0) if t1 > t0 else 0
            if isinstance(v0, list):
                return [a + (b - a) * f for a, b in zip(v0, v1)]
            return v0 + (v1 - v0) * f
    return keys[-1][1]


def embers(op, period=30):
    dots = []
    for i, (x, y, t0) in enumerate([(193, 262, 0), (210, 268, 12)]):
        keys = []
        t = t0
        while t <= op:
            keys += [(t, 100), (t + period / 2, 25)]
            t += period
        keys = [(0, 60)] + [k for k in keys if 0 < k[0] <= op]
        dots.append(layer(f"brasa{i}", [group([ellipse(x, y, 9), fill(FLAMA)])], op, o=an(keys)))
    return dots


def flame_out():
    op = 60
    return comp("flama apagada", op, embers(op) + [
        smoke(190, 0, op, name="humo1"),
        smoke(212, 30, op, name="humo2"),
        layer("flama", flame_group(CENIZA, CENIZA_OSC, animate=False), op, p=PIVOT, a=PIVOT,
              s=scale_keys([(0, 96), (30, 98), (60, 96)])),
        halo(HALO_CENIZA, op),
    ])


def flame_complete():
    op = 48
    ring = layer("anillo", [group([ellipse(200, 205, 300), stroke(ORO, 6)])], op, p=(200, 205), a=(200, 205),
                 s=scale_keys([(0, 92), (24, 100), (48, 92)]), o=an([(0, 30), (24, 90), (48, 30)]))
    return comp("flama completa", op, [
        sparkle(318, 92, 20, ORO, 0, 32, op, "destello1"),
        sparkle(88, 128, 12, ORO, 14, 32, op, "destello2"),
        sparkle(300, 300, 10, BLANCO, 24, 32, op, "destello3"),
        layer("flama", flame_group(FLAMA, BRASA, step=12), op, p=PIVOT, a=PIVOT,
              s=scale_keys([(0, 100), (24, 104), (48, 100)])),
        ring,
        halo(HALO_ORO, op),
    ])


def mini_flame(outer, inner, size=55, cx=200, cy=205):
    """Flama dentro del cubo: misma figura escalada."""
    s = size / 100 * 2
    o = path_from([
        (50, 95),
        ((25, 95), (12, 78), (14, 60)),
        ((15, 48), (22, 40), (28, 34)),
        ((29, 44), (32, 50), (38, 53)),
        ((37, 35), (45, 18), (60, 5)),
        ((70, 22), (86, 38), (86, 62)),
        ((86, 82), (72, 95), (50, 95)),
    ], sx=s / 2, sy=s / 2, ox=cx - 25 * s, oy=cy - 25 * s)
    i = path_from([
        (50, 92),
        ((38, 92), (33, 84), (33, 76)),
        ((33, 66), (42, 58), (50, 46)),
        ((58, 58), (67, 66), (67, 76)),
        ((67, 84), (62, 92), (50, 92)),
    ], sx=s / 2, sy=s / 2, ox=cx - 25 * s, oy=cy - 25 * s)
    return [group([sh(i), fill(inner)], name="mini_centro"), group([sh(o), fill(outer)], name="mini_cuerpo")]


def frost_cube(op, with_flame=True):
    """Cubo con flama azul y borde claro (estado congelada)."""
    shapes = []
    if with_flame:
        shapes += mini_flame(HIELO_FLAMA, HIELO_CLARO, size=50)
    shapes += [
        group([rect(200, 205, 170, 170, 34), stroke(HIELO, 6)], name="borde"),
        group([rect(200, 205, 170, 170, 34), fill(hexc("1E3446"))], name="fondo_cubo"),
    ]
    return shapes


def flame_frozen():
    op = 60
    # Brillo de escarcha: una barra blanca que recorre el borde superior del cubo.
    glint = layer("escarcha", [group([rect(0, 0, 46, 8, 4), fill(BLANCO)])], op,
                  p=pos_keys([(0, [140, 128]), (30, [262, 128]), (60, [262, 128])]), a=(0, 0),
                  o=an([(0, 0), (8, 90), (26, 90), (32, 0), (60, 0)]))
    return comp("flama congelada", op, [
        sparkle(300, 110, 14, HIELO_CLARO, 10, 60, op),
        glint,
        # Misma flama que al final de "congelador gastado": mitad de tamaño, dentro del cubo.
        layer("flama", [
            group([sh(wave(INNER_FRAMES, 15)), fill(HIELO_CLARO)]),
            group([sh(wave(OUTER_FRAMES, 15)), fill(HIELO_FLAMA)]),
        ], op, p=(200, 248), a=PIVOT, s=50),
        layer("cubo", frost_cube(op, with_flame=False), op, p=(200, 205), a=(200, 205),
              s=scale_keys([(0, 100), (30, 102), (60, 100)])),
        halo(HALO_HIELO, op),
    ])


def flame_none():
    op = 30
    return comp("sin racha", op, [
        layer("flama", flame_group(CENIZA, CENIZA_OSC, animate=False), op, p=PIVOT, a=PIVOT, s=70),
        halo(HALO_CENIZA, op, size=240),
    ])


def sparks(op, t0, color, n=8, radius=150, name="chispa"):
    layers = []
    for k in range(n):
        ang = 2 * math.pi * k / n - math.pi / 2
        ex, ey = 200 + radius * math.cos(ang), 200 + radius * math.sin(ang)
        layers.append(layer(
            f"{name}{k}", [group([ellipse(0, 0, 12), fill(color)])], op,
            p=pos_keys([(t0, [200, 200], LINEAR), (t0 + 16, [ex, ey], EASE)]), a=(0, 0),
            s=scale_keys([(t0, 100), (t0 + 16, 40)]),
            o=an([(0, 0), (t0, 0), (t0 + 2, 100), (t0 + 16, 0)]),
        ))
    return layers


def color_keys(*keys):
    return an([(t, c) for t, c in keys])


def ignite():
    """Apagada → encendida: se encoge, cambia de color y crece con chispas."""
    op = 36
    outer = color_keys((0, CENIZA), (10, CENIZA), (18, FLAMA))
    inner = color_keys((0, CENIZA_OSC), (10, CENIZA_OSC), (18, BRASA))
    shapes = [
        group([sh(wave(INNER_FRAMES, 6)), fill(inner)], name="centro"),
        group([sh(wave(OUTER_FRAMES, 6)), fill(outer)], name="cuerpo"),
    ]
    return comp("encender", op, sparks(op, 14, BRASA) + [
        layer("flama", shapes, op, p=PIVOT, a=PIVOT,
              s=scale_keys([(0, 96), (10, 84, EASE_IN), (20, 116, OUT_BACK), (30, 100)])),
        layer("halo", [group([ellipse(200, 205, 300), fill(color_keys((0, HALO_CENIZA), (18, HALO_FLAMA)))])],
              op, p=(200, 205), a=(200, 205), s=scale_keys([(0, 90), (20, 104), (30, 100)])),
    ])


def freezer_earned():
    """Cubo de hielo que cae, rebota y brilla."""
    op = 40
    return comp("congelador ganado", op, [
        sparkle(330, 110, 22, BLANCO, 22, 40, op, "destello1"),
        sparkle(95, 300, 12, HIELO_CLARO, 28, 40, op, "destello2"),
        layer("cubo", cube_group(size=170), op,
              p=pos_keys([(0, [200, -120], EASE_IN), (14, [200, 205], LINEAR), (20, [200, 186]), (26, [200, 205])]),
              a=(200, 205),
              r=an([(0, -18), (14, 4), (22, -2), (28, 0)]),
              s=an([(13, [100, 100, 100]), (15, [110, 88, 100]), (20, [96, 104, 100]), (26, [100, 100, 100])])),
        halo(HALO_HIELO, op, s=scale_keys([(0, 60), (16, 100, OUT_BACK)]), o=an([(0, 0), (14, 100)])),
    ])


def freezer_lost():
    """Cae el cubo y se parte: tope lleno."""
    op = 44
    half = lambda dx, rot, name: layer(
        name, cube_group(size=170), op,
        p=pos_keys([(0, [200, -120], EASE_IN), (14, [200, 205]), (22, [200, 205]), (40, [200 + dx, 260])]),
        a=(200, 205),
        r=an([(0, -18), (14, 0), (22, 0), (40, rot)]),
        o=an([(0, 100), (26, 100), (42, 0)]),
        s=an([(13, [100, 100, 100]), (16, [108, 90, 100]), (22, [100, 100, 100]), (40, [70, 70, 100])]),
    )
    crack = layer("grieta", [group([
        sh({"i": [[0, 0]] * 4, "o": [[0, 0]] * 4, "v": [[200, 125], [188, 175], [212, 220], [196, 285]], "c": False}),
        stroke(hexc("1E3446"), 7)])], op, o=an([(0, 0), (16, 0), (18, 100), (24, 100), (28, 0)]))
    return comp("congelador perdido", op, [
        crack,
        half(-70, -35, "mitad_izq"),
        half(70, 35, "mitad_der"),
        halo(HALO_CENIZA, op),
    ])


def freezer_spent():
    """El hielo envuelve la flama: la racha se salva."""
    op = 40
    outer = color_keys((0, FLAMA), (12, FLAMA), (24, HIELO_FLAMA))
    inner = color_keys((0, BRASA), (12, BRASA), (24, HIELO_CLARO))
    flame = layer("flama", [
        group([sh(INNER_FRAMES[0]), fill(inner)]),
        group([sh(OUTER_FRAMES[0]), fill(outer)]),
    ], op, p=an([(0, [200, 285, 0]), (24, [200, 248, 0])]), a=PIVOT,
        s=scale_keys([(0, 100), (12, 100), (24, 50)]))
    cube = layer("cubo", [
        group([rect(200, 205, 170, 170, 34), stroke(HIELO, 6)]),
        group([rect(200, 205, 170, 170, 34), fill(hexc("1E3446"))]),
    ], op, p=(200, 205), a=(200, 205),
        s=scale_keys([(0, 0), (8, 0), (22, 110, OUT_BACK), (30, 100)]), o=an([(0, 0), (8, 0), (14, 100)]))
    return comp("congelador gastado", op, [
        sparkle(300, 110, 16, HIELO_CLARO, 26, 40, op),
        flame,
        cube,
        halo(HALO_HIELO, op),
    ])


def streak_broken():
    """La flama pierde el color, se encoge y echa humo."""
    op = 48
    outer = color_keys((0, FLAMA), (8, FLAMA), (28, CENIZA))
    inner = color_keys((0, BRASA), (8, BRASA), (28, CENIZA_OSC))
    shapes = [
        group([sh(wave(INNER_FRAMES, 7)), fill(inner)]),
        group([sh(wave(OUTER_FRAMES, 7)), fill(outer)]),
    ]
    puff = lambda x, t0, name: layer(name, [group([
        sh({"i": [[0, 0], [6, -6], [-6, -6]], "o": [[6, 6], [-6, 6], [0, 0]],
            "v": [[x, 100], [x, 82], [x, 64]], "c": False}), stroke(HUMO, 6)])], op,
        p=pos_keys([(0, [x, 40]), (t0, [x, 40], LINEAR), (op, [x, -20])]), a=(x, 0),
        o=an([(0, 0), (t0, 0), (t0 + 8, 80), (op, 0)]))
    return comp("racha rota", op, [
        puff(192, 26, "humo1"),
        puff(212, 32, "humo2"),
        layer("flama", shapes, op, p=PIVOT, a=PIVOT, s=scale_keys([(0, 100), (10, 100), (30, 72)])),
        layer("halo", [group([ellipse(200, 205, 300), fill(color_keys((0, HALO_FLAMA), (28, HALO_CENIZA)))])],
              op, p=(200, 205), a=(200, 205), s=scale_keys([(0, 100), (30, 82)])),
    ])


def streak_restored():
    """El cubo se rompe hacia afuera y la flama vuelve a su color."""
    op = 40
    outer = color_keys((0, HIELO_FLAMA), (10, HIELO_FLAMA), (22, FLAMA))
    inner = color_keys((0, HIELO_CLARO), (10, HIELO_CLARO), (22, BRASA))
    flame = layer("flama", [
        group([sh(wave(INNER_FRAMES, 6)), fill(inner)]),
        group([sh(wave(OUTER_FRAMES, 6)), fill(outer)]),
    ], op, p=an([(0, [200, 248, 0]), (10, [200, 248, 0]), (24, [200, 285, 0])]), a=PIVOT,
        s=scale_keys([(0, 50), (10, 50), (24, 108, OUT_BACK), (32, 100)]))
    cube = layer("cubo", [
        group([rect(200, 205, 170, 170, 34), stroke(HIELO, 6)]),
        group([rect(200, 205, 170, 170, 34), fill(hexc("1E3446"))]),
    ], op, p=(200, 205), a=(200, 205),
        s=scale_keys([(0, 100), (6, 96), (16, 140)]), o=an([(0, 100), (8, 100), (16, 0)]))
    return comp("racha recuperada", op, sparks(op, 12, HIELO, n=6, radius=160, name="esquirla") + [
        flame,
        cube,
        layer("halo", [group([ellipse(200, 205, 300), fill(color_keys((0, HALO_HIELO), (22, HALO_FLAMA)))])],
              op, p=(200, 205), a=(200, 205)),
    ])


def error():
    op = 30
    tri = path_from([
        (50, 8),
        ((50, 8), (94, 86), (94, 86)),
        ((94, 86), (6, 86), (6, 86)),
        ((6, 86), (50, 8), (50, 8)),
    ], sx=1.8, sy=1.8, ox=110, oy=110)
    bar = rect(200, 228, 14, 60, 7)
    dot = ellipse(200, 282, 16)
    return comp("error", op, [
        layer("alerta", [
            group([bar, fill(BRASA)]),
            group([dot, fill(BRASA)]),
            group([sh(tri), stroke(BRASA, 14)]),
        ], op, p=(200, 230), a=(200, 230),
            r=an([(0, 0), (4, -8), (8, 7), (12, -4), (16, 0)]),
            s=scale_keys([(0, 80), (8, 104, OUT_BACK), (14, 100)])),
        halo(hexc("2B2114"), op),
    ])


ANIMS = {
    "tap_flame_lit": flame_lit,
    "tap_flame_out": flame_out,
    "tap_flame_complete": flame_complete,
    "tap_flame_frozen": flame_frozen,
    "tap_flame_none": flame_none,
    "tap_ignite": ignite,
    "tap_freezer_earned": freezer_earned,
    "tap_freezer_lost": freezer_lost,
    "tap_freezer_spent": freezer_spent,
    "tap_streak_broken": streak_broken,
    "tap_streak_restored": streak_restored,
    "tap_error": error,
}


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else "app/src/main/res/raw"
    os.makedirs(out, exist_ok=True)
    for name, fn in ANIMS.items():
        with open(os.path.join(out, name + ".json"), "w") as f:
            json.dump(fn(), f, separators=(",", ":"))
    print(f"{len(ANIMS)} animaciones en {out}")


if __name__ == "__main__":
    main()
