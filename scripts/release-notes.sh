#!/usr/bin/env bash
# Prints the text of a release: what the changelog says about it, which file to take, and where to see
# all commits since the release before.
# Usage: release-notes.sh <version> [preview]
set -euo pipefail

version=$1
flavor=${2:-}
cd "$(dirname "$0")/.."

repository=https://github.com/Brokoli5191/selkie
# Selkie's own history begins after this commit of Seal.
fork=dc3ddca9115bb3ad86635d6fe1d58a41559670a6

section() {
  # The part of the changelog from the heading of a version to the next heading, without links.
  awk -v heading="## [$1]" '
    index($0, heading) == 1 { found = 1; next }
    found && (/^## \[/ || /^\[[^]]+\]: / || /^---$/) { exit }
    found { print }
  ' CHANGELOG.md | sed -e '/./,$!d'
}

# Makes one line of every paragraph. In a release, GitHub shows each line break of the text as one.
unwrap() {
  awk '
    function finish() { if (line != "") print line; line = "" }
    /^ *$/ { finish(); print; next }
    /^#/ || /^ *- / { finish(); line = $0; next }
    { sub(/^ +/, ""); line = line == "" ? $0 : line " " $0 }
    END { finish() }
  '
}

if [[ $flavor == preview ]]; then
  unwrap <<TEXT
This is a preview for testing, and [this list]($repository/blob/main/docs/DEVICE_TEST.md) says what to
try. It is an app of its own, so you can have it on your phone together with Selkie. Every preview is
signed with a new key, and Android does not install one over the other. Uninstall the old one first. A
backup keeps your settings and the list of your downloads.

TEXT
fi

changes=$(section "$version")
[[ -n $changes ]] || changes=$(section Unreleased)
unwrap <<< "$changes"
echo

# The app shows only what stands above this line.
unwrap <<'TEXT'
---

**Which file?** Almost every phone from the last years needs `arm64-v8a`. `armeabi-v7a` is for old phones
with 32 bits, `x86` and `x86_64` are for emulators and some Chromebooks. `universal` runs on all of them but
is more than three times the size.

`SHA256SUMS.txt` has the checksums of all files.

TEXT

# A finished version goes back to the last finished one, not to its last candidate.
pattern='*-none*'
[[ $version == *-* ]] || pattern='*-*'
previous=$(git describe --tags --abbrev=0 --match 'v*' --exclude "$pattern" HEAD 2> /dev/null || true)
if [[ -n $previous ]] && git merge-base --is-ancestor "$previous" "$fork"; then
  previous= # One of Seal's
fi
tag=v$version
[[ $flavor != preview ]] || tag=preview-$version
echo "[All commits since ${previous:-the fork from Seal}]($repository/compare/${previous:-$fork}...$tag)"
