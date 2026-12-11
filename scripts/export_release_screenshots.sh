#!/usr/bin/env bash
# Release screenshot pipeline.
#
# Two lanes, different jobs:
#   1. DEVICE (published): scripts/capture_device_screenshots.sh drives the real
#      debug app on a phone and writes release-screenshots/ + docs/screenshots/
#      at native panel resolution. scripts/build_feature_shots.py then composes
#      docs/screenshots/features/ (hero collage + framed panels) for the README.
#      These are the images the README, chompass.app and optional Codeberg
#      attachments use.
#   2. JVM PREVIEWS (regression): `updateDebugScreenshotTest` re-renders the
#      @PreviewTest reference PNGs. Deterministic, no device — the pixel gate.
#
# Usage:
#   ./scripts/export_release_screenshots.sh               # device capture + JVM refs
#   ./scripts/export_release_screenshots.sh --previews-only  # JVM refs only (no device)
#   ./scripts/export_release_screenshots.sh --validate    # no writes: JVM validate + freshness
#   ./scripts/export_release_screenshots.sh --check       # freshness gate only
#   ./scripts/export_release_screenshots.sh --skip-previews  # device capture only
#   ./scripts/export_release_screenshots.sh --accept-screenshot-changes  # skip the JVM validate gate (intended UI changes)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
VALIDATE_ONLY=0
CHECK_ONLY=0
SKIP_DEVICE=0
SKIP_PREVIEWS=0
ACCEPT_SCREENSHOT_CHANGES=0

usage() { sed -n '2,21p' "$0"; exit "${1:-0}"; }

while [[ $# -gt 0 ]]; do
  case "$1" in
    --validate) VALIDATE_ONLY=1 ;;
    --check) CHECK_ONLY=1 ;;
    --previews-only) SKIP_DEVICE=1 ;;
    --skip-previews) SKIP_PREVIEWS=1 ;;
    --accept-screenshot-changes) ACCEPT_SCREENSHOT_CHANGES=1 ;;
    -h|--help) usage 0 ;;
    *) echo "Unknown option: $1" >&2; usage 2 ;;
  esac
  shift
done

run_in_devenv() {
  local cmd="$1"
  if [[ -n "${DEVENV_IN_SHELL:-}" ]]; then
    bash -lc "$cmd"
  elif command -v devenv >/dev/null 2>&1; then
    devenv shell bash -lc "$cmd"
  else
    bash -lc "$cmd"
  fi
}

if [[ "${CHECK_ONLY}" -eq 1 ]]; then
  exec "${ROOT}/scripts/check_ui_screenshot_staleness.sh"
fi

if [[ "${VALIDATE_ONLY}" -eq 1 ]]; then
  echo "==> Validating JVM preview references"
  run_in_devenv 'cd android && ./gradlew :app:validateDebugScreenshotTest'
  "${ROOT}/scripts/check_ui_screenshot_staleness.sh"
  exit 0
fi

# Published images: real app on a real device.
if [[ "${SKIP_DEVICE}" -eq 0 ]]; then
  "${ROOT}/scripts/check_ui_screenshot_staleness.sh" || true
  echo ""
  echo "==> Capturing device screenshots"
  "${ROOT}/scripts/capture_device_screenshots.sh"
else
  echo "==> Skipping device capture; published PNGs are untouched"
fi

if [[ "${SKIP_PREVIEWS}" -eq 0 && "${ACCEPT_SCREENSHOT_CHANGES}" -ne 1 ]]; then
  echo ""
  echo "==> Validating JVM preview references against the committed baseline"
  echo "    (fails on rendering drift; re-run with --accept-screenshot-changes after reviewing it)"
  run_in_devenv 'cd android && ./gradlew :app:validateDebugScreenshotTest'
fi

# Regression references.
if [[ "${SKIP_PREVIEWS}" -eq 0 ]]; then
  echo ""
  echo "==> Updating JVM screenshot preview references"
  run_in_devenv 'cd android && ./gradlew :app:updateDebugScreenshotTest'
fi

# README feature shots (hero collage + framed panels), composed from the full
# captures. Device lane only: a previews-only run must not touch published PNGs.
if [[ "${SKIP_DEVICE}" -eq 0 ]]; then
  echo ""
  echo "==> Composing README feature shots"
  uv run --with pillow python "${ROOT}/scripts/build_feature_shots.py"

# Published PNGs are committed to git; recaptures never delta, so compress
# them hard (pngquant/Pillow palette, in place, never grows a file). The JVM
# preview references are NOT compressed — they are the pixel gate.
echo "==> Compressing published PNGs"
uv run --with pillow python "${ROOT}/scripts/compress_pngs.py" \
  "${ROOT}/docs/screenshots" "${ROOT}/release-screenshots" \
  "${ROOT}/metadata/en-US/images/phoneScreenshots"

# ── size budget ────────────────────────────────────────────────────────────
# A bad capture (mid-animation parallax frame, wrong screen state) once
# tripled the per-shot sizes; the excess entered git history and later
# needed a full history rewrite to purge (Codeberg git quota: issue #166,
# request 2709). Runs after compression so the gate measures the bytes that
# would actually be committed, not the pre-quantize RGBA crops.
budget_bytes=$((16 * 1024 * 1024))
total_bytes=0
for dir in "${ROOT}/docs/screenshots" "${ROOT}/metadata/en-US/images/phoneScreenshots"; do
  [ -d "${dir}" ] || continue
  bytes="$(du -bc "${dir}"/*.png 2>/dev/null | awk 'END{print $1 + 0}')"
  total_bytes=$((total_bytes + bytes))
done
if [ "${total_bytes}" -gt "${budget_bytes}" ]; then
  echo "Size budget exceeded: committed PNGs total $((total_bytes / 1024)) KiB," \
    "budget $((budget_bytes / 1024)) KiB. Largest files:" >&2
  for dir in "${ROOT}/docs/screenshots" "${ROOT}/metadata/en-US/images/phoneScreenshots"; do
    [ -d "${dir}" ] || continue
    du -ab "${dir}"/*.png 2>/dev/null
  done | sort -rn | sed -n '1,5p' >&2
  echo "A capture usually balloons when a frame catches an animation or the wrong" >&2
  echo "screen state. Inspect the shots above and re-capture; do not commit them." >&2
  exit 1
fi
fi

# After a capture docs/screenshots/ is dirty until committed — that counts as fresh.
# --previews-only leaves published PNGs untouched, so a stale UI still fails here.
"${ROOT}/scripts/check_ui_screenshot_staleness.sh"

cat <<'EOF'

Done.
  docs/screenshots/           committed README + site gallery (device captures)
  docs/screenshots/features/  composed README feature shots (hero + panels)
  release-screenshots/        optional Codeberg attachments (gitignored)
  android/app/src/screenshotTestDebug/reference/   JVM pixel-regression refs

Commit docs/screenshots/ (and the preview refs) with the release.
EOF
