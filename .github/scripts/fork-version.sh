#!/usr/bin/env bash
# Works out the fork's version from commit messages, walking the branch's first-parent history
# from the repository's first commit up to HEAD.
#
#   [release-major]  major + 1, minor = 0
#   [release]        minor + 1
#   [pre-release]    patch + 1, publishes a GitHub pre-release (not marked latest)
#   any other commit counts toward the last number
#
# The last number: a release sets it to the number of commits it ships (commits since the
# previous release), then every later commit adds one (1.3.4 + 7 commits + [release] -> 1.4.7,
# next commit 1.4.8). So within a minor version it only ever goes up.
#
# Prints: name=<x.y.z> code=<versionCode> release=<true|false> prerelease=<true|false> to stdout.
set -euo pipefail

# .github/fork-version-base holds "<version> <versionCode>" of the repository's first commit.
read -r base_version base_code < .github/fork-version-base
base_commit=$(git rev-list --max-parents=0 --first-parent HEAD | tail -n 1)
IFS=. read -r major minor _ <<< "$base_version"

patch=0
since_release=0
is_release=false
is_prerelease=false
while IFS= read -r -d '' message; do
  is_release=false
  is_prerelease=false
  if [[ "$message" == *"[release-major]"* ]]; then
    major=$((major + 1)); minor=0; patch=$since_release; since_release=0; is_release=true
  elif [[ "$message" == *"[release]"* ]]; then
    minor=$((minor + 1)); patch=$since_release; since_release=0; is_release=true
  elif [[ "$message" == *"[pre-release]"* ]]; then
    since_release=$((since_release + 1)); patch=$((patch + 1)); is_release=true; is_prerelease=true
  else
    since_release=$((since_release + 1)); patch=$((patch + 1))
  fi
done < <(git log --first-parent --reverse --format='%B%x00' "$base_commit..HEAD")

# Grows by one per commit, so every build installs over the previous one.
commits=$(git rev-list --first-parent --count "$base_commit..HEAD")
echo "name=$major.$minor.$patch"
echo "code=$((base_code + commits))"
echo "release=$is_release"
echo "prerelease=$is_prerelease"
