import type { SessionLifecycleStatus, StreamKind } from './index';

export type StudyType =
  | 'OVERNIGHT_PSG'
  | 'HOME_SLEEP_TEST'
  | 'RESPIRATORY_AUDIO_SCREEN'
  | 'RESEARCH_PROTOCOL';

export type ClinicalWorkflowStatus =
  | 'DRAFT'
  | 'UPLOADED'
  | 'SUBMITTED_FOR_PROCESSING'
  | 'AWAITING_DOCTOR_REVIEW'
  | 'UNDER_REVIEW'
  | 'IN_REVIEW'
  | 'RETURNED_FOR_CORRECTION'
  | 'RESUBMITTED'
  | 'APPROVED'
  | 'REJECTED'
  | 'CANCELLED'
  | 'RELEASED';

export type DetectedFileFormat = 'WAV_PCM16' | 'WAV_OTHER' | 'CSV' | 'JSON' | 'UNKNOWN';
export type DetectionConfidence = 'HIGH' | 'MEDIUM' | 'LOW' | 'AMBIGUOUS' | 'MANUAL' | 'UNSUPPORTED';
export type MappingStatus = 'AUTO_MAPPED' | 'NEEDS_MAPPING' | 'USER_CONFIRMED' | 'REJECTED' | 'UNSUPPORTED';
export type ValidationStatus = 'PASS' | 'WARNING' | 'ERROR' | 'UNKNOWN';
export type AssetRole = 'ORIGINAL' | 'DERIVED';
export type MappingDecisionSource = 'AUTO_DETECTED' | 'USER_CONFIRMED' | 'USER_CORRECTED';
export type ModelInputRequirement =
  | 'REQUIRED'
  | 'OPTIONAL'
  | 'ACCEPTED_UNUSED'
  | 'OPTIONAL_UNUSED'
  | 'UNSUPPORTED'
  | 'UNVERIFIED';
export type TechnicalReadinessStatus =
  | 'READY_FOR_PROCESSING'
  | 'READY_WITH_WARNINGS'
  | 'INCOMPLETE'
  | 'BLOCKED';

export interface ValidationFinding {
  code: string;
  severity: ValidationStatus;
  field: string;
  message: string;
  remediation: string;
}

export interface ColumnCandidate {
  name: string;
  index: number;
  role: string;
  detectedUnit: string | null;
  numericRatio: number;
  minValue: number | null;
  maxValue: number | null;
}

export interface UpdateStudyMetadataRequest {
  studyTitle?: string | null;
  studyType?: StudyType | null;
  recordingStartedAt?: string | null;
  recordingEndedAt?: string | null;
  recordingTimezone?: string | null;
  deviceMetadata?: Record<string, unknown> | null;
  studyNotes?: string | null;
}

export interface StudyMetadataResponse {
  sessionId: string;
  patientId: string;
  patientPseudonym: string;
  tenantId: string | null;
  studyTitle: string | null;
  studyType: StudyType;
  recordingStartedAt: string | null;
  recordingEndedAt: string | null;
  recordingTimezone: string | null;
  deviceMetadata: Record<string, unknown>;
  studyNotes: string | null;
  lifecycleStatus: SessionLifecycleStatus;
  clinicalWorkflowStatus: ClinicalWorkflowStatus;
  syncContract: string;
  durationSeconds: number;
  ingestedAt: string;
  finalizedAt: string | null;
  updatedAt: string;
  updatedBySubject: string | null;
}

export interface StudyAssetVersionResponse {
  assetVersionId: string;
  sessionId: string;
  streamKind: StreamKind | null;
  logicalChannelKey: string;
  versionNumber: number;
  assetRole: AssetRole;
  sourceAssetVersionId: string | null;
  supersedesVersionId: string | null;
  transformationProvenance: Record<string, unknown>;
  originalFilename: string;
  sha256Hex: string;
  byteSize: number;
  detectedFormat: DetectedFileFormat;
  detectionConfidence: DetectionConfidence;
  detectionEvidence: Record<string, unknown>;
  mappingStatus: MappingStatus;
  sampleRateHz: number | null;
  durationSeconds: number | null;
  audioChannels: number | null;
  recordingCoverageStartS: number | null;
  recordingCoverageEndS: number | null;
  clockTimezone: string | null;
  clockUncertaintyNote: string | null;
  validationStatus: ValidationStatus;
  validationFindings: ValidationFinding[];
  uploadedBySubject: string;
  createdAt: string;
  isCurrent: boolean;
}

export interface FileUploadItemResult {
  originalFilename: string;
  status: 'ACCEPTED' | 'NEEDS_MAPPING' | 'DUPLICATE_REPLAY' | 'REJECTED';
  message: string;
  assetVersion: StudyAssetVersionResponse | null;
}

