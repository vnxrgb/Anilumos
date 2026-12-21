#!/bin/sh
set -eu
# Keep the shared design tokens in one source file, then inline the same trusted
# CSS in the public pages. This preserves the invite page's strict CSP.
test -s website/app-ui.css
render_page() {
  sed 's|\.\./docs/|/docs/|g' "$1" | awk -v appcss="website/app-ui.css" '
    {
      at = index($0, "</head>")
      if (at > 0) {
        print substr($0, 1, at - 1)
        print "<style id=\"anilumos-app-ui\">"
        while ((getline line < appcss) > 0) print line
        close(appcss)
        print "</style>"
        print substr($0, at)
      } else print
    }
  ' > "$2"
}

mkdir -p website/dist/docs/assets website/dist/docs/store/screenshots website/dist/site
cp website/index.html website/dist/site/index.html
cp docs/assets/anilumos-logo.svg website/dist/docs/assets/
cp docs/store/screenshots/*.jpg website/dist/docs/store/screenshots/
# Keep relative asset paths valid and serve the landing page at the root.
render_page website/index.html website/dist/index.html
rm -rf website/dist/site

# Publish an isolated design preview without replacing the production homepage.
cp website/redesign.html website/dist/redesign.html
# Stable URL for TV sideloading, independent of the mobile release.
render_page website/tv.html website/dist/tv.html

# Verified mobile App Links and browser fallback (same static host, no backend).
mkdir -p website/dist/.well-known
cp website/assetlinks.json website/dist/.well-known/assetlinks.json
render_page website/join.html website/dist/join.html
