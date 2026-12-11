#!/usr/bin/env bash
# One-command release version bump across every metadata file.
#
# The release choreography used to be 5+ hand-edited files per release plus a
# second commit to pin the F-Droid build hash. This script performs the whole
# bump in one step and then runs check_release_metadata.sh to prove the files
# agree.
#
# Usage: ./scripts/bump_release.sh <versionName> <versionCode>
#   e.g.  ./scripts/bump_release.sh 3.17.0 55
#
# What it updates:
#   - android/app/build.gradle.kts        versionName / versionCode
#   - docs/CHANGELOG.md                   [Unreleased] -> [NEW] - <date>, fresh Unreleased header
#   - docs/fdroid/app.chompass.yml        CurrentVersion/Code + new Builds entry
#   - website/hugo.toml                   params.version
#   - metadata/app.chompass.yml           CurrentVersion/Code + new Builds entry
#
# Not written (add by hand before tagging):
#   - metadata/en-US/changelogs/<versionCode>.txt   F-Droid store changelog
#     checkupdates copies this; without it the version ships with no changelog
#
# The script makes two commits: the bump, then the F-Droid build-hash pin
# pointing at that bump commit. Tag the second one (the pin commit) so the
# published tag matches the pinned hash.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
GRADLE_FILE="$ROOT/android/app/build.gradle.kts"
CHANGELOG="$ROOT/docs/CHANGELOG.md"
FDROID_YML="$ROOT/docs/fdroid/app.chompass.yml"
HUGO_TOML="$ROOT/website/hugo.toml"
METADATA_YML="$ROOT/metadata/app.chompass.yml"

if [[ $# -ne 2 ]]; then
  echo "Usage: $0 <versionName> <versionCode>" >&2
  exit 1
fi
NEW_NAME="$1"
NEW_CODE="$2"

if ! [[ "$NEW_NAME" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "versionName must be X.Y.Z, got '$NEW_NAME'" >&2
  exit 1
fi
if ! [[ "$NEW_CODE" =~ ^[0-9]+$ ]]; then
  echo "versionCode must be an integer, got '$NEW_CODE'" >&2
  exit 1
fi

OLD_NAME="$(sed -n 's/.*versionName = "\(.*\)"/\1/p' "$GRADLE_FILE" | head -1)"
OLD_CODE="$(sed -n 's/.*versionCode = \([0-9]*\)/\1/p' "$GRADLE_FILE" | head -1)"
if [[ -z "$OLD_NAME" || -z "$OLD_CODE" ]]; then
  echo "Could not read current version from $GRADLE_FILE" >&2
  exit 1
fi
echo "Bumping $OLD_NAME ($OLD_CODE) -> $NEW_NAME ($NEW_CODE)"

if [[ "$NEW_CODE" -le "$OLD_CODE" ]]; then
  echo "versionCode must increase ($OLD_CODE -> $NEW_CODE)" >&2
  exit 1
fi

# 1. build.gradle.kts
sed -i "s/versionCode = $OLD_CODE/versionCode = $NEW_CODE/" "$GRADLE_FILE"
sed -i "s/versionName = \"$OLD_NAME\"/versionName = \"$NEW_NAME\"/" "$GRADLE_FILE"
echo "  updated $GRADLE_FILE"

# 2. CHANGELOG.md: [Unreleased] -> [NEW] - date, fresh Unreleased header
TODAY="$(date +%F)"
if grep -q "^## \[$NEW_NAME\]" "$CHANGELOG"; then
  echo "CHANGELOG already has a section for $NEW_NAME; leaving it in place" >&2
else
  # Rename the Unreleased header and insert a fresh one above it.
  sed -i "0,/^## \[Unreleased\]/s//## [$NEW_NAME] - $TODAY/" "$CHANGELOG"
  sed -i "0,/^## \[$NEW_NAME\] - $TODAY/s//## [Unreleased]\n\n## [$NEW_NAME] - $TODAY/" "$CHANGELOG"
  echo "  updated $CHANGELOG"
fi

# 3. docs/fdroid/app.chompass.yml (commit pinned in step 6, after the bump commit)
uv run python - "$FDROID_YML" "$NEW_NAME" "$NEW_CODE" <<'PYEOF'
import sys
path, name, code = sys.argv[1], sys.argv[2], sys.argv[3]
s = open(path).read()
entry = (
    f"  - versionName: {name}\n"
    f"    versionCode: {code}\n"
    "    commit: PENDING\n"
    "    subdir: android/app\n"
    "    gradle:\n"
    "      - yes\n"
    "    scandelete:\n"
    "      - web\n"
    "    gradleprops:\n"
    "      - releaseAbi=arm64-v8a\n"
)
s = s.replace("Builds:\n", "Builds:\n" + entry, 1)
import re
s = re.sub(r"^CurrentVersion: .*$", f"CurrentVersion: {name}", s, flags=re.M)
s = re.sub(r"^CurrentVersionCode: .*$", f"CurrentVersionCode: {code}", s, flags=re.M)
open(path, "w").write(s)
PYEOF
echo "  updated $FDROID_YML (commit pinned after the bump commit)"

# 4. website/hugo.toml
sed -i "s/^  version = '.*'/  version = '$NEW_NAME'/" "$HUGO_TOML"
echo "  updated $HUGO_TOML"

# 5. metadata/app.chompass.yml (F-Droid metadata mirror)
uv run python - "$METADATA_YML" "$NEW_NAME" "$NEW_CODE" <<'PYEOF'
import sys, re
path, name, code = sys.argv[1], sys.argv[2], sys.argv[3]
s = open(path).read()
entry = (
    f"  - versionName: {name}\n"
    f"    versionCode: {code}\n"
    "    commit: PENDING\n"
    "    subdir: android/app\n"
    "    gradle:\n"
    "      - yes\n"
    "    scandelete:\n"
    "      - web\n"
    "    gradleprops:\n"
    "      - releaseAbi=arm64-v8a\n"
)
s = s.replace("Builds:\n", "Builds:\n" + entry, 1)
s = re.sub(r"^CurrentVersion: .*$", f"CurrentVersion: {name}", s, flags=re.M)
s = re.sub(r"^CurrentVersionCode: .*$", f"CurrentVersionCode: {code}", s, flags=re.M)
open(path, "w").write(s)
PYEOF
echo "  updated $METADATA_YML"

# 6. Two commits: the bump, then the pin to that bump's commit. Tag the second.
git -C "$ROOT" add "$GRADLE_FILE" "$CHANGELOG" "$FDROID_YML" "$HUGO_TOML" "$METADATA_YML"
git -C "$ROOT" commit -m "Release $NEW_NAME ($NEW_CODE)"
RELEASE_COMMIT="$(git -C "$ROOT" rev-parse HEAD)"
sed -i "s/commit: PENDING/commit: $RELEASE_COMMIT/" "$FDROID_YML" "$METADATA_YML"
git -C "$ROOT" add "$FDROID_YML" "$METADATA_YML"
git -C "$ROOT" commit -m "fdroid: $NEW_NAME metadata"

# 7. Verify everything agrees
"$ROOT/scripts/check_release_metadata.sh"
echo "Release bump complete: $NEW_NAME ($NEW_CODE); tag $RELEASE_COMMIT"