#!/usr/bin/env bash
# Checks from this Mac that the IBM ICA gateway answers the two shapes the relay uses (P13 part B):
#   1. a tool call (purpose route): POST /chat-models/chat/completions with "tools", not streamed
#   2. a streamed text answer (purpose workflow_explain): the same with "stream": true
# The key is read from the environment, never a file or an argument, so it stays out of shell history and the repo:
#   export ICA_ENDPOINT='https://<host>/<prefix>'   # the part in front of /chat-models
#   export ICA_MODEL='<id from the model list>'
#   read -rs ICA_API_KEY && export ICA_API_KEY      # paste the key, press Enter (nothing is shown)
#   server/scripts/ica-check.sh                      # without ICA_MODEL it lists the models and stops
set -euo pipefail
: "${ICA_ENDPOINT:?set ICA_ENDPOINT}" "${ICA_API_KEY:?set ICA_API_KEY}"
base="${ICA_ENDPOINT%/}/chat-models"
auth=(-H "Authorization: Bearer ${ICA_API_KEY}")

if [[ -z "${ICA_MODEL:-}" ]]; then
  echo "== models"
  curl -sS "${auth[@]}" "$base/models" | python3 -c 'import json,sys; d=json.load(sys.stdin); [print(m.get("id"), "-", m.get("name","")) for m in d.get("data",[])]'
  exit 0
fi

echo "== 1. tool call (route)"
curl -sS -w '\nHTTP %{http_code} in %{time_total}s\n' "${auth[@]}" -H 'content-type: application/json' "$base/chat/completions" -d @- <<JSON
{"model":"${ICA_MODEL}","stream":false,"max_tokens":200,
 "messages":[{"role":"system","content":"Call the tool once for the message. Pick the amount by id."},
             {"role":"user","content":"{\"words\":[\"auto\",\"250\"],\"amounts\":[{\"id\":\"a1\",\"words\":[1,1]}]}"}],
 "tools":[{"type":"function","function":{"name":"log_entry","description":"Record one expense.",
   "parameters":{"type":"object","properties":{"words":{"type":"array","items":{"type":"integer"}},"amount":{"type":"string"}},
   "required":["words","amount"]}}}]}
JSON

echo "== 2. streamed text (workflow_explain)"
curl -sS -N -w '\nHTTP %{http_code} in %{time_total}s\n' "${auth[@]}" -H 'content-type: application/json' "$base/chat/completions" -d @- <<JSON
{"model":"${ICA_MODEL}","stream":true,"max_tokens":60,"stream_options":{"include_usage":true},
 "messages":[{"role":"system","content":"Answer in one short sentence."},{"role":"user","content":"Say hello to a Penny Pulse tester."}]}
JSON
