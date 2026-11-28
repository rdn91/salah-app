#!/usr/bin/env python3
"""Builds the Quran data bundled with the app from openly licensed sources.

    python3 tools/build_data.py

Downloads the Tanzil Uthmani text, the Pickthall translation and Tanzil's metadata, then writes
  app/src/main/assets/quran.db        chapters, juz, ayahs and the Tanzil license notice
  app/src/main/assets/lock_duas.json  Quranic du'as shown on the prayer block screen
The Quran text is stored verbatim, as Tanzil's terms require. Standard library only.
"""
import json
import os
import sqlite3
import urllib.request
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
ASSETS = os.path.join(ROOT, "app", "src", "main", "assets")
UA = {"User-Agent": "Salah-FOSS build script"}
SOURCES = {
    "text": "https://tanzil.net/pub/download/index.php?quranType=uthmani&outType=txt-2&marks=true&sajdah=true&tatweel=true&agree=true",
    "translation": "https://tanzil.net/trans/?transID=en.pickthall&type=txt-2",
    "metadata": "https://tanzil.net/res/text/metadata/quran-data.xml",
}

# Du'as that are whole ayahs, so the text stays verbatim: (surah, ayah).
DUAS = [
    (1, 6), (2, 127), (2, 128), (2, 201), (2, 250), (3, 8), (3, 147), (3, 193), (3, 194), (7, 23),
    (14, 40), (14, 41), (17, 80), (20, 25), (21, 87), (23, 29), (23, 118), (25, 74), (26, 83), (28, 24),
    (60, 5), (71, 28),
]


def fetch(url: str) -> str:
    with urllib.request.urlopen(urllib.request.Request(url, headers=UA), timeout=60) as r:
        return r.read().decode("utf-8")


def parse_lines(raw: str):
    """'sura|aya|text' lines, plus the '#' comment block that holds the license notice."""
    rows, notice = {}, []
    for line in raw.splitlines():
        if line.startswith("#"):
            notice.append(line)
        elif line.count("|") >= 2:
            s, a, t = line.split("|", 2)
            rows[(int(s), int(a))] = t
    return rows, "\n".join(notice)


def main():
    text, text_notice = parse_lines(fetch(SOURCES["text"]))
    trans, trans_notice = parse_lines(fetch(SOURCES["translation"]))
    meta = ET.fromstring(fetch(SOURCES["metadata"]))
    suras = [s.attrib for s in meta.find("suras")]
    juz = [j.attrib for j in meta.find("juzs")]
    assert len(text) == 6236 and len(trans) == 6236 and len(suras) == 114 and len(juz) == 30, "unexpected source size"
    assert set(text) == set(trans), "text and translation disagree on ayah numbering"

    db_path = os.path.join(ASSETS, "quran.db")
    if os.path.exists(db_path):
        os.remove(db_path)
    db = sqlite3.connect(db_path)
    db.executescript("""
        CREATE TABLE chapters(id INTEGER PRIMARY KEY, name_ar TEXT, name_en TEXT, revelation TEXT, verses INTEGER);
        CREATE TABLE juz(n INTEGER PRIMARY KEY, surah INTEGER, ayah INTEGER);
        CREATE TABLE ayahs(surah INTEGER, ayah INTEGER, text TEXT, translation TEXT, PRIMARY KEY(surah, ayah));
        CREATE TABLE license(source TEXT, notice TEXT);
    """)
    db.executemany("INSERT INTO chapters VALUES(?,?,?,?,?)",
                   [(int(s["index"]), s["name"], s["tname"], s["type"], int(s["ayas"])) for s in suras])
    db.executemany("INSERT INTO juz VALUES(?,?,?)", [(int(j["index"]), int(j["sura"]), int(j["aya"])) for j in juz])
    db.executemany("INSERT INTO ayahs VALUES(?,?,?,?)", [(s, a, text[(s, a)], trans[(s, a)]) for (s, a) in sorted(text)])
    db.executemany("INSERT INTO license VALUES(?,?)", [
        ("Quran text: Tanzil Project, https://tanzil.net", text_notice),
        ("Translation: M. M. Pickthall (1930), via Tanzil, https://tanzil.net", trans_notice),
        ("Metadata: Tanzil Project, https://tanzil.net (CC BY)", meta.attrib.get("copyright", "")),
    ])
    db.commit()
    db.execute("VACUUM")
    db.close()

    names = {int(s["index"]): s["name"] for s in suras}
    duas = [{
        "id": i + 1,
        "arabic": text[(s, a)],
        "transliteration": "",
        "translation": {"en": trans[(s, a)], "ar": ""},
        "source": {"en": f"Quran {s}:{a}", "ar": f"{names[s]} {a}"},
    } for i, (s, a) in enumerate(DUAS)]
    with open(os.path.join(ASSETS, "lock_duas.json"), "w", encoding="utf-8") as f:
        json.dump({"duas": duas}, f, ensure_ascii=False, indent=1)
    print(f"quran.db: {len(text)} ayahs, {len(suras)} surahs, {len(juz)} juz; lock_duas.json: {len(duas)} du'as")


if __name__ == "__main__":
    main()
