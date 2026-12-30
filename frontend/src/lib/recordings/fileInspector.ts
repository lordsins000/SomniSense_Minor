import type { StreamKind } from '@/types/api';
import { formatByteSize, MAX_AUDIO_BYTES, MAX_TEXT_ASSET_BYTES } from './validation';

/**
 * Client-side content-aware pre-upload recording inspector.
 * Strictly read-only: NEVER modifies file bytes, units, sample rates, timestamp origins, or values.
 * Mirrors backend RecordingInspectorService AND warns explicitly where StreamValidator (finalization)
 * is stricter (comma-only delimiter, numeric relative-second timestamps).
 */

export type AssetModelRole =
  | 'REQUIRED_P6B'
  | 'ACCEPTED_UNUSED_P6B'
  | 'OPTIONAL_UNUSED_P6B'
  | 'NEEDS_MAPPING'
  | 'UNSUPPORTED';

export type DetectedClientFormat = 'WAV_PCM16' | 'WAV_OTHER' | 'CSV' | 'JSON' | 'BINARY_UNSUPPORTED' | 'EMPTY' | 'UNKNOWN';
export type InspectionSeverity = 'PASS' | 'WARNING' | 'ERROR';

export interface InspectionIssue {
  code: string;
  severity: 'WARNING' | 'ERROR';
  message: string;
  remediation: string;
}

export interface ClientFileInspection {
  fileName: string;
  byteSize: number;
  mimeType: string;
  detectedFormat: DetectedClientFormat;
  detectedStreamKind: StreamKind | null;
  modelRole: AssetModelRole;
  severity: InspectionSeverity;
  canUpload: boolean;
  /** True when the file passes both RecordingInspectorService and StreamValidator finalization rules. */
  finalizeCompatible: boolean;
  issues: InspectionIssue[];
  // WAV metadata
  sampleRateHz?: number;
  channels?: number;
  bitsPerSample?: number;
  frameCount?: number;
  durationSeconds?: number;
  // CSV metadata
  delimiter?: 'comma (,)' | 'semicolon (;)' | 'tab (\\t)';
  headers?: string[];
  dataRowCount?: number;
  rejectedRowCount?: number;
  missingValueCount?: number;
  duplicateTimestampCount?: number;
  outOfOrderCount?: number;
  timestampColumn?: string;
  timestampFormat?: 'RELATIVE_SECONDS' | 'TIME_OF_DAY_HHMMSS' | 'ISO_8601' | 'UNKNOWN';
  measurementColumn?: string;
  detectedUnit?: string;
  valueMin?: number;
  valueMax?: number;
  estimatedHz?: number;
  // JSON metadata
  jsonRootType?: 'object' | 'array';
  eventCount?: number;
  hasRelativeTimestamps?: boolean;
  invalidTimestampCount?: number;
}

const MAX_WAV_HEADER_SCAN = 65_536;
const MAX_CSV_PREVIEW_BYTES = 1024 * 1024; // Inspect up to first 1 MiB client-side for responsive UX
const MAX_JSON_PREVIEW_BYTES = 512 * 1024;
const MAX_DURATION_S = 172_800;
const MAX_SPO2_TIMESTAMP_S = 172_799;
const MISSING_TOKENS = new Set(['', 'nan', '-', 'na', 'null', 'none']);
const TIME_HINTS = new Set(['t_rel_s', 't_rel', 'time', 'timestamp', 'elapsed', 'elapsed_s', 'sec', 'seconds', 'datetime', 'date_time', 'ts', 'utc']);
const SPO2_HINTS = new Set(['spo2', 'sao2', 'o2', 'oxygen', 'sat', 'spo2_pct', 'oximetry']);
const HR_HINTS = new Set(['hr', 'heart_rate', 'heartrate', 'bpm', 'pulse', 'pr', 'hr_bpm']);

export const STREAM_KIND_PLAIN_LABEL: Record<StreamKind, string> = {
  RAW_AUDIO_WAV: 'Respiratory Audio (WAV)',
  SPO2_1HZ_CSV: 'Oxygen Saturation — SpO₂ (CSV)',
  HR_1HZ_CSV: 'Heart Rate (CSV)',
  ANNOTATIONS_JSON: 'Event Annotations (JSON)',
};

export const MODEL_ROLE_LABEL: Record<AssetModelRole, string> = {
  REQUIRED_P6B: 'Required for P6B analysis',
  ACCEPTED_UNUSED_P6B: 'Stored — not used by P6B',
  OPTIONAL_UNUSED_P6B: 'Optional context — not used by P6B',
  NEEDS_MAPPING: 'Needs manual channel mapping',
  UNSUPPORTED: 'Unsupported format',
};

async function readBytes(blob: Blob): Promise<Uint8Array> {
  if (typeof blob.arrayBuffer === 'function') {
    return new Uint8Array(await blob.arrayBuffer());
  }
  return new Promise<Uint8Array>((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => {
      if (reader.result instanceof ArrayBuffer) resolve(new Uint8Array(reader.result));
      else reject(new Error('Could not read file bytes.'));
    };
    reader.onerror = () => reject(new Error('Could not read file bytes.'));
    reader.readAsArrayBuffer(blob);
  });
}

function ascii(bytes: Uint8Array, offset: number, len: number): string {
  let out = '';
  for (let i = 0; i < len && offset + i < bytes.length; i += 1) {
    out += String.fromCharCode(bytes[offset + i]);
  }
  return out;
}

function u16le(b: Uint8Array, off: number): number {
  return b[off] | (b[off + 1] << 8);
}

function u32le(b: Uint8Array, off: number): number {
  return (b[off] | (b[off + 1] << 8) | (b[off + 2] << 16) | (b[off + 3] << 24)) >>> 0;
}

