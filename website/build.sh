#!/bin/sh
set -eu
mkdir -p website/dist/docs/assets website/dist/docs/store/screenshots website/dist/site
cp website/index.html website/dist/site/index.html
cp docs/assets/anilumos-logo.svg website/dist/docs/assets/
cp docs/store/screenshots/*.jpg website/dist/docs/store/screenshots/
# Keep relative asset paths valid and serve the landing page at the root.
sed 's|\.\./docs/|/docs/|g' website/index.html > website/dist/index.html
rm -rf website/dist/site

# Publish an isolated design preview without replacing the production homepage.
cp website/redesign.html website/dist/redesign.html
# Stable URL for TV sideloading, independent of the mobile release.
cp website/tv.html website/dist/tv.html

# Verified mobile App Links and browser fallback (same static host, no backend).
mkdir -p website/dist/.well-known
cp website/assetlinks.json website/dist/.well-known/assetlinks.json
cp website/join.html website/dist/join.html
