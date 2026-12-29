#!/bin/sh
# Prints one version's part of CHANGELOG.md. Fails if it is not there.
set -eu
notes=$(awk -v head="## [$1]" 'index($0, "## [") == 1 { on = index($0, head) == 1; next } /^\[[^]]*\]: / { on = 0 } on' "$(dirname "$0")/../CHANGELOG.md")
[ -n "$notes" ] || { echo "CHANGELOG.md has no notes for $1" >&2; exit 1; }
echo "$notes"
