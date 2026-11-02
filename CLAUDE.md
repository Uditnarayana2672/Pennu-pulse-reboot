# Penny Pulse — working rules

## Read first, every session
- docs/progress.md — what is actually built
- docs/specs.md — what to build (requirement IDs S-xx-n)
- docs/architecture.md — how it is structured (ADR-01..08, edge cases C-01..C-31)
- design/reference/*.png — what it must look like

## Standing product rule (P7, owner)
**Least friction.** Every control has to earn its place. Between two working designs pick the one with fewer taps, fields and words.
Do not add a field, toggle, confirmation or explanatory line the comp does not show without asking first.

## Never break these
1. :core:domain is pure Kotlin. No android.*, no androidx.*, no Room, no Compose imports.
2. Money is Long minor units. The token "Double" or "Float" must not appear in money code.
3. Account balance is DERIVED (opening anchor + signed txns). Never a stored, mutated column. (ADR-01)
4. The limit sheet writes budget_limit.flexibility_override, never category.flexibility. (ADR-02)
5. Time comes from an injected Clock and ZoneId. Never LocalDate.now() or System.currentTimeMillis() in domain or UI.
6. Any write touching more than one row runs in a single Room transaction.
7. No literal colour, radius or font size in :feature:* — only PennyTheme tokens.
8. Room: exportSchema = true, schema JSON committed, a migration test for every version bump.
   Never edit a migration that has shipped.
9. Soft delete (deleted_at) everywhere except the explicit "delete all data".
10. The comp (Penny_Pulse.html) is authoritative for APPEARANCE ONLY. Its behavioural bugs are
    listed in specs.md §12 — do not reproduce them.

## When the sources disagree
migrations 0001-0010 > architecture.md Part A > specs.md > spec.txt / API docx > the comp.

## Stop and ask, do not decide alone
- Any change to a shipped Room schema
- Anything that would break an ADR
- Any requirement in specs.md that is ambiguous or contradicts the comp
- Any new third-party dependency

## Definition of done for a milestone
- Every listed S-id has a passing test or a recorded screenshot
- Every listed C-id has a named passing test
- ./gradlew ktlintCheck detekt test passes
- Screenshot tests pass against design/reference
- docs/progress.md updated, including the session log
