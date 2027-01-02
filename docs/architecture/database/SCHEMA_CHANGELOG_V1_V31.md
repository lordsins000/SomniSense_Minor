# SOMNISENSE ADVANCED — Schema Changelog (`V1`–`V31`)

All `31` forward-only immutable migrations grouped chronologically and by milestone.

| Version | File | Milestone / Domain |
|---:|---|---|
| `V1` | `V1__initial_core_schema.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V2` | `V2__roles_and_seed_models.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V3` | `V3__retention_and_timeline_constraints.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V4` | `V4__tighten_app_role_privileges.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V5` | `V5__active_run_unique_index.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V6` | `V6__register_qualified_p6b_model.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V7` | `V7__recording_session_finalization.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V8` | `V8__prediction_run_quality_reference.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V9` | `V9__harden_prediction_run_lineage_immutability.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V10` | `V10__identity_tenant_lifecycle_foundation.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V11` | `V11__oidc_bff_session_and_authorized_client.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V12` | `V12__rls_context_helpers_and_policies.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V13` | `V13__m5_patient_consent_durable_queue_and_gpu_leases.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V14` | `V14__durable_retry_scheduling.sql` | Foundation / P0–P2 Core (`V1`–`V14`: schema, models, sessions, assets, OIDC, RLS, durable queue, GPU leases, retry scheduling) |
| `V15` | `V15__p13_identity_rbac_patient_domain.sql` | P1.3 (`V15`–`V16`: identity, RBAC, tenant isolation, admin clinical restriction) |
| `V16` | `V16__p13_closeout_least_privilege_rls.sql` | P1.3 (`V15`–`V16`: identity, RBAC, tenant isolation, admin clinical restriction) |
| `V17` | `V17__p2_study_metadata_versioning_and_upload.sql` | P2 (`V17`–`V19`: study metadata, immutable asset versioning, mapping decisions) |
| `V18` | `V18__p2_hardening_triggers_and_constraints.sql` | P2 (`V17`–`V19`: study metadata, immutable asset versioning, mapping decisions) |
| `V19` | `V19__p2_closeout_asset_immutability_hardening.sql` | P2 (`V17`–`V19`: study metadata, immutable asset versioning, mapping decisions) |
| `V20` | `V20__p3_asset_to_inference_bridge_and_provenance.sql` | P3 (`V20`: asset-to-inference bridge & immutable `prediction_run_asset_inputs`) |
| `V21` | `V21__p4_clinical_workflow_reporting_and_notifications.sql` | P4 / P6 (`V21`–`V23`: clinical workflow, reports, notifications, hardening) |
| `V22` | `V22__p4_hardening_patient_pdf_and_rls_guards.sql` | P4 / P6 (`V21`–`V23`: clinical workflow, reports, notifications, hardening) |
| `V23` | `V23__p6_clinical_integrity_and_composite_fk_hardening.sql` | P4 / P6 (`V21`–`V23`: clinical workflow, reports, notifications, hardening) |
| `V24` | `V24__p7_release_notification_linked_patient_subject.sql` | P7 (`V24`–`V25`: release recipient least-privilege `SECURITY DEFINER`) |
| `V25` | `V25__p7_release_recipient_least_privilege_hardening.sql` | P7 (`V24`–`V25`: release recipient least-privilege `SECURITY DEFINER`) |
| `V26` | `V26__m1_blk05_rls_least_privilege_hardening.sql` | M1 (`V26`–`V29`: `BLK-05-RLS`, patient/professional domain, verified links, trigger polish) |
| `V27` | `V27__m1_patient_professional_domain_and_link_verification.sql` | M1 (`V26`–`V29`: `BLK-05-RLS`, patient/professional domain, verified links, trigger polish) |
| `V28` | `V28__m1_review_remediation_security_hardening.sql` | M1 (`V26`–`V29`: `BLK-05-RLS`, patient/professional domain, verified links, trigger polish) |
| `V29` | `V29__m1_final_trigger_and_lifecycle_polish.sql` | M1 (`V26`–`V29`: `BLK-05-RLS`, patient/professional domain, verified links, trigger polish) |
| `V30` | `V30__m2_mapping_provenance_and_notification_delivery.sql` | M2 (`V30`: mapping provenance pinning, notification idempotency & append-only delivery attempts) |
| `V31` | `V31__m3_notification_outbox_and_delivery_queue.sql` | M3 (`V31`: transactional `notification_outbox`, lease fencing, column immutability) |
