#!/usr/bin/env bash
# Builds a signed release APK for one billing provider and update source and copies it to
# build/release-assets/pianoweave-<billing>-<versionCode>.apk, the name GitHub updates look for. Uploads nothing:
# prints the `gh release create` command to run by hand.
# Usage: scripts/release-apk.sh <google_play|stripe> [github|google_play] [owner/repo]
#   update source defaults to github (only those builds update themselves from a release);
#   owner/repo defaults to UPDATE_REPOSITORY in config.txt.
source "$(dirname "$0")/_common.sh"
billing="$1"; updates="${2:-github}"; repo="$3"
case "$billing" in google_play|stripe) ;; *) echo "usage: $0 <google_play|stripe> [github|google_play] [owner/repo]"; exit 2;; esac
case "$updates" in google_play|github) ;; *) echo "update source must be github or google_play"; exit 2;; esac
config=app/src/main/assets/config/config.txt
[ -z "$repo" ] && repo=$(grep -E '^\s*UPDATE_REPOSITORY\s*=' "$config" 2>/dev/null | head -1 | cut -d= -f2- | tr -d ' "\r')
args=(:app:assembleRelease --console=plain -q "-PbillingProvider=$billing" "-PupdateSource=$updates")
[ -n "$repo" ] && args+=("-PupdateRepository=$repo")
out=$(./gradlew "${args[@]}" 2>&1); status=$?
if [ $status -ne 0 ]; then
  echo "$out" | grep -E '^e: |What went wrong|must|needs|contains' -A3 | head -40
  echo "FAILED"; exit $status
fi
dir=app/build/outputs/apk/release
apk=$(ls -t "$dir"/*.apk | head -1)
version=$(grep -o '"versionCode" *: *[0-9]*' "$dir/output-metadata.json" | grep -o '[0-9]*$')
name=$(grep -o '"versionName" *: *"[^"]*"' "$dir/output-metadata.json" | sed 's/.*"\([^"]*\)"$/\1/')
mkdir -p build/release-assets
target="build/release-assets/pianoweave-$billing-$version.apk"
cp "$apk" "$target"
echo "Wrote $target ($(du -h "$target" | cut -f1); billing $billing, updates $updates)"
[ "$updates" = google_play ] && echo "Note: this build updates through Google Play; it will not update itself from a release."
echo "Publish (after building every billing provider for versionCode $version):"
echo "  gh release create v$name --repo ${repo:-<owner/repo>} --title \"Piano Weave $name\" --notes-file <notes.md> build/release-assets/pianoweave-*-$version.apk"
[ $status -eq 0 ] && echo "OK"
