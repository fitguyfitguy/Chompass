#!/usr/bin/env bash
# Verify version consistency across release metadata files.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
GRADLE_FILE="$ROOT/android/app/build.gradle.kts"
CHANGELOG="$ROOT/docs/CHANGELOG.md"
FDROID_YML="$ROOT/docs/fdroid/app.chompass.yml"
METADATA_YML="$ROOT/metadata/app.chompass.yml"
HUGO_TOML="$ROOT/website/hugo.toml"

read_gradle_value() {
  local key="$1"
  sed -n "s/.*${key} = \\(.*\\)/\\1/p" "$GRADLE_FILE" | head -1 | tr -d ' "'
}

VERSION_NAME="$(read_gradle_value versionName)"
VERSION_CODE="$(read_gradle_value versionCode)"

if [[ -z "$VERSION_NAME" || -z "$VERSION_CODE" ]]; then
  echo "Could not read versionName/versionCode from $GRADLE_FILE" >&2
  exit 1
fi

if ! grep -q "^## \\[${VERSION_NAME}\\]" "$CHANGELOG"; then
  echo "docs/CHANGELOG.md is missing a section: ## [${VERSION_NAME}]" >&2
  exit 1
fi

FDROID_VERSION="$(sed -n "s/^CurrentVersion: '\\?\\(.*\\)'\\?$/\\1/p" "$FDROID_YML" | head -1)"
FDROID_CODE="$(sed -n 's/^CurrentVersionCode: \(.*\)/\1/p' "$FDROID_YML" | head -1)"

if [[ "$FDROID_VERSION" != "$VERSION_NAME" ]]; then
  echo "fdroid metadata CurrentVersion (${FDROID_VERSION:-<missing>}) != build.gradle versionName (${VERSION_NAME})" >&2
  exit 1
fi

if [[ "$FDROID_CODE" != "$VERSION_CODE" ]]; then
  echo "fdroid metadata CurrentVersionCode (${FDROID_CODE:-<missing>}) != build.gradle versionCode (${VERSION_CODE})" >&2
  exit 1
fi

# F-Droid store changelog: checkupdates copies this file, so a missing one
# ships the version with no changelog.
if [[ ! -f "$ROOT/metadata/en-US/changelogs/${VERSION_CODE}.txt" ]]; then
  echo "metadata/en-US/changelogs/${VERSION_CODE}.txt is missing" >&2
  exit 1
fi

# The Builds entry for this version must pin a real commit, not the PENDING
# placeholder bump_release.sh writes before its second commit.
PIN="$(awk -v name="$VERSION_NAME" -v code="$VERSION_CODE" '
  $1=="-" && $2=="versionName:" { v=$3 }
  $1=="versionCode:" { c=$2 }
  $1=="commit:" { if (v==name && c==code) { print $2; exit } }
' "$FDROID_YML")"

if [[ -z "$PIN" ]]; then
  echo "fdroid metadata has no Builds entry for ${VERSION_NAME} (${VERSION_CODE})" >&2
  exit 1
fi
if [[ "$PIN" == "PENDING" ]]; then
  echo "fdroid metadata has no pinned commit for ${VERSION_NAME} (${VERSION_CODE}): commit is PENDING" >&2
  exit 1
fi
if git -C "$ROOT" rev-parse --git-dir >/dev/null 2>&1; then
  if ! git -C "$ROOT" cat-file -e "${PIN}^{commit}" 2>/dev/null; then
    echo "fdroid metadata Builds commit ${PIN} is not a commit in this repository" >&2
    exit 1
  fi
  PIN_CODE="$(git -C "$ROOT" show "${PIN}:android/app/build.gradle.kts" 2>/dev/null \
    | sed -n 's/.*versionCode = \([0-9]*\)/\1/p' | head -1)"
  if [[ "$PIN_CODE" != "$VERSION_CODE" ]]; then
    echo "fdroid metadata Builds commit ${PIN} has versionCode ${PIN_CODE:-<missing>}, expected ${VERSION_CODE}" >&2
    exit 1
  fi
fi

METADATA_VERSION="$(sed -n "s/^CurrentVersion: '\\?\\(.*\\)'\\?$/\\1/p" "$METADATA_YML" | head -1)"
METADATA_CODE="$(sed -n 's/^CurrentVersionCode: \(.*\)/\1/p' "$METADATA_YML" | head -1)"

if [[ "$METADATA_VERSION" != "$VERSION_NAME" ]]; then
  echo "metadata/app.chompass.yml CurrentVersion (${METADATA_VERSION:-<missing>}) != build.gradle versionName (${VERSION_NAME})" >&2
  exit 1
fi

if [[ "$METADATA_CODE" != "$VERSION_CODE" ]]; then
  echo "metadata/app.chompass.yml CurrentVersionCode (${METADATA_CODE:-<missing>}) != build.gradle versionCode (${VERSION_CODE})" >&2
  exit 1
fi

HUGO_VERSION="$(sed -n 's/^[[:space:]]*version[[:space:]]*=[[:space:]]*'\''\(.*\)'\''/\1/p' "$HUGO_TOML" | head -1)"
if [[ -z "$HUGO_VERSION" ]]; then
  HUGO_VERSION="$(sed -n 's/^[[:space:]]*version[[:space:]]*=[[:space:]]*"\(.*\)"/\1/p' "$HUGO_TOML" | head -1)"
fi

if [[ "$HUGO_VERSION" != "$VERSION_NAME" ]]; then
  echo "website/hugo.toml version (${HUGO_VERSION:-<missing>}) != build.gradle versionName (${VERSION_NAME})" >&2
  exit 1
fi

# Contributor credits: a changelog entry that links a pull request must credit
# its author, so a contributor's work never ships anonymously.
"$ROOT/scripts/changelog_credits.sh" --check

# Compact-label gate (UI string-fit rule): fixed-width chips/tabs/status lines/
# buttons must stay within the budget in every locale. Warnings in the normal
# parity run; the release checklist fails on violations.
uv run python "$ROOT/scripts/check_android_strings.py" --strict-compact

echo "Release metadata is consistent for ${VERSION_NAME} (${VERSION_CODE})."
