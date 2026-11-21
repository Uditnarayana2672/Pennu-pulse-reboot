# Normaliser fixtures, v1

Handwritten messages and the candidates the phone's preparer must find in them (P13 part D, LLD 21 §4). One file per wave 1 language:
`android/core/formats/src/test/resources/normaliser/{en,hinglish,hi}.json`, at least 100 cases each. The local-model training repo
reuses these files, so the format only grows: new fields are optional, nothing is renamed or removed. Types: `NormaliserFixtures` in
`:core:formats`; `NormaliserFixturesTest` in `:core:ai` runs every case.

```json
{ "v": 1, "language": "hinglish", "cases": [
  { "text": "kal auto pe 250 lage", "today": "2026-11-22", "amounts": [25000], "dates": ["2026-11-21"],
    "note": "FC-143: past verb, kal = yesterday" } ] }
```

| Field | Meaning |
|---|---|
| `text` | the message as typed |
| `today` | the date the message is read on (ISO) |
| `amounts` | amounts written in the message, in paise, in the order their words appear |
| `computed` | amounts code adds: products ("2 coffee 150 each" gives 30000) and remainders ("1000 ... rest") |
| `dates` | date candidates in order; "kal" with no verb gives both yesterday and tomorrow |
| `times` | "HH:mm" (reminders); a time's number is never an amount |
| `strong` | the amounts with ₹, rs or rupees written next to them |
| `note` | why the case exists (an FC number, a rule) |

Candidates say what a message COULD mean; which one is right is the model's choice (by id) or an ask-back, never the normaliser's.
