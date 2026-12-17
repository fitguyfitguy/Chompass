#!/usr/bin/env python3
"""Self-tests for the repo gates.

Each case copies a gate plus its inputs into a scratch directory, requires the
gate to pass there (positive control), then mutates one input and requires the
gate to fail with the expected message. A gate that silently stops checking
something fails its own self-test.

Run from the repo root:
    uv run --with jsonschema python scripts/gate_selftests.py

Exit 0 = every case passed, 1 = at least one FAIL line.
"""
from __future__ import annotations

import json
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]


def copy_inputs(tmp: Path, rels: list[str]) -> None:
    for rel in rels:
        src = ROOT / rel
        dst = tmp / rel
        dst.parent.mkdir(parents=True, exist_ok=True)
        if src.is_dir():
            shutil.copytree(src, dst)
        else:
            shutil.copy2(src, dst)


def run_gate(tmp: Path, gate: str, args: list[str], shell: bool) -> subprocess.CompletedProcess[str]:
    script = tmp / "scripts" / gate
    cmd = ["bash", str(script), *args] if shell else [sys.executable, str(script), *args]
    return subprocess.run(cmd, cwd=tmp, capture_output=True, text=True)


# --- mutations -------------------------------------------------------------


def mutate_contract_version(tmp: Path) -> None:
    p = tmp / "testdata/parity/diary-sample.json"
    doc = json.loads(p.read_text(encoding="utf-8"))
    doc["export"]["format_version"] = "0.0"
    p.write_text(json.dumps(doc, indent=2) + "\n", encoding="utf-8")


def mutate_matrix_status(tmp: Path) -> None:
    p = tmp / "docs/PARITY.md"
    lines = p.read_text(encoding="utf-8").splitlines()
    for i, line in enumerate(lines):
        if not line.startswith("|"):
            continue
        cells = line.split("|")
        if len(cells) < 4:
            continue
        if cells[2].strip() in {"shared", "android-only", "pwa-only"}:
            cells[2] = " shard "
            lines[i] = "|".join(cells)
            p.write_text("\n".join(lines) + "\n", encoding="utf-8")
            return
    raise RuntimeError("no matrix row with a known status")


def mutate_locale_fallback(tmp: Path) -> None:
    p = tmp / "testdata/parity/locales.json"
    doc = json.loads(p.read_text(encoding="utf-8"))
    doc["fallbackLocale"] = "de"
    p.write_text(json.dumps(doc, indent=2) + "\n", encoding="utf-8")


def mutate_hardcoded_string(tmp: Path) -> None:
    p = tmp / "android/app/src/main/java/app/chompass/ui/Probe.kt"
    p.write_text(
        'package app.chompass.ui\n\nfun Probe() {\n    Text(text = "Hardcoded probe sentence")\n}\n',
        encoding="utf-8",
    )


def mutate_placeholder(tmp: Path) -> None:
    p = tmp / "android/app/src/main/res/values-de/strings.xml"
    text = p.read_text(encoding="utf-8")
    if "%1$d angezeigt" not in text:
        raise RuntimeError("values-de placeholder not found")
    p.write_text(text.replace("%1$d angezeigt", "angezeigt"), encoding="utf-8")


def mutate_fdroid_version(tmp: Path) -> None:
    p = tmp / "docs/fdroid/app.chompass.yml"
    text = p.read_text(encoding="utf-8")
    new = re.sub(r"(?m)^CurrentVersion: .*$", "CurrentVersion: 0.0.0", text, count=1)
    if new == text:
        raise RuntimeError("CurrentVersion line not found")
    p.write_text(new, encoding="utf-8")


def mutate_missing_brand_file(tmp: Path) -> None:
    (tmp / "website/layouts/partials/mark.html").unlink()


def mutate_fdroid_pin_pending(tmp: Path) -> None:
    p = tmp / "docs/fdroid/app.chompass.yml"
    text = p.read_text(encoding="utf-8")
    new = re.sub(r"(?m)^    commit: .*$", "    commit: PENDING", text, count=1)
    if new == text:
        raise RuntimeError("Builds commit line not found")
    p.write_text(new, encoding="utf-8")


def mutate_uncredited_pr(tmp: Path) -> None:
    p = tmp / "docs/CHANGELOG.md"
    gradle = (tmp / "android/app/build.gradle.kts").read_text(encoding="utf-8")
    match = re.search(r'versionName = "([^"]+)"', gradle)
    if not match:
        raise RuntimeError("no versionName to probe")
    header = f"## [{match.group(1)}]"
    text = p.read_text(encoding="utf-8")
    start = text.find(header)
    if start == -1:
        raise RuntimeError(f"no {header} section to probe")
    line_end = text.find("\n", start)
    if line_end == -1:
        raise RuntimeError(f"no newline after {header}")
    probe = (
        "\n- **Probe entry** (Android): links a pull request with no credit. "
        "Follows Codeberg [#999](https://codeberg.org/fitguy/Chompass/pulls/999)\n"
    )
    p.write_text(text[: line_end + 1] + probe + text[line_end + 1 :], encoding="utf-8")


def mutate_missing_changelog_txt(tmp: Path) -> None:
    for p in (tmp / "metadata/en-US/changelogs").glob("*.txt"):
        p.unlink()


