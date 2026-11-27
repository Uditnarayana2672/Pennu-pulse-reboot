# Port notes — where the Room schema deliberately differs from the deployed Postgres schema

The Room schema is a port (architecture.md Part F'). Anything not listed here is a faithful copy and is checked column-by-column
by `SchemaFidelityTest`. The generator is `tools/gen_room.py`; the authority is `docs/migrations/deployed/*.sql`.

| # | Deployed | Port | Reason |
|---|---|---|---|
| 1 | `icon_asset.keywords text[]` | dropped; child table `icon_asset_keyword(token, keyword)` | SQLite has no arrays; a child table lets search use an index (F'3) |
| 2 | `habit_log.logged` generated column | plain `INTEGER NOT NULL DEFAULT 0` + `CHECK (logged = (txn_count > 0 OR zero_spend_confirmed))` | generated columns need SQLite 3.31; Android 8–10 ships 3.18–3.28 (minSdk 26). The CHECK keeps it honest |
| 3 | `notification_ledger.local_week` generated (`date_trunc('week')`) | plain column + `CHECK (local_week = date(local_date, '-6 days', 'weekday 1'))` | same reason; the CHECK pins it to the Monday of that date |
| 4 | `colour_swatch.hex ~ '^#[0-9A-Fa-f]{6}$'` | `length = 7 AND hex GLOB '#[0-9A-Fa-f]…'` | SQLite has no regex operator |
| 5 | `period_no_overlap EXCLUDE USING gist … DEFERRABLE` | none | no SQLite equivalent; `PeriodPlanner.assertNoOverlap` runs in the same transaction (C-09) |
| 6 | trigram `gin` indexes on `category.name_normalized`, `txn.merchant_normalized`, `txn.note` | none | no SQLite equivalent; search uses `LIKE` / FTS in a later phase |
| 7 | 39 triggers, 9 plpgsql functions | none | architecture F'3: `touch_updated_at` -> repositories set `updated_at` from the injected Clock; cross-table guards -> domain validators + guarded DAOs (`BudgetLimitDao.insert`) |
| 8 | `auth.users`, `household` and Phase 3+ foreign keys | dropped; columns kept | F'4: one user per device |
| 9 | 140 RLS policies | dropped | F'4 |
| 10 | `boolean` | `INTEGER` 0/1 | SQLite 3.18 has no TRUE/FALSE keywords |
| 11 | `uuid`, `timestamptz`, `date`, `time`, `jsonb`, `numeric`, `char(n)` | `TEXT` (+ `length = n` CHECK for `char(n)`) | F'3 |
| 12 | `profile_month_start_day_check`: `month_start_day BETWEEN 1 AND 28` | `… <= 28) OR (month_start_day = 31)` (`CHECK_OVERRIDES` in `gen_room.py`; Room v2, `MIGRATION_1_2`) | 31 means "last day of every month" (C-10). The Supabase table still says 1–28 and needs the same change before any sync |

## Differences between the spec text and the deployed dump
* Architecture ADR-08 / Part G call the Phase 2 table `notification_log` with `UNIQUE(local_date)`. The deployed table is
  **`notification_ledger`**, and the cap is three partial unique indexes: `notif_cap_daily (user_id, local_date) WHERE slot='daily' AND consumes_budget`,
  `notif_cap_weekly`, `notif_cap_event`. The port follows the dump (the dump wins).
* `analysis_block` seed keys are `spend_by_category, trends_over_time, weekday_weekend, drift_vs_shock, …`, not the six placeholders in the comp.
* The streak table has `freezes_reset_on` and no `last_evaluated_date`; the evaluation is a deterministic replay (see `StreakCalculator`), so none is needed.

## Android quirk worth knowing
`txn.transfer_peer_txn_id` is `DEFERRABLE INITIALLY DEFERRED` (as deployed) so the two transfer legs can reference each other. If a commit is
refused because a peer never arrived, the Android framework leaves that connection's transaction open. The repository therefore always inserts
both legs in one `withTransaction` and validates the pair first; it never relies on the commit failing.

## Phone-only columns: `txn` time evidence (Room v5, P17 part B)

`time_basis`, `time_window_min`, `daypart`, `source_at` and `logging_session_id` were added by `MIGRATION_4_5` (LLD 23 §4.1, approved in P17 Phase 0 Q1). They are not in the deployed Postgres DDL. `SchemaFidelityTest` lists them as phone-only. Nothing syncs txn rows to the server today. Before anything does, the server's `txn` needs the same five columns and checks.
