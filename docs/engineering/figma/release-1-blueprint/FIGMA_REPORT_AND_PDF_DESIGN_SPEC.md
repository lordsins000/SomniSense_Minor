# SOMNISENSE ADVANCED — Report & PDF Design Specification

**Authoritative Backend Sources:**
- `backend/src/main/java/com/somnisense/advanced/service/ClinicalReportService.java` (lines 306–590)
- `backend/src/main/java/com/somnisense/advanced/service/ClinicalReportPdfGenerator.java` (lines 27–206)
- `backend/src/main/java/com/somnisense/advanced/web/P4Dtos.java` (lines 35–243)
- `backend/src/main/java/com/somnisense/advanced/domain/ClinicalReportEntity.java`
- `frontend/src/pages/clinical/ClinicalStudyReviewPage.tsx` (lines 1–746)
- `frontend/src/components/portal/PatientReleasedReportsSection.tsx` (lines 1–197)

**Non-Clinical Framing:** Report templates must clearly distinguish **(1) Measured / Source Data**, **(2) Model-Generated Research Outputs (Not a Diagnosis)**, and **(3) Clinician-Authored Interpretation**. Do NOT invent AHI, OSA severity grades, diagnosis codes, or treatment efficacy claims.

---

## 1. Three-Layer Information Separation

| Layer | Data Source | Examples | Clinician View / PDF | Patient View / PDF |
|---|---|---|---|---|
| **1. Measured / Source Data** | `recording_sessions` + immutable `study_asset_versions` snapshot | `patientPseudonym`, `cohortOrigin`, `sessionId`, `studyTitle`, `studyType`, `recordingStartedAt`, `recordingTimezone`, asset manifest (`streamKind`, `versionNumber`, `originalFilename`, `byteSize`, `sha256Hex`) | Full metadata + asset manifest | Pseudonym, `studyTitle`, `studyType`, `recordingStartedAt`, `recordingTimezone` (DTO only) — **NO asset manifest, NO cohortOrigin** |
| **2. Model-Generated Research Outputs** | Pinned `prediction_runs` snapshot (`aiOutputSnapshot` JSONB, immutable) | `runId`, `jobStatus`, `modelTag`, `modelBundleSha256`, `operatingRegime`, `calibrationStatus`, `syncContractUsed`, `abstainPct`, `eventRatePerValidHour`, `outputNpzSha256`, `completedAt`, `aiReviewDisposition` | Full provenance snapshot + disclaimer (or explicit `"No AI prediction run attached"`) | **OMITTED COMPLETELY** |
| **3. Clinician-Authored Interpretation** | `ClinicalReportEntity` editable fields (locked on `APPROVED`/`REJECTED`/`RELEASED`) | `reportTitle`, `clinicalIndication`, `studyFindingsNotes`, `clinicianConclusion`, `recommendations`, `patientFacingSummary`, `approvalAttestation`, `rejectionReason` | All fields visible (editable only in `DRAFT`/`UNDER_REVIEW`) | **ONLY** `reportTitle`, `patientFacingSummary`, `clinicianConclusion`, `recommendations` |

---

## 2. Report Editor Layout (`/clinical-review/:sessionId`)

Implemented in `ClinicalStudyReviewPage.tsx` (visible to `clinician_reviewer` only):

