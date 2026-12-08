#!/usr/bin/env bash
#
# Prints a Markdown summary of which custom features a build contains.
#
# Usage: summary.sh <report file> <level>
#
# Exits with 0 if the build contains all features, and with 1 if features were left out.

set -euo pipefail

REPORT_FILE=$1
LEVEL=$2

if [ "$LEVEL" = basic ]; then
  echo "The build with all features failed, so this build has only the basic features."
  echo
fi

complete=true
while IFS=$'\t' read -r name status reason; do
  if [ "$status" = applied ]; then
    echo "- ✅ \`$name\`"
  else
    complete=false
    echo "- ❌ \`$name\`: left out, $reason"
  fi
done < "$REPORT_FILE"

[ "$complete" = true ]
