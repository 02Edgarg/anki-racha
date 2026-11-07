#!/usr/bin/env python3
"""
Genera los respaldos de muestra de las pruebas del importador (Fase 5).

    pip install zstandard
    python3 tools/gen_sample_backup.py app/src/test/resources/importer

Zona America/Mexico_City (UTC-6 todo el año desde 2022), hora de corte 4:00.
"Hoy" en las pruebas = 2026-10-20 a mediodía.

Historial (mazo 100 = Japonés, 200 = Inglés, 300 = filtrado con tarjetas de 100):

    2026-09-01 … 09-12  estudio (12 días: racha más larga)
    2026-09-13          solo "Establecer fecha" (ease 0): no cuenta
    2026-10-09          solo ease 0: no cuenta
    2026-10-10, 10-11   Japonés
    2026-10-12          solo una tarjeta ya borrada (no está en `cards`)
    2026-10-13          solo Inglés
    2026-10-14          un repaso el 15 a las 2:30 (antes del corte: cuenta para el 14)
    2026-10-15 … 10-19  Japonés; el 16 solo por el mazo filtrado (odid = 100)
    2026-10-21          un repaso con fecha futura (reloj adelantado): se ignora

Con "Todos": 22 días hasta hoy, racha actual 10 (10-10 … 10-19), más larga 12.
Solo Japonés: 20 días, racha actual 6 (10-14 … 10-19), más larga 12.

Archivos:
    muestra.colpkg            formato actual: meta + collection.anki21b (zstd, 2 cuadros,
                              encabezado WAL como el de AnkiDroid) + collection.anki2 vacío
    muestra-legacy.apkg       collection.anki21 sin comprimir, esquema 11 (rollover en col.conf)
    sin-programacion.colpkg   colección sin repasos
    no-es-respaldo.zip        ZIP sin colección
"""
import datetime as dt
import json
import os
import sqlite3
import sys
import tempfile
import zipfile

import zstandard

TZ = dt.timezone(dt.timedelta(hours=-6))

CARDS = {  # id → (did, odid)
    1: (100, 0), 2: (100, 0), 3: (100, 0),
    20: (200, 0),
    30: (300, 100),
}
DELETED_CARD = 999


def ms(y, m, d, h=12, mi=0):
    return int(dt.datetime(y, m, d, h, mi, tzinfo=TZ).timestamp() * 1000)


def reviews():
    rows = []  # (id_ms, cid, ease)

    def add(t, cid, ease=3):
        while any(r[0] == t for r in rows):
            t += 1
        rows.append((t, cid, ease))

    for day in range(1, 13):
        base = ms(2026, 9, day, 10)
        for i, cid in enumerate([1, 2, 3, 1]):  # 4 repasos, 3 tarjetas
            add(base + i * 60_000, cid)
    add(ms(2026, 9, 13), 1, ease=0)
    add(ms(2026, 10, 9), 2, ease=0)
    add(ms(2026, 10, 10), 1)
    add(ms(2026, 10, 11), 2)
    add(ms(2026, 10, 12), DELETED_CARD)
    add(ms(2026, 10, 13), 20)
    add(ms(2026, 10, 15, 2, 30), 3)  # día de Anki 10-14
    add(ms(2026, 10, 15), 1)
    add(ms(2026, 10, 16), 30)
    add(ms(2026, 10, 17), 2)
    add(ms(2026, 10, 18), 3)
    add(ms(2026, 10, 19, 23, 50), 1)
    add(ms(2026, 10, 20, 3, 59), 2)  # todavía 10-19
    add(ms(2026, 10, 21), 1)  # futuro
    return sorted(rows)


REVLOG_SQL = """CREATE TABLE revlog (
    id integer primary key, cid integer not null, usn integer not null,
    ease integer not null, ivl integer not null, lastIvl integer not null,
    factor integer not null, time integer not null, type integer not null)"""

CARDS_SQL = """CREATE TABLE cards (
    id integer primary key, nid integer not null, did integer not null, ord integer not null,
    mod integer not null, usn integer not null, type integer not null, queue integer not null,
    due integer not null, ivl integer not null, factor integer not null, reps integer not null,
    lapses integer not null, left integer not null, odue integer not null, odid integer not null,
    flags integer not null, data text not null)"""

