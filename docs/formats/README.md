# Frozen formats

Formats that are expensive to change later. Each is written down as code and locked by a test. Adding is fine; removing or renaming fails a test.

| Format | Version | Where defined | Locked by |
| --- | --- | --- | --- |
| Backup file | v1 (`PPB1`) | [backup.md](backup.md), `core/backup` | `BackupCoordinatorTest.goldenV1Backup_alwaysRestores`, `BackupCryptoTest` |
| Feature keys | LLD 05 §3 + step 7 (19 keys) | `core/domain` `FeatureKeys`, [feature-keys.txt](feature-keys.txt) | `FeatureKeysTest` |
| Action names | 59 actions (33 in step 1, 13 reads in P13 part F, 2 reads in P16a part A, 3 reads in P16a part D, 2 reads in P17 part C, 1 in P17 part E, 5 reads in P19 part D) | [action-names.txt](action-names.txt) | `CatalogueTest.everyFrozenActionNameStillResolves` |
| Answer brief | v1 | [answer-brief.md](answer-brief.md), `core/ai` `response/AnswerBrief.kt` | `ResponsePipelineTest.theBriefRoundTripsThroughItsFrozenJson` |
| Playbook file | v2 (`format: 2`) | [playbook-v2.md](playbook-v2.md), `core/formats` `Playbook.kt` | `PlaybookFormatTest` (samples in `src/test/resources/playbooks`), `ConfigSourceFilesTest` |
| Workflow file | v1 | `core/formats` `Workflow.kt` | `WorkflowFormatTest` (samples in `src/test/resources/workflows`) |
| Visual spec | v2: v1 plus the LINE variant `forecast` ([visual-forecast.md](visual-forecast.md)) | `core/formats` `Visual.kt` | `VisualFormatTest` (samples in `src/test/resources/visuals`) |
| Signed config | schema 1 | [config.md](config.md), `core/formats` | `ConfigVerifierTest`, `ConfigSourceFilesTest`, `core/config` tests |
| Content section | v1 | [content.md](content.md), `core/formats` `Content.kt` | `ContentParserTest`, `ConfigSourceFilesTest`, `ContentRepositoryTest` |
| Normaliser fixtures | v1 | [normaliser-fixtures.md](normaliser-fixtures.md), `core/formats` `NormaliserFixtures.kt` | `NormaliserFixturesFormatTest`, `NormaliserFixturesTest` (`core/ai`) |

The workflow format is run by `core/ai` `WorkflowRunner` (P13 part F; the starting workflows are in `config/source/test.json`). From step 5 the chat draws visual specs (`core/ui` `Visuals.kt`, one renderer per kind, TABLE for an unknown kind); units: `INR` is minor units, `PERCENT` is hundredths of a percent (10000 = 100%), anything else is a plain count. Chart limits count "Other" inside the total: HBAR 8, DONUT 7, VBAR 12, PROGRESS 8, TABLE 20, LINE 3 series x 60 points; BAR_LINE is one bar and one line series in the same unit.
