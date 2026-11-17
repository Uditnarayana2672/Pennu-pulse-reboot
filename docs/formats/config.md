# Signed config (schema 1)

A JSON file the app downloads, checks against pinned public keys, caches and reads. Format: LLD 05 §5. Code: `core/formats` (`Config.kt`), tool: `android/tools/configsigner`.

## Envelope (what is published)
```json
{ "keyId": "pp-1a2b3c4d", "payload": "<base64 of the exact payload bytes>", "signature": "<base64 DER ECDSA>" }
```
- Algorithm: ECDSA P-256 with SHA-256 (`SHA256withECDSA`). Ed25519 is not used: minSdk 26, Ed25519 is built in only from API 33 (P9-C3; LLD 05 §5 still says Ed25519 and needs a correction).
- The signature covers the decoded payload bytes exactly. The app verifies first, then decodes.
- Public keys are pinned in the app (X.509 SPKI, base64) by `keyId`. Private keys (PKCS#8) live in `~/.pennypulse/keys/` and a password manager, never in the repo (`*.key`, `*.pem` are git-ignored; `keygen` refuses any folder inside a git repository).

## Payload
`meta {schemaVersion, configVersion, channel "test"|"prod", issuedAt}`, `killSwitches {key: bool}`, `features {key: [plans]}`, `limits {..}` (display only), plus carried-but-unused `campaigns, content, workflows, smsTemplates, ads, cfoPacks, models`.

## Reading rules
- Unknown sections, fields and feature keys are ignored. A section that fails validation is skipped and the rest applies. A bad `meta` rejects the file.
- `configVersion` must be strictly greater than the cached one (checked by the cache in `:core:config`).
- Any failure keeps the last good copy; first install uses the bundled copy. `screens_all` and `reads_basic` can never be switched off.
- Step 3: every key lists `"free"`. The full plan resolution (LLD 05 §2) replaces that later; nothing should hard-code "free".

## Signing
```
./gradlew :tools:configsigner:run --args="keygen --out ~/.pennypulse/keys"
./gradlew :tools:configsigner:run --args="sign --in config/source/test.json --key ~/.pennypulse/keys/<keyId>.key --keyId <keyId> --out build/signed/test.json"
./gradlew :tools:configsigner:run --args="verify --in build/signed/test.json --pub <public key base64>"
```
Relative paths are from the repository root.

## Publishing
See part D of `docs/prompts/P9-steps2-3-formats-and-config.md` (filled in at the end of P9): edit `config/source/<channel>.json`, bump `configVersion`, sign, copy to `penny-pulse-site` at `config/v1/<channel>.json`, push.
