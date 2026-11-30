# P17 phone test results, 29 November 2026

Run by Claude over wireless debugging on Udit's POCO X5 Pro 5G (Android 14), in the main app, at Udit's request. Signed in, Free plan, online. The hosted `ai-converse` relay was **not** redeployed. The phone's date was not changed.

**Build:** internal 0.3.0 with the weekend crash fix and the test-entry importer (uncommitted), release key, config v9. Updated in place. A JSON export could not be saved off the phone (the share menu has no clear save-to-phone option), so there is no full backup from before the test.

**Data:** the 23 existing entries plus 47 imported ones (`Phone builds/P17-I-fix/test-entries-november.json`, 1–22 Nov). These are not the plan's demo datasets, so demo figures A–C were not checked.

## Bugs found
| # | Severity | Finding |
|---|---|---|
| 1 | **Critical** | Two AI-reworded answers were shown with wrong content. **(a)** After "Tell me more": "The ₹₹2,500 payment on 19 Nov … repayment for the ₹₹2,700 entry on 17 Nov ("team dinner"). Your other hdfc hdfc entries …". The payment was ₹4,000. **(b)** "What did that dinner cost me?" after confirming the link: ₹1,500 was right, but "you paid in hdfc hdfc" and "about 31% of that account's spending for the day, with the rest at ₹3,395". Plan row P1 fails. |
| 2 | High | "…excluding EMI" left out the `EMI & Loans` category but still counted `HDFC Bank EMI` and `Money view EMI` in the plan and forecast. |
| 3 | Medium | A "weekend dinner" habit (7 payments, all Saturday or Sunday) is expected to add ₹98 when the only day still to come is Monday 30 Nov. |
| 4 | Medium | Records' delete confirmation reads "Delete everything?" for one entry. `delete_title` is defined in both `feature:records` and `feature:settings`; the Settings text wins. Only the one entry is deleted. |
| 5 | Low | "And the third highest?" ranked by total spend, straight after a list ranked by amount over budget. |
| 6 | Low | "What did that dinner cost me?" (first time) also described a bracelet, a lunch and a Transport + Shopping cluster. |
| 7 | Low | Saving a money-back link says "1 entry", "Total ₹0" and "in Records now". |

## Bug 1: cause and fix (29 Nov, after the test; not yet on the phone)
Reproduced in tests with learned words and hand-written model replies. The real replies from the phone weren't captured.

- **"hdfc hdfc" (confirmed in code).** A word learned for an account (`outside`, `food` mean hdfc) was hidden before sending, like the account's name, then restored as **the account's name**. The phone's own answers were affected too, **offline as well**. Now the written words come back. What is hidden before sending is unchanged.
- **"₹₹".** The check refused a currency sign only before digits, not before an amount reference. Now both are refused.
- **₹2,700 in place of ₹4,000.** Any supplied amount passed, wherever it was put. A reworded spending answer must now state the same amounts, hidden words and numbers, each in the same order, or the phone's answer stays.
- **"that account's spending".** The model can't read a hidden word. An answer that holds one, or says a taught word, is now not sent to be reworded. With `food` learned, most food answers will stay in the phone's wording.

**Still not checked by anything:** wording that is wrong while every fact stays in order. And the amount-order rule covers only the spending engine's answers, not other AI answers.

## Bugs 2, 3 and 4: cause and fix (29 Nov, after the test; not yet on the phone)
- **2, "excluding EMI".** One word naming several categories kept only the first. Now every category it names is left out; a full name ("excluding Money view EMI") leaves out only that one. Asking about a word covers every category holding it, unless one is named exactly that ("food", beside "Pet Food"). Same matcher, also fixed: "premium" counted as EMI and "parents" as rent through their everyday words, and "where did most of my money go?" narrowed to "Money view EMI". (`CategoryWordsTest`)
  - A loan category without "EMI" in its name is still not left out by "excluding EMI".