function looksBinaryMagic(p: Uint8Array): boolean {
  if (p.length >= 4 && p[0] === 0x25 && p[1] === 0x50 && p[2] === 0x44 && p[3] === 0x46) return true; // PDF
  if (p.length >= 4 && p[0] === 0x50 && p[1] === 0x4b && p[2] === 0x03 && p[3] === 0x04) return true; // ZIP
  if (p.length >= 4 && p[0] === 0x89 && p[1] === 0x50 && p[2] === 0x4e && p[3] === 0x47) return true; // PNG
  if (p.length >= 3 && p[0] === 0xff && p[1] === 0xd8 && p[2] === 0xff) return true; // JPEG
  if (p.length >= 4 && p[0] === 0x7f && p[1] === 0x45 && p[2] === 0x4c && p[3] === 0x46) return true; // ELF
  if (p.length >= 2 && p[0] === 0x4d && p[1] === 0x5a) return true; // PE/EXE
  if (p.length >= 2 && p[0] === 0x1f && p[1] === 0x8b) return true; // GZIP
  for (let i = 0; i < Math.min(p.length, 16); i += 1) {
    if (p[i] === 0) return true;
  }
  return false;
}

function computeSeverity(issues: InspectionIssue[]): InspectionSeverity {
  if (issues.some((i) => i.severity === 'ERROR')) return 'ERROR';
  if (issues.some((i) => i.severity === 'WARNING')) return 'WARNING';
  return 'PASS';
}

function decodeUtf8Safe(bytes: Uint8Array, truncated: boolean): string | null {
  let end = bytes.length;
  if (truncated) {
    let tail = end - 1;
    while (tail >= 0 && (bytes[tail] & 0xc0) === 0x80) tail -= 1;
    if (tail >= 0 && (bytes[tail] & 0x80) !== 0) end = tail;
  }
  try {
    return new TextDecoder('utf-8', { fatal: true }).decode(bytes.subarray(0, end)).replace(/^\uFEFF/, '');
  } catch {
    return null;
  }
}

