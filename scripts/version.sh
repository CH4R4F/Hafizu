#!/bin/sh
# Prints the version in app/build.gradle.kts, such as 1.0.0.
set -eu
version=$(sed -n 's/^ *versionName = "\([0-9][0-9.]*\)"$/\1/p' "$(dirname "$0")/../app/build.gradle.kts")
[ -n "$version" ] || { echo "No versionName found" >&2; exit 1; }
echo "$version"