- **3, weekend habit on a Monday.** Habits were only "weekdays" or "any day". There is now "weekends", decided by the same rule as weekdays. Choices, names and hidden items saved for such a habit under "any day" still apply. A habit with nothing left to come is no longer said as "₹0 more", and "what can I do?" no longer calls it fixed or kept. (`WeekendHabitTest`)
  - A habit on one particular day, such as only Fridays, is still spread over any day.
- **4, "Delete everything?".** The app keeps one text per resource name across all modules. Two more names clashed: `action_failed` (Accounts, Budget) and `toast_deleted_sub` (Records, Categories). All are renamed per module, and `ResourceNamesTest` fails on any new clash.

## Bugs 5, 6 and 7: cause and fix (29 Nov; not yet on the phone)
- **5, "third highest".** A follow-up kept the first question's default basis, spend. Now it takes the basis of the list just shown: by overrun after an overspending answer across categories. Words that name a basis win ("third highest spend"). Chosen days such as weekends are ranked by spend, because limits are for the whole period; "what about weekends?" after an overrun ranking now also ranks by spend. (`RankFollowUpTest`, one flow case)
- **6, dinner cost.** Only the money-back lookup used the word "dinner"; the one-off detector listed the two biggest of anything, and a cluster. Now a cost question that names a payment tells only of that payment's one-off. If it no longer stands out but money came back, or may have, none takes its place. Without totals in the question, "paid, came back, cost" covers only the named payment. (`CostQuestionTest`)
  - The named payment is the biggest whose note has the word. If it neither stands out nor has money back to speak of, the other one-offs are still told, as before.
  - The follow-up form of the question still gives the total of the earlier question's scope first.
- **7, saving money back.** The shared review form treated every row as a logged entry. A form with no logged entry now says "1 change · check and save" with no total; the toast says "Saved 1"; the note adds "in Records now" only when an entry was added or changed. (`ProposalServiceTest`, screenshot `review-choice-only`)

Also found before the fix: the app's last-crash note showed `Template occasion.note needs {share}` (29 Nov, 2:02 am). Reproduced in a test and fixed; with some weekend spending the same bug printed "3000% of its spending here; the rest was -₹2,900".

## Passed
- **Weekend question:** "What about weekends?" didn't crash; ₹3,350 over 8 entries, ₹372.22 per weekend day over 9 days; the Tuesday dinner wasn't in it.
- **Why / Tell me more:** ₹3,795 over ₹3,600; the ₹4,000 dinner as 54% with ₹3,395 the rest; 6 weekend dinners, ₹2,700, in four weeks.
- **Forecast (lunch):** ₹2,700 lunch and ₹300 tea match.
- **Flexibility question (F2):** the three choices appeared; "Only this month" updated the answer on the phone (₹1,884 of ₹2,022 would remain). Not checked: whether it stays unasked afterwards. The first tap didn't register.
- **Money back (F5, F6):** asked before linking, review row, Save, then ₹4,000 − ₹2,500 = ₹1,500 (wording failed, bug 1). Budget and Analysis weren't checked while the link existed.
- **Memory screen (F4, part):** both test choices were listed and removed one at a time.
- **Counts (M1, part):** the metric lines in the log buffer held no amounts, quotes or the checked words.
- **Importer:** preview matched the file; entries 23 → 70, spend ₹20,807 → ₹32,717, income ₹5,500 → ₹8,000; the same file again added nothing. "Remove imported entries" was not run on the phone (unit tests only).
- **Budget:** all limits and the ₹42,590 total are the same before and after.

## Not run
Demos A–C with their own figures; "Without that one-off?"; F3; F7; P2, P3, P7; Hinglish and Hindi (P5, P6); app lock (L1); anything offline; the emulator import screen.

## Test-session notes
- A third "Tell me more" appeared that the script didn't intend to send (possibly a scroll touching the button). Bug 1(a) is its answer.
- The notification panel was seen open once. The safety check at the time didn't detect overlays; it does now. That screenshot was deleted.

