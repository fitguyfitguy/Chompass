#!/usr/bin/env bash
# Cross-app parity gate: PWA tests + typecheck + JSON Schema validation of
# committed fixtures. Android unit tests (including shared formula goldens) run
# via package_release.sh / `./gradlew test`.
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
cd "$ROOT"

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

echo "==> Kotlin lint (ktlint; scope in android/.editorconfig)"
if command -v ktlint >/dev/null 2>&1 || [[ -n "${DEVENV_IN_SHELL:-}" ]] || command -v devenv >/dev/null 2>&1; then
  run_in_devenv "cd '$ROOT/android' && ktlint --relative 'app/src/**/*.kt' '!app/src/main/java/com/health/openscale/**'"
else
  echo "ktlint not available: run inside 'devenv shell'; refusing to skip the lint gate." >&2
  exit 1
fi

echo "==> PWA unit tests (chompass-core + lib parity)"
# Parity fixtures are UTC-authored; zone-dependent placement must read them in UTC (#122).
run_in_devenv 'cd web && TZ=UTC node --test --test-timeout=30000 app/src/lib/chompass-core/__tests__/*.test.js app/src/lib/__tests__/*.test.js'

echo "==> PWA typecheck"
run_in_devenv 'cd web && tsc --checkJs --noEmit -p tsconfig.json'

echo "==> Guard brand tokens (Kotlin / PWA / site)"
uv run python "$ROOT/scripts/check_brand_tokens.py"

echo "==> Gate self-tests"
uv run --with jsonschema python "$ROOT/scripts/gate_selftests.py"

echo "==> Validate parity fixtures against contracts/ JSON Schemas"
uv run --with jsonschema python "$ROOT/scripts/validate_parity_contracts.py"

echo "==> Validate docs/PARITY.md feature matrix structure"
uv run python "$ROOT/scripts/check_parity_matrix.py"

echo "==> Validate shared locales contract (Android dirs + PWA ids)"
uv run python "$ROOT/scripts/check_locales_contract.py"

echo "==> Validate Android string placeholders vs English"
uv run python "$ROOT/scripts/check_android_strings.py" --strict-compact

echo "==> Guard against hardcoded user-facing strings in Kotlin UI code"
uv run python "$ROOT/scripts/check_hardcoded_strings.py"

echo "==> Parity checks passed"
