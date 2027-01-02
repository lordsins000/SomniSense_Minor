# SOMNISENSE ADVANCED — Database Schema Package Index

## Canonical Package: `V1`–`V31` (Current — Post-M3 Integration `681339e`)

Generated from a **fresh, isolated, disposable PostgreSQL 19.0 database** migrated sequentially through `V1`–`V31` under `somnisense_migrator`, and restore-validated into a second fresh disposable PostgreSQL 19.0 database (`38/38 ENABLE + FORCE RLS`, `0` rows under `somnisense_app` with no GUCs, `0` security-scan hits).

| File | Purpose |
|---|---|
| [`SOMNISENSE_SCHEMA_V1_V31.sql`](SOMNISENSE_SCHEMA_V1_V31.sql) | Schema-only `pg_dump` export (`310,194` bytes, SHA-256 `1c92038abdc719db40ed06687cd05d045ad0ccf167f1c2f2c393d11213a0b5cf`). Zero rows, zero credentials, zero secrets. |
| [`SOMNISENSE_SCHEMA_V1_V31.dbml`](SOMNISENSE_SCHEMA_V1_V31.dbml) | Verified DBML diagram representation (`90,781` bytes, SHA-256 `62b719804ce7ed4c22d098b6c2bbab89aa08e3637e830f26c4a36ef767c3b5bb`, `@dbml/core` parse PASS: `38` tables, `500` columns, `38` PKs, `75` FKs, `16` UQ constraints, `8` TableGroups). Documents RLS/triggers/functions/grants/CHECK limitations; SQL export remains authoritative. |
| [`schema_inventory_v1_v31.json`](schema_inventory_v1_v31.json) | Machine-readable catalog (`38` tables, `500` columns, `38` PKs, `75` FKs, `16` UQs, `249` CHECKs, `131` indexes, `1` sequence, `48` functions, `30` triggers, `163` RLS policies, grants). |
| [`DATABASE_RELATIONSHIP_MAP_V1_V31.md`](DATABASE_RELATIONSHIP_MAP_V1_V31.md) | 8 domain-split Mermaid ER diagrams, complete `75`-FK catalog, and non-FK logical relationships. |
| [`DATABASE_DATA_DICTIONARY_V1_V31.md`](DATABASE_DATA_DICTIONARY_V1_V31.md) | Every table & column (`500` columns) with types, nullability, defaults, constraints, indexes, sensitivity, and audit rules. |
| [`DATABASE_ROLE_AND_RLS_MATRIX_V1_V31.md`](DATABASE_ROLE_AND_RLS_MATRIX_V1_V31.md) | Role boundaries (`system_admin`, `researcher_analyst`, `clinician_reviewer`, `ml_operator`, `patient`, `ROLE_notification_worker`, internal roles), grants, and all `163` live RLS policies. |
| [`DATABASE_SETUP_AND_SCHEMA_GUIDE_V1_V31.md`](DATABASE_SETUP_AND_SCHEMA_GUIDE_V1_V31.md) | PG 19 prerequisites, role separation, Flyway vs schema-only restore, and RLS verification (placeholder credentials only). |
| [`SCHEMA_CHANGELOG_V1_V31.md`](SCHEMA_CHANGELOG_V1_V31.md) | Chronological changelog of all `31` immutable forward-only migrations grouped by milestone. |
| [`SomniSense_Frontend_Database_Handoff_V1_V31.zip`](SomniSense_Frontend_Database_Handoff_V1_V31.zip) | Frontend handoff bundle (`129,311` bytes, SHA-256 `acbfb6fb7b96e28a780b9f20f72596b0f4afb3fb94cf40c8441725899a5af48e`) containing all 8 `V1`–`V31` artifacts (incl. `SOMNISENSE_SCHEMA_V1_V31.dbml`) + `somnisense-v1-openapi.json` + `FRONTEND_API_INTEGRATION_GUIDE.md` + `CHECKSUM_MANIFEST_SHA256.txt`. |

> **Frontend teams integrate exclusively via HTTP API (`somnisense-v1-openapi.json`), never via direct database credentials.**

---

## Historical Archive: `V1`–`V25` (Preserved Read-Only — Superseded by `V1`–`V31`)

Do **not** use these historical `V1`–`V25` files for M1–M3 development. They are retained intact for audit traceability:

- `SOMNISENSE_SCHEMA_V1_V25.sql` (`236,994` bytes, SHA-256 `df07daf13778a4527abc39b8c1e37c2d939891d2d187a2468f05b473b6247289`)
- `schema_inventory_v1_v25.json` (`310,580` bytes)
- `DATABASE_RELATIONSHIP_MAP.md` (`53` FKs)
- [`../DATABASE_SCHEMA_REFERENCE.md`](../DATABASE_SCHEMA_REFERENCE.md) (`29` tables, `343` columns, `103` policies)
