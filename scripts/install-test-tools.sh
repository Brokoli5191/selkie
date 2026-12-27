#!/bin/bash
# Installs what the tests with the real yt-dlp and gallery-dl need, on a runner of GitHub Actions.
set -euo pipefail

sudo apt-get update -qq
sudo apt-get install -y -qq --no-install-recommends ffmpeg python3-mutagen

packages="$RUNNER_TEMP/gallery-dl"
python3 -m pip install --quiet --no-deps --only-binary :all: --require-hashes \
    --target "$packages" --requirement "$(dirname "$0")/gallery-dl.txt"
echo "GALLERY_DL_PACKAGES=$packages" >> "$GITHUB_ENV"