function inspectWavHeader(file: File, prefix: Uint8Array, headerBytes: Uint8Array, issues: InspectionIssue[]): ClientFileInspection {
  const base: ClientFileInspection = {
    fileName: file.name,
    byteSize: file.size,
    mimeType: file.type || '(none)',
    detectedFormat: 'WAV_OTHER',
    detectedStreamKind: 'RAW_AUDIO_WAV',
    modelRole: 'UNSUPPORTED',
    severity: 'ERROR',
    canUpload: false,
    finalizeCompatible: false,
    issues,
  };

  if (file.size > MAX_AUDIO_BYTES) {
    issues.push({
      code: 'FILE_TOO_LARGE',
      severity: 'ERROR',
      message: `Audio file (${formatByteSize(file.size)}) exceeds the ${formatByteSize(MAX_AUDIO_BYTES)} upload limit.`,
      remediation: 'Split the recording or export a shorter PCM16 WAV segment.',
    });
    return { ...base, severity: 'ERROR', canUpload: false };
  }

  if (file.size < 44 || ascii(prefix, 0, 4) !== 'RIFF' || ascii(prefix, 8, 4) !== 'WAVE') {
    issues.push({
      code: 'WAV_TOO_SHORT',
      severity: 'ERROR',
      message: 'WAV file is shorter than the required 44-byte RIFF/WAVE header.',
      remediation: 'Re-export a complete, uncompressed PCM16 WAV recording.',
    });
    return base;
  }

  const riffSize = u32le(headerBytes, 4);
  const riffEnd = 8 + riffSize;
  if (riffSize < 36 || riffEnd > file.size) {
    issues.push({
      code: 'WAV_TRUNCATED',
      severity: 'ERROR',
      message: `WAV container declares ${formatByteSize(riffEnd)}, but file contains only ${formatByteSize(file.size)}.`,
      remediation: 'Ensure the recording finished copying and re-export without truncation.',
    });
    return base;
  }

  const scanLimit = Math.min(riffEnd, headerBytes.length, MAX_WAV_HEADER_SCAN);
  let pos = 12;
  let foundFmt = false;
  let foundData = false;
  let audioFormat = -1;
  let channels = -1;
  let sampleRateHz = -1;
  let byteRate = -1;
  let blockAlign = -1;
  let bitsPerSample = -1;
  let dataChunkSize = 0;

  while (pos + 8 <= scanLimit && (!foundFmt || !foundData)) {
    const id = ascii(headerBytes, pos, 4);
    const size = u32le(headerBytes, pos + 4);
    const payload = pos + 8;
    if (payload + size > riffEnd || payload + size > file.size) {
      issues.push({
        code: 'WAV_CHUNK_TRUNCATED',
        severity: 'ERROR',
        message: `WAV chunk "${id}" extends past the end of the file.`,
        remediation: 'Re-export the audio as a clean standard PCM16 WAV file.',
      });
      return base;
    }
    if (id === 'fmt ') {
      if (foundFmt || size < 16 || payload + 16 > scanLimit) {
        issues.push({
          code: 'WAV_MALFORMED_FMT',
          severity: 'ERROR',
          message: 'WAV fmt chunk is duplicate, malformed, or outside the 64 KiB header window.',
          remediation: 'Export a standard PCM16 WAV header.',
        });
        return base;
      }
      audioFormat = u16le(headerBytes, payload);
      channels = u16le(headerBytes, payload + 2);
      sampleRateHz = u32le(headerBytes, payload + 4);
      byteRate = u32le(headerBytes, payload + 8);
      blockAlign = u16le(headerBytes, payload + 12);
      bitsPerSample = u16le(headerBytes, payload + 14);
      foundFmt = true;
    } else if (id === 'data') {
      if (!foundFmt || foundData) {
        issues.push({
          code: 'WAV_INVALID_DATA_CHUNK',
          severity: 'ERROR',
          message: 'WAV data chunk appears before fmt or is duplicated.',
          remediation: 'Re-export a standard PCM16 WAV file.',
        });
        return base;
      }
      dataChunkSize = size;
      foundData = true;
    }
    if (foundFmt && foundData) break;
    const next = payload + size + (size & 1);
    if (next <= pos || next > scanLimit) break;
    pos = next;
  }

  if (!foundFmt || !foundData) {
    issues.push({
      code: 'WAV_MISSING_CHUNKS',
      severity: 'ERROR',
      message: 'Required WAV fmt or data chunk was not found in the first 64 KiB.',
      remediation: 'Upload a standard uncompressed PCM16 WAV file.',
    });
    return base;
  }

  const isPcm16 = audioFormat === 1 && bitsPerSample === 16;
  const frameCount = blockAlign > 0 ? Math.floor(dataChunkSize / blockAlign) : 0;
  const durationSeconds = sampleRateHz > 0 && blockAlign > 0 ? frameCount / sampleRateHz : 0;

  if (!file.name.toLowerCase().endsWith('.wav')) {
    issues.push({
      code: 'EXTENSION_MISMATCH',
      severity: 'WARNING',
      message: `File extension does not match .wav (detected RIFF/WAVE audio content).`,
      remediation: 'No rename is required — the server detects WAV from file contents.',
    });
  }
  if (file.type && !file.type.includes('wav') && !file.type.includes('audio')) {
    issues.push({
      code: 'MIME_MISMATCH',
      severity: 'WARNING',
      message: `Browser reported MIME type "${file.type}" instead of audio/wav.`,
      remediation: 'The server inspects file bytes authoritatively, not browser MIME type.',
    });
  }
  if (!isPcm16 || channels < 1 || channels > 2) {
    issues.push({
      code: 'WAV_UNSUPPORTED_ENCODING',
      severity: 'ERROR',
      message: `Unsupported WAV encoding (format=${audioFormat}, ${bitsPerSample}-bit, ${channels} ch). Required: 16-bit PCM, 1–2 channels.`,
      remediation: 'Convert to uncompressed 16-bit PCM WAV (mono or stereo) without altering timing.',
    });
  } else {
    const expBlockAlign = channels * 2;
    const expByteRate = sampleRateHz * expBlockAlign;
    if (blockAlign !== expBlockAlign || byteRate !== expByteRate) {
      issues.push({
        code: 'WAV_HEADER_MISMATCH',
        severity: 'ERROR',
        message: 'WAV header blockAlign/byteRate does not match PCM16 parameters.',
        remediation: 'Re-export the audio with a valid PCM16 WAV header.',
      });
    }
  }
  if (sampleRateHz < 4000 || sampleRateHz > 48000) {
    issues.push({
      code: 'WAV_SAMPLE_RATE_OUT_OF_RANGE',
      severity: 'ERROR',
      message: `Sample rate ${sampleRateHz} Hz is outside the supported 4,000–48,000 Hz range.`,
      remediation: 'Provide audio exported between 4 kHz and 48 kHz (e.g., 16 kHz or 48 kHz).',
    });
  }
  if (dataChunkSize <= 0 || (blockAlign > 0 && dataChunkSize % blockAlign !== 0)) {
    issues.push({
      code: 'WAV_UNALIGNED_DATA',
      severity: 'ERROR',
      message: 'Audio data chunk is empty or truncated mid-sample.',
      remediation: 'Verify the full recording exported correctly before uploading.',
    });
  } else if (durationSeconds > MAX_DURATION_S) {
    issues.push({
      code: 'WAV_DURATION_EXCEEDED',
      severity: 'ERROR',
      message: `Duration (${durationSeconds.toFixed(1)} s) exceeds the 48-hour limit.`,
      remediation: 'Split the audio into study segments under 48 hours.',
    });
  }
  if (channels === 2 && isPcm16) {
    issues.push({
      code: 'WAV_STEREO_INPUT',
      severity: 'WARNING',
      message: 'Stereo (2-channel) WAV detected.',
      remediation: 'Confirm which channel captures respiratory audio before downstream analysis.',
    });
  }

  const severity = computeSeverity(issues);
  const valid = severity !== 'ERROR';
  return {
    fileName: file.name,
    byteSize: file.size,
    mimeType: file.type || '(none)',
    detectedFormat: isPcm16 ? 'WAV_PCM16' : 'WAV_OTHER',
    detectedStreamKind: 'RAW_AUDIO_WAV',
    modelRole: valid ? 'REQUIRED_P6B' : 'UNSUPPORTED',
    severity,
    canUpload: valid,
    finalizeCompatible: valid,
    issues,
    sampleRateHz: sampleRateHz > 0 ? sampleRateHz : undefined,
    channels: channels > 0 ? channels : undefined,
    bitsPerSample: bitsPerSample > 0 ? bitsPerSample : undefined,
    frameCount,
    durationSeconds: durationSeconds > 0 ? durationSeconds : undefined,
  };
}

function classifyCsvColumn(name: string): 'TIMESTAMP' | 'SPO2' | 'HR' | 'OTHER' {
  const low = name.toLowerCase().replace(/[^a-z0-9_]+/g, '_');
  if (TIME_HINTS.has(low) || low.includes('time') || low.startsWith('t_rel') || low.includes('elapsed')) return 'TIMESTAMP';
  if (SPO2_HINTS.has(low) || low.includes('spo2') || low.includes('sao2') || low.includes('oxim')) return 'SPO2';
  if (HR_HINTS.has(low) || low.includes('heart') || low === 'bpm' || low.includes('pulse')) return 'HR';
  return 'OTHER';
}

function parseTimestampToken(raw: string): { kind: 'RELATIVE_SECONDS' | 'TIME_OF_DAY_HHMMSS' | 'ISO_8601'; val: number } | null {
  const t = raw.trim().replace(/^"|"$/g, '');
  if (!t) return null;
  if (/^[+-]?\d+(\.\d+)?([eE][+-]?\d+)?$/.test(t)) {
    const n = Number(t);
    return Number.isFinite(n) && n >= 0 ? { kind: 'RELATIVE_SECONDS', val: n } : null;
  }
  if (/^\d{2}:\d{2}:\d{2}(\.\d+)?$/.test(t)) {
    const [h, m, s] = t.split(':').map(Number);
    if (h < 24 && m < 60 && s < 60) return { kind: 'TIME_OF_DAY_HHMMSS', val: h * 3600 + m * 60 + s };
    return null;
  }
  if (/^\d{4}-\d{2}-\d{2}[T ]\d{2}:\d{2}:\d{2}/.test(t)) {
    const normalized = t.replace(' ', 'T');
    // Append 'Z' when no explicit UTC offset is present to match backend ZoneOffset.UTC.
    const hasOffset = /(?:Z|[+-]\d{2}:?\d{2})$/i.test(normalized);
    const ms = Date.parse(hasOffset ? normalized : `${normalized}Z`);
    if (Number.isFinite(ms)) return { kind: 'ISO_8601', val: ms / 1000 };
  }
  return null;
}

