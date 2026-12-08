#!/usr/bin/env bash
#
# Applies the custom features onto upstream, one feature at a time, and leaves out the features that don't apply.
#
# Usage: apply-features.sh <features file> <custom commit> <upstream commit> <all|basic> <report file>
#
# Checks out <upstream commit> (detached) and cherry-picks the custom commits, which are the commits between
# <custom commit> and its merge base with <upstream commit>, grouped by their "Custom-Feature" trailer, in the order of
# the features file. A feature is left out when:
#   - one of its commits doesn't apply (the feature's other commits are undone as well),
#   - a feature it needs was left out, or
#   - the level is "basic" and the feature isn't a basic one.
#
# Writes one line per feature to the report file: <name> TAB <applied|left-out> TAB <reason>.
# Exits with 0 when done, even when features were left out, and with 2 when the input is invalid.

set -euo pipefail

FEATURES_FILE=$1
CUSTOM_COMMIT=$2
UPSTREAM_COMMIT=$3
LEVEL=$4
REPORT_FILE=$5

fail() {
  echo "::error::$1" >&2
  exit 2
}

case "$LEVEL" in
  all | basic) ;;
  *) fail "Unknown level: $LEVEL" ;;
esac

declare -A TIER=()
declare -A NEEDS=()
FEATURES=()
while read -r name tier needs; do
  case "$tier" in
    basic | extra | infra) ;;
    *) fail "$FEATURES_FILE: unknown tier '$tier' of feature '$name'" ;;
  esac
  for needed in $needs; do
    [ -n "${TIER[$needed]:-}" ] || fail "$FEATURES_FILE: '$name' needs '$needed', which isn't listed before it"
  done
  TIER[$name]=$tier
  NEEDS[$name]=$needs
  FEATURES+=("$name")
done < <(sed -e 's/#.*//' -e '/^[[:space:]]*$/d' "$FEATURES_FILE")

MERGE_BASE=$(git merge-base "$CUSTOM_COMMIT" "$UPSTREAM_COMMIT")

# The commits of each feature, oldest first
declare -A COMMITS=()
while read -r commit feature; do
  [ -n "$feature" ] || fail "Commit $(git log -1 --format='%h %s' "$commit") has no Custom-Feature trailer"
  [ -n "${TIER[$feature]:-}" ] || fail "Commit $(git log -1 --format='%h %s' "$commit") names unknown feature '$feature'"
  COMMITS[$feature]="${COMMITS[$feature]:-} $commit"
done < <(git log --reverse --format='%H %(trailers:key=Custom-Feature,valueonly,separator=%x20)' \
  "$MERGE_BASE..$CUSTOM_COMMIT")

git cherry-pick --abort > /dev/null 2>&1 || true
git checkout --quiet --force --detach "$UPSTREAM_COMMIT"

# Applies one commit. Returns 1, with the cherry-pick still in progress, if it conflicts.
apply_commit() {
  local commit=$1
  git cherry-pick --allow-empty-message "$commit" > /dev/null 2>&1 && return 0

  # Nothing left to apply, e.g. because upstream already contains the change
  if [ -z "$(git diff --name-only --diff-filter=U)" ] && git diff --cached --quiet; then
    git cherry-pick --skip > /dev/null 2>&1 && return 0
  fi
  return 1
}

declare -A STATUS=()
: > "$REPORT_FILE"
report() {
  STATUS[$1]=$2
  printf '%s\t%s\t%s\n' "$1" "$2" "$3" >> "$REPORT_FILE"
  printf '%-28s %-9s %s\n' "$1" "$2" "$3"
}

for feature in "${FEATURES[@]}"; do
  [ "${TIER[$feature]}" = infra ] && continue

  if [ "$LEVEL" = basic ] && [ "${TIER[$feature]}" != basic ]; then
    report "$feature" left-out "not a basic feature"
    continue
  fi

  missing=""
  for needed in ${NEEDS[$feature]}; do
    [ "${STATUS[$needed]:-}" = applied ] || missing="$missing $needed"
  done
  if [ -n "$missing" ]; then
    report "$feature" left-out "needs${missing}"
    continue
  fi

  start=$(git rev-parse HEAD)
  conflict=""
  for commit in ${COMMITS[$feature]:-}; do
    if ! apply_commit "$commit"; then
      files=$(git diff --name-only --diff-filter=U | tr '\n' ' ')
      conflict="$(git log -1 --format='%h %s' "$commit") conflicts with upstream${files:+ in: $files}"
      git cherry-pick --abort > /dev/null 2>&1 || true
      git reset --quiet --hard "$start"
      break
    fi
  done

  if [ -n "$conflict" ]; then
    report "$feature" left-out "$conflict"
  else
    report "$feature" applied ""
  fi
done
