#!/usr/bin/env bash
set -euo pipefail
: "${GITHUB_SHA:?GitHub commit required}"

semver='^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$'
if git tag --points-at "$GITHUB_SHA" | grep -E "$semver"; then
  echo "The deployed commit already has a release tag."
  exit 0
fi

latest=$(git tag --list --sort=-version:refname | awk '/^v(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)$/ && !found { print; found=1 }')
if [[ -z "$latest" ]]; then
  tag=v1.0.0
else
  tag="${latest%.*}.$((${latest##*.} + 1))"
fi

git tag "$tag" "$GITHUB_SHA"
git push origin "refs/tags/$tag"