function splitCsvRow(line: string, delimChar: string): string[] {
  const out: string[] = [];
  let cur = '';
  let inQuotes = false;
  for (let i = 0; i < line.length; i += 1) {
    const ch = line[i];
    if (ch === '"') {
      if (inQuotes && line[i + 1] === '"') {
        cur += '"';
        i += 1;
      } else {
        inQuotes = !inQuotes;
      }
    } else if (ch === delimChar && !inQuotes) {
      out.push(cur);
      cur = '';
    } else {
      cur += ch;
    }
  }
  out.push(cur);
  return out;
}

function inspectCsvText(file: File, text: string, truncated: boolean, issues: InspectionIssue[]): ClientFileInspection {
  const base: ClientFileInspection = {
    fileName: file.name,
    byteSize: file.size,
    mimeType: file.type || '(none)',
    detectedFormat: 'CSV',
    detectedStreamKind: null,
    modelRole: 'NEEDS_MAPPING',
    severity: 'ERROR',
    canUpload: false,
    finalizeCompatible: false,
    issues,
  };

  if (file.size > MAX_TEXT_ASSET_BYTES) {
    issues.push({
      code: 'FILE_TOO_LARGE',
      severity: 'ERROR',
      message: `CSV file (${formatByteSize(file.size)}) exceeds the ${formatByteSize(MAX_TEXT_ASSET_BYTES)} upload limit.`,
      remediation: 'Export only the required physiological channel under 512 MiB.',
    });
    return base;
  }

  const lines = text.split(/\r\n|\n|\r/);
  if (truncated) {
    if (lines.length > 1) lines.pop(); // ignore partial trailing line in preview slice
    issues.push({
      code: 'CSV_LARGE_PREVIEW',
      severity: 'WARNING',
      message: 'CSV exceeds 1 MiB client preview window; rows beyond 1 MiB will be validated by the server.',
      remediation: 'Proceed with upload — authoritative server validation inspects the complete file.',
    });
  }

  const firstIdx = lines.findIndex((l) => l.trim().length > 0);
  if (firstIdx < 0) {
    issues.push({
      code: 'CSV_EMPTY_HEADER',
      severity: 'ERROR',
      message: 'CSV file has no header row.',
      remediation: 'Include a header row naming timestamp and measurement columns (for example: t_rel_s,spo2_pct).',
    });
    return base;
  }

  const headerLine = lines[firstIdx];
  const commas = (headerLine.match(/,/g) ?? []).length;
  const semis = (headerLine.match(/;/g) ?? []).length;
  const tabs = (headerLine.match(/\t/g) ?? []).length;
  const delimChar = tabs > commas && tabs >= semis ? '\t' : semis > commas ? ';' : ',';
  const delimiterLabel: ClientFileInspection['delimiter'] =
    delimChar === '\t' ? 'tab (\\t)' : delimChar === ';' ? 'semicolon (;)' : 'comma (,)';

  const headers = splitCsvRow(headerLine, delimChar).map((c) => c.trim());
  if (headers.length < 2) {
    issues.push({
      code: 'CSV_TOO_FEW_COLUMNS',
      severity: 'ERROR',
      message: 'CSV must contain at least two columns (timestamp and measurement).',
      remediation: 'Provide a comma-delimited CSV with timestamp and physiological value columns.',
    });
    return { ...base, headers, delimiter: delimiterLabel };
  }

  const headerLooksNumeric = /^[+-]?(\d+\.?\d*|\.\d+)([eE][+-]?\d+)?$/.test(headers[0]);
  if (!file.name.toLowerCase().endsWith('.csv')) {
    issues.push({
      code: 'EXTENSION_MISMATCH',
      severity: 'WARNING',
      message: 'File extension is not .csv, though contents appear to be tabular text.',
      remediation: 'Server classifies files by content; confirm the channel after upload if prompted.',
    });
  }

  const roles = headers.map(classifyCsvColumn);
  const tsIdxs = roles.map((r, i) => (r === 'TIMESTAMP' ? i : -1)).filter((i) => i >= 0);
  const tsIdx = tsIdxs.length > 0 ? tsIdxs[0] : -1;
  const spo2Idxs = roles.map((r, i) => (r === 'SPO2' ? i : -1)).filter((i) => i >= 0);
  const hrIdxs = roles.map((r, i) => (r === 'HR' ? i : -1)).filter((i) => i >= 0);
  const otherIdxs = roles.map((r, i) => (r === 'OTHER' && i !== tsIdx ? i : -1)).filter((i) => i >= 0);

  let detectedStreamKind: StreamKind | null = null;
  let modelRole: AssetModelRole = 'NEEDS_MAPPING';
  let measIdx = -1;
  let detectedUnit: string | undefined;

  if (tsIdxs.length === 1 && spo2Idxs.length === 1 && hrIdxs.length === 0 && otherIdxs.length === 0 && !headerLooksNumeric) {
    detectedStreamKind = 'SPO2_1HZ_CSV';
    modelRole = 'REQUIRED_P6B';
    measIdx = spo2Idxs[0];
    detectedUnit = '%';
  } else if (tsIdxs.length === 1 && hrIdxs.length === 1 && spo2Idxs.length === 0 && otherIdxs.length === 0 && !headerLooksNumeric) {
    detectedStreamKind = 'HR_1HZ_CSV';
    modelRole = 'ACCEPTED_UNUSED_P6B';
    measIdx = hrIdxs[0];
    detectedUnit = 'bpm';
  } else if (spo2Idxs.length === 1 && hrIdxs.length === 0) {
    detectedStreamKind = 'SPO2_1HZ_CSV';
    modelRole = 'NEEDS_MAPPING';
    measIdx = spo2Idxs[0];
    detectedUnit = '%';
    issues.push({
      code: 'CHANNEL_NEEDS_CONFIRMATION',
      severity: 'WARNING',
      message: 'Extra columns or header ambiguity detected alongside SpO₂ column.',
      remediation: 'You will be prompted to confirm timestamp and SpO₂ columns after upload.',
    });
  } else if (hrIdxs.length === 1 && spo2Idxs.length === 0) {
    detectedStreamKind = 'HR_1HZ_CSV';
    modelRole = 'NEEDS_MAPPING';
    measIdx = hrIdxs[0];
    detectedUnit = 'bpm';
    issues.push({
      code: 'CHANNEL_NEEDS_CONFIRMATION',
      severity: 'WARNING',
      message: 'Extra columns or header ambiguity detected alongside Heart Rate column.',
      remediation: 'Confirm mapping after upload. Note: HR is stored for provenance and NOT used by P6B.',
    });
  } else {
    issues.push({
      code: 'CHANNEL_AMBIGUOUS',
      severity: 'WARNING',
      message: 'Channel could not be determined automatically from CSV headers.',
      remediation: 'After upload, use Guided Mapping to assign SpO₂ or Heart Rate and select columns.',
    });
    if (otherIdxs.length > 0) measIdx = otherIdxs[0];
  }

  // Match backend RecordingInspectorService.java: for SPO2_1HZ_CSV (required P6B input),
  // delimiter, non-numeric header, and col-0 timestamp constraints are blocking ERRORs
  // so accepted files never unexpectedly fail at Finalization or QC.
  const isStrictSpo2 = detectedStreamKind === 'SPO2_1HZ_CSV';
  if (delimChar !== ',') {
    issues.push({
      code: isStrictSpo2 ? 'CSV_NON_COMMA_DELIMITER_UNSUPPORTED' : 'CSV_NON_COMMA_DELIMITER',
      severity: isStrictSpo2 ? 'ERROR' : 'WARNING',
      message: isStrictSpo2
        ? `Detected ${delimiterLabel} delimiter. P6B SpO₂ finalization and inference require comma-delimited (,) UTF-8 CSV.`
        : `Detected ${delimiterLabel} delimiter. Stored-only modalities (HR) remain readable, while SpO₂ requires comma-delimited (,) CSV.`,
      remediation: 'Re-export as standard comma-delimited CSV without altering timestamps or values.',
    });
  }
  if (headerLooksNumeric) {
    issues.push({
      code: isStrictSpo2 ? 'CSV_MISSING_HEADER_UNSUPPORTED' : 'CSV_MISSING_HEADER',
      severity: isStrictSpo2 ? 'ERROR' : 'WARNING',
      message: isStrictSpo2
        ? 'First column header looks numeric — P6B SpO₂ finalization requires a non-numeric header row.'
        : 'First column header looks numeric — header row may be missing.',
      remediation: 'Add a non-numeric header row (e.g., t_rel_s,spo2_pct) before uploading.',
    });
  }
  if (isStrictSpo2 && headers.some((h) => h.length === 0)) {
    issues.push({
      code: 'CSV_EMPTY_HEADER_COLUMN',
      severity: 'ERROR',
      message: 'SpO₂ CSV header must not contain empty column names.',
      remediation: 'Name every column clearly (e.g., t_rel_s,spo2_pct).',
    });
  }
  if (isStrictSpo2 && tsIdx > 0) {
    issues.push({
      code: 'CSV_TIMESTAMP_COLUMN_POSITION',
      severity: 'ERROR',
      message: 'SpO₂ timestamp column must be column 0 for P6B finalization and inference.',
      remediation: 'Place the relative timestamp column first (e.g., t_rel_s,spo2_pct).',
    });
  }
  if (isStrictSpo2 && measIdx >= 0 && measIdx !== 1) {
    issues.push({
      code: 'CSV_MEASUREMENT_COLUMN_POSITION',
      severity: 'ERROR',
      message: 'SpO₂ measurement column must be column 1 for P6B inference (quality audit reads column 1).',
      remediation: 'Place SpO₂ immediately after the timestamp column (e.g., t_rel_s,spo2_pct).',
    });
  }

  let dataRowCount = 0;
  let rejectedRowCount = 0;
  let missingValueCount = 0;
  let duplicateTimestampCount = 0;
  let outOfOrderCount = 0;
  let invalidTimestampCount = 0;
  let outOfBoundsTimestampCount = 0;
  let prevTs = -Infinity;
  let prevTod: number | null = null;
  let todRolloverOffsetS = 0;
  let minVal = Infinity;
  let maxVal = -Infinity;
  let tsFormat: ClientFileInspection['timestampFormat'] = 'UNKNOWN';
  const deltas: number[] = [];

  for (let i = firstIdx + 1; i < lines.length; i += 1) {
    const raw = lines[i];
    if (raw.trim().length === 0) continue;
    const parts = splitCsvRow(raw, delimChar);
    if (parts.length !== headers.length) {
      rejectedRowCount += 1;
      continue;
    }

    let rowValid = true;
    let parsedTsVal: number | null = null;

    if (tsIdx >= 0) {
      const parsedTs = parseTimestampToken(parts[tsIdx]);
      if (!parsedTs) {
        invalidTimestampCount += 1;
        rowValid = false;
      } else {
        if (tsFormat === 'UNKNOWN') tsFormat = parsedTs.kind;
        parsedTsVal = parsedTs.val;
        if (parsedTs.kind === 'TIME_OF_DAY_HHMMSS') {
          if (prevTod !== null && parsedTs.val + 3_600 < prevTod) {
            todRolloverOffsetS += 86_400;
          }
          prevTod = parsedTs.val;
          parsedTsVal = parsedTs.val + todRolloverOffsetS;
        }
      }
    }

    if (measIdx >= 0) {
      const mTok = parts[measIdx].trim();
      if (MISSING_TOKENS.has(mTok.toLowerCase())) {
        missingValueCount += 1;
      } else {
        const v = Number(mTok);
        if (Number.isFinite(v)) {
          if (v < minVal) minVal = v;
          if (v > maxVal) maxVal = v;
        } else {
          rejectedRowCount += 1;
          rowValid = false;
        }
      }
    }

    let extraNonNumeric = false;
    if (isStrictSpo2) {
      for (let c = 1; c < parts.length; c += 1) {
        if (c === measIdx) continue;
        const tok = parts[c].trim();
        if (!MISSING_TOKENS.has(tok.toLowerCase()) && !Number.isFinite(Number(tok))) {
          extraNonNumeric = true;
          break;
        }
      }
    }
    if (extraNonNumeric) {
      rejectedRowCount += 1;
      rowValid = false;
    }

    if (!rowValid) continue;
    dataRowCount += 1;

    if (parsedTsVal !== null) {
      if (isStrictSpo2 && tsFormat === 'RELATIVE_SECONDS' && parsedTsVal > MAX_SPO2_TIMESTAMP_S) {
        outOfBoundsTimestampCount += 1;
      }
      if (parsedTsVal === prevTs) duplicateTimestampCount += 1;
      else if (parsedTsVal < prevTs) outOfOrderCount += 1;
      else if (prevTs !== -Infinity && deltas.length < 10_000) deltas.push(parsedTsVal - prevTs);
      if (parsedTsVal > prevTs) prevTs = parsedTsVal;
    }
  }

  if (dataRowCount === 0) {
    issues.push({
      code: 'CSV_NO_DATA_ROWS',
      severity: 'ERROR',
      message: 'CSV contains only a header row with zero valid data rows.',
      remediation: 'Export a recording that includes physiological sample rows.',
    });
  }
  if (rejectedRowCount > 0) {
    issues.push({
      code: isStrictSpo2 ? 'CSV_MALFORMED_ROWS_UNSUPPORTED' : 'CSV_REJECTED_ROWS',
      severity: isStrictSpo2 ? 'ERROR' : 'WARNING',
      message: `${rejectedRowCount} row(s) have mismatched column counts or non-numeric measurements.`,
      remediation: isStrictSpo2
        ? 'Fix malformed rows before re-uploading; P6B finalization rejects mismatched or non-numeric SpO₂ rows.'
        : 'Inspect malformed rows before finalizing; original file bytes are never altered.',
    });
  }
  if (invalidTimestampCount > 0) {
    issues.push({
      code: 'CSV_INVALID_TIMESTAMPS',
      severity: 'ERROR',
      message: `Found ${invalidTimestampCount} unparseable or negative timestamp value(s).`,
      remediation: 'Ensure every row has a valid finite non-negative numeric timestamp in seconds (e.g., 0, 1, 2...).',
    });
  }
  if (outOfBoundsTimestampCount > 0) {
    issues.push({
      code: 'CSV_TIMESTAMP_OUT_OF_BOUNDS',
      severity: 'ERROR',
      message: `Found ${outOfBoundsTimestampCount} SpO₂ timestamp(s) exceeding ${MAX_SPO2_TIMESTAMP_S} s maximum.`,
      remediation: 'Verify timestamps are in seconds and within a 48-hour study window.',
    });
  }
  if (outOfOrderCount > 0) {
    issues.push({
      code: 'CSV_OUT_OF_ORDER',
      severity: 'ERROR',
      message: `Found ${outOfOrderCount} out-of-order timestamp(s).`,
      remediation: 'Sort rows in strictly increasing timestamp order before uploading.',
    });
  }
  if (duplicateTimestampCount > 0) {
    issues.push({
      code: isStrictSpo2 ? 'CSV_DUPLICATE_TIMESTAMPS_UNSUPPORTED' : 'CSV_DUPLICATE_TIMESTAMPS',
      severity: isStrictSpo2 ? 'ERROR' : 'WARNING',
      message: `Found ${duplicateTimestampCount} duplicate timestamp(s).`,
      remediation: isStrictSpo2
        ? 'Remove duplicate rows before re-uploading; P6B finalization and inference require strictly increasing timestamps.'
        : 'Check for repeated export rows; duplicates can block strict 1 Hz finalization.',
    });
  }
  if (tsFormat === 'TIME_OF_DAY_HHMMSS' || tsFormat === 'ISO_8601') {
    issues.push({
      code: isStrictSpo2 ? 'CSV_NON_RELATIVE_TIMESTAMP_UNSUPPORTED' : 'CSV_NON_RELATIVE_TIMESTAMP',
      severity: isStrictSpo2 ? 'ERROR' : 'WARNING',
      message: isStrictSpo2
        ? `Detected ${tsFormat} timestamps. P6B SpO₂ finalization and inference require finite non-negative relative numeric seconds (e.g., t_rel_s = 0, 1, 2...).`
        : `Detected ${tsFormat} timestamps. Stored-only modalities (HR) preserve original timestamps, while SpO₂ requires relative seconds.`,
      remediation: 'Convert timestamps explicitly before export; the platform never shifts time origins silently.',
    });
  }

  let estimatedHz: number | undefined;
  if (deltas.length > 0) {
    deltas.sort((a, b) => a - b);
    const med = deltas[Math.floor((deltas.length - 1) / 2)];
    if (med > 0) estimatedHz = 1 / med;
  }

  if (detectedStreamKind === 'SPO2_1HZ_CSV') {
    if (minVal !== Infinity && (minVal < 0 || maxVal > 100)) {
      issues.push({
        code: 'SPO2_OUT_OF_RANGE',
        severity: 'ERROR',
        message: `SpO₂ values (${minVal.toFixed(1)} to ${maxVal.toFixed(1)}) fall outside valid [0, 100]% bounds.`,
        remediation: 'Confirm the selected column is oxygen saturation in percent (not heart rate or fraction 0–1).',
      });
    }
    if (estimatedHz !== undefined && Math.abs(estimatedHz - 1.0) > 0.15) {
      issues.push({
        code: 'SPO2_RATE_DRIFT',
        severity: 'WARNING',
        message: `Estimated sampling rate is ${estimatedHz.toFixed(2)} Hz (P6B contract expects ~1.0 Hz).`,
        remediation: 'Verify export frequency; the platform never resamples silently.',
      });
    }
  } else if (detectedStreamKind === 'HR_1HZ_CSV') {
    if (minVal !== Infinity && (minVal < 10 || maxVal > 300)) {
      issues.push({
        code: 'HR_OUT_OF_RANGE',
        severity: 'WARNING',
        message: `Heart rate values (${minVal.toFixed(1)} to ${maxVal.toFixed(1)}) fall outside typical [10, 300] bpm bounds.`,
        remediation: 'Confirm the selected column contains heart rate in bpm.',
      });
    }
  }

  const severity = computeSeverity(issues);
  const canUpload = severity !== 'ERROR';
  const finalizeCompatible =
    canUpload &&
    delimChar === ',' &&
    !headerLooksNumeric &&
    duplicateTimestampCount === 0 &&
    outOfOrderCount === 0 &&
    (tsFormat === 'RELATIVE_SECONDS' || tsFormat === 'UNKNOWN');

  return {
    fileName: file.name,
    byteSize: file.size,
    mimeType: file.type || '(none)',
    detectedFormat: 'CSV',
    detectedStreamKind,
    modelRole,
    severity,
    canUpload,
    finalizeCompatible,
    issues,
    delimiter: delimiterLabel,
    headers,
    dataRowCount,
    rejectedRowCount,
    missingValueCount,
    duplicateTimestampCount,
    outOfOrderCount,
    invalidTimestampCount,
    timestampColumn: tsIdx >= 0 ? headers[tsIdx] : undefined,
    timestampFormat: tsFormat,
    measurementColumn: measIdx >= 0 ? headers[measIdx] : undefined,
    detectedUnit,
    valueMin: minVal !== Infinity ? minVal : undefined,
    valueMax: maxVal !== -Infinity ? maxVal : undefined,
    estimatedHz,
  };
}

