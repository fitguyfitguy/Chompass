#!/usr/bin/env python3
"""Build a compact Swiss Food Composition Database SQLite index for Chompass.

Downloads the four localized CSVs published by the Swiss federal authorities
(naehrwertdaten.ch) via the pinned mirror bundle used by the open-source Food You
project (the same per-100g dataset), normalizes nutrients to Chompass units, and
writes a compact multi-language index:

  android/app/src/main/assets/swiss/swiss_foods.sqlite
  android/app/src/main/assets/swiss/swiss_foods.manifest.json

The four CSVs (en / de / fr / it) contain the same foods but are NOT row-aligned
(each file is sorted in its own language), and carry no shared ID. Each language
file is therefore indexed as its own set of rows tagged with a `lang`, matching
how the source publisher ships them. The app ranks hits for the device language
first and falls back to other languages.

Usage (from repo root):
  uv run --with openpyxl python scripts/build_swiss_food_index.py

The Food You mirror carries no vitamin A, omega-3 or vitamin K (those columns
are empty on every row), so the builder merges the official `Vitamin A
activity, RAE (µg)` column and the omega-3 fatty acids (alpha-linolenic acid,
EPA and DHA, g) from the published XLSX (v7.1, naehrwertdaten.ch downloads) by
food name, per language. The official database publishes no vitamin K column,
so `vitamin_k` stays empty. The mirror stays the base for every other nutrient.

Raw downloads land under build/swiss-sfdc/ (gitignored). Source: Federal
authorities of the Swiss Confederation, https://naehrwertdaten.ch — see the
bundled COPYRIGHT in ASSET_CREDITS.md. Per-100g values; minerals/vitamins are
stored as grams per 100 g in the CSV and converted here.
"""

from __future__ import annotations

import argparse
import csv
import io
import sqlite3
import unicodedata
from pathlib import Path
from urllib.request import urlretrieve

from _food_index_common import (
    create_schema,
    rebuild_fts,
    set_meta,
    tokenize,
    write_manifest,
)

REPO = Path(__file__).resolve().parents[1]
OUT_DIR = REPO / "android" / "app" / "src" / "main" / "assets" / "swiss"
CACHE_DIR = REPO / "build" / "swiss-sfdc"

DATASET_VERSION = "swiss-sfdc-2026-12"
SOURCE_LABEL = "Swiss Food Composition Database (naehrwertdaten.ch)"
VITAMIN_A_SOURCE = "naehrwertdaten.ch XLSX v7.1 (2026-07), Vitamin A activity RAE"
OMEGA3_SOURCE = (
    "naehrwertdaten.ch XLSX v7.1 (2026-07), omega-3 = sum of published "
    "ALA/EPA/DHA components (g); DPA not published"
)

# Official XLSX downloads (one per language). The Food You mirror drops the
# vitamin A and omega-3 columns, so the official file supplies them, matched by
# food name.
OFFICIAL_FILES = {
    "en": "https://naehrwertdaten.ch/wp-content/uploads/2026/07/Swiss_food_composition_database.xlsx",
    "de": "https://naehrwertdaten.ch/wp-content/uploads/2026/07/Schweizer_Nahrwertdatenbank.xlsx",
    "fr": "https://naehrwertdaten.ch/wp-content/uploads/2026/07/Base_de_donnees_suisse_des_valeurs_nutritives.xlsx",
    "it": "https://naehrwertdaten.ch/wp-content/uploads/2026/07/Banca_dati_svizzera_dei_valori_nutritivi.xlsx",
}

# Food You bundles the four per-100g CSVs published by the Swiss federal
# authorities. Keep the mirror URL pinned; the CSV schema is the official one.
FOOD_YOU_BASE = (
    "https://raw.githubusercontent.com/maksimowiczm/FoodYou/main/app/src/"
    "commonMain/composeResources/files/swiss-food-composition-database"
)
FILES = {
    "en": "data.csv",
    "de": "data-de-DE.csv",
    "fr": "data-fr-FR.csv",
    "it": "data-it-IT.csv",
}

