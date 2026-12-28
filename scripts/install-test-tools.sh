#!/bin/bash
# install-test-tools.sh [--newest] [folder] : puts gallery-dl into the folder, for the tests that run
# the real one. On a runner of GitHub Actions it also installs ffmpeg and mutagen, and tells the next
# steps where gallery-dl is.
# With --newest, it takes what phones download today: the newest gallery-dl instead of the pinned one,
# and also the newest nightly of yt-dlp.
set -euo pipefail

newest=
if [ "${1:-}" = --newest ]; then
    newest=yes
    shift
fi
packages=${1:-${RUNNER_TEMP:?name a folder}/gallery-dl}
if [ -n "${CI:-}" ]; then
    sudo apt-get update -qq
    sudo apt-get install -y -qq --no-install-recommends ffmpeg python3-mutagen
fi
if [ -z "$newest" ]; then
    python3 -m pip install --quiet --no-deps --only-binary :all: --require-hashes \
        --target "$packages" --requirement "$(dirname "$0")/gallery-dl.txt"
else
    # Phones only take packages without machine code.
    python3 -m pip install --upgrade --only-binary :all: --platform any --target "$packages" gallery-dl
    # GitHub redirects to the newest release. Both files have to come from the same one.
    file=$(curl --fail --silent --show-error --retry 3 --output /dev/null --write-out '%{redirect_url}' \
        https://github.com/yt-dlp/yt-dlp-nightly-builds/releases/latest/download/yt-dlp)
    echo "Downloading $file"
    (
        cd "$packages"
        curl --fail --silent --show-error --retry 3 --location --remote-name-all \
            "$file" "$(dirname "$file")/SHA2-256SUMS"
        sha256sum --check --ignore-missing SHA2-256SUMS
    )
    if [ -n "${GITHUB_ENV:-}" ]; then echo "YT_DLP=$packages/yt-dlp" >> "$GITHUB_ENV"; fi
fi
if [ -n "${GITHUB_ENV:-}" ]; then echo "GALLERY_DL_PACKAGES=$packages" >> "$GITHUB_ENV"; fi