### Editable Form Fields (`CreateClinicalReportRequest` / `UpdateClinicalReportRequest`)
| UI Label | API Property | Control | Required | Editable States | Notes |
|---|---|---|---|---|---|
| Report Title | `reportTitle` | Single-line `Input` (default `"Sleep Study Clinical Report"`) | Yes | `DRAFT`, `UNDER_REVIEW` | Included in both PDFs |
| AI Review Disposition | `aiReviewDisposition` | `select` (5 enum values) | Optional (defaults `NO_AI_RUN_AVAILABLE`) | `DRAFT`, `UNDER_REVIEW` | `NO_AI_RUN_AVAILABLE`, `REVIEWED_AGREED`, `REVIEWED_MODIFIED`, `REVIEWED_OVERRIDDEN`, `REVIEWED_INSUFFICIENT_QUALITY`. **Clinician-only.** |
| Clinical Indication | `clinicalIndication` | Multi-line `textarea` (2 rows) | No | `DRAFT`, `UNDER_REVIEW` | **Clinician-only** (omitted from patient PDF/DTO) |
| Study Findings & Notes | `studyFindingsNotes` | Multi-line `textarea` (3 rows) | No | `DRAFT`, `UNDER_REVIEW` | **Internal clinician-only** (omitted from patient PDF/DTO) |
| Clinician Conclusion | `clinicianConclusion` | Multi-line `textarea` (3 rows) | **Required for Approve** | `DRAFT`, `UNDER_REVIEW` | Included in both PDFs |
| Recommendations | `recommendations` | Multi-line `textarea` (2 rows) | No | `DRAFT`, `UNDER_REVIEW` | Included in both PDFs |
| Patient-Facing Summary | `patientFacingSummary` | Multi-line `textarea` (3 rows) | No *(strongly recommended before Release)* | `DRAFT`, `UNDER_REVIEW` | Shown to patient after explicit Release |
| Linked AI Run *(create only)* | `predictionRunId` | System/selection on create | No | Create only | Locks `modelTag`, `modelBundleSha256`, `inputSnapshotSha256`, `assetSnapshot`, `aiOutputSnapshot` |

*Optimistic Locking:* Updates pass `expectedVersionLock` (missing → `400 OPTIMISTIC_LOCK_REQUIRED`, stale → `409 CONCURRENT_MODIFICATION`). Dirty draft resets via `"Reset to saved v{versionNumber}"` button.

### System-Populated & Attribution Fields (Read-Only)
`reportId`, `tenantId`, `sessionId`, `patientId`, `patientPseudonym`, `versionNumber`, `supersedesReportId`, `reportStatus` (`DRAFT` | `UNDER_REVIEW` | `APPROVED` | `REJECTED` | `RELEASED`), `currentVersion`, `versionLock`, `createdBySubject`, `createdAt`, `updatedAt`, `updatedBySubject`, `approvedBySubject`, `approvedAt`, `approvalAttestation`, `rejectedBySubject`, `rejectedAt`, `rejectionReason`, `releasedBySubject`, `releasedAt`, `reportSha256`, `pdfSha256`, `pdfByteSize`, `pdfAvailable`, `disclaimer`.

---

## 3. Approval vs. Separate Release Controls

1. **Approve (`POST .../reports/{reportId}/approve`):**
   - Inputs: optional `attestation`, mandatory `expectedVersionLock`, `expectedWorkflowVersion`.
   - Precondition: assigned `clinician_reviewer`, `reportStatus in {DRAFT, UNDER_REVIEW}`, non-blank `clinicianConclusion`.
   - Side effects: transitions report & session workflow → `APPROVED`; computes length-prefixed SHA-256 (`reportSha256`, v2); atomically generates, stages, and commits **BOTH** clinician PDF and patient-safe PDF (rolling back on error); freezes all report fields permanently.
2. **Reject (`POST .../reports/{reportId}/reject`):**
   - Inputs: mandatory `reason`, `expectedVersionLock`, `expectedWorkflowVersion`.
   - Transitions report & workflow → `REJECTED`. Owner may later resubmit for correction.
3. **Release (`POST .../reports/{reportId}/release`):**
   - **Strictly separate action from Approve.**
   - Inputs: `expectedVersionLock`, `expectedWorkflowVersion`.
   - Precondition: assigned `clinician_reviewer`, report is `APPROVED`, patient is **non-synthetic** (`cohortOrigin != SYNTHETIC_SIM`, pseudonym not `ADV_SIM_*`).
   - Side effects: transitions report & workflow → `RELEASED`; records `releasedBySubject`/`releasedAt`; notifies researcher owner and (when linked + `GRANTED` consent resolved via V25 `internal_resolve_released_patient_recipient(patientId, sessionId, reportId)`) notifies patient.

---

## 4. Clinician PDF vs. Patient-Safe PDF Specification

Both PDFs are generated deterministically server-side as pure-Java **PDF 1.4** documents (`ClinicalReportPdfGenerator.java`) and streamed with `Content-Type: application/pdf`, `Cache-Control: no-store`, `X-Content-Type-Options: nosniff`, `Content-Disposition: attachment`, and `X-Content-SHA256`.