# CSV column (per 100 g) -> (Chompass column, conversion to Chompass unit).
# Gram-based columns here are grams per 100 g in the CSV; mg/µg columns carry
# their explicit "_milli"/"_micro" suffix in the CSV header.
NUTRIENT_MAP = {
    "calories": ("energy", 1.0),
    "protein": ("proteins", 1.0),
    "carbs": ("carbohydrates", 1.0),
    "fat": ("fats", 1.0),
    "fiber": ("dietary_fiber", 1.0),
    "sugar": ("sugars", 1.0),
    "saturated_fat": ("saturated_fats", 1.0),
    "monounsaturated_fat": ("monounsaturated_fats", 1.0),
    "polyunsaturated_fat": ("polyunsaturated_fats", 1.0),
    "cholesterol": ("cholesterol", 1000.0),  # g -> mg
    "omega3": ("omega3", 1.0),
    "sodium": ("sodium", 1000.0),  # g -> mg
    "potassium": ("potassium", 1000.0),  # g -> mg
    "calcium": ("calcium", 1000.0),  # g -> mg
    "iron": ("iron", 1000.0),  # g -> mg
    "magnesium": ("magnesium", 1000.0),  # g -> mg
    "zinc": ("zinc", 1000.0),  # g -> mg
    "vitamin_a": ("vitamin_a", 1_000_000.0),  # g -> µg
    "vitamin_c": ("vitamin_c", 1000.0),  # g -> mg
    "vitamin_d": ("vitamin_d", 1_000_000.0),  # g -> µg
    "vitamin_b12": ("vitamin_b12", 1_000_000.0),  # g -> µg
    "vitamin_e": ("vitamin_e", 1000.0),  # g -> mg
    "vitamin_k": ("vitamin_k_micro", 1.0),  # already µg
    "folate": ("vitamin_b9", 1_000_000.0),  # g -> µg
}

NUTRIENT_COLUMNS = list(NUTRIENT_MAP.keys())
# Columns the mirror leaves empty and the official XLSX supplies by food name.
OFFICIAL_COLUMNS = ("vitamin_a", "omega3")
LANGS = ["en", "de", "fr", "it"]


def parse_float(value: str | None) -> float | None:
    if value is None or value.strip() == "":
        return None
    try:
        return float(value)
    except ValueError:
        return None


def fetch_csvs(cache_dir: Path, out: list[tuple[str, Path]]) -> list[tuple[str, Path]]:
    """Download missing CSVs; return (lang, path) pairs in place."""
    cache_dir.mkdir(parents=True, exist_ok=True)
    ready = []
    for lang, fname in FILES.items():
        path = cache_dir / fname
        if not path.exists() or path.stat().st_size == 0:
            url = f"{FOOD_YOU_BASE}/{fname}"
            print(f"  downloading {lang} <- {url}")
            urlretrieve(url, path)  # noqa: S310 (pinned https mirror)
        ready.append((lang, path))
    if not (cache_dir / "COPYRIGHT").exists():
        urlretrieve(f"{FOOD_YOU_BASE}/COPYRIGHT", cache_dir / "COPYRIGHT")
    return ready


def load_lang_rows(path: Path) -> list[dict[str, str]]:
    with path.open("r", encoding="utf-8", newline="") as fh:
        raw = fh.read()
        # The CSV uses a bare newline inside some quoted names; csv handles it
        # only if the file is read as text with newline="".
        fh2 = io.StringIO(raw, newline="")
        return list(csv.DictReader(fh2))


def _norm_name(value: str) -> str:
    return " ".join(value.replace("\u00a0", " ").split()).casefold()


def _fold_header(value: str) -> str:
    """Lowercase and strip accents so localized headers match one keyword."""
    decomposed = unicodedata.normalize("NFKD", value)
    return "".join(ch for ch in decomposed if not unicodedata.combining(ch)).casefold()


