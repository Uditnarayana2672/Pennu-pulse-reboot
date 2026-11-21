# Ask Penny trace comp (Lilac)

This comp shows how Ask Penny lays out its whole workflow while it runs, in the style of Claude Code. For every step it shows:
- the tool it called;
- where the step ran (this phone or Penny cloud);
- the data that came back and the calculation;
- what was sent to Penny cloud and what stayed on the phone;
- Penny cloud's written reasoning for its plan.

The worked example is one complex question: *"Why am I spending so much more this month? Where can I cut ₹3,000 before salary day?"*

| File | What it is |
|---|---|
| `ask-penny-trace.html` | Standalone page with all five screens side by side. Open it in any browser. Screen 1 plays the run live. |
| `dc/*.dc.html`, `dc/canvas.json` | Source files of the Design canvas (https://claude.ai/artifact/VsWNCRSk42mY5RVSVFiUFb). They need the canvas runtime (`support.js`) to render, so use the standalone page to view them locally. |

**Screens**
1. Live run.
2. A phone step tapped open: the tool call, the data that came back, the calculation.
3. A cloud step tapped open: exactly what was sent, what was kept on the phone, the placeholder swap and the number guard.
4. The finished answer with its chart.
5. A failed step (red) and its retry.

**Design sources:** vault `LLD 21 AI End to End` §14, `THEME.md` §5 (Transparency trace) and `PP-D68`.

**Proposed change from THEME.md:** the step dot shows the step's **status** (green done, yellow `signal` running, red `bad` failed). Where the step ran moves to a tag: green "This phone" or purple `hi` "Penny cloud". THEME.md currently uses the dot for where the step ran. Update THEME.md before building if this is approved.

**Scope note:** this question needs plan-then-run, which is step 10. In step 7 only, questions that match a workflow show the same trace with fewer steps.

**Sample data:** every name, amount and date here is sample data. The new values are added to `design/sample-data-blocklist.txt`.