### A. Clinician PDF (`generate`, `ClinicalReportPdfGenerator.java:49-158`)
- **Access:** `GET /api/v1/clinical/sessions/{sessionId}/reports/{reportId}/pdf` (`canReadSession`: owning `researcher_analyst` or assigned `clinician_reviewer`).
- **Page Sections:**
  1. **Header Banner:** Report status label, `v{versionNumber}`, `reportId`, `reportSha256`.
  2. **Section 1 — Study & Patient Identifiers (Pseudonymous):** `patientPseudonym`, `cohortOrigin`, `sessionId`, `studyTitle`, `studyType`, `recordingStartedAt`, `recordingTimezone`, `reportTitle`.
  3. **Section 2 — Clinician-Entered Assessment & Conclusions:** `clinicalIndication`, `studyFindingsNotes`, `clinicianConclusion`, `recommendations`, `patientFacingSummary`, `aiReviewDisposition`.
  4. **Section 3 — Model-Generated Research Analysis Provenance (Not a Diagnosis):** `runId`, `modelTag`, `modelBundleSha256`, `jobStatus`, `operatingRegime`, `calibrationStatus`, `syncContractUsed`, `outputNpzSha256`, `completedAt` (or explicit `"No AI prediction run attached"` note).
  5. **Section 4 — Linked Immutable Recording Asset Manifest:** Table/list of each asset's `streamKind`, `versionNumber`, `originalFilename`, `byteSize`, `sha256Hex`, `assetVersionId`.
  6. **Section 5 — Approval & Release Attribution:** `createdBySubject`, `createdAt`, `approvedBySubject`, `approvedAt`, `approvalAttestation`, `releasedBySubject`, `releasedAt`.

### B. Patient-Safe PDF (`generatePatientSafePdf`, `ClinicalReportPdfGenerator.java:164-206`)
- **Access:** `GET /api/v1/patient/reports/{reportId}/pdf` (`patient` role + `ACTIVE` account + `ACTIVE` tenant/membership + 1:1 link + non-synthetic + `GRANTED` `PORTAL_SUMMARY_READ` consent + `RELEASED` status). Streams **only** `patient_pdf_storage_uri`; returns uniform `404 REPORT_NOT_FOUND` on any missing/unreleased/cross-patient attempt.
- **Included Fields:** `reportId`, `versionNumber`, `reportSha256`, `patientPseudonym`, `studyTitle`, `studyType`, `recordingStartedAt`, `reportTitle`, `patientFacingSummary`, `clinicianConclusion`, `recommendations`, `approvedBySubject`, `approvedAt` (+ `PatientReleasedReportResponse` DTO adds `sessionId`, `recordingTimezone`, `currentVersion`, `releasedBySubject`, `releasedAt`, `pdfSha256`, `pdfByteSize`, `pdfAvailable`, `clinicalDisclaimer`).
- **Strictly Redacted / Omitted:** `clinicalIndication`, `studyFindingsNotes`, `aiReviewDisposition`, entire AI provenance/snapshot (`predictionRunId`, `modelTag`, `modelBundleSha256`, `inputSnapshotSha256`, `aiOutputSnapshot`, `abstainPct`, `eventRatePerValidHour`), `assetSnapshot` / original filenames, `approvalAttestation`, `rejectionReason`, `createdBySubject`, `updatedBySubject`, internal clinician PDF URI/hash.

### Design Recommendations for Figma Print Frames
- **Page size:** A4 / US Letter portrait safe area (`20mm` margins recommended for Figma print frames; backend `ClinicalReportPdfGenerator.java:27-29` currently emits US Letter `612×792 pt` with `48 pt` / ~16.9 mm horizontal margins).
- **Non-clinical footer on every page:** explicit research-prototype disclaimer matching backend `disclaimer` / `clinicalDisclaimer`.
- **No AHI / severity gauge / diagnostic stamp** anywhere in either PDF frame.
- **Long SHA-256 hashes:** monospace, wrapped cleanly (`break-all`) in muted metadata blocks.
- **No inline PDF preview endpoint exists in backend** — both UIs trigger binary file download (`Download PDF`). Do NOT design an embedded browser PDF viewer claiming server streaming support.