function inspectJsonAnnotations(file: File, text: string, truncated: boolean, issues: InspectionIssue[]): ClientFileInspection {
  const base: ClientFileInspection = {
    fileName: file.name,
    byteSize: file.size,
    mimeType: file.type || '(none)',
    detectedFormat: 'JSON',
    detectedStreamKind: 'ANNOTATIONS_JSON',
    modelRole: 'OPTIONAL_UNUSED_P6B',
    severity: 'PASS',
    canUpload: true,
    finalizeCompatible: true,
    issues,
  };

  if (file.size > MAX_TEXT_ASSET_BYTES) {
    issues.push({
      code: 'FILE_TOO_LARGE',
      severity: 'ERROR',
      message: `JSON file (${formatByteSize(file.size)}) exceeds the ${formatByteSize(MAX_TEXT_ASSET_BYTES)} limit.`,
      remediation: 'Split oversized annotation exports under 512 MiB.',
    });
    return { ...base, severity: 'ERROR', canUpload: false, finalizeCompatible: false, modelRole: 'UNSUPPORTED' };
  }

  const trimmed = text.trimStart();
  const rootType: 'object' | 'array' = trimmed.startsWith('[') ? 'array' : 'object';

  if (truncated) {
    issues.push({
      code: 'JSON_LARGE_PREVIEW',
      severity: 'WARNING',
      message: 'File exceeds 512 KiB client preview window; full JSON syntax will be validated by the server.',
      remediation: 'Proceed with upload — the server streaming parser validates the full file within configured token limits.',
    });
    return { ...base, jsonRootType: rootType, severity: 'WARNING' };
  }

  let parsed: unknown;
  try {
    parsed = JSON.parse(trimmed);
  } catch (err) {
    issues.push({
      code: 'JSON_SYNTAX_ERROR',
      severity: 'ERROR',
      message: `Malformed JSON syntax: ${err instanceof Error ? err.message : 'parse error'}.`,
      remediation: 'Validate the JSON file and fix syntax errors (trailing commas, unquoted keys, or truncation).',
    });
    return { ...base, jsonRootType: rootType, severity: 'ERROR', canUpload: false, finalizeCompatible: false, modelRole: 'UNSUPPORTED' };
  }

  let eventCount = 0;
  let hasRelativeTimestamps = false;
  let invalidTimestampCount = 0;
  let traversalCapped = false;
  const tsKeys = new Set(['t_rel_s', 'onset_rel_s', 'offset_rel_s']);

  const MAX_DEPTH = 64;
  const MAX_NODES = 50_000;
  const stack: Array<{ node: unknown; isRootArrElem: boolean; depth: number }> = [
    { node: parsed, isRootArrElem: false, depth: 0 },
  ];
  let visited = 0;

  while (stack.length > 0) {
    const frame = stack.pop()!;
    visited += 1;
    if (visited > MAX_NODES || frame.depth > MAX_DEPTH) {
      traversalCapped = true;
      break;
    }
    const { node, isRootArrElem, depth } = frame;
    if (Array.isArray(node)) {
      const childIsRootElem = node === parsed;
      for (let i = node.length - 1; i >= 0; i -= 1) {
        stack.push({ node: node[i], isRootArrElem: childIsRootElem, depth: depth + 1 });
      }
    } else if (node !== null && typeof node === 'object') {
      const obj = node as Record<string, unknown>;
      let localHasTs = false;
      for (const [k, v] of Object.entries(obj)) {
        if (tsKeys.has(k) && typeof v === 'number') {
          hasRelativeTimestamps = true;
          localHasTs = true;
          if (!Number.isFinite(v) || v < 0) invalidTimestampCount += 1;
        } else if (v !== null && typeof v === 'object') {
          stack.push({ node: v, isRootArrElem: false, depth: depth + 1 });
        }
      }
      if (localHasTs || isRootArrElem) eventCount += 1;
    }
  }

  if (traversalCapped) {
    issues.push({
      code: 'JSON_DEPTH_OR_SIZE_LIMIT',
      severity: 'WARNING',
      message: 'JSON nesting or node count exceeded the client preview cap; deep validation is deferred to the server.',
      remediation: 'Proceed with upload — server streaming parser enforces full structural limits.',
    });
  }

  if (invalidTimestampCount > 0) {
    issues.push({
      code: 'JSON_INVALID_TIMESTAMP',
      severity: 'ERROR',
      message: `Found ${invalidTimestampCount} negative or non-finite relative timestamp(s).`,
      remediation: 'Ensure all t_rel_s, onset_rel_s, and offset_rel_s values are >= 0.0 seconds.',
    });
  }
  if (!hasRelativeTimestamps) {
    issues.push({
      code: 'JSON_NO_RELATIVE_TIMESTAMPS',
      severity: 'WARNING',
      message: 'No standard relative timestamp fields (t_rel_s, onset_rel_s, offset_rel_s) found.',
      remediation: 'You can still upload and confirm mapping manually. Note: annotations are supplementary and not used by P6B.',
    });
  }

  const severity = computeSeverity(issues);
  return {
    ...base,
    jsonRootType: rootType,
    eventCount,
    hasRelativeTimestamps,
    invalidTimestampCount,
    severity,
    canUpload: severity !== 'ERROR',
    finalizeCompatible: severity !== 'ERROR',
    modelRole: severity === 'ERROR' ? 'UNSUPPORTED' : hasRelativeTimestamps ? 'OPTIONAL_UNUSED_P6B' : 'NEEDS_MAPPING',
  };
}

