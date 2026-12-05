#!/usr/bin/env bash
set -euo pipefail

output=${1:?Usage: package-release-source.sh path/to/output.tar.gz}
case "$output" in /*) ;; *) output="$PWD/$output" ;; esac
staging=$(mktemp -d)
trap 'rm -rf "$staging"' EXIT
export RELEASE_SOURCE_TREE="$staging/just-tv-launcher-source"
mkdir -p "$RELEASE_SOURCE_TREE"
git archive HEAD | tar -xf - -C "$RELEASE_SOURCE_TREE"

# Archive the pinned commit, not the checkout that Gradle modifies in place.
git submodule foreach --recursive '
    test "$(git rev-parse HEAD)" = "$sha1" &&
    mkdir -p "$RELEASE_SOURCE_TREE/$displaypath" &&
    git archive "$sha1" | tar -xf - -C "$RELEASE_SOURCE_TREE/$displaypath"
'
openssl_archive=$(find app/.cxx -type f -name openssl-3.4.4.tar.gz -print -quit)
test -s "$openssl_archive"
mkdir -p "$RELEASE_SOURCE_TREE/upstream-sources"
cp "$openssl_archive" "$RELEASE_SOURCE_TREE/upstream-sources/"
git rev-parse HEAD > "$RELEASE_SOURCE_TREE/SOURCE_REVISION"
tar -czf "$output" -C "$staging" just-tv-launcher-source
