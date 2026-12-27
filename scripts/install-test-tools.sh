#!/bin/bash
# install-test-tools.sh [folder] : puts gallery-dl into the folder, for the tests that run the real
# one. On a runner of GitHub Actions it also installs ffmpeg and mutagen, and tells the next steps
# where gallery-dl is.
set -euo pipefail

packages=${1:-${RUNNER_TEMP:?name a folder}/gallery-dl}
if [ -n "${CI:-}" ]; then
    sudo apt-get update -qq
    sudo apt-get install -y -qq --no-install-recommends ffmpeg python3-mutagen
fi
python3 -m pip install --quiet --no-deps --only-binary :all: --require-hashes \
    --target "$packages" --requirement "$(dirname "$0")/gallery-dl.txt"
if [ -n "${GITHUB_ENV:-}" ]; then echo "GALLERY_DL_PACKAGES=$packages" >> "$GITHUB_ENV"; fi