def _header_index(header: tuple, *keywords: str) -> int | None:
    for i, cell in enumerate(header):
        if isinstance(cell, str) and all(k in _fold_header(cell) for k in keywords):
            return i
    return None


def _as_float(value: object) -> float | None:
    if value is None or value == "":
        return None
    try:
        return float(value)
    except (TypeError, ValueError):
        return None


def load_official_nutrients(lang: str, cache_dir: Path) -> dict[str, dict[str, float]]:
    """Normalized food name -> official nutrient values (per 100 g).

    The mirror CSVs leave `vitamin_a`, `omega3` and `vitamin_k_micro` empty on
    every row. The official XLSX supplies vitamin A activity RAE (µg) and the
    omega-3 fatty acids ALA, EPA and DHA (g); it publishes no vitamin K column.
    Names match the mirror files because both descend from the same federal
    dataset.
    """
    try:
        import openpyxl
    except ImportError as exc:  # pragma: no cover
        raise SystemExit(
            "openpyxl is required: "
            "uv run --with openpyxl python scripts/build_swiss_food_index.py"
        ) from exc

    cache_dir.mkdir(parents=True, exist_ok=True)
    path = cache_dir / f"official-{lang}.xlsx"
    if not path.exists() or path.stat().st_size == 0:
        print(f"  downloading official {lang} <- {OFFICIAL_FILES[lang]}")
        urlretrieve(OFFICIAL_FILES[lang], path)  # noqa: S310 (pinned https source)

    wb = openpyxl.load_workbook(path, read_only=True, data_only=True)
    try:
        ws = wb[wb.sheetnames[0]]
        header = next(ws.iter_rows(min_row=3, max_row=3, values_only=True))
        va_idx = _header_index(header, "rae", "itamin")
        ala_idx = _header_index(header, "linolen")
        epa_idx = _header_index(header, "eicosapenta", "epa")
        dha_idx = _header_index(header, "docosa", "dha")
        missing = [
            label
            for label, idx in (
                ("vitamin A RAE", va_idx),
                ("alpha-linolenic acid", ala_idx),
                ("EPA", epa_idx),
                ("DHA", dha_idx),
            )
            if idx is None
        ]
        if missing:
            raise SystemExit(
                f"official {lang} XLSX: missing header(s) on row 3: {', '.join(missing)}"
            )
        out: dict[str, dict[str, float]] = {}
        for row in ws.iter_rows(min_row=4, values_only=True):
            if not row or row[3] in (None, ""):
                continue
            values = out.setdefault(_norm_name(str(row[3])), {})
            vitamin_a = _as_float(row[va_idx])
            if vitamin_a is not None:
                values.setdefault("vitamin_a", vitamin_a)
            # Total omega-3 sums whichever published components are numeric;
            # a row with none of them stays empty rather than reporting 0.
            omega3 = [_as_float(row[i]) for i in (ala_idx, epa_idx, dha_idx)]
            if any(v is not None for v in omega3):
                values.setdefault("omega3", sum(v for v in omega3 if v is not None))
    finally:
        wb.close()
    va_rows = sum(1 for v in out.values() if "vitamin_a" in v)
    o3_rows = sum(1 for v in out.values() if "omega3" in v)
    print(f"  official {lang}: {va_rows} vitamin A rows, {o3_rows} omega-3 rows")
    return out