ANDROID_STRINGS_INPUTS = [
    "android/app/src/main/res",
    "testdata/parity/locales.json",
    "testdata/parity/copy_exemptions.json",
    "testdata/parity/compact_strings.json",
]

RELEASE_METADATA_INPUTS = [
    *ANDROID_STRINGS_INPUTS,
    "scripts/check_android_strings.py",
    "scripts/changelog_credits.sh",
    "android/app/build.gradle.kts",
    "docs/CHANGELOG.md",
    "docs/fdroid/app.chompass.yml",
    "metadata/app.chompass.yml",
    "metadata/en-US/changelogs",
    "website/hugo.toml",
]

CASES: list[dict] = [
    {
        "gate": "validate_parity_contracts.py",
        "args": [],
        "inputs": [
            "contracts",
            "testdata/parity",
            "android/app/src/main/assets/provider_directory.json",
        ],
        "mutate": mutate_contract_version,
        "expect": "FAIL testdata/parity/diary-sample.json",
        "shell": False,
    },
    {
        "gate": "check_parity_matrix.py",
        "args": [],
        "inputs": ["docs/PARITY.md"],
        "mutate": mutate_matrix_status,
        "expect": "unknown Status",
        "shell": False,
    },
    {
        "gate": "check_locales_contract.py",
        "args": [],
        "inputs": [
            "testdata/parity/locales.json",
            "web/app/src/lib/i18n/locales.js",
            "android/app/src/main/res",
        ],
        "mutate": mutate_locale_fallback,
        "expect": "fallback must be en",
        "shell": False,
    },
    {
        "gate": "check_hardcoded_strings.py",
        "args": [],
        "inputs": ["android/app/src/main/java"],
        "mutate": mutate_hardcoded_string,
        "expect": "Hardcoded user-facing strings",
        "shell": False,
    },
    {
        "gate": "check_android_strings.py",
        "args": ["--strict-compact"],
        "inputs": ANDROID_STRINGS_INPUTS,
        "mutate": mutate_placeholder,
        "expect": "placeholder mismatch",
        "shell": False,
    },
    {
        "gate": "check_release_metadata.sh",
        "args": [],
        "inputs": RELEASE_METADATA_INPUTS,
        "mutate": mutate_fdroid_version,
        "expect": "fdroid metadata CurrentVersion",
        "shell": True,
    },
    {
        "gate": "check_release_metadata.sh",
        "args": [],
        "inputs": RELEASE_METADATA_INPUTS,
        "mutate": mutate_fdroid_pin_pending,
        "expect": "no pinned commit",
        "shell": True,
    },
    {
        "gate": "check_release_metadata.sh",
        "args": [],
        "inputs": RELEASE_METADATA_INPUTS,
        "mutate": mutate_missing_changelog_txt,
        "expect": "is missing",
        "shell": True,
    },
    {
        "gate": "changelog_credits.sh",
        "args": ["--check"],
        "inputs": [
            "scripts/changelog_credits.sh",
            "android/app/build.gradle.kts",
            "docs/CHANGELOG.md",
        ],
        "mutate": mutate_uncredited_pr,
        "expect": "without a contributor credit",
        "shell": True,
    },
    {
        "gate": "check_brand_tokens.py",
        "args": [],
        "inputs": [
            "android/app/src/main/java/app/chompass/ui/theme/BrandPalette.kt",
            "android/app/src/main/java/app/chompass/ui/components/ChompassMark.kt",
            "web/app/css/main.css",
            "web/app/index.html",
            "website/assets/css/main.css",
            "website/layouts/partials/mark.html",
        ],
        "mutate": mutate_missing_brand_file,
        "expect": "missing file",
        "shell": False,
    },
]


def run_case(case: dict) -> bool:
    gate = case["gate"]
    with tempfile.TemporaryDirectory(prefix="gate-selftest-") as raw:
        tmp = Path(raw)
        copy_inputs(tmp, case["inputs"])
        (tmp / "scripts").mkdir(parents=True, exist_ok=True)
        shutil.copy2(ROOT / "scripts" / gate, tmp / "scripts" / gate)

        control = run_gate(tmp, gate, case["args"], case["shell"])
        if control.returncode != 0:
            print(f"FAIL {gate} (positive control exited {control.returncode})")
            print((control.stdout + control.stderr).strip()[:2000])
            return False

        case["mutate"](tmp)
        mutated = run_gate(tmp, gate, case["args"], case["shell"])
        output = mutated.stdout + mutated.stderr
        if mutated.returncode == 0:
            print(f"FAIL {gate} (mutation still passed)")
            return False
        if case["expect"] not in output:
            print(f"FAIL {gate} (expected {case['expect']!r} in the output)")
            print(output.strip()[:2000])
            return False

        print(f"PASS {gate} ({case['expect']})")
        return True


def main() -> int:
    failures = 0
    for case in CASES:
        try:
            if not run_case(case):
                failures += 1
        except Exception as exc:  # noqa: BLE001 - a broken case must not hide the rest
            print(f"FAIL {case['gate']} ({exc})")
            failures += 1
    if failures:
        print(f"{failures} gate self-test(s) failed", file=sys.stderr)
        return 1
    print(f"All {len(CASES)} gate self-tests passed.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
