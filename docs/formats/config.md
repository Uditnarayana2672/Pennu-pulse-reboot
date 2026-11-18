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
`meta {schemaVersion, configVersion, channel "test"|"prod", issuedAt}`, `killSwitches {key: bool}`, `features {key: [plans]}`, `limits {..}` (step 4 reads `mistakeCheck`, `budgetWarning`, `quotes`, `insights`; see [content.md](content.md)), `content` (step 4, [content.md](content.md)), plus carried-but-unused `campaigns, workflows, smsTemplates, ads, cfoPacks, models`.

## Reading rules
- Unknown sections, fields and feature keys are ignored. A section that fails validation is skipped and the rest applies. A bad `meta` rejects the file.
- `configVersion` must be strictly greater than the cached one (checked by the cache in `:core:config`).
- Any failure keeps the last good copy; first install uses the bundled copy. `screens_all` and `reads_basic` can never be switched off.
- Step 3: a key the file lists with `"free"` is allowed; a key not listed is not. The full plan resolution (LLD 05 §2) replaces that later; nothing should hard-code "free".

## Signing
```
./gradlew :tools:configsigner:run --args="keygen --out ~/.pennypulse/keys"
./gradlew :tools:configsigner:run --args="sign --in config/source/test.json --key ~/.pennypulse/keys/<keyId>.key --keyId <keyId> --out build/signed/test.json"
./gradlew :tools:configsigner:run --args="verify --in build/signed/test.json --pub <public key base64>"
```
Relative paths are from the repository root.

## Source files
`config/source/prod.json` enables only keys whose code exists today (`screens_all`, `reads_basic`, and from step 4 `mistake_check`, `quotes`, `insights`); every other key is absent, so the gate says no. `test.json` may enable more for testing. `example.json` holds placeholder campaigns and content for documentation and tests and is never signed or published. `ConfigSourceFilesTest` locks these rules.

## Build types and trust
| Build | Channel and URL | Trusts | Bundled copy |
| --- | --- | --- | --- |
| debug | test, `https://pennypulse.co.in/config/v1/test.json` | `dev-1` | `app/src/debug/assets/config/bundled.json` (test, signed `dev-1`) |
| internal (testers, signed like release) | test, same URL | `dev-1` and `prod-1` | `app/src/internal/assets/config/bundled.json` |
| release | prod, `https://pennypulse.co.in/config/v1/prod.json` | `prod-1` only | `app/src/release/assets/config/bundled.json` (prod, signed `prod-1`) |

## Publishing
1. Edit `config/source/<channel>.json` (`test` or `prod`).
2. Raise `meta.configVersion` by at least one. A file that is not newer than what the app has is rejected.
3. Sign from the repository root (use `dev-1` for test, `prod-1` for prod):
   ```
   ./gradlew :tools:configsigner:run --args="sign --in config/source/<channel>.json --key $HOME/.pennypulse/keys/<keyId>.key --keyId <keyId> --out build/signed/<channel>.json"
   ```
4. Check it: `... --args="verify --in build/signed/<channel>.json --pub <public key base64>"` must print `OK`.
5. Copy `build/signed/<channel>.json` to the `penny-pulse-site` repository as `config/v1/<channel>.json`, commit and push. GitHub Pages serves it at `https://pennypulse.co.in/config/v1/<channel>.json` within a few minutes (`cache-control: max-age=600`).
6. Phones pick it up at the next 6-hour refresh or the next app start after 6 hours. A debug build logs `config applied v=<n>` (tag `PennyConfig`; the version only, never the payload).

To roll back a bad publish, publish a corrected file with a higher `configVersion`; never republish an older number.

When a new release should start with newer defaults, re-sign the bundled copy for that build type and rebuild. The app uses the newest valid of cache, previous and bundled.

## Public keys
`dev-1`: `MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAEBrQrFFzZxpLpftGQ/MGlzaUN9wKUNLfjpng12vUxYN7RBknd/dV2sLqsEzCAbsxvZl7UIW9VukRp/rItsr8JLQ==`
`prod-1`: `MFkwEwYHKoZIzj0CAQYIKoZIzj0DAQcDQgAE2ZrBsuMsxQ5IWW7OM7G9fWBFqvEOHbEOL7S/uObtQgQ3fG9Bom8uKVO0j8EyBcPHkhh9RlHzLFhZiBTcPg5Gog==`
