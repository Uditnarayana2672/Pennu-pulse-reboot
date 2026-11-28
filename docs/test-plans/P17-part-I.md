# Spending engine on your phone (P17 part I)

APK: `Phone builds/P17-I/PennyPulse-P17-internal.apk` (version 0.3.0, 64-bit ARM, Android 8.0 or later). It carries test config **version 9**, which has the `diagnose_spending` playbook.

## Before you start

1. **Use a spare phone or a spare Android user.** The tests delete all data and change the phone's date. Don't run them on your real ledger.
2. **Install.** Open the APK in Files and choose Install, or run `adb install -r PennyPulse-P17-internal.apk`. If Android reports a signing conflict, don't uninstall an app that holds real data.
3. **Deploy the AI relay** (needed only for the online rows, P1–P7). From the repo root:
   ```
   cd server
   supabase functions deploy ai-converse --yes --project-ref snrkfyncxakbkgjfbxxy
   ```
4. **Tester plan (before 1 Dec).** The Free plan in force has no chat logging, setup or settings, and 10 cloud questions. If a row shows a locked note, run `server/scripts/grant-tester.sql` with your Support ID (Settings → Account).
5. **Sign in, on the real date, with a network.** A signed-out phone gives no chat answers, even offline.
6. Optional, for the counts in row M1: `adb logcat -s PennyAgentMetrics:I '*:S'`.

**Publishing the config is not needed for this test.** If you publish later: the live file is version 8, so the first publish makes version 9, which this APK ignores because it already has 9. Publish again to reach 10 if this phone must receive the change.

```
cd server && supabase functions deploy config-publish --yes --project-ref snrkfyncxakbkgjfbxxy && cd ..
node server/scripts/admin-publish.mjs publish test --dry-run
node server/scripts/admin-publish.mjs publish test
```

## The three demos (offline, with the phone's date set back)

The figures below appear only with the stated date, because forecasts and "same days last month" depend on today. They come from running the same entries through the engine on a computer. Setting a phone's date back has **not** been tried with this app: if you get a sign-in or locked note afterwards, mark the demos **blocked** and say what it showed.

For each demo: Settings → delete all data, set up with **salary day 1**, sign in if asked, set the limit, then turn on **airplane mode** and set the date. Add each entry on the add screen with its date and note. Leave the time alone.

### Demo A: lunch rose by ₹210. Date: 24 Nov 2026

Limit: Food ₹8,000.

| Entries | Dates |
|---|---|
| Food ₹180, note `lunch` | 1, 5, 7, 9, 13, 15, 19, 21 Oct and 2, 4, 6, 10, 12, 16, 18, 20 Nov (16 entries) |
| Food ₹35, note `lunch` | 2, 4, 6, 10, 12, 16 Nov (6 entries) |
| Shopping ₹20, one word each as the note | 2 Oct `pen`, 3 `soap`, 6 `stamp`, 8 `key`, 10 `tape`, 12 `glue`, 14 `comb`, 16 `salt`, 17 `rope`, 20 `bulb`, 22 `card`, 23 `mug`; 3 Nov `pin`, 5 `map`, 7 `cap`, 9 `fan`, 11 `jar`, 13 `net`, 14 `oil`, 17 `bag`, 19 `ink`, 21 `box`, 23 `nail` (23 entries) |

The Shopping rows tell Penny you were logging on those days. With too few logged days it makes no habit claims.

| # | Ask | Expected |
|---|---|---|
| A1 | Why is food more than last month? | "You spent ₹1,650, against ₹1,440 in the comparable days before: ₹210 more." Then: your "lunch" payments are new, +₹210; 14 payments over 8 days; a smaller payment of about ₹35 came with the ₹180 one on 6 of 8 days. **No "office", "egg" or "puff" anywhere.** |

### Demo B: Church Street. Date: 24 Nov 2026

Limit: Food ₹8,000.

| Entries | Dates |
|---|---|
| Food ₹400, no note | each day 1–14 Nov (14 entries) |
| Food ₹3,000, note `dinner with friends` | 21 Nov |
| Transport ₹200, note `Church Street` | 21 Nov |

| # | Ask | Expected |
|---|---|---|
| B1 | Why is food so high this month? | "Food is ₹600 over its ₹8,000 budget." On 21 Nov, ₹3,000 in Food stood out, 35% of Food; the rest was ₹5,600. A forecast chart and cards may follow. |
| B2 | Tell me more | "On the same day you also logged ₹200 in Transport, "Church Street"." **It must not say "after", "partied" or that the ride was for the dinner.** The ride isn't in the first answer; say if you think it should be. |
| B3 | Without that dinner? | Food is ₹5,600 and within its limit. Transport is unchanged. |

### Demo C: ₹400 left and the ₹680 gap. Date: 20 Nov 2026

Limit: Food ₹8,000.

| Entries | Dates |
|---|---|
| Food ₹180, note `lunch` | every weekday 2–20 Nov (15 entries) |
| Food ₹100, note `tea` | every weekday 2–20 Nov (15 entries) |
| Food ₹3,400, note `party order` | 14 Nov |

