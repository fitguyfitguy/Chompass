#!/usr/bin/env bash
# Changelog contributor credits.
#
# Every changelog entry that links a Codeberg pull request must credit its
# author, so a contributor's work never ships anonymously. This script lists
# the PRs closed since the previous release (with authors) and gates the
# current version's section.
#
# Usage:
#   ./scripts/changelog_credits.sh                 # audit every external PR against the changelog
#   ./scripts/changelog_credits.sh --since v6.5.0  # narrow to PRs closed since a tag
#   ./scripts/changelog_credits.sh --check         # offline gate (no network)
#
# Credit forms accepted on a line that links a pull request:
#   ... Follows Codeberg [#177](https://codeberg.org/fitguy/Chompass/pulls/177) by [@friskchen](https://codeberg.org/friskchen).
#   ... Closes Codeberg [#140](https://codeberg.org/fitguy/Chompass/pulls/140) by @PhilipWhiteside
#   ... By DontBlameMe. Closes Codeberg [#214](https://codeberg.org/fitguy/Chompass/pulls/214)
#
# Env:
#   REPO        default fitguy/Chompass
#   API_BASE    default https://codeberg.org/api/v1
#   MAINTAINER        default DontBlameMe (the maintainer's changelog byline)
#   MAINTAINER_LOGIN  default DontBlameMe (their forge login; own PRs need no credit)
set -euo pipefail

ROOT="$(cd "$(dirname "$0")/.." && pwd)"
REPO="${REPO:-fitguy/Chompass}"
API_BASE="${API_BASE:-https://codeberg.org/api/v1}"
MAINTAINER="${MAINTAINER:-DontBlameMe}"
MAINTAINER_LOGIN="${MAINTAINER_LOGIN:-DontBlameMe}"
GRADLE_FILE="$ROOT/android/app/build.gradle.kts"
CHANGELOG="$ROOT/docs/CHANGELOG.md"

MODE="list"
SINCE=""

while [ $# -gt 0 ]; do
  case "$1" in
    --check) MODE="check" ;;
    --since) SINCE="${2:?--since needs a tag}"; shift ;;
    -h|--help) sed -n '2,24p' "$0"; exit 0 ;;
    *) echo "Unknown arg: $1 (try --help)" >&2; exit 2 ;;
  esac
  shift
done

[ -f "$CHANGELOG" ] || { echo "ERROR: $CHANGELOG not found" >&2; exit 1; }

VERSION="$(sed -n 's/.*versionName = "\(.*\)"/\1/p' "$GRADLE_FILE" | head -1)"
[ -n "$VERSION" ] || { echo "ERROR: could not read versionName from $GRADLE_FILE" >&2; exit 1; }

# The current version's section: from "## [X.Y.Z]" to the next "## [".
SECTION="$(awk -v v="$VERSION" '
  $0 ~ "^## \\[" v "\\]" { inside = 1; next }
  inside && /^## \[/ { exit }
  inside { print }
' "$CHANGELOG")"

if [ -z "$SECTION" ]; then
  echo "ERROR: docs/CHANGELOG.md has no section for ${VERSION}" >&2
  exit 1
fi

# A credit is a linked handle, a bare handle, or the maintainer's byline.
CREDIT_RE='by \[@[A-Za-z0-9_.-]+\]\(https://codeberg\.org/[A-Za-z0-9_.-]+\)|by @[A-Za-z0-9_.-]+|By '"${MAINTAINER}"'\.'

if [ "$MODE" = "check" ]; then
  missing=0
  while IFS= read -r line; do
    case "$line" in
      *pulls/[0-9]*) ;;
      *) continue ;;
    esac
    if ! printf '%s' "$line" | grep -qE "$CREDIT_RE"; then
      pr="$(printf '%s' "$line" | grep -oE 'pulls/[0-9]+' | head -1 | cut -d/ -f2)"
      echo "FAIL ${VERSION}: pull request #${pr} is linked without a contributor credit" >&2
      echo "     add: by [@handle](https://codeberg.org/handle)" >&2
      missing=$((missing + 1))
    fi
  done <<< "$SECTION"

  if [ "$missing" -gt 0 ]; then
    echo "" >&2
    echo "${missing} changelog entr(y/ies) link a pull request without crediting its author." >&2
    echo "Run ./scripts/changelog_credits.sh to see the authors." >&2
    exit 1
  fi
  echo "Changelog credits OK for ${VERSION}"
  exit 0
fi

# --- listing mode: external PRs and their changelog credit -------------------
# Advisory, not a gate: the forge records these as closed, not merged (the
# maintainer merges locally), so "closed" cannot prove "shipped". The enforced
# rule is --check above; this list is what the maintainer reviews when writing
# the section.
#
# No date window by default: a PR is often closed days before its work lands in
# a release, so "closed since the last tag" misses exactly the ones that slip.
# The external set is small, so audit all of it; --since narrows on request.
echo "External pull requests and their changelog credit"
echo "Changelog section under review: ${VERSION}"
if [ -n "$SINCE" ]; then
  SINCE_DATE="$(git -C "$ROOT" log -1 --format=%cI "$SINCE" 2>/dev/null || true)"
  [ -n "$SINCE_DATE" ] || { echo "ERROR: unknown tag ${SINCE}" >&2; exit 1; }
  echo "Window: closed since ${SINCE} (${SINCE_DATE})"
fi
echo ""

json="$(curl -fsS --max-time 30 \
  "${API_BASE}/repos/${REPO}/pulls?state=closed&sort=recentupdate&limit=50")" \
  || { echo "ERROR: could not reach ${API_BASE}" >&2; exit 1; }

rows="$(printf '%s' "$json" | jq -r --arg since "${SINCE_DATE:-}" --arg me "$MAINTAINER_LOGIN" '
  .[]
  | select(.closed_at != null)
  | select(.user.login != $me)
  | select($since == "" or .closed_at > $since)
  | "\(.number)\t\(.user.login)\t\(.closed_at[0:10])\t\(.title)"
')"

if [ -z "$rows" ]; then
  echo "No external pull requests in this range."
  exit 0
fi

needs=0
while IFS=$'\t' read -r number author closed title; do
  [ -n "$number" ] || continue
  if printf '%s' "$SECTION" | grep -qE "pulls/${number}([^0-9]|$)"; then
    if printf '%s' "$SECTION" | grep -E "pulls/${number}([^0-9]|$)" | grep -qE "$CREDIT_RE"; then
      mark="credited"
    else
      mark="NOT CREDITED"
      needs=$((needs + 1))
    fi
  elif grep -qE "pulls/${number}([^0-9]|$)" "$CHANGELOG"; then
    mark="credited (earlier section)"
  else
    # Not linked: the entry may still name the author without the PR number
    # (the quick-paste entry credits @friskchen against the issue instead), so
    # this is a review item, not a verdict.
    if grep -qiE "@${author}\b" "$CHANGELOG"; then
      mark="not linked (handle seen)"
    else
      mark="not linked"
    fi
    needs=$((needs + 1))
  fi
  printf '  #%-4s %-18s %-10s %-26s %s\n' "$number" "@${author}" "$closed" "$mark" "${title:0:44}"
done <<< "$rows"

echo ""
if [ "$needs" -gt 0 ]; then
  echo "${needs} pull request(s) need a decision: credit the author, or confirm it did not ship."
  echo "Credit form: by [@handle](https://codeberg.org/handle)"
else
  echo "Every external pull request is credited."
fi
