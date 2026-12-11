#!/usr/bin/env bash
# Run Maestro device-pass flows against the phone, natively from WSL.
#
# The device must be visible to the WSL adb server (connect once with
# scripts/adb_wifi.sh; USB devices on the Windows adb are invisible here), or
# use --emulator to run the pass on the headless AVD (scripts/emulator.sh).
#
# Usage:
#   ./scripts/device_pass_maestro.sh                # build+install+seed, all flows
#   ./scripts/device_pass_maestro.sh --no-build     # reuse the built debug APK
#   ./scripts/device_pass_maestro.sh --fresh        # pm clear first (item-7 state)
#   ./scripts/device_pass_maestro.sh --emulator     # headless AVD instead of the phone; stopped afterwards
#   ./scripts/device_pass_maestro.sh --emulator --keep-emulator   # ...and left running
#   ./scripts/device_pass_maestro.sh --serial emulator-5554 untracked   # pick one of several devices
#   ./scripts/device_pass_maestro.sh untracked      # only flows matching "untracked"
#
# Artifacts: android/build/maestro/<ts>/ (junit report.xml, maestro logs).
# Exit code mirrors Maestro (non-zero = any flow failed).
#
# Env:
#   SERIAL    device serial to target (same as --serial)
#   PACKAGE   default: app.chompass.debug

set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
FLOWS_DIR="${ROOT}/android/maestro/flows"
OUT_BASE="${ROOT}/android/build/maestro"
PACKAGE="${PACKAGE:-app.chompass.debug}"

FRESH=0
BUILD=1
EMULATOR=0
KEEP_EMULATOR=0
SERIAL="${SERIAL:-}"
FILTERS=()
while [ $# -gt 0 ]; do
  case "$1" in
    --fresh) FRESH=1 ;;
    --no-build) BUILD=0 ;;
    --emulator) EMULATOR=1 ;;
    --keep-emulator) KEEP_EMULATOR=1 ;;
    --serial) SERIAL="${2:?--serial needs a value}"; shift ;;
    -h|--help) sed -n '2,22p' "$0"; exit 0 ;;
    *) FILTERS+=("$1") ;;
  esac
  shift
done

# Device must be on the WSL adb server — never fall back to Windows adb.exe
# (Maestro talks to this same server).
export ADB_BIN="${ADB_BIN:-adb}"
if [ "${ADB_BIN}" = adb ] && ! command -v adb >/dev/null 2>&1; then
  echo "No adb on PATH (enter devenv shell)." >&2
  exit 1
fi

# --serial wins; one online device is picked; several (Wi-Fi phone + emulator)
# need an explicit serial so the flows never run on the wrong one.
if [ "${EMULATOR}" -eq 1 ]; then
  [ -z "${SERIAL}" ] || { echo "--emulator and --serial pick different devices; use one." >&2; exit 2; }
  SERIAL="$("${ROOT}/scripts/emulator.sh" start)"
  [ "${KEEP_EMULATOR}" -eq 1 ] || trap '"${ROOT}/scripts/emulator.sh" stop' EXIT
elif [ -z "${SERIAL}" ]; then
  mapfile -t ONLINE < <(adb devices | awk 'NR > 1 && $2 == "device" { print $1 }')
  case ${#ONLINE[@]} in
    1) SERIAL="${ONLINE[0]}" ;;
    0) echo "No device on the WSL adb server. Either connect the phone once:" >&2
       echo "  ./scripts/adb_wifi.sh --tcpip      # cable plugged in (until reboot)" >&2
       echo "  ./scripts/adb_wifi.sh pair .../connect ...   # wireless debugging" >&2
       echo "or run the pass on the headless emulator (no phone needed):" >&2
       echo "  ./scripts/device_pass_maestro.sh --emulator" >&2
       exit 1 ;;
    *) echo "Several devices on the WSL adb server; pick one with --serial <serial>:" >&2
       printf '  %s\n' "${ONLINE[@]}" >&2
       exit 1 ;;
  esac
fi
export ANDROID_SERIAL="${SERIAL}"   # adb and install_debug.sh target this device only
echo "Device: ${SERIAL}"

MAESTRO_BIN="$("${ROOT}/scripts/ensure_maestro.sh")"
echo "Maestro: ${MAESTRO_BIN}"

# Staging: fresh state (optional) + install + seed_full launch.
fresh_state() {
  echo "pm clear ${PACKAGE} (fresh state)"
  adb shell pm clear "${PACKAGE}" >/dev/null
}
INSTALL_ARGS=()
[ "${BUILD}" -eq 1 ] || INSTALL_ARGS+=(--no-build)
if [ "${EMULATOR}" -eq 1 ]; then
  # x86_64 guest: install the universal APK (the ABI splits are arm64/v7a
  # only) and switch the app to German before the seeded launch; the flow
  # selectors are the values-de strings, as on the maintainer's de-DE phone.
  "${ROOT}/scripts/install_debug.sh" "${INSTALL_ARGS[@]}" --universal --no-launch
  [ "${FRESH}" -eq 0 ] || fresh_state
  adb shell cmd locale set-app-locales "${PACKAGE}" --locales de-DE
  "${ROOT}/scripts/install_debug.sh" --reseed
else
  [ "${FRESH}" -eq 0 ] || fresh_state
  "${ROOT}/scripts/install_debug.sh" "${INSTALL_ARGS[@]}"
fi

FLOWS=()
if [ ${#FILTERS[@]} -gt 0 ]; then
  for f in "${FILTERS[@]}"; do
    match="$(find "${FLOWS_DIR}" -maxdepth 1 -name "*${f}*.yaml" | head -1)"
    [ -n "${match}" ] || { echo "No flow matches '${f}' in ${FLOWS_DIR}" >&2; exit 2; }
    FLOWS+=("${match}")
  done
else
  # shellcheck disable=SC2012
  while IFS= read -r f; do FLOWS+=("${f}"); done < <(ls "${FLOWS_DIR}"/*.yaml | sort)
fi
[ ${#FLOWS[@]} -gt 0 ] || { echo "No flows found in ${FLOWS_DIR}" >&2; exit 2; }
echo "Flows: ${FLOWS[*]#"$ROOT"/}"

OUT="${OUT_BASE}/$(date +%Y%m%d_%H%M%S)"
mkdir -p "${OUT}"

# Maestro 2.11 lists devices from the adb server on 5037 or, when that is
# empty, from a localhost port scan; it does not read ANDROID_ADB_SERVER_PORT.
# So an emulator is addressed through its own adb endpoint (console port + 1)
# and any other device by its serial.
MAESTRO_TARGET=(--device "${SERIAL}")
case "${SERIAL}" in
  emulator-*) MAESTRO_TARGET=(--host localhost --port "$(( ${SERIAL#emulator-} + 1 ))") ;;
esac

set +e
( cd "${OUT}" && "${MAESTRO_BIN}" "${MAESTRO_TARGET[@]}" test \
    --format junit --output "${OUT}/report.xml" \
    "${FLOWS[@]}" )
STATUS=$?
set -e

echo ""
if [ "${STATUS}" -eq 0 ]; then
  echo "PASS — report: ${OUT}/report.xml"
else
  echo "FAIL (exit ${STATUS}) — report: ${OUT}/report.xml (failure screenshots in ${OUT})"
fi
exit "${STATUS}"
