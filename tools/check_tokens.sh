#!/usr/bin/env bash
# CLAUDE.md rule 7 / architecture E1: no literal colour, radius, font size or 1dp border in :feature:* or :app.
# Fails the build on any hit. Theme tokens live in :core:ui only.
set -euo pipefail
cd "$(dirname "$0")/../android"
paths=(feature app/src/main/kotlin)
pattern='Color\(0x|Color\(red|fontSize *= *[0-9]|[0-9]\.sp\b|RoundedCornerShape\([0-9]|CornerRadius\([0-9]|\.border\([0-9]+\.dp|Color\.(Red|Green|Blue|Black|White)\b'
if grep -rnE "$pattern" "${paths[@]}" --include='*.kt' | grep -v '/build/' ; then
  echo "TOKEN VIOLATION: use PennyTheme tokens (colors/radii/type/spacing) instead of literals." >&2
  exit 1
fi
echo "token check passed"
