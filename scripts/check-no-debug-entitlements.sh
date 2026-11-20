#!/usr/bin/env bash
# S6-C15: DebugEntitlements (the pretend-plan switcher) must exist ONLY in the debug source set and the debug build.
# Fails if it is anywhere else in the source, or inside the release or internal build.
#   bash scripts/check-no-debug-entitlements.sh            source check + build check (build the three variants first)
#   bash scripts/check-no-debug-entitlements.sh --source   source check only
# Run through Gradle: ./gradlew verifyNoDebugEntitlements  (assembles debug, release and internal first)
set -euo pipefail
cd "$(dirname "$0")/.."
status=0
fail() { echo "FAIL: $1"; status=1; }

# 1. Source folders: only android/app/src/debug may mention it.
hits=$(grep -rln --include='*.kt' --include='*.xml' -e 'DebugEntitlements' android/app/src android/core/*/src android/feature/*/src android/tools/*/src 2>/dev/null \
  | grep -v '/build/' | grep -v '^android/app/src/debug/' || true)
[[ -n "$hits" ]] && fail "DebugEntitlements named outside android/app/src/debug:"$'\n'"$hits"

[[ "${1:-}" == "--source" ]] && { [[ $status -eq 0 ]] && echo "OK (source)"; exit $status; }

# 2. Builds. A minified build renames classes, so look for what survives renaming: the class in R8's mapping file, and the
#    string literals the class carries (the broadcast action and the preferences name), in every dex file and in the manifest.
# (Python, not `strings`: the binary manifest keeps its text as UTF-16, which macOS `strings` cannot read.)
scan_apk() { # prints every needle found in the dex files and manifest of one apk
  python3 - "$1" <<'PY'
import re, sys, zipfile
needles = ["DebugEntitlements", "app.pennypulse.debug.ENTITLEMENT", "debug_entitlements"]
found = set()
with zipfile.ZipFile(sys.argv[1]) as z:
    for name in z.namelist():
        if name == "AndroidManifest.xml" or re.fullmatch(r"classes\d*\.dex", name):
            data = z.read(name)
            for n in needles:
                if n.encode() in data or n.encode("utf-16-le") in data:
                    found.add(f"{n} in {name}")
print("\n".join(sorted(found)))
PY
}
apk_of() { ls android/app/build/outputs/apk/"$1"/*.apk 2>/dev/null | head -1; }

for variant in release internal; do
  apk=$(apk_of "$variant")
  [[ -z "$apk" ]] && { fail "no $variant APK: run ./gradlew :app:assemble${variant^}"; continue; }
  found=$(scan_apk "$apk")
  [[ -n "$found" ]] && fail "$variant build contains the debug stand-in:"$'\n'"$found"
  mapping="android/app/build/outputs/mapping/$variant/mapping.txt"
  if [[ -f "$mapping" ]] && grep -q 'DebugEntitlements' "$mapping"; then fail "$variant mapping.txt lists DebugEntitlements"; fi
  echo "checked $variant: $(basename "$apk")"
done

# 3. Positive control: the same scan MUST find it in the debug build, or this check proves nothing.
debug_apk=$(apk_of debug)
if [[ -z "$debug_apk" ]]; then fail "no debug APK for the control: run ./gradlew :app:assembleDebug"
elif [[ -z "$(scan_apk "$debug_apk")" ]]; then fail "control failed: the scan did not find DebugEntitlements in the debug build, so it cannot be trusted"
else echo "control ok: found in the debug build, as it should be"; fi

[[ $status -eq 0 ]] && echo "OK: release and internal builds contain no DebugEntitlements"
exit $status
