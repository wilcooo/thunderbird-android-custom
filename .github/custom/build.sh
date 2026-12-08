#!/usr/bin/env bash
#
# Builds Wilco's Thunderbird: applies the custom features onto upstream, configures the app, runs the tests of the
# modules with custom changes, and builds the APK. If that fails with all features, it's retried with only the basic
# features.
#
# Usage: build.sh <custom commit> <upstream commit>
#
# Needs APP_NAME and APPLICATION_ID. Writes level, version_name and report to $GITHUB_OUTPUT (if set). With
# SKIP_GRADLE=true, only applies and configures, for trying it out.

set -euo pipefail

CUSTOM_COMMIT=$1
UPSTREAM_COMMIT=$2

SCRIPT_DIR=$(cd "$(dirname "$0")" && pwd)
WORK_DIR=${RUNNER_TEMP:-$(mktemp -d)}
OUTPUT=${GITHUB_OUTPUT:-/dev/null}

# Tests of the modules the custom features change
TEST_TASKS=(
  :mail:common:testsOnCi
  :mail:protocols:imap:testsOnCi
  :core:android:account:testsOnCi
  :feature:account:storage:legacy:testsOnCi
  :feature:search:impl-legacy:testsOnCi
  :feature:account:settings:impl:testsOnCi
  :legacy:core:testsOnCi
  :legacy:ui:legacy:testsOnCi
)

# A version code based on the date always increases, so the app can be updated in place.
VERSION_CODE=$(date -u +%y%m%d%H)
DATE=$(date -u +%Y%m%d%H)

# Same approach as upstream's shippable_builds.yml: adjust the build file in the runner only.
configure_app() {
  local gradle_file=app-thunderbird/build.gradle.kts
  local strings_file=app-thunderbird/src/daily/res/values/strings.xml
  # Android needs a backslash before an apostrophe in a string, and sed needs it twice.
  local label=${APP_NAME//\'/\\\'}

  sed -i -E "s/versionCode = [0-9]+/versionCode = $VERSION_CODE/" "$gradle_file"
  sed -i "s/applicationIdSuffix = \".daily\"/applicationIdSuffix = \".custom\"/" "$gradle_file"
  sed -i "s/versionNameSuffix = \"a1\"/versionNameSuffix = \"-custom.$DATE\"/" "$gradle_file"
  sed -i "s|>Thunderbird Daily<|>${label//\\/\\\\}<|" "$strings_file"

  # Fail loudly if upstream changed the build file in a way the commands above don't handle.
  grep -q "versionCode = $VERSION_CODE" "$gradle_file"
  grep -q 'applicationIdSuffix = ".custom"' "$gradle_file"
  grep -q "versionNameSuffix = \"-custom.$DATE\"" "$gradle_file"
  grep -qF ">$label<" "$strings_file"

  VERSION_NAME=$(sed -n -E 's/.*versionName = "([^"]+)".*/\1/p' "$gradle_file" | head -n 1)-custom.$DATE
}

build() {
  [ "${SKIP_GRADLE:-false}" = true ] && return 0
  ./gradlew --continue "${TEST_TASKS[@]}" && ./gradlew :app-thunderbird:assembleFossDaily
}

applied_features() {
  awk -F '\t' '$2 == "applied" { print $1 }' "$1" | tr '\n' ' '
}

previous_report=""
for level in all basic; do
  report="$WORK_DIR/features-$level.tsv"
  echo "::group::Apply $level features"
  "$SCRIPT_DIR/apply-features.sh" "$SCRIPT_DIR/features.txt" "$CUSTOM_COMMIT" "$UPSTREAM_COMMIT" "$level" "$report"
  echo "::endgroup::"

  if [ -n "$previous_report" ] && [ "$(applied_features "$report")" = "$(applied_features "$previous_report")" ]; then
    echo "::error::The build failed, and leaving out the extra features doesn't change what's built."
    exit 1
  fi
  previous_report=$report

  configure_app
  if build; then
    {
      echo "level=$level"
      echo "version_name=$VERSION_NAME"
      echo "report=$report"
    } >> "$OUTPUT"
    echo "Built $VERSION_NAME with $level features: $(applied_features "$report")"
    exit 0
  fi

  echo "::warning::The build with $level features failed."
done

echo "::error::The build failed, also with only the basic features."
exit 1