## Left on the phone
47 imported entries (Settings → Internal testing → Remove imported entries (47)); the test chats; `penny-test-entries-november.json` in Downloads; the empty-of-expenses Dual apps copy; wireless debugging paired and on.

## Retest on the phone, 30 November 2026
Same phone, real date, online, `ai-converse` still not redeployed. First on the `P17-I-fix2` build, then on `P17-I-fix3` (SHA-256 `ccdaec00d368763320dff244fad8218e25b178cc7670afad221d4344e89ba2bb`; same signing key and bundled settings; updated in place).

**Passed on fix2:** bug 1, both answers ("Tell me more", and the dinner cost after linking) had the right amounts and no "hdfc hdfc", "₹₹" or "that account's spending"; bug 2 (₹22,380 plan, ₹20,717 spent); bug 3 (₹0 more on the last day); bug 4 (title and Cancel; nothing deleted); bug 5 (third by overrun: Lunch + Snacks, ₹1,852); bug 6; bug 7 ("1 change · check and save", "Saved 1. Checked by you.", "Saved 1"). F6: Budget and Records unchanged while linked; removing the line restored ₹4,000. F7: after **No** the pair wasn't asked again.

This shows the wrong wording didn't recur in these runs. It doesn't show the real model can't produce another kind of wrong wording.

**Found on 30 Nov, fixed in fix3, each reproduced in a test first and rechecked on the phone:**
| # | Finding | Cause and fix |
|---|---|---|
| 8 | "What about weekends?" after four categories over budget repeated the month's list; nothing about weekends. | The month's limit lines filled the six-sentence answer. About chosen days, limits are no longer said; the answer gives the days' total, highest day and per-day figure. (`WeekendAnswerTest`) Phone: ₹5,364, 12 entries, about ₹596 per weekend day. A direct "did I overspend at weekends?" now gets the same figures, without limits. |
| 9 | The dinner cost, asked after linking, opened with "You spent ₹30,217 … across 67 entries". | Listed on 29 Nov as a limit of the bug 6 fix. The total is dropped once something is said about the named payment; it stays if nothing is. (`CostQuestionTest`) Phone: checked on the unlinked follow-up only, since the test pair had been refused by then; the linked case is covered by the test. |
| 10 | "Don't show this again" after "Tell me more" about a habit offered to hide the earlier 17 Nov one-off. | "This" meant the oldest thing told in the thread. It now means the latest answer's; "keep it" and "call that …" use the same order. (`DiagnoseSpendingFlowTest`) |

**Missed tests:**
- F3, F4: **pass.** "keep outside food this month" and "don't show this again" made review rows; once saved, both were listed and could be removed. As designed, they need a spending answer first. Typed in a new chat, "keep outside food this month" went to the cloud (3 calls) and ended "Couldn't cover".
- P5, Hinglish: **understanding passes** (five questions); **replies are English**, because there is no language setting yet.
- P6, Hindi: **not run.** Devanagari can't be typed over adb. Replies would be English too.
- Offline: **not run.** Turning the network off also cuts wireless debugging.
- P3, P7 (need the relay deploy), P2, L1 and demos A–C: not run.

**Noted, not changed:**
- In a review form with no entry, the remove button's screen-reader label still says "Remove this entry".
- A **No** to a money-back question is not listed in "Things Penny knows", so that screen can't undo it.
- `AddViewModelTest.theExpressionGrammarIsLive` failed once in the full run and passed three reruns and the next full run. Neither the test nor that screen changed; it appears to read the state before the last key arrives.

**Test-session notes:** three problems came from the test script: dropped characters sent "Whatout weekends?" (it now checks the typed text before sending); a tap at a fixed position opened the Import test entries file picker (closed, nothing chosen); and scrolling over the open keyboard typed "by by by…" (cleared, not sent).

**Left on the phone:** as on 29 Nov, plus more test chats and the refused dinner pair (both are imported test entries). The test link, keep choice and hidden habit were removed; the four learned words are unchanged.
