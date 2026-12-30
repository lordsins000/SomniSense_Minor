import { describe, expect, it } from 'vitest';
import { inspectRecordingFile } from '@/lib/recordings/fileInspector';

function makeWavBytes(opts: {
  sampleRate?: number;
  channels?: number;
  bitsPerSample?: number;
  audioFormat?: number;
  durationSec?: number;
  truncateBytes?: number;
} = {}): Uint8Array<ArrayBuffer> {
  const sr = opts.sampleRate ?? 4000;
  const ch = opts.channels ?? 1;
  const bits = opts.bitsPerSample ?? 16;
  const fmt = opts.audioFormat ?? 1;
  const dur = opts.durationSec ?? 2;
  const blockAlign = ch * (bits / 8);
  const frames = Math.round(sr * dur);
  const dataBytes = frames * blockAlign;
  const total = 44 + dataBytes;
  const buf = new ArrayBuffer(total);
  const view = new DataView(buf);
  const writeStr = (off: number, s: string) => {
    for (let i = 0; i < s.length; i += 1) view.setUint8(off + i, s.charCodeAt(i));
  };
  writeStr(0, 'RIFF');
  view.setUint32(4, 36 + dataBytes, true);
  writeStr(8, 'WAVE');
  writeStr(12, 'fmt ');
  view.setUint32(16, 16, true);
  view.setUint16(20, fmt, true);
  view.setUint16(22, ch, true);
  view.setUint32(24, sr, true);
  view.setUint32(28, sr * blockAlign, true);
  view.setUint16(32, blockAlign, true);
  view.setUint16(34, bits, true);
  writeStr(36, 'data');
  view.setUint32(40, dataBytes, true);
  const out = new Uint8Array(buf);
  return opts.truncateBytes ? out.slice(0, total - opts.truncateBytes) : out;
}

