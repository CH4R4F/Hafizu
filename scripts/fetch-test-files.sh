#!/bin/sh
# Robolectric downloads Android system files while the tests run, and one failed download fails them all.
# This gets the files first: from Google's mirror of Maven Central, then from Maven Central itself, until each
# one matches its checksum. The versions belong to Robolectric 4.16 and SDK 28, 32 and 35: if they become
# outdated, the tests still work and download their own.
set -eu

fetch() { # folder, file name
  for try in 1 2 3 4 5 6; do
    if [ $((try % 2)) = 1 ]; then site=https://maven-central.storage-download.googleapis.com/maven2
    else site=https://repo1.maven.org/maven2; fi
    rm -f "$1/part"
    if curl -fsS --max-time 300 -o "$1/$2.sha512" "$site/$path/$2.sha512" &&
      curl -fsS --max-time 300 -o "$1/part" "$site/$path/$2" && matches "$1/part" "$1/$2.sha512"; then
      mv "$1/part" "$1/$2"
      return
    fi
    sleep $((try * 3))
  done
  echo "Could not get $2" >&2
  exit 1
}

matches() { [ "$(sha512sum < "$1" | cut -d' ' -f1)" = "$(cut -c1-128 "$2")" ]; }

for version in 9-robolectric-4913185-2-i7 12.1-robolectric-8229987-i7 15-robolectric-13954326-i7; do
  path="org/robolectric/android-all-instrumented/$version"
  dir="$HOME/.m2/repository/$path"
  mkdir -p "$dir"
  for ext in pom jar; do
    name="android-all-instrumented-$version.$ext"
    [ -f "$dir/$name" ] || fetch "$dir" "$name"
  done
done