export async function inspectRecordingFile(file: File): Promise<ClientFileInspection> {
  const issues: InspectionIssue[] = [];

  if (file.size <= 0) {
    issues.push({
      code: 'EMPTY_FILE',
      severity: 'ERROR',
      message: 'File is empty (0 bytes).',
      remediation: 'Select a non-empty PCM16 WAV, UTF-8 CSV, or JSON annotation file.',
    });
    return {
      fileName: file.name,
      byteSize: 0,
      mimeType: file.type || '(none)',
      detectedFormat: 'EMPTY',
      detectedStreamKind: null,
      modelRole: 'UNSUPPORTED',
      severity: 'ERROR',
      canUpload: false,
      finalizeCompatible: false,
      issues,
    };
  }

  const prefix = await readBytes(file.slice(0, 16));
  if (prefix.length >= 12 && ascii(prefix, 0, 4) === 'RIFF' && ascii(prefix, 8, 4) === 'WAVE') {
    const hdr = await readBytes(file.slice(0, Math.min(file.size, MAX_WAV_HEADER_SCAN)));
    return inspectWavHeader(file, prefix, hdr, issues);
  }

  if (looksBinaryMagic(prefix)) {
    issues.push({
      code: 'UNSUPPORTED_BINARY_FORMAT',
      severity: 'ERROR',
      message: 'File signature is not a supported recording format (e.g., PDF, ZIP, image, or executable).',
      remediation: 'Upload an original PCM16 WAV audio file, physiological UTF-8 CSV, or JSON annotation file.',
    });
    return {
      fileName: file.name,
      byteSize: file.size,
      mimeType: file.type || '(none)',
      detectedFormat: 'BINARY_UNSUPPORTED',
      detectedStreamKind: null,
      modelRole: 'UNSUPPORTED',
      severity: 'ERROR',
      canUpload: false,
      finalizeCompatible: false,
      issues,
    };
  }

  const truncatedPreview = file.size > MAX_CSV_PREVIEW_BYTES;
  const textBytes = await readBytes(file.slice(0, Math.min(file.size, MAX_CSV_PREVIEW_BYTES)));
  if (textBytes.includes(0)) {
    issues.push({
      code: 'BINARY_NUL_BYTES',
      severity: 'ERROR',
      message: 'File contains binary NUL bytes and cannot be parsed as UTF-8 CSV or JSON.',
      remediation: 'Verify you selected a text export (.csv or .json) rather than a binary file.',
    });
    return {
      fileName: file.name,
      byteSize: file.size,
      mimeType: file.type || '(none)',
      detectedFormat: 'BINARY_UNSUPPORTED',
      detectedStreamKind: null,
      modelRole: 'UNSUPPORTED',
      severity: 'ERROR',
      canUpload: false,
      finalizeCompatible: false,
      issues,
    };
  }

  const decoded = decodeUtf8Safe(textBytes, truncatedPreview);
  if (decoded === null) {
    issues.push({
      code: 'INVALID_UTF8',
      severity: 'ERROR',
      message: 'File is not valid UTF-8 encoded text.',
      remediation: 'Re-export the file using UTF-8 encoding without changing any numeric values.',
    });
    return {
      fileName: file.name,
      byteSize: file.size,
      mimeType: file.type || '(none)',
      detectedFormat: 'UNKNOWN',
      detectedStreamKind: null,
      modelRole: 'UNSUPPORTED',
      severity: 'ERROR',
      canUpload: false,
      finalizeCompatible: false,
      issues,
    };
  }

  const firstChar = decoded.trimStart()[0];
  if (firstChar === '{' || firstChar === '[') {
    const jsonTrunc = file.size > MAX_JSON_PREVIEW_BYTES;
    const jsonText = jsonTrunc ? decoded.slice(0, MAX_JSON_PREVIEW_BYTES) : decoded;
    return inspectJsonAnnotations(file, jsonText, jsonTrunc, issues);
  }
  if (firstChar) {
    return inspectCsvText(file, decoded, truncatedPreview, issues);
  }

  issues.push({
    code: 'WHITESPACE_ONLY',
    severity: 'ERROR',
    message: 'File contains only whitespace characters.',
    remediation: 'Upload a valid recording file with data.',
  });
  return {
    fileName: file.name,
    byteSize: file.size,
    mimeType: file.type || '(none)',
    detectedFormat: 'EMPTY',
    detectedStreamKind: null,
    modelRole: 'UNSUPPORTED',
    severity: 'ERROR',
    canUpload: false,
    finalizeCompatible: false,
    issues,
  };
}
