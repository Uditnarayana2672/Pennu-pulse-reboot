# Golden transcripts (P14 F2)

One file per language, made from the J2 route-check messages (`server/scripts/route-check/messages.json`): `text` is what a good
recogniser would return, `amountsMinor` the amounts (paise) the phone's own normalisers must find in it, `intents` what the cloud route
is expected to pick (checked by the J2 script, not here). Run by `GoldenTranscriptTest` in `:core:ai`: spoken text -> speech session -> harness
intake unchanged (S8-C11), then `Preparer` finds every expected amount.