export interface MultiFileUploadResponse {
  sessionId: string;
  totalFiles: number;
  acceptedCount: number;
  needsMappingCount: number;
  duplicateReplayCount: number;
  rejectedCount: number;
  results: FileUploadItemResult[];
}

export interface ConfirmAssetMappingRequest {
  streamKind: StreamKind;
  timestampColumn?: string | null;
  measurementColumn?: string | null;
  timezoneOverride?: string | null;
  rationale?: string | null;
}

export interface AssetMappingDecisionResponse {
  decisionId: string;
  assetVersionId: string;
  priorStreamKind: string | null;
  assignedStreamKind: StreamKind;
  timestampColumn: string | null;
  measurementColumn: string | null;
  timezoneOverride: string | null;
  decisionSource: MappingDecisionSource;
  rationale: string | null;
  decidedBySubject: string;
  decidedAt: string;
}

export interface ModalityContractEntry {
  streamKind: StreamKind;
  requirement: ModelInputRequirement;
  consumedByActiveModel: boolean;
  expectedFormat: string;
  rationale: string;
}

export interface ActiveModelInputContractResponse {
  modelTag: string;
  architecture: string;
  calibrationKind: string;
  activeForResearch: boolean;
  runtimeBundleVerified: boolean;
  runtimeBundleNote: string;
  modalities: ModalityContractEntry[];
}

export interface StudyModalityReadiness {
  streamKind: StreamKind;
  requirement: ModelInputRequirement;
  present: boolean;
  mapped: boolean;
  currentAssetVersionId: string | null;
  currentVersionNumber: number | null;
  validationStatus: ValidationStatus;
  durationSeconds: number | null;
  coverageStartSeconds: number | null;
  coverageEndSeconds: number | null;
}

export interface StudyReadinessResponse {
  sessionId: string;
  technicalReadinessStatus: TechnicalReadinessStatus;
  lifecycleStatus: SessionLifecycleStatus;
  clinicalWorkflowStatus: ClinicalWorkflowStatus;
  canSubmitForProcessing: boolean;
  activeModelTag: string;
  runtimeBundleVerified: boolean;
  runtimeBundleNote: string;
  modalities: StudyModalityReadiness[];
  currentAssets: StudyAssetVersionResponse[];
  pendingMappingAssets: StudyAssetVersionResponse[];
  crossFileAlignmentStatus: ValidationStatus;
  crossFileAlignmentNote: string;
  missingRequiredChannels: string[];
  findings: ValidationFinding[];
  disclaimer: string;
}

export interface SubmitStudyResponse {
  sessionId: string;
  lifecycleStatus: SessionLifecycleStatus;
  clinicalWorkflowStatus: ClinicalWorkflowStatus;
  technicalReadinessStatus: TechnicalReadinessStatus;
  message: string;
  submittedAt: string;
}

export type AssetSource = 'STUDY_ASSET_VERSIONS' | 'LEGACY_STREAM_ASSETS';
export type RuntimeReadinessStatus =
  | 'READY'
  | 'MODEL_RUNTIME_NOT_PROVISIONED'
  | 'RUNTIME_BUNDLE_UNVERIFIED'
  | 'INFERENCE_SERVICE_DISABLED';

export interface ModelRuntimeReadinessResponse {
  ready: boolean;
  status: RuntimeReadinessStatus;
  modelTag: string;
  bundleSha256: string | null;
  expectedManifestRelativePath: string;
  runtimeBundlePresent: boolean;
  manifestVerified: boolean;
  executionAllowed: boolean;
  message: string;
}

export interface RunInputAssetProvenanceDto {
  inputId: string;
  streamKind: StreamKind;
  assetSource: AssetSource;
  assetVersionId: string | null;
  legacyStreamAssetId: string | null;
  versionNumber: number | null;
  sha256Hex: string;
  byteSize: number;
  pinnedAt: string;
}

export interface RunProvenanceResponse {
  runId: string;
  sessionId: string;
  tenantId: string | null;
  patientPseudonym: string;
  jobStatus: string;
  assetSource: AssetSource | null;
  inputContractVersion: string | null;
  inputSnapshotSha256: string | null;
  modelTag: string;
  modelBundleSha256: string | null;
  modelManifestUri: string | null;
  calibratorSha256: string | null;
  preprocessingDigest: string | null;
  runtimeVersion: string | null;
  outputNpzSha256: string | null;
  idempotencyKey: string | null;
  createdAt: string;
  startedAt: string | null;
  completedAt: string | null;
  pinnedInputs: RunInputAssetProvenanceDto[];
  researchDisclaimer: string;
}
