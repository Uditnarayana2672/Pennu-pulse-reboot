#!/usr/bin/env bash
# S8-C2: speech recognition must stay on the phone. Fails the build if Kotlin or Java source calls the STANDARD Android recogniser
# (it may send audio to Google) or uses the "prefer offline" flag as a stand-in for the on-device one.
# The only allowed recogniser is createOnDeviceSpeechRecognizer. Wired into ./gradlew check (see android/build.gradle.kts).
set -euo pipefail
cd "$(dirname "$0")/.."

pattern='createSpeechRecognizer[[:space:]]*\(|EXTRA_PREFER_OFFLINE'
hits=$(grep -rnE "$pattern" android --include='*.kt' --include='*.java' \
  --exclude-dir=build --exclude-dir=.gradle --exclude-dir=konsist || true)

if [ -n "$hits" ]; then
  echo "check_no_cloud_stt: the standard speech recogniser or EXTRA_PREFER_OFFLINE is used (S8-C2):"
  echo "$hits"
  echo "Use SpeechRecognizer.createOnDeviceSpeechRecognizer only (API 31+)."
  exit 1
fi
echo "check_no_cloud_stt: ok"