def build(db_path: Path, cache_dir: Path) -> int:
    db_path.parent.mkdir(parents=True, exist_ok=True)
    if db_path.exists():
        db_path.unlink()

    lang_paths = fetch_csvs(cache_dir, [])
    lang_rows = {lang: load_lang_rows(path) for lang, path in lang_paths}
    official = {lang: load_official_nutrients(lang, cache_dir) for lang in LANGS}
    counts = {lang: len(rows) for lang, rows in lang_rows.items()}
    if len(set(counts.values())) != 1:
        raise SystemExit(f"CSV row counts differ across languages: {counts}")
    n = counts["en"]

    headers = set(lang_rows["en"][0].keys()) if n else set()
    expected = {"name", "energy", "proteins", "carbohydrates", "fats"}
    if not expected.issubset(headers):
        raise SystemExit(f"Unexpected CSV headers: {sorted(headers)[:10]} …")

    conn = sqlite3.connect(db_path)
    # Rebuilt-from-scratch output: no crash-recovery pragmas needed.
    conn.execute("PRAGMA journal_mode=OFF")
    conn.execute("PRAGMA synchronous=OFF")
    try:
        create_schema(
            conn,
            nutrient_columns=NUTRIENT_COLUMNS,
            fixed_columns=[
                "id INTEGER PRIMARY KEY",
                "lang TEXT NOT NULL",
                "name TEXT NOT NULL",
                "tokens TEXT NOT NULL",
            ],
            fts_columns=["name", "tokens"],
            fts_rowid="id",
            extra_statements=[
                # Indexes created after the bulk insert below.
            ],
        )
        food_id = 0
        hits = {col: {lang: 0 for lang in LANGS} for col in OFFICIAL_COLUMNS}
        rows_out: list[tuple] = []
        for lang in LANGS:
            for row in lang_rows[lang]:
                values: list = [food_id, lang, row["name"], tokenize(row["name"])]
                official_row = official[lang].get(_norm_name(row["name"])) or {}
                for col in NUTRIENT_COLUMNS:
                    if col in OFFICIAL_COLUMNS:
                        value = official_row.get(col)
                        if value is not None:
                            hits[col][lang] += 1
                        values.append(value)
                        continue
                    src, mult = NUTRIENT_MAP[col]
                    value = parse_float(row.get(src))
                    values.append(value * mult if value is not None else None)
                rows_out.append(tuple(values))
                food_id += 1
        cols = ["id", "lang", "name", "tokens", *NUTRIENT_COLUMNS]
        placeholders = ",".join("?" for _ in cols)
        conn.executemany(
            f"INSERT OR REPLACE INTO foods ({','.join(cols)}) VALUES ({placeholders})",
            rows_out,
        )
        conn.execute("CREATE INDEX foods_name_idx ON foods(name)")
        conn.execute("CREATE INDEX foods_lang_idx ON foods(lang)")
        rebuild_fts(conn)
        set_meta(conn, "dataset_version", DATASET_VERSION)
        set_meta(conn, "source", SOURCE_LABEL)
        set_meta(conn, "vitamin_a_source", VITAMIN_A_SOURCE)
        set_meta(conn, "omega3_source", OMEGA3_SOURCE)
        set_meta(conn, "langs", ",".join(LANGS))
        conn.commit()
    finally:
        conn.close()
    for col, minimum in (("vitamin_a", 0.9), ("omega3", 0.8)):
        print(f"  {col} merged: " + ", ".join(f"{k} {v}/{n}" for k, v in hits[col].items()))
        for lang, count in hits[col].items():
            if count < minimum * n:
                raise SystemExit(
                    f"{col} merge too thin for {lang}: {count}/{n} "
                    "(official names drifted from the mirror?)"
                )
    return food_id


def main() -> None:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--out-dir", type=Path, default=OUT_DIR)
    parser.add_argument("--cache-dir", type=Path, default=CACHE_DIR)
    args = parser.parse_args()
    out_dir = args.out_dir
    cache_dir = args.cache_dir

    print(f"Building {DATASET_VERSION} from {len(FILES)} CSVs into {out_dir}")
    db_path = out_dir / "swiss_foods.sqlite"
    count = build(db_path, cache_dir)
    manifest = write_manifest(
        db_path,
        {
            "dataset_version": DATASET_VERSION,
            "food_count": count,
            "langs": LANGS,
            "source": SOURCE_LABEL,
            "vitamin_a_source": VITAMIN_A_SOURCE,
            "omega3_source": OMEGA3_SOURCE,
        },
    )
    print(f"  wrote {db_path} ({db_path.stat().st_size} bytes, {count} foods)")
    print(f"  wrote {manifest}")


if __name__ == "__main__":
    main()
