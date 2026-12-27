#!/usr/bin/env bash
# Prints the text of a release: what the changelog says about it, which file to take, and all
# commits since the release before.
# Usage: release-notes.sh <version>
set -euo pipefail

version=$1
cd "$(dirname "$0")/.."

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

changes=$(section "$version")
[[ -n $changes ]] || changes=$(section Unreleased)
printf '%s\n\n' "$changes"

# The app shows only what stands above this line.
cat <<'TEXT'
---

**Which file?** `arm64-v8a` is right for almost every phone from the last years, including the
Galaxy S23. `armeabi-v7a` is for old phones with 32 bits, `x86` and `x86_64` are for emulators and
some Chromebooks. `universal` runs on all of them, but it is more than three times as large.

`SHA256SUMS.txt` contains the checksums of all files.
TEXT

# A finished version lists everything since the last finished one, not since its last candidate.
pattern='*-none*'
[[ $version == *-* ]] || pattern='*-*'
previous=$(git describe --tags --abbrev=0 --match 'v*' --exclude "$pattern" HEAD 2> /dev/null || true)
if [[ -n $previous ]] && git merge-base --is-ancestor "$previous" "$fork"; then
  previous= # One of Seal's
fi
printf '\n<details><summary>All commits since %s</summary>\n\n' "${previous:-the fork from Seal}"
git log --no-merges --format='- %s (%h)' "${previous:-$fork}..HEAD"
printf '\n</details>\n'
