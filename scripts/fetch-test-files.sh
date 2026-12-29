#!/bin/sh
# Robolectric downloads Android system files while the tests run, and one failed download fails them all.
# This gets the files first, with retries. The versions belong to Robolectric 4.16 and SDK 28, 32 and 35:
# if they become outdated, the tests still work and download their own.
set -eu
for v in 9-robolectric-4913185-2-i7 12.1-robolectric-8229987-i7 15-robolectric-13954326-i7; do
  dir="$HOME/.m2/repository/org/robolectric/android-all-instrumented/$v"
  name="android-all-instrumented-$v"
  mkdir -p "$dir"
  for ext in pom pom.sha512 jar.sha512 jar; do
    [ -f "$dir/$name.$ext" ] && continue
    curl -fsS --retry 6 --retry-all-errors --retry-delay 5 -o "$dir/part" \
      "https://repo1.maven.org/maven2/org/robolectric/android-all-instrumented/$v/$name.$ext"
    mv "$dir/part" "$dir/$name.$ext"
  done
  for ext in pom jar; do
    [ "$(sha512sum < "$dir/$name.$ext" | cut -d' ' -f1)" = "$(cut -c1-128 "$dir/$name.$ext.sha512")" ] ||
      { echo "$name.$ext is damaged" >&2; rm "$dir/$name.$ext"; exit 1; }
  done
done