describe('Content-aware fileInspector ingestion matrix', () => {
  it('accepts valid mono PCM16 WAV (4 kHz) as REQUIRED_P6B', async () => {
    const file = new File([makeWavBytes({ sampleRate: 4000, channels: 1, durationSec: 10 })], 'audio.wav', { type: 'audio/wav' });
    const res = await inspectRecordingFile(file);
    expect(res.severity).toBe('PASS');
    expect(res.canUpload).toBe(true);
    expect(res.finalizeCompatible).toBe(true);
    expect(res.detectedFormat).toBe('WAV_PCM16');
    expect(res.detectedStreamKind).toBe('RAW_AUDIO_WAV');
    expect(res.modelRole).toBe('REQUIRED_P6B');
    expect(res.sampleRateHz).toBe(4000);
    expect(res.channels).toBe(1);
    expect(res.bitsPerSample).toBe(16);
    expect(res.durationSeconds).toBeCloseTo(10, 1);
  });

  it('warns on stereo PCM16 WAV and wrong extension/MIME while remaining uploadable', async () => {
    const file = new File([makeWavBytes({ sampleRate: 16000, channels: 2, durationSec: 2 })], 'recording.bin', { type: 'application/octet-stream' });
    const res = await inspectRecordingFile(file);
    expect(res.canUpload).toBe(true);
    expect(res.severity).toBe('WARNING');
    expect(res.detectedFormat).toBe('WAV_PCM16');
    expect(res.issues.some((i) => i.code === 'EXTENSION_MISMATCH')).toBe(true);
    expect(res.issues.some((i) => i.code === 'MIME_MISMATCH')).toBe(true);
    expect(res.issues.some((i) => i.code === 'WAV_STEREO_INPUT')).toBe(true);
  });

  it('rejects unsupported WAV encodings and out-of-range sample rates', async () => {
    const f24 = new File([makeWavBytes({ bitsPerSample: 24 })], '24bit.wav', { type: 'audio/wav' });
    const r24 = await inspectRecordingFile(f24);
    expect(r24.canUpload).toBe(false);
    expect(r24.issues.some((i) => i.code === 'WAV_UNSUPPORTED_ENCODING')).toBe(true);

    const fLow = new File([makeWavBytes({ sampleRate: 2000 })], '2khz.wav', { type: 'audio/wav' });
    const rLow = await inspectRecordingFile(fLow);
    expect(rLow.canUpload).toBe(false);
    expect(rLow.issues.some((i) => i.code === 'WAV_SAMPLE_RATE_OUT_OF_RANGE')).toBe(true);

    const fHigh = new File([makeWavBytes({ sampleRate: 96000 })], '96khz.wav', { type: 'audio/wav' });
    const rHigh = await inspectRecordingFile(fHigh);
    expect(rHigh.canUpload).toBe(false);
    expect(rHigh.issues.some((i) => i.code === 'WAV_SAMPLE_RATE_OUT_OF_RANGE')).toBe(true);
  });

  it('rejects empty, truncated WAV, and non-recording binary signatures', async () => {
    const empty = await inspectRecordingFile(new File([], 'empty.wav', { type: 'audio/wav' }));
    expect(empty.canUpload).toBe(false);
    expect(empty.detectedFormat).toBe('EMPTY');

    const trunc = await inspectRecordingFile(new File([makeWavBytes({ durationSec: 2, truncateBytes: 100 })], 'trunc.wav', { type: 'audio/wav' }));
    expect(trunc.canUpload).toBe(false);
    expect(trunc.issues.some((i) => i.code === 'WAV_TRUNCATED')).toBe(true);

    const pdf = await inspectRecordingFile(new File(['%PDF-1.7\nfake'], 'report.pdf', { type: 'application/pdf' }));
    expect(pdf.canUpload).toBe(false);
    expect(pdf.detectedFormat).toBe('BINARY_UNSUPPORTED');

    const nulBytes = new TextEncoder().encode('t_rel_s,spo2_pct\n0,97\n');
    const withLateNul = new Uint8Array(nulBytes.length + 1);
    withLateNul.set(nulBytes);
    withLateNul[nulBytes.length] = 0x00;
    const nul = await inspectRecordingFile(new File([withLateNul], 'bad.csv', { type: 'text/csv' }));
    expect(nul.canUpload).toBe(false);
    expect(nul.issues.some((i) => i.code === 'BINARY_NUL_BYTES')).toBe(true);
  });

  it('accepts valid 1 Hz SpO2 CSV as REQUIRED_P6B with full metadata', async () => {
    const csv = 't_rel_s,spo2_pct\n0,97.2\n1,97.0\n2,96.5\n3,NaN\n4,95.8\n';
    const res = await inspectRecordingFile(new File([csv], 'spo2.csv', { type: 'text/csv' }));
    expect(res.canUpload).toBe(true);
    expect(res.finalizeCompatible).toBe(true);
    expect(res.detectedStreamKind).toBe('SPO2_1HZ_CSV');
    expect(res.modelRole).toBe('REQUIRED_P6B');
    expect(res.detectedUnit).toBe('%');
    expect(res.delimiter).toBe('comma (,)');
    expect(res.dataRowCount).toBe(5);
    expect(res.missingValueCount).toBe(1);
    expect(res.estimatedHz).toBeCloseTo(1, 2);
    expect(res.valueMin).toBeCloseTo(95.8, 1);
    expect(res.valueMax).toBeCloseTo(97.2, 1);
  });

  it('classifies valid HR CSV truthfully as ACCEPTED_UNUSED_P6B (not consumed by P6B)', async () => {
    const csv = 't_rel_s,hr_bpm\n0,72\n1,73\n2,71\n';
    const res = await inspectRecordingFile(new File([csv], 'hr.csv', { type: 'text/csv' }));
    expect(res.canUpload).toBe(true);
    expect(res.detectedStreamKind).toBe('HR_1HZ_CSV');
    expect(res.modelRole).toBe('ACCEPTED_UNUSED_P6B');
    expect(res.detectedUnit).toBe('bpm');
  });

  it('rejects non-comma delimiter and ISO-8601/HH:MM:SS timestamps for SPO2_1HZ_CSV while keeping HR stored-only warnings uploadable', async () => {
    const tabCsv = 't_rel_s\tspo2_pct\n0\t97\n1\t96\n';
    const rTab = await inspectRecordingFile(new File([tabCsv], 'spo2.tsv', { type: 'text/tab-separated-values' }));
    expect(rTab.canUpload).toBe(false);
    expect(rTab.finalizeCompatible).toBe(false);
    expect(rTab.issues.some((i) => i.code === 'CSV_NON_COMMA_DELIMITER_UNSUPPORTED')).toBe(true);

    const isoCsv = 'timestamp,spo2_pct\n2026-12-26T10:00:00Z,97\n2026-12-26T10:00:01Z,96\n';
    const rIso = await inspectRecordingFile(new File([isoCsv], 'iso.csv', { type: 'text/csv' }));
    expect(rIso.canUpload).toBe(false);
    expect(rIso.finalizeCompatible).toBe(false);
    expect(rIso.timestampFormat).toBe('ISO_8601');
    expect(rIso.issues.some((i) => i.code === 'CSV_NON_RELATIVE_TIMESTAMP_UNSUPPORTED')).toBe(true);

    const hrTab = 't_rel_s\thr_bpm\n0\t72\n1\t73\n';
    const rHrTab = await inspectRecordingFile(new File([hrTab], 'hr.tsv', { type: 'text/tab-separated-values' }));
    expect(rHrTab.canUpload).toBe(true);
    expect(rHrTab.modelRole).toBe('ACCEPTED_UNUSED_P6B');
    expect(rHrTab.issues.some((i) => i.code === 'CSV_NON_COMMA_DELIMITER')).toBe(true);

    const todCsv = 'time,spo2_pct\n23:59:59,97\n23:59:60,96\n';
    const rTod = await inspectRecordingFile(new File([todCsv], 'tod.csv', { type: 'text/csv' }));
    expect(rTod.canUpload).toBe(false);
    expect(rTod.issues.some((i) => i.code === 'CSV_INVALID_TIMESTAMPS')).toBe(true);
  });

  it('rejects single-column CSV, header-only CSV, out-of-range SpO2, and out-of-order timestamps', async () => {
    const oneCol = await inspectRecordingFile(new File(['spo2_pct\n97\n96\n'], 'one.csv', { type: 'text/csv' }));
    expect(oneCol.canUpload).toBe(false);
    expect(oneCol.issues.some((i) => i.code === 'CSV_TOO_FEW_COLUMNS')).toBe(true);

    const hdrOnly = await inspectRecordingFile(new File(['t_rel_s,spo2_pct\n'], 'empty_rows.csv', { type: 'text/csv' }));
    expect(hdrOnly.canUpload).toBe(false);
    expect(hdrOnly.issues.some((i) => i.code === 'CSV_NO_DATA_ROWS')).toBe(true);

    const badUnit = await inspectRecordingFile(new File(['t_rel_s,spo2_pct\n0,145\n1,98\n'], 'bad_unit.csv', { type: 'text/csv' }));
    expect(badUnit.canUpload).toBe(false);
    expect(badUnit.issues.some((i) => i.code === 'SPO2_OUT_OF_RANGE')).toBe(true);

    const unordered = await inspectRecordingFile(new File(['t_rel_s,spo2_pct\n0,97\n5,96\n3,95\n'], 'unordered.csv', { type: 'text/csv' }));
    expect(unordered.canUpload).toBe(false);
    expect(unordered.issues.some((i) => i.code === 'CSV_OUT_OF_ORDER')).toBe(true);

    const malformedRows = await inspectRecordingFile(new File(['t_rel_s,spo2_pct\n0,97\nbadrow\n2,96\n'], 'malformed.csv', { type: 'text/csv' }));
    expect(malformedRows.rejectedRowCount).toBe(1);
    expect(malformedRows.canUpload).toBe(false);
    expect(malformedRows.issues.some((i) => i.code === 'CSV_MALFORMED_ROWS_UNSUPPORTED')).toBe(true);
  });

  it('classifies valid JSON annotations as OPTIONAL_UNUSED_P6B and rejects malformed/negative timestamps', async () => {
    const validJson = JSON.stringify({ events: [{ label: 'OSA', onset_rel_s: 12.5, offset_rel_s: 28.0 }] });
    const rOk = await inspectRecordingFile(new File([validJson], 'annotations.json', { type: 'application/json' }));
    expect(rOk.canUpload).toBe(true);
    expect(rOk.detectedStreamKind).toBe('ANNOTATIONS_JSON');
    expect(rOk.modelRole).toBe('OPTIONAL_UNUSED_P6B');
    expect(rOk.eventCount).toBe(1);
    expect(rOk.hasRelativeTimestamps).toBe(true);

    const rBad = await inspectRecordingFile(new File(['{broken'], 'bad.json', { type: 'application/json' }));
    expect(rBad.canUpload).toBe(false);
    expect(rBad.issues.some((i) => i.code === 'JSON_SYNTAX_ERROR')).toBe(true);

    const rNeg = await inspectRecordingFile(new File([JSON.stringify([{ t_rel_s: -5 }])], 'neg.json', { type: 'application/json' }));
    expect(rNeg.canUpload).toBe(false);
    expect(rNeg.issues.some((i) => i.code === 'JSON_INVALID_TIMESTAMP')).toBe(true);
  });

  it('handles HH:MM:SS midnight rollover, multiple timestamp columns, and deeply nested JSON safely', async () => {
    const overnight = 'time,spo2_pct\n23:59:58,97\n23:59:59,96\n00:00:00,96\n00:00:01,95\n';
    const rOver = await inspectRecordingFile(new File([overnight], 'overnight.csv', { type: 'text/csv' }));
    expect(rOver.outOfOrderCount).toBe(0);
    expect(rOver.estimatedHz).toBeCloseTo(1, 2);
    expect(rOver.canUpload).toBe(false);
    expect(rOver.issues.some((i) => i.code === 'CSV_NON_RELATIVE_TIMESTAMP_UNSUPPORTED')).toBe(true);

    const dualTs = 't_rel_s,time,spo2_pct\n0,00:00:00,97\n1,00:00:01,96\n';
    const rDual = await inspectRecordingFile(new File([dualTs], 'dual_ts.csv', { type: 'text/csv' }));
    expect(rDual.modelRole).toBe('NEEDS_MAPPING');
    expect(rDual.issues.some((i) => i.code === 'CHANNEL_NEEDS_CONFIRMATION')).toBe(true);

    const allBadValues = 't_rel_s,spo2_pct\n0,abc\n1,xyz\n';
    const rBadVals = await inspectRecordingFile(new File([allBadValues], 'bad_vals.csv', { type: 'text/csv' }));
    expect(rBadVals.dataRowCount).toBe(0);
    expect(rBadVals.canUpload).toBe(false);
    expect(rBadVals.issues.some((i) => i.code === 'CSV_NO_DATA_ROWS')).toBe(true);

    const deepJson = `${'['.repeat(200)}1${']'.repeat(200)}`;
    const rDeep = await inspectRecordingFile(new File([deepJson], 'deep.json', { type: 'application/json' }));
    expect(rDeep.canUpload).toBe(true);
    expect(rDeep.issues.some((i) => i.code === 'JSON_DEPTH_OR_SIZE_LIMIT')).toBe(true);

    // Exact parity checks (MISSING_TOKENS, negative t_rel_s, >172799s bound, multi-column placement)
    const rNaSlash = await inspectRecordingFile(new File(['t_rel_s,spo2_pct\n0,n/a\n1,96\n'], 'naslash.csv', { type: 'text/csv' }));
    expect(rNaSlash.canUpload).toBe(false);
    expect(rNaSlash.issues.some((i) => i.code === 'CSV_MALFORMED_ROWS_UNSUPPORTED')).toBe(true);

    const rNegTs = await inspectRecordingFile(new File(['t_rel_s,spo2_pct\n-1,97\n0,96\n'], 'negts.csv', { type: 'text/csv' }));
    expect(rNegTs.canUpload).toBe(false);
    expect(rNegTs.issues.some((i) => i.code === 'CSV_INVALID_TIMESTAMPS')).toBe(true);

    const rTooHigh = await inspectRecordingFile(new File(['t_rel_s,spo2_pct\n0,97\n172800,96\n'], 'high.csv', { type: 'text/csv' }));
    expect(rTooHigh.canUpload).toBe(false);
    expect(rTooHigh.issues.some((i) => i.code === 'CSV_TIMESTAMP_OUT_OF_BOUNDS')).toBe(true);

    const rExtraCol = await inspectRecordingFile(new File(['t_rel_s,quality_flag,spo2_pct\n0,1,97\n1,1,96\n'], 'extra.csv', { type: 'text/csv' }));
    expect(rExtraCol.canUpload).toBe(false);
    expect(rExtraCol.issues.some((i) => i.code === 'CSV_MEASUREMENT_COLUMN_POSITION')).toBe(true);
  });
});
