#!/usr/bin/env bash
# Fails if sample/mock values from the design comp leak into production sources.
# Wire into: ./gradlew check (Exec task) and .claude/settings.json PostToolUse hook.
set -euo pipefail
ROOT="${1:-.}"
LIST="$ROOT/design/sample-data-blocklist.txt"
status=0
while IFS= read -r needle; do
  [[ -z "$needle" || "$needle" == \#* ]] && continue
  hits=$(grep -rnF --include='*.kt' --include='*.xml' --include='*.kts' -- "$needle" \
        "$ROOT"/android/app/src/main "$ROOT"/android/core/*/src/main "$ROOT"/android/feature/*/src/main 2>/dev/null \
        | grep -vE '/preview/|Preview[A-Za-z]*\.kt|/res/values/strings.xml:.*(hint|example)' || true)
  if [[ -n "$hits" ]]; then echo "SAMPLE DATA LEAK: \"$needle\""; echo "$hits"; status=1; fi
done < "$LIST"
exit $status
