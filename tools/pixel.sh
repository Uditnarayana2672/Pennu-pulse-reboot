#!/usr/bin/env bash
# usage: tools/pixel.sh <reference-name> <feature-module> <screenshot-name> [out.png]
# e.g. tools/pixel.sh categories categories categories
set -euo pipefail
cd "$(dirname "$0")/.."
out="${4:-/tmp/pixel_$3.png}"
/private/tmp/claude-501/venv/bin/python tools/pixel_compare.py "design/reference/$1.png" "android/feature/$2/src/test/screenshots/$3.png" "$out"
echo "side-by-side (reference | rendered | 4x difference): $out"
