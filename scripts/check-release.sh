#!/usr/bin/env bash
# Checks the APKs of a release before anybody can download them.
# Usage: check-release.sh <version> <folder> [preview]
set -euo pipefail

version=$1
folder=$2
name=Selkie-$version
id=app.brokoli5191.selkie
if [[ ${3:-generic} != generic ]]; then
  name+=-$3
  id+=.$3
fi
tools=$(find "${ANDROID_HOME:?}/build-tools" -mindepth 1 -maxdepth 1 | sort -V | tail -1)

fail() {
  echo "::error::$1"
  exit 1
}

# The same formula as in buildSrc, on purpose written down a second time.
[[ $version =~ ^([0-9]+)\.([0-9]+)\.([0-9]+)(-rc([0-9]+))?$ ]] || fail "$version is not a version"
base=$(((BASH_REMATCH[1] * 1000000 + BASH_REMATCH[2] * 10000 + BASH_REMATCH[3] * 100 + ${BASH_REMATCH[5]:-99}) * 10))

index=0
for abi in universal armeabi-v7a arm64-v8a x86 x86_64; do
  apk="$folder/$name-$abi.apk"
  [[ -f $apk ]] || fail "$apk is missing"

  certificates=$("$tools/apksigner" verify --print-certs "$apk") || fail "$apk is not signed"
  grep -q "CN=Android Debug" <<< "$certificates" && fail "$apk is signed with a debug key"

  badging=$("$tools/aapt2" dump badging "$apk")
  package=${badging%%$'\n'*}
  expected="package: name='$id' versionCode='$((base + index))' versionName='$version'"
  [[ $package == "$expected"* ]] || fail "$apk says $package, expected $expected"
  processors=$abi
  [[ $abi == universal ]] && processors="arm64-v8a armeabi-v7a x86 x86_64"
  code=$(grep "^native-code:" <<< "$badging" | tr -d "'") || fail "$apk has no native code"
  [[ $code == "native-code: $processors" ]] || fail "$apk has $code, expected $processors"
  echo "$apk: $((base + index)), $(grep -m1 "certificate SHA-256" <<< "$certificates")"
  index=$((index + 1))
done

[[ $(find "$folder" -name "*.apk" | wc -l) == 5 ]] || fail "There are more APKs than expected in $folder"