COL_SQL = """CREATE TABLE col (
    id integer primary key, crt integer not null, mod integer not null, scm integer not null,
    ver integer not null, dty integer not null, usn integer not null, ls integer not null,
    conf text not null, models text not null, decks text not null, dconf text not null,
    tags text not null)"""


def build_db(path, schema, with_reviews=True, wal=False):
    db = sqlite3.connect(path)
    db.execute(COL_SQL)
    db.execute(CARDS_SQL)
    db.execute(REVLOG_SQL)
    conf = {"rollover": 4, "collapseTime": 1200} if schema == 11 else {}
    db.execute("INSERT INTO col VALUES (1, 1660000000, 0, 0, ?, 0, 0, 0, ?, '{}', '{}', '{}', '{}')",
               (schema, json.dumps(conf)))
    if schema == 18:
        db.execute("CREATE TABLE config (KEY text NOT NULL PRIMARY KEY, usn integer NOT NULL, "
                   "mtime_secs integer NOT NULL, val blob NOT NULL) without rowid")
        db.execute("INSERT INTO config VALUES ('rollover', 0, 0, ?)", (b"4",))
        db.execute("INSERT INTO config VALUES ('creationOffset', 0, 0, ?)", (b"360",))
    for cid, (did, odid) in CARDS.items():
        db.execute("INSERT INTO cards VALUES (?, ?, ?, 0, 0, 0, 2, 2, 0, 1, 2500, 1, 0, 0, 0, ?, 0, '')",
                   (cid, cid, did, odid))
    if with_reviews:
        for rid, cid, ease in reviews():
            db.execute("INSERT INTO revlog VALUES (?, ?, 0, ?, 1, 0, 2500, 5000, 1)", (rid, cid, ease))
    db.commit()
    if wal:
        db.execute("PRAGMA journal_mode=WAL")
        db.execute("PRAGMA wal_checkpoint(TRUNCATE)")
    db.close()
    with open(path, "rb") as f:
        return f.read()


def legacy_dummy(tmp):
    """La base vieja que Anki agrega a los respaldos nuevos: sin repasos."""
    return build_db(os.path.join(tmp, "dummy.anki2"), 11, with_reviews=False)


def zstd_two_frames(data):
    c = zstandard.ZstdCompressor(level=3)
    half = len(data) // 2
    return c.compress(data[:half]) + c.compress(data[half:])


def write_zip(path, entries):
    with zipfile.ZipFile(path, "w", zipfile.ZIP_STORED) as z:
        for name, data in entries:
            z.writestr(name, data)


def main(out):
    os.makedirs(out, exist_ok=True)
    with tempfile.TemporaryDirectory() as tmp:
        modern = build_db(os.path.join(tmp, "c18.db"), 18, wal=True)
        assert modern[18] == 2 and modern[19] == 2, "se esperaba encabezado WAL"
        dummy = legacy_dummy(tmp)
        media = zstandard.ZstdCompressor().compress(b"")
        write_zip(os.path.join(out, "muestra.colpkg"), [
            ("meta", bytes([0x08, 0x03])),
            ("collection.anki21b", zstd_two_frames(modern)),
            ("collection.anki2", dummy),
            ("media", media),
        ])

        legacy = build_db(os.path.join(tmp, "c11.db"), 11)
        with zipfile.ZipFile(os.path.join(out, "muestra-legacy.apkg"), "w", zipfile.ZIP_DEFLATED) as z:
            z.writestr("collection.anki21", legacy)
            z.writestr("collection.anki2", dummy)
            z.writestr("media", "{}")

        empty = build_db(os.path.join(tmp, "e18.db"), 18, with_reviews=False)
        write_zip(os.path.join(out, "sin-programacion.colpkg"), [
            ("meta", bytes([0x08, 0x03])),
            ("collection.anki21b", zstandard.ZstdCompressor().compress(empty)),
        ])

        write_zip(os.path.join(out, "no-es-respaldo.zip"), [("notas.txt", b"hola")])
    print("Listo:", sorted(os.listdir(out)))


if __name__ == "__main__":
    main(sys.argv[1] if len(sys.argv) > 1 else "app/src/test/resources/importer")