| # | Ask | Expected |
|---|---|---|
| C1 | Will I stay within my food budget? | About ₹9,280 by 30 Nov, ₹1,280 over. "lunch" alone is expected to add ₹1,080, more than the ₹400 left. "tea": ₹600 more. The chart ends at the same ₹9,280. |
| C2 | What can I do? | Lunch half as often saves about ₹540, none about ₹1,080. Tea: about ₹300 and ₹600. With none of those, the ₹1,280 would be covered. Food is a built-in category, so **no question** is asked. |
| C3 | Look for the ₹680 gap | **Known gap:** the phone can't read "what if I skip all the tea?" by itself, and its offline answers don't state "₹680 over". By the figures, ₹9,280 − ₹600 = ₹8,680, which is ₹680 over. Online, ask the question and record whether Penny states ₹8,680 and ₹680. |

## Follow-ups, choices and money back (offline, on demo C's data)

| # | Do this | Expected |
|---|---|---|
| F1 | "Where and when did I overspend, excluding EMI?" → "Tell me more" → "What about weekends?" → "And the third highest?" | Each keeps the same scope. Weekends give a per-weekend-day figure, or say there is nothing. With one category, "third highest" says how many exist. |
| F2 | Make your own category "Snacks" with a ₹1,000 limit. Add ₹150 with note `chai` on each weekday 2–20 Nov. Ask "Will I stay within my snacks budget?", then "What can I do?" | One question after the answer: **Usually flexible · Only this month · Keep them**. Tap **Only this month**: the answer updates and now suggests it. Asking again doesn't ask the question. |
| F3 | "keep food this month", then "don't show this again" after an answer that names a habit | Each makes a row in the review form. Nothing changes until you tap Save. |
| F4 | Settings → Things Penny knows about you | Your choices are under "What you keep or can cut"; the hidden item is under "Hidden". Removing a line puts things back. |
| F5 | Add Food ₹4,000, note `team dinner`, 17 Nov, and income ₹2,500, note `dinner share`, 19 Nov. Ask "What did that dinner cost me?" | Penny asks whether the ₹2,500 was for the ₹4,000 payment, with **Yes, it was** and **No**. No figure has changed yet. |
| F6 | Tap **Yes, it was**, Save, and ask again | "You paid ₹4,000 … ₹2,500 came back, so it cost you ₹1,500." Budget and Analysis still show ₹4,000 and ₹2,500. "Things Penny knows" lists it under "Money that came back"; removing it restores ₹4,000 in chat. |
| F7 | Remove that line, ask again, tap **No**, then ask once more | The question for that pair never returns. |

## Online (set the date back to real first, then turn off airplane mode)

| # | Do this | Expected |
|---|---|---|
| P1 | On any data with an overspend, ask why. Open the trace. | The phone's answer appears first. A polished version may replace it. Every amount matches the phone's answer. |
| P2 | **Free timeout:** on a Free account, throttle the network heavily (or switch it off just after sending) | The phone's answer stays on screen. "I couldn't finish checking this" never appears. At most one use is counted. |
| P3 | Note your uses. Ask "Which day did I spend most on food?" | A lookup counts no use once the relay is deployed. |
| P4 | Ask a spending question, then affordability and "plan my budget" in one message | Three sections. If one fails, the others keep their answers. |
| P5 | **Hinglish:** "Is mahine kahan zyada kharch hua EMI chhod ke?", "Food pe itna kyun gaya?", "Aur batao", "Aur weekends?", "Main kya karu?" | Hinglish answers with the same amounts as English. |
| P6 | **Hindi:** "इस महीने EMI छोड़कर कहाँ ज़्यादा खर्च हुआ?", "खाने पर इतना क्यों गया?", "और बताओ", "और वीकेंड?", "मैं क्या करूँ?" | Hindi answers with the same amounts. Note any wording that reads wrong. |
| P7 | Say one thing about yourself in a chat, then start a new chat | After the relay deploy, Penny may show "Penny remembered …". |

## Locked, and counts

| # | Do this | Expected |
|---|---|---|
| L1 | With app lock on, lock the app during an answer, and also try to reach chat while locked | The lock screen covers everything: no money is visible and no chat is reachable. **Diagnosis while locked (DS-20) is not built**; that is the current rule (PP-D21). |
| M1 | With the logcat command running, ask a lookup, a "why", and "What can I do?" | Lines such as `findings.shown`, `answer.local_only`, `claim_rewrite`, `ask.spend_choice`, `ask_avoided.spend_choice`, `dismissed.<type>`. **No line contains your words, a name or an amount.** |

## Record results

For each row write **pass**, **fail**, **blocked** or **unobserved**, with the language and what actually happened. For a failure, give the shortest question that reproduces it, the expected and actual figure, and a screenshot of the answer with its trace open.

Also tell me:
1. Whether the new wording from parts G and H reads right in all three languages (questions, chips, review rows, suggestion and "came back" sentences, memory screen).
2. Rows B2 and C3: are the differences from the design acceptable?
