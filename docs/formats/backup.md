# Backup format v1 (frozen)

File extension `.ppb`. Written by `core/backup` `BackupFormatV1`; chosen on read by the magic number in `BackupCrypto`.

| Offset | Size | Field |
| --- | --- | --- |
| 0 | 4 | magic `PPB1` = 0x50504231, big-endian int |
| 4 | 4 | PBKDF2 rounds = 600000, big-endian int (any other value is refused) |
| 8 | 16 | salt (random) |
| 24 | 12 | IV (random) |
| 36 | n | AES-256-GCM ciphertext |
| 36+n | 16 | GCM tag (appended by the cipher) |

- Key: PBKDF2WithHmacSHA256(passphrase, salt, 600000 rounds) -> 256 bits.
- AAD: the whole 36-byte header. Any change to magic, rounds, salt or IV fails authentication.
- Passphrase: at least 12 characters. Plaintext at most 64 MiB. Total size 56 .. 64 MiB + 128.
- Plaintext: a ZIP made by `SnapshotArchive` with only `manifest.json`, `database.db`, `database.db-wal`, `database.db-shm`.
- Manifest keys: `app_version`, `schema_version`, `row_counts`, `device_id`, `created_at`, `database_sha256`.
- `row_counts` has one key per table that restore copies, and which tables those are depends on `schema_version`:

| `schema_version` | Tables counted and restored |
|---|---|
| 1 to 5 | the ported tables (`PortedSchema.tableNames`) |
| 6 | the ported tables, `penny_memory`, `penny_advice` (P16b part I, 28 Nov 2026) |
| 7 | the schema 6 tables, `spend_preference`, `behaviour_label`, `behaviour_dismissal` (P17 part G, 28 Nov 2026) |
| 8 | the schema 7 tables, `txn_link` (P17 part H, 28 Nov 2026) |
| 9 and later | the schema 8 tables, `debt_detail` (P18, 2 Dec 2026) |

  The container, magic and encryption did not change. Restore migrates the staged database first, so an older backup has the newer tables empty: restoring it leaves Penny's memory, spending choices and links empty. An older app already refuses a newer schema.
- `database.db` is the whole main database file, so tables that are not restored (the rule tables and the review tables, learned words included) are inside it too. `chat.db` is never in a backup.

## Rules
- An unknown magic fails with the message key `backup_format_unknown` (the app needs updating).
- A new format gets a new magic and a new entry in the registry. `PPB1` is never changed or removed.
- Golden fixture: `core/backup/src/test/resources/fixtures/backup-v1.ppb` (passphrase `correct horse battery staple`). It was written by the v1 code on 2026-11-17 and is restored by `BackupCoordinatorTest.goldenV1Backup_alwaysRestores`. Never delete or change it.
- v2 (LLD 16 §2: magic `PPBK`, Argon2id, recovery code) is planned before public launch and is not built yet.
