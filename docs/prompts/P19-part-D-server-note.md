# P19 part D: server note for Udit (nothing deployed)

N1 reads payment strength ("only on EMI", "EMI options?", "no EMI") on the phone with `PaymentHints` (English, Hinglish, Hindi) and sets the `emi` slot in `LaneSelector.resolve`. No server change is needed for part D to work.

Optional later, only if you want the cloud understand step to see the hint too:
1. Extend the understand prompt so a Question segment may carry `emi: considering|only|excluded`, and add the field to `SegmentFields.Question` (a format bump: STOP and ask first).
2. Deploy: `cd server && <your usual deploy command>` — I did not run it and will not.

Still needed from you: a verified helpline for `tmpl.afford.distress` (the template currently names no number), and re-signing the debug, internal and release `bundled.json` config copies (needs your key).
