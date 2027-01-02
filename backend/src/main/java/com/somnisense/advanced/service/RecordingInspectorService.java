package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.web.P2Dtos;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.SeekableByteChannel;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.time.format.DateTimeParseException;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.stereotype.Service;
import tools.jackson.core.JsonParser;
import tools.jackson.core.JsonToken;
import tools.jackson.databind.ObjectMapper;

/**
 * Content- and signature-driven physiological recording inspector.
 * Never trusts client-supplied filenames or browser MIME types for channel identity or timestamps.
 */
@Service
public class RecordingInspectorService {

    private static final long MAX_WAV_HEADER_SCAN_BYTES = 65_536L;
    private static final int MAX_WAV_CHUNKS_TO_SCAN = 4_096;
    private static final long MAX_CSV_ROWS = 500_000L;
    private static final long MAX_TOTAL_CSV_LINES = MAX_CSV_ROWS + 10_000L;
    private static final int MAX_CSV_LINE_CHARS = 65_536;
    private static final int MAX_CSV_COLUMNS = 128;
    private static final long MAX_JSON_TOKENS = 1_000_000L;
    private static final int MAX_CSV_SAMPLE_LIST = 50_000;
    private static final double MAX_SPO2_TIMESTAMP_SECONDS = 172_799.0;
    private static final Set<String> MISSING_TOKENS = Set.of("", "nan", "-", "na", "null", "none");
    private static final Set<String> TIME_HINTS = Set.of("t_rel_s", "t_rel", "time", "timestamp", "elapsed", "elapsed_s", "sec", "seconds", "datetime", "date_time", "ts", "utc");
    private static final Set<String> SPO2_HINTS = Set.of("spo2", "sao2", "o2", "oxygen", "sat", "spo2_pct", "oximetry");
    private static final Set<String> HR_HINTS = Set.of("hr", "heart_rate", "heartrate", "bpm", "pulse", "pr", "hr_bpm");

    private final ObjectMapper objectMapper;

    public RecordingInspectorService(ObjectMapper objectMapper) {
        this.objectMapper = objectMapper;
    }

    public record InspectionResult(
            DomainEnums.DetectedFileFormat detectedFormat,
            DomainEnums.StreamKind suggestedStreamKind,
            DomainEnums.DetectionConfidence detectionConfidence,
            DomainEnums.MappingStatus mappingStatus,
            DomainEnums.ValidationStatus validationStatus,
            Integer sampleRateHz,
            Double durationSeconds,
            Integer audioChannels,
            Double coverageStartSeconds,
            Double coverageEndSeconds,
            String clockTimezone,
            String clockUncertaintyNote,
            List<P2Dtos.ColumnCandidate> columnCandidates,
            P2Dtos.AudioMetadata audioMetadata,
            P2Dtos.CsvTimingSummary csvTimingSummary,
            List<P2Dtos.ValidationFinding> findings,
            Map<String, Object> evidence
    ) {
    }

    public InspectionResult inspectFile(Path filePath) {
        return inspectFile(filePath, null, null, null);
    }

    public InspectionResult inspectFile(
            Path filePath,
            DomainEnums.StreamKind overrideKind,
            String overrideTimestampCol,
            String overrideMeasurementCol
    ) {
        byte[] prefix = readPrefixBytes(filePath, 16);
        if (prefix.length == 0) {
            return unsupported("EMPTY_FILE", "Uploaded file is empty.", "Provide a non-empty recording file.");
        }

        // 1. RIFF/WAVE binary signature detection
        if (prefix.length >= 12
                && prefix[0] == 'R' && prefix[1] == 'I' && prefix[2] == 'F' && prefix[3] == 'F'
                && prefix[8] == 'W' && prefix[9] == 'A' && prefix[10] == 'V' && prefix[11] == 'E') {
            return inspectWav(filePath, overrideKind);
        }

        // 2. Reject obvious non-supported binary magic signatures (PDF, ZIP, PNG, ELF, PE, etc.)
        if (looksBinaryMagic(prefix)) {
            return unsupported(
                    "UNSUPPORTED_BINARY_FORMAT",
                    "File signature does not match a supported recording format (PCM16 WAV, CSV, or JSON annotations).",
                    "Upload an original PCM16 WAV audio file, physiological CSV file, or JSON annotation file."
            );
        }

        // 3. Detect UTF-8 JSON vs CSV by inspecting leading non-whitespace byte (ignoring optional UTF-8 BOM)
        char firstChar = firstNonWhitespaceChar(filePath);
        if (firstChar == '{' || firstChar == '[') {
            return inspectJsonAnnotations(filePath, overrideKind);
        }
        if (firstChar != '\0') {
            return inspectCsv(filePath, overrideKind, overrideTimestampCol, overrideMeasurementCol);
        }
        return unsupported(
                "UNRECOGNIZED_FORMAT",
                "Could not identify a supported recording format from file contents.",
                "Verify the file is valid UTF-8 CSV, JSON annotations, or PCM16 WAV."
        );
    }

    private InspectionResult inspectWav(Path filePath, DomainEnums.StreamKind overrideKind) {
        List<P2Dtos.ValidationFinding> findings = new ArrayList<>();
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("signature", "RIFF/WAVE");

        try (SeekableByteChannel ch = Files.newByteChannel(filePath, StandardOpenOption.READ)) {
            long fileSize = ch.size();
            if (fileSize < 44) {
                findings.add(error("WAV_TOO_SHORT", "header", "WAV file is shorter than the 44-byte RIFF header.", "Re-export or replace the truncated WAV file."));
                return wavResult(DomainEnums.DetectedFileFormat.WAV_OTHER, overrideKind, DomainEnums.ValidationStatus.ERROR, null, null, null, null, findings, evidence);
            }
            ByteBuffer riffHdr = readExact(ch, 12);
            long riffDeclaredSize = Integer.toUnsignedLong(riffHdr.getInt(4));
            if (riffDeclaredSize < 36L || 8L + riffDeclaredSize > fileSize) {
                findings.add(error("WAV_TRUNCATED", "riff_size", "WAV container size exceeds actual file bytes.", "Verify the complete audio file finished copying before upload."));
                return wavResult(DomainEnums.DetectedFileFormat.WAV_OTHER, overrideKind, DomainEnums.ValidationStatus.ERROR, null, null, null, null, findings, evidence);
            }
            long riffEnd = 8L + riffDeclaredSize;
            long scanLimit = Math.min(riffEnd, MAX_WAV_HEADER_SCAN_BYTES);

            boolean foundFmt = false, foundData = false;
            int audioFormat = -1, channels = -1, sampleRateHz = -1, byteRate = -1, blockAlign = -1, bitsPerSample = -1;
            long dataChunkSize = 0L;
            int chunks = 0;

            while (ch.position() + 8 <= scanLimit && (!foundFmt || !foundData)) {
                if (++chunks > MAX_WAV_CHUNKS_TO_SCAN) {
                    findings.add(error("WAV_EXCESS_CHUNKS", "chunks", "WAV header contains too many chunks to inspect safely.", "Re-export a clean standard PCM16 WAV file."));
                    return wavResult(DomainEnums.DetectedFileFormat.WAV_OTHER, overrideKind, DomainEnums.ValidationStatus.ERROR, null, null, null, null, findings, evidence);
                }
                ByteBuffer chunkHdr = readExact(ch, 8);
                String chunkId = asciiTag(chunkHdr, 0);
                long chunkSize = Integer.toUnsignedLong(chunkHdr.getInt(4));
                long payloadPos = ch.position();
                if (payloadPos + chunkSize > riffEnd || payloadPos + chunkSize > fileSize) {
                    findings.add(error("WAV_CHUNK_TRUNCATED", chunkId, "WAV chunk '" + chunkId + "' is truncated.", "Re-export or replace the corrupted WAV file."));
                    return wavResult(DomainEnums.DetectedFileFormat.WAV_OTHER, overrideKind, DomainEnums.ValidationStatus.ERROR, null, null, null, null, findings, evidence);
                }
                if ("fmt ".equals(chunkId)) {
                    if (foundFmt || chunkSize < 16 || payloadPos + 16 > scanLimit) {
                        findings.add(error("WAV_MALFORMED_FMT", "fmt", "WAV fmt chunk is duplicate, malformed, or outside the 64 KiB header window.", "Export a standard PCM16 WAV header."));
                        return wavResult(DomainEnums.DetectedFileFormat.WAV_OTHER, overrideKind, DomainEnums.ValidationStatus.ERROR, null, null, null, null, findings, evidence);
                    }
                    ByteBuffer fmt = readExact(ch, 16);
                    audioFormat = Short.toUnsignedInt(fmt.getShort(0));
                    channels = Short.toUnsignedInt(fmt.getShort(2));
                    sampleRateHz = fmt.getInt(4);
                    byteRate = fmt.getInt(8);
                    blockAlign = Short.toUnsignedInt(fmt.getShort(12));
                    bitsPerSample = Short.toUnsignedInt(fmt.getShort(14));
                    foundFmt = true;
                } else if ("data".equals(chunkId)) {
                    if (!foundFmt || foundData) {
                        findings.add(error("WAV_INVALID_DATA_CHUNK", "data", "WAV data chunk appears before fmt chunk or is duplicated.", "Re-export a clean PCM16 WAV file."));
                        return wavResult(DomainEnums.DetectedFileFormat.WAV_OTHER, overrideKind, DomainEnums.ValidationStatus.ERROR, null, null, null, null, findings, evidence);
                    }
                    dataChunkSize = chunkSize;
                    foundData = true;
                }
                if (foundFmt && foundData) break;
                long nextPos = payloadPos + chunkSize + (chunkSize & 1L);
                if (nextPos <= payloadPos - 8L || nextPos > riffEnd || nextPos > scanLimit) break;
                ch.position(nextPos);
            }

            if (!foundFmt || !foundData) {
                findings.add(error("WAV_MISSING_CHUNKS", "header", "WAV file is missing required fmt or data chunks within the header scan window.", "Upload a valid PCM16 WAV file."));
                return wavResult(DomainEnums.DetectedFileFormat.WAV_OTHER, overrideKind, DomainEnums.ValidationStatus.ERROR, null, null, null, null, findings, evidence);
            }

            boolean isPcm16 = audioFormat == 1 && bitsPerSample == 16;
            long frameCount = (blockAlign > 0) ? (dataChunkSize / blockAlign) : 0L;
            double duration = (sampleRateHz > 0 && blockAlign > 0) ? ((double) frameCount / sampleRateHz) : 0.0;
            P2Dtos.AudioMetadata meta = new P2Dtos.AudioMetadata("RIFF/WAVE", isPcm16, sampleRateHz, channels, bitsPerSample, frameCount, duration);
            evidence.put("audioFormat", audioFormat);
            evidence.put("sampleRateHz", sampleRateHz);
            evidence.put("channels", channels);
            evidence.put("bitsPerSample", bitsPerSample);
            evidence.put("durationSeconds", duration);

            if (!isPcm16 || channels < 1 || channels > 2) {
                findings.add(error("WAV_UNSUPPORTED_ENCODING", "format",
                        "Expected PCM16 WAV with 1 or 2 channels (found format=" + audioFormat + ", bits=" + bitsPerSample + ", channels=" + channels + ").",
                        "Convert audio to uncompressed 16-bit PCM WAV (mono or stereo) without altering timing."));
            } else {
                int expectedBlockAlign = channels * (bitsPerSample / 8);
                int expectedByteRate = sampleRateHz * expectedBlockAlign;
                if (blockAlign != expectedBlockAlign || byteRate != expectedByteRate) {
                    findings.add(error("WAV_HEADER_MISMATCH", "fmt", "WAV blockAlign/byteRate does not match PCM16 parameters.", "Re-export the WAV container with valid PCM16 header fields."));
                }
            }
            if (sampleRateHz < 4000 || sampleRateHz > 48000) {
                findings.add(error("WAV_SAMPLE_RATE_OUT_OF_RANGE", "sample_rate_hz",
                        "Audio sample rate " + sampleRateHz + " Hz is outside supported bounds [4000, 48000] Hz.",
                        "Provide audio recorded or exported within [4000, 48000] Hz."));
            }
            if (dataChunkSize <= 0 || (blockAlign > 0 && (dataChunkSize % blockAlign) != 0)) {
                findings.add(error("WAV_UNALIGNED_DATA", "data", "WAV data chunk is empty or unaligned to PCM frames.", "Verify the audio recording is complete and uncorrupted."));
            } else if (duration > 172_800.0) {
                findings.add(error("WAV_DURATION_EXCEEDED", "duration", "Audio duration exceeds the 48-hour (172800 s) limit.", "Verify the recording duration or split into valid study segments."));
            }
            if (channels == 2) {
                findings.add(warn("WAV_STEREO_INPUT", "channels", "Audio contains 2 channels; verify channel orientation before downstream processing.", "Confirm which channel represents respiratory audio if applicable."));
            }
            findings.add(unknown("AUDIO_CLOCK_OFFSET_UNKNOWN", "clock",
                    "Standard WAV headers do not embed wall-clock start time or timezone.",
                    "Confirm study start time/timezone in study metadata if aligning across separate devices."));

            DomainEnums.ValidationStatus status = worstStatus(findings);
            DomainEnums.DetectedFileFormat fmt = isPcm16 ? DomainEnums.DetectedFileFormat.WAV_PCM16 : DomainEnums.DetectedFileFormat.WAV_OTHER;
            return wavResult(fmt, overrideKind, status, sampleRateHz > 0 ? sampleRateHz : null, duration > 0 ? duration : null, channels > 0 ? channels : null, meta, findings, evidence);
        } catch (IOException ex) {
            findings.add(error("WAV_READ_ERROR", "file", "Unable to parse WAV audio header.", "Ensure the file is a valid readable WAV file."));
            return wavResult(DomainEnums.DetectedFileFormat.WAV_OTHER, overrideKind, DomainEnums.ValidationStatus.ERROR, null, null, null, null, findings, evidence);
        }
    }

    private InspectionResult wavResult(
            DomainEnums.DetectedFileFormat fmt,
            DomainEnums.StreamKind overrideKind,
            DomainEnums.ValidationStatus status,
            Integer sampleRateHz,
            Double duration,
            Integer channels,
            P2Dtos.AudioMetadata meta,
            List<P2Dtos.ValidationFinding> findings,
            Map<String, Object> evidence
    ) {
        DomainEnums.StreamKind kind = overrideKind != null ? overrideKind : DomainEnums.StreamKind.RAW_AUDIO_WAV;
        boolean formatCompatible = fmt == DomainEnums.DetectedFileFormat.WAV_PCM16 && kind == DomainEnums.StreamKind.RAW_AUDIO_WAV;
        if (overrideKind != null && !formatCompatible) {
            findings.add(error("INCOMPATIBLE_FORMAT_FOR_CHANNEL", "streamKind",
                    "Detected format " + fmt + " is incompatible with channel " + kind + ".",
                    "Assign PCM16 WAV files exclusively to RAW_AUDIO_WAV."));
            status = DomainEnums.ValidationStatus.ERROR;
        }
        DomainEnums.DetectionConfidence conf = !formatCompatible
                ? DomainEnums.DetectionConfidence.UNSUPPORTED
                : (overrideKind != null ? DomainEnums.DetectionConfidence.MANUAL : DomainEnums.DetectionConfidence.HIGH);
        DomainEnums.MappingStatus mapping = !formatCompatible
                ? DomainEnums.MappingStatus.REJECTED
                : (overrideKind != null ? DomainEnums.MappingStatus.USER_CONFIRMED : DomainEnums.MappingStatus.AUTO_MAPPED);
        evidence.put("timeBaseKind", "RELATIVE_FROM_START");
        Double covStart = duration != null ? 0.0 : null;
        return new InspectionResult(
                fmt, kind, conf, mapping, status, sampleRateHz, duration, channels,
                covStart, duration, null,
                "WAV RIFF/WAVE header does not store wall-clock start time or timezone.",
                List.of(), meta, null, findings, evidence
        );
    }

    private static final class JsonFrame {
        final boolean isObject;
        final boolean isRootArrayElement;
        String currentField;
        boolean hasTimestamp;

        JsonFrame(boolean isObject, boolean isRootArrayElement) {
            this.isObject = isObject;
            this.isRootArrayElement = isRootArrayElement;
        }
    }

    private static final class CsvLineTooLongException extends IOException {
        CsvLineTooLongException(int maxChars) {
            super("CSV line exceeds maximum length limit (" + maxChars + ").");
        }
    }

    private InspectionResult inspectJsonAnnotations(Path filePath, DomainEnums.StreamKind overrideKind) {
        List<P2Dtos.ValidationFinding> findings = new ArrayList<>();
        Map<String, Object> evidence = new LinkedHashMap<>();
        evidence.put("signature", "JSON");
        long eventCount = 0L;
        long invalidTsCount = 0L;
        boolean sawTimestampField = false;
        boolean tokenLimitExceeded = false;
        Double minTs = null, maxTs = null;

        try (InputStream in = Files.newInputStream(filePath, StandardOpenOption.READ);
             JsonParser parser = objectMapper.createParser(in)) {
            JsonToken root = parser.nextToken();
            if (root != JsonToken.START_OBJECT && root != JsonToken.START_ARRAY) {
                findings.add(error("JSON_INVALID_ROOT", "root", "JSON annotations must start with an object or array.", "Upload valid JSON annotations."));
                return new InspectionResult(DomainEnums.DetectedFileFormat.JSON, DomainEnums.StreamKind.ANNOTATIONS_JSON,
                        DomainEnums.DetectionConfidence.UNSUPPORTED, DomainEnums.MappingStatus.REJECTED,
                        DomainEnums.ValidationStatus.ERROR, null, null, null, null, null, null, null,
                        List.of(), null, null, findings, evidence);
            }
            Deque<JsonFrame> stack = new ArrayDeque<>();
            stack.push(new JsonFrame(root == JsonToken.START_OBJECT, false));
            long tokenCount = 0L;
            while (true) {
                JsonToken tok = parser.nextToken();
                if (tok == null) break;
                if (++tokenCount > MAX_JSON_TOKENS) {
                    tokenLimitExceeded = true;
                    findings.add(error("JSON_TOKEN_LIMIT_EXCEEDED", "file",
                            "JSON annotation file exceeded maximum token safety limit.",
                            "Split oversized annotation exports before uploading."));
                    break;
                }
                JsonFrame top = stack.peek();
                if (tok == JsonToken.START_OBJECT) {
                    boolean isRootArrElem = stack.size() == 1 && top != null && !top.isObject;
                    if (top != null && top.isObject) {
                        top.currentField = null;
                    }
                    stack.push(new JsonFrame(true, isRootArrElem));
                } else if (tok == JsonToken.START_ARRAY) {
                    if (top != null && top.isObject) {
                        top.currentField = null;
                    }
                    stack.push(new JsonFrame(false, false));
                } else if (tok == JsonToken.END_OBJECT) {
                    if (!stack.isEmpty()) {
                        JsonFrame closed = stack.pop();
                        if (closed.isObject && (closed.hasTimestamp || closed.isRootArrayElement)) {
                            eventCount++;
                        }
                    }
                } else if (tok == JsonToken.END_ARRAY) {
                    if (!stack.isEmpty()) {
                        stack.pop();
                    }
                } else if (tok == JsonToken.PROPERTY_NAME) {
                    if (top != null && top.isObject) {
                        top.currentField = parser.currentName();
                    }
                } else if (tok == JsonToken.VALUE_NUMBER_INT || tok == JsonToken.VALUE_NUMBER_FLOAT) {
                    if (top != null && top.isObject) {
                        String fld = top.currentField;
                        top.currentField = null;
                        if ("t_rel_s".equals(fld) || "onset_rel_s".equals(fld) || "offset_rel_s".equals(fld)) {
                            sawTimestampField = true;
                            top.hasTimestamp = true;
                            double v = parser.getDoubleValue();
                            if (!Double.isFinite(v) || v < 0.0) {
                                invalidTsCount++;
                            } else {
                                minTs = minTs == null ? v : Math.min(minTs, v);
                                maxTs = maxTs == null ? v : Math.max(maxTs, v);
                            }
                        }
                    }
                } else if (top != null && top.isObject) {
                    top.currentField = null;
                }
            }
            if (tokenLimitExceeded) {
                evidence.put("eventCount", eventCount);
                evidence.put("sawTimestampField", sawTimestampField);
                evidence.put("timeBaseKind", "UNKNOWN");
                return new InspectionResult(
                        DomainEnums.DetectedFileFormat.JSON, DomainEnums.StreamKind.ANNOTATIONS_JSON,
                        DomainEnums.DetectionConfidence.UNSUPPORTED, DomainEnums.MappingStatus.REJECTED,
                        DomainEnums.ValidationStatus.ERROR, null, null, null, null, null, null,
                        "Annotation JSON exceeded token safety limit and could not be fully validated.",
                        List.of(), null, null, findings, evidence
                );
            }
            if (invalidTsCount > 0) {
                findings.add(error("JSON_INVALID_TIMESTAMP", "timestamps",
                        "Found " + invalidTsCount + " negative or non-finite relative timestamp(s).",
                        "Fix invalid annotation timestamps (>= 0.0 seconds) without shifting valid events."));
            }
            if (!sawTimestampField) {
                findings.add(warn("JSON_NO_RELATIVE_TIMESTAMPS", "timestamps",
                        "No standard relative timestamp fields (t_rel_s, onset_rel_s, offset_rel_s) were detected.",
                        "Confirm whether this JSON contains study annotations."));
            }
            evidence.put("eventCount", eventCount);
            evidence.put("sawTimestampField", sawTimestampField);
            evidence.put("timeBaseKind", "RELATIVE_FROM_START");
            DomainEnums.StreamKind kind = overrideKind != null ? overrideKind : DomainEnums.StreamKind.ANNOTATIONS_JSON;
            boolean formatCompatible = kind == DomainEnums.StreamKind.ANNOTATIONS_JSON;
            if (!formatCompatible) {
                findings.add(error("INCOMPATIBLE_FORMAT_FOR_CHANNEL", "streamKind",
                        "JSON content cannot be mapped to channel " + kind + ".",
                        "Assign JSON files exclusively to ANNOTATIONS_JSON."));
            }
            DomainEnums.DetectionConfidence conf = !formatCompatible
                    ? DomainEnums.DetectionConfidence.UNSUPPORTED
                    : (overrideKind != null ? DomainEnums.DetectionConfidence.MANUAL
                            : (sawTimestampField ? DomainEnums.DetectionConfidence.HIGH : DomainEnums.DetectionConfidence.MEDIUM));
            DomainEnums.MappingStatus mapping = !formatCompatible
                    ? DomainEnums.MappingStatus.REJECTED
                    : (overrideKind != null ? DomainEnums.MappingStatus.USER_CONFIRMED
                            : (sawTimestampField ? DomainEnums.MappingStatus.AUTO_MAPPED : DomainEnums.MappingStatus.NEEDS_MAPPING));
            return new InspectionResult(
                    DomainEnums.DetectedFileFormat.JSON, kind, conf, mapping, worstStatus(findings),
                    null, (minTs != null && maxTs != null) ? Math.max(0.0, maxTs - minTs) : null, null,
                    minTs, maxTs, null,
                    "Annotation JSON is stored as supplementary context and is not consumed by P6B inference.",
                    List.of(), null, null, findings, evidence
            );
        } catch (Exception ex) {
            findings.add(error("JSON_PARSE_ERROR", "file", "Malformed annotations JSON payload.", "Verify JSON syntax before re-uploading."));
            return new InspectionResult(DomainEnums.DetectedFileFormat.JSON, DomainEnums.StreamKind.ANNOTATIONS_JSON,
                    DomainEnums.DetectionConfidence.UNSUPPORTED, DomainEnums.MappingStatus.REJECTED,
                    DomainEnums.ValidationStatus.ERROR, null, null, null, null, null, null, null,
                    List.of(), null, null, findings, evidence);
        }
    }

    private InspectionResult inspectCsv(
            Path filePath,
            DomainEnums.StreamKind overrideKind,
            String overrideTsCol,
            String overrideMeasCol
    ) {
        List<P2Dtos.ValidationFinding> findings = new ArrayList<>();
        Map<String, Object> evidence = new LinkedHashMap<>();
        var decoder = StandardCharsets.UTF_8.newDecoder()
                .onMalformedInput(CodingErrorAction.REPORT)
                .onUnmappableCharacter(CodingErrorAction.REPORT);

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(Files.newInputStream(filePath), decoder))) {
            String rawHeader = readBoundedLine(reader);
            if (rawHeader == null || rawHeader.isBlank()) {
                findings.add(error("CSV_EMPTY_HEADER", "header", "CSV file has an empty header row.", "Include a descriptive header row naming timestamp and channel columns."));
                return csvError(findings, evidence);
            }
            if (!rawHeader.isEmpty() && rawHeader.charAt(0) == '\uFEFF') {
                rawHeader = rawHeader.substring(1);
            }
            String delimiter = detectDelimiter(rawHeader);
            evidence.put("delimiter", delimiter.equals("\t") ? "TAB" : delimiter);
            String[] cols;
            try {
                cols = splitCsvRecord(stripLineEnding(rawHeader), delimiter);
            } catch (IllegalArgumentException ex) {
                findings.add(error("CSV_MALFORMED_QUOTES", "header", "CSV header contains malformed RFC-4180 quoting.", "Fix unclosed or misplaced quotes in the header row."));
                return csvError(findings, evidence);
            }
            if (cols.length < 2) {
                findings.add(error("CSV_TOO_FEW_COLUMNS", "header", "CSV must contain at least a timestamp column and one measurement column.", "Provide a CSV with timestamp and physiological value columns."));
                return csvError(findings, evidence);
            }
            if (cols.length > MAX_CSV_COLUMNS) {
                findings.add(error("CSV_TOO_MANY_COLUMNS", "header", "CSV exceeds maximum allowed column count (" + MAX_CSV_COLUMNS + ").", "Export only relevant physiological channels."));
                return csvError(findings, evidence);
            }

            String[] cleanCols = new String[cols.length];
            boolean hasEmptyHeaderCol = false;
            for (int i = 0; i < cols.length; i++) {
                String trimmedCol = cols[i].trim();
                if (trimmedCol.isEmpty()) {
                    hasEmptyHeaderCol = true;
                    cleanCols[i] = "col_" + i;
                } else {
                    cleanCols[i] = trimmedCol;
                }
            }

            // First pass stats across rows
            long[] nonMissing = new long[cols.length];
            long[] numericCount = new long[cols.length];
            double[] mins = new double[cols.length];
            double[] maxs = new double[cols.length];
            for (int i = 0; i < cols.length; i++) { mins[i] = Double.POSITIVE_INFINITY; maxs[i] = Double.NEGATIVE_INFINITY; }

            long rowCount = 0L, totalLines = 0L, malformedRows = 0L;
            List<String[]> previewRows = new ArrayList<>();
            String line;
            while ((line = readBoundedLine(reader)) != null) {
                if (++totalLines > MAX_TOTAL_CSV_LINES) {
                    findings.add(error("CSV_ROW_LIMIT_EXCEEDED", "rows", "CSV exceeds maximum total line safety limit.", "Verify sampling rate and split oversized exports."));
                    break;
                }
                if (line.isBlank()) continue;
                String[] parts;
                try {
                    parts = splitCsvRecord(stripLineEnding(line), delimiter);
                } catch (IllegalArgumentException ex) {
                    malformedRows++;
                    if (rowCount + malformedRows > MAX_CSV_ROWS) break;
                    continue;
                }
                if (isAllBlankCells(parts)) continue;
                if (parts.length != cols.length) {
                    malformedRows++;
                    if (rowCount + malformedRows > MAX_CSV_ROWS) break;
                    continue;
                }
                if (rowCount >= MAX_CSV_ROWS) {
                    findings.add(error("CSV_ROW_LIMIT_EXCEEDED", "rows", "CSV exceeds the 500,000-row safety limit.", "Verify sampling rate and split oversized exports."));
                    break;
                }
                rowCount++;
                if (previewRows.size() < 25) previewRows.add(parts);
                for (int c = 0; c < cols.length; c++) {
                    String tok = parts[c].trim();
                    if (!MISSING_TOKENS.contains(tok.toLowerCase(Locale.ROOT))) {
                        nonMissing[c]++;
                        if (tok.indexOf('_') < 0) {
                            try {
                                double v = Double.parseDouble(tok);
                                if (Double.isFinite(v)) {
                                    numericCount[c]++;
                                    if (v < mins[c]) mins[c] = v;
                                    if (v > maxs[c]) maxs[c] = v;
                                }
                            } catch (NumberFormatException ignored) {
                            }
                        }
                    }
                }
            }

            if (rowCount == 0L) {
                findings.add(error("CSV_NO_DATA_ROWS", "rows", "CSV file contains a header only with zero valid data rows.", "Export a recording containing physiological samples."));
                return csvError(findings, evidence);
            }
            if (malformedRows > 0) {
                findings.add(warn("CSV_MALFORMED_ROWS", "rows", "Skipped " + malformedRows + " row(s) with mismatched column counts.", "Review CSV formatting for missing commas or truncated lines."));
            }

            List<P2Dtos.ColumnCandidate> candidates = new ArrayList<>();
            for (int c = 0; c < cols.length; c++) {
                double ratio = nonMissing[c] > 0 ? (double) numericCount[c] / nonMissing[c] : 0.0;
                String role = classifyColumnHeader(cleanCols[c], mins[c], maxs[c], ratio, previewRows, c);
                candidates.add(new P2Dtos.ColumnCandidate(
                        cleanCols[c], c, role, inferUnit(cleanCols[c], role), ratio,
                        numericCount[c] > 0 ? mins[c] : null,
                        numericCount[c] > 0 ? maxs[c] : null
                ));
            }

            int tsIdx = resolveColumnIndex(candidates, overrideTsCol, "TIMESTAMP");
            int measIdx = resolveMeasurementIndex(candidates, overrideMeasCol, overrideKind, tsIdx);
            int headerCheckIdx = tsIdx >= 0 ? tsIdx : 0;
            boolean headerLooksNumeric = looksNumeric(cleanCols[headerCheckIdx]);
            if (headerLooksNumeric) {
                findings.add(warn("CSV_MISSING_HEADER", "header",
                        "Timestamp column header appears numeric; file may be missing a header row.",
                        "Confirm column mapping explicitly before submission."));
            }

            if (overrideTsCol != null && !overrideTsCol.isBlank() && tsIdx < 0) {
                findings.add(error("OVERRIDE_TIMESTAMP_COLUMN_NOT_FOUND", "timestampColumn",
                        "Selected timestamp column does not exist in CSV header.",
                        "Select one of the detected column names."));
            }
            if (overrideMeasCol != null && !overrideMeasCol.isBlank() && measIdx < 0) {
                findings.add(error("OVERRIDE_MEASUREMENT_COLUMN_NOT_FOUND", "measurementColumn",
                        "Selected measurement column does not exist in CSV header.",
                        "Select one of the detected column names."));
            }

            // Second pass: detailed timestamp, rollover, timezone, gap, duplicate & missing-value inspection
            String tsFormat = "UNKNOWN";
            String detectedTz = null;
            boolean rollover = false;
            long duplicates = 0L, outOfOrder = 0L, missingMeas = 0L, badTimestamps = 0L;
            double firstTs = Double.NaN, minTsSeen = Double.POSITIVE_INFINITY, prevTs = Double.NEGATIVE_INFINITY, maxTs = Double.NEGATIVE_INFINITY;
            List<Double> intervals = new ArrayList<>();
            Double rawPrevTimeOfDay = null;
            double rolloverOffsetS = 0.0;
            Instant firstInstant = null;

            if (tsIdx >= 0) {
                try (BufferedReader r2 = new BufferedReader(new InputStreamReader(Files.newInputStream(filePath), StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)))) {
                    readBoundedLine(r2); // skip header
                    long pass2Rows = 0L;
                    long pass2Lines = 0L;
                    while ((line = readBoundedLine(r2)) != null) {
                        if (++pass2Lines > MAX_TOTAL_CSV_LINES) break;
                        if (line.isBlank()) continue;
                        String[] parts;
                        try {
                            parts = splitCsvRecord(stripLineEnding(line), delimiter);
                        } catch (IllegalArgumentException ex) {
                            continue;
                        }
                        if (isAllBlankCells(parts) || parts.length != cols.length) continue;
                        if (++pass2Rows > MAX_CSV_ROWS) break;
                        String rawTs = parts[tsIdx].trim();
                        ParsedTimestamp parsed = parseTimestamp(rawTs, rawPrevTimeOfDay, rolloverOffsetS, firstInstant);
                        if (parsed == null) {
                            badTimestamps++;
                            continue;
                        }
                        if ("UNKNOWN".equals(tsFormat)) {
                            tsFormat = parsed.format();
                            detectedTz = parsed.timezone();
                            firstInstant = parsed.anchorInstant();
                        }
                        if (parsed.rolledOver()) {
                            rollover = true;
                            rolloverOffsetS = parsed.rolloverOffsetS();
                        }
                        rawPrevTimeOfDay = parsed.rawTimeOfDay();
                        double t = parsed.seconds();
                        if (t < minTsSeen) minTsSeen = t;
                        if (Double.isNaN(firstTs)) {
                            firstTs = t;
                        } else if (t == prevTs) {
                            duplicates++;
                        } else if (t < prevTs) {
                            outOfOrder++;
                        } else if (intervals.size() < MAX_CSV_SAMPLE_LIST) {
                            intervals.add(t - prevTs);
                        }
                        if (t > prevTs) prevTs = t;
                        if (t > maxTs) maxTs = t;

                        if (measIdx >= 0) {
                            String mTok = parts[measIdx].trim().replaceAll("^\"|\"$", "");
                            if (MISSING_TOKENS.contains(mTok.toLowerCase(Locale.ROOT))) {
                                missingMeas++;
                            }
                        }
                    }
                }
            }
            if (badTimestamps > 0) {
                findings.add(error("CSV_INVALID_TIMESTAMPS", "timestamp",
                        "Encountered " + badTimestamps + " unparseable timestamp value(s).",
                        "Verify the selected timestamp column formatting."));
            }

            Double medianDt = null, minDt = null, maxDt = null, estHz = null;
            long gapCount = 0L;
            if (!intervals.isEmpty()) {
                List<Double> sorted = new ArrayList<>(intervals);
                Collections.sort(sorted);
                // Lower median prevents a single large gap in a 2-interval series from masking itself.
                medianDt = sorted.get((sorted.size() - 1) / 2);
                minDt = sorted.get(0);
                maxDt = sorted.get(sorted.size() - 1);
                if (medianDt > 0) {
                    estHz = 1.0 / medianDt;
                    double gapThreshold = medianDt * 2.0;
                    for (double dt : intervals) {
                        if (dt > gapThreshold) gapCount++;
                    }
                }
            }

            Double covStart = (minTsSeen == Double.POSITIVE_INFINITY) ? null : minTsSeen;
            Double covEnd = (maxTs == Double.NEGATIVE_INFINITY) ? null : maxTs;
            Double covDur = (covStart != null && covEnd != null) ? Math.max(0.0, covEnd - covStart) : null;
            String timeBaseKind = switch (tsFormat) {
                case "RELATIVE_SECONDS" -> "RELATIVE_FROM_START";
                case "TIME_OF_DAY_HHMMSS" -> "TIME_OF_DAY";
                case "ISO_8601_OFFSET", "ISO_8601_LOCAL" -> "ABSOLUTE_INSTANT";
                default -> "UNKNOWN";
            };
            evidence.put("timeBaseKind", timeBaseKind);

            P2Dtos.CsvTimingSummary timing = new P2Dtos.CsvTimingSummary(
                    delimiter.equals("\t") ? "TAB" : delimiter,
                    tsIdx >= 0 ? cleanCols[tsIdx] : null,
                    measIdx >= 0 ? cleanCols[measIdx] : null,
                    tsFormat, detectedTz, rowCount, missingMeas, duplicates, outOfOrder,
                    gapCount, malformedRows, rollover, estHz, medianDt, minDt, maxDt, covStart, covEnd, covDur
            );

            // Quality findings
            if (tsIdx < 0) {
                findings.add(error("CSV_TIMESTAMP_NOT_FOUND", "timestamp", "No timestamp column could be identified.", "Use the guided mapping interface to select the timestamp column."));
            }
            if (duplicates > 0) {
                findings.add(warn("CSV_DUPLICATE_TIMESTAMPS", "timestamp", "Detected " + duplicates + " duplicate timestamp(s).", "Review recording export for repeated rows; originals are preserved."));
            }
            if (outOfOrder > 0) {
                findings.add(error("CSV_OUT_OF_ORDER_TIMESTAMPS", "timestamp", "Detected " + outOfOrder + " out-of-order timestamp(s).", "Verify timestamp ordering or device clock rollover before submission."));
            }
            if (gapCount > 0) {
                findings.add(warn("CSV_TEMPORAL_GAPS", "timestamp", "Detected " + gapCount + " sampling gap(s) exceeding 2x the median interval.", "Confirm whether gaps correspond to sensor disconnections."));
            }
            if (rollover) {
                findings.add(warn("CSV_MIDNIGHT_ROLLOVER", "timestamp", "Time-of-day timestamps crossed midnight and were unwrapped strictly for duration inspection.", "Confirm study recording start date/timezone; original file bytes remain unchanged."));
            }
            if (missingMeas > 0) {
                findings.add(warn("CSV_MISSING_VALUES", "measurement", "Measurement column contains " + missingMeas + " missing/NaN value(s).", "No values were interpolated; missingness is preserved for downstream quality gating."));
            }
            if (detectedTz == null) {
                findings.add(unknown("CSV_TIMEZONE_UNKNOWN", "timezone", "CSV timestamps do not specify an explicit timezone or UTC offset.", "Provide recording timezone in study metadata if aligning multi-device files."));
            }

            // Channel & confidence inference
            DomainEnums.StreamKind suggested = overrideKind;
            DomainEnums.DetectionConfidence conf;
            DomainEnums.MappingStatus mapping;

            if (overrideKind != null) {
                boolean compatible = overrideKind == DomainEnums.StreamKind.SPO2_1HZ_CSV
                        || overrideKind == DomainEnums.StreamKind.HR_1HZ_CSV;
                if (!compatible) {
                    findings.add(error("INCOMPATIBLE_FORMAT_FOR_CHANNEL", "streamKind",
                            "CSV content cannot be mapped to channel " + overrideKind + ".",
                            "Assign CSV files exclusively to SPO2_1HZ_CSV or HR_1HZ_CSV."));
                    conf = DomainEnums.DetectionConfidence.UNSUPPORTED;
                    mapping = DomainEnums.MappingStatus.REJECTED;
                } else {
                    conf = DomainEnums.DetectionConfidence.MANUAL;
                    mapping = DomainEnums.MappingStatus.USER_CONFIRMED;
                }
            } else {
                List<P2Dtos.ColumnCandidate> tsMatches = candidates.stream().filter(c -> "TIMESTAMP".equals(c.role())).toList();
                List<P2Dtos.ColumnCandidate> spo2Matches = candidates.stream().filter(c -> "SPO2".equals(c.role())).toList();
                List<P2Dtos.ColumnCandidate> hrMatches = candidates.stream().filter(c -> "HR".equals(c.role())).toList();
                List<P2Dtos.ColumnCandidate> genericNum = candidates.stream().filter(c -> "NUMERIC".equals(c.role()) && !c.name().equals(tsIdx >= 0 ? cleanCols[tsIdx] : "")).toList();

                if (!headerLooksNumeric && tsMatches.size() == 1 && spo2Matches.size() == 1 && hrMatches.isEmpty() && genericNum.isEmpty()) {
                    suggested = DomainEnums.StreamKind.SPO2_1HZ_CSV;
                    conf = DomainEnums.DetectionConfidence.HIGH;
                    mapping = DomainEnums.MappingStatus.AUTO_MAPPED;
                } else if (!headerLooksNumeric && tsMatches.size() == 1 && hrMatches.size() == 1 && spo2Matches.isEmpty() && genericNum.isEmpty()) {
                    suggested = DomainEnums.StreamKind.HR_1HZ_CSV;
                    conf = DomainEnums.DetectionConfidence.HIGH;
                    mapping = DomainEnums.MappingStatus.AUTO_MAPPED;
                } else if (spo2Matches.size() == 1 && hrMatches.isEmpty() && tsIdx >= 0) {
                    suggested = DomainEnums.StreamKind.SPO2_1HZ_CSV;
                    conf = DomainEnums.DetectionConfidence.MEDIUM;
                    mapping = DomainEnums.MappingStatus.NEEDS_MAPPING;
                    findings.add(warn("CHANNEL_AMBIGUOUS_EXTRA_COLUMNS", "columns", "Multiple columns present alongside SpO2 candidate; please confirm mapping.", "Confirm the timestamp and SpO2 columns in guided mapping."));
                } else if (hrMatches.size() == 1 && spo2Matches.isEmpty() && tsIdx >= 0) {
                    suggested = DomainEnums.StreamKind.HR_1HZ_CSV;
                    conf = DomainEnums.DetectionConfidence.MEDIUM;
                    mapping = DomainEnums.MappingStatus.NEEDS_MAPPING;
                    findings.add(warn("CHANNEL_AMBIGUOUS_EXTRA_COLUMNS", "columns", "Multiple columns present alongside HR candidate; please confirm mapping.", "Confirm the timestamp and HR columns in guided mapping."));
                } else {
                    suggested = null;
                    conf = DomainEnums.DetectionConfidence.AMBIGUOUS;
                    mapping = DomainEnums.MappingStatus.NEEDS_MAPPING;
                    findings.add(warn("CHANNEL_MAPPING_REQUIRED", "columns", "Automatic detection could not unambiguously determine the physiological channel from file content.", "Use guided mapping to assign this file to SpO2, HR, or another supported channel."));
                }
            }

            // Reconcile SPO2_1HZ_CSV strictly with StreamValidator & inference_service/quality_audit.py.
            // Files accepted for P6B SpO2 readiness MUST NOT fail unexpectedly at finalization or QC.
            if (suggested == DomainEnums.StreamKind.SPO2_1HZ_CSV) {
                if (!",".equals(delimiter)) {
                    findings.add(error("CSV_NON_COMMA_DELIMITER_UNSUPPORTED", "delimiter",
                            "SpO2 CSV uses " + (delimiter.equals("\t") ? "tab" : delimiter)
                                    + " delimiter; P6B finalization and inference require comma-delimited (,) UTF-8 CSV.",
                            "Re-export as standard comma-delimited CSV without altering original timestamps or values."));
                }
                if (headerLooksNumeric) {
                    findings.add(error("CSV_MISSING_HEADER_UNSUPPORTED", "header",
                            "SpO2 CSV header starts with a numeric token; P6B finalization requires a non-numeric header row.",
                            "Include a descriptive header row (for example: t_rel_s,spo2_pct)."));
                }
                if (hasEmptyHeaderCol) {
                    findings.add(error("CSV_EMPTY_HEADER_COLUMN", "header",
                            "SpO2 CSV header must not contain empty column names.",
                            "Name every column clearly (for example: t_rel_s,spo2_pct)."));
                }
                if (tsIdx > 0 && (overrideTsCol == null || overrideTsCol.isBlank())) {
                    findings.add(error("CSV_TIMESTAMP_COLUMN_POSITION", "timestamp",
                            "SpO2 timestamp column must be column 0 unless explicitly mapped via guided column mapping.",
                            "Place the relative timestamp column first or explicitly confirm the timestamp column mapping."));
                }
                if (measIdx >= 0 && measIdx != 1 && (overrideMeasCol == null || overrideMeasCol.isBlank())) {
                    findings.add(error("CSV_MEASUREMENT_COLUMN_POSITION", "measurement",
                            "SpO2 measurement column must be column 1 unless explicitly mapped via guided column mapping.",
                            "Place SpO2 immediately after the timestamp column or explicitly confirm the measurement column mapping."));
                }
                if (!"RELATIVE_SECONDS".equals(tsFormat) && !"UNKNOWN".equals(tsFormat)) {
                    findings.add(error("CSV_NON_RELATIVE_TIMESTAMP_UNSUPPORTED", "timestamp",
                            "SpO2 CSV uses " + tsFormat + " timestamps; P6B finalization and inference require finite non-negative relative seconds (e.g., 0, 1, 2...).",
                            "Export timestamps explicitly as relative seconds from recording start; original files are never shifted silently."));
                }
                if ("RELATIVE_SECONDS".equals(tsFormat) && maxTs > MAX_SPO2_TIMESTAMP_SECONDS) {
                    findings.add(error("CSV_TIMESTAMP_OUT_OF_BOUNDS", "timestamp",
                            "SpO2 timestamp exceeds maximum allowed bound (" + (long) MAX_SPO2_TIMESTAMP_SECONDS + " s).",
                            "Verify timestamps are in seconds and within a 48-hour study window."));
                }
                if (duplicates > 0) {
                    findings.add(error("CSV_DUPLICATE_TIMESTAMPS_UNSUPPORTED", "timestamp",
                            "SpO2 CSV contains " + duplicates + " duplicate timestamp(s); P6B finalization and inference require strictly increasing timestamps.",
                            "Remove duplicate export rows before re-uploading."));
                }
                if (malformedRows > 0) {
                    findings.add(error("CSV_MALFORMED_ROWS_UNSUPPORTED", "rows",
                            "SpO2 CSV contains " + malformedRows + " row(s) with mismatched column counts; P6B finalization rejects malformed rows.",
                            "Fix truncated or misaligned rows before re-uploading."));
                }
                for (int c = 0; c < cleanCols.length; c++) {
                    if (c == tsIdx) {
                        continue;
                    }
                    if (nonMissing[c] > numericCount[c]) {
                        findings.add(error("CSV_NON_NUMERIC_MEASUREMENT", cleanCols[c],
                                "SpO2 CSV column '" + cleanCols[c] + "' contains non-numeric value(s) outside missing tokens ('', nan, na, null, none, -).",
                                "Remove non-numeric cells or export only timestamp and SpO2 columns."));
                        break;
                    }
                }
            } else if (!",".equals(delimiter)) {
                findings.add(warn("CSV_NON_COMMA_DELIMITER", "delimiter",
                        "CSV uses " + (delimiter.equals("\t") ? "tab" : delimiter)
                                + " delimiter. Stored-only modalities (HR) remain readable, while SpO2 requires comma-delimited (,) CSV.",
                        "Re-export as comma-delimited CSV if this file will be mapped as SPO2_1HZ_CSV."));
            } else if (!"RELATIVE_SECONDS".equals(tsFormat) && !"UNKNOWN".equals(tsFormat)) {
                findings.add(warn("CSV_NON_RELATIVE_TIMESTAMP", "timestamp",
                        "CSV uses " + tsFormat + " timestamps. Stored-only modalities (HR) preserve original timestamps, while SpO2 requires relative seconds.",
                        "Export relative seconds if this file will be mapped as SPO2_1HZ_CSV."));
            }

            // Plausibility checks for resolved channel
            if (measIdx >= 0 && suggested == DomainEnums.StreamKind.SPO2_1HZ_CSV) {
                P2Dtos.ColumnCandidate mc = candidates.get(measIdx);
                if (mc.minValue() != null && mc.maxValue() != null && (mc.minValue() < 0.0 || mc.maxValue() > 100.0)) {
                    findings.add(error("SPO2_OUT_OF_RANGE", mc.name(), "SpO2 values fall outside [0, 100]% (min=" + mc.minValue() + ", max=" + mc.maxValue() + ").", "Verify the selected measurement column is SpO2 percentage."));
                }
                if (estHz != null && Math.abs(estHz - 1.0) > 0.15) {
                    findings.add(warn("SPO2_SAMPLING_RATE_DRIFT", "timestamp", "Estimated SpO2 sampling rate is " + String.format(Locale.ROOT, "%.2f", estHz) + " Hz (expected ~1.0 Hz).", "Confirm the file matches the 1 Hz SpO2 contract; no resampling is performed silently."));
                }
            } else if (measIdx >= 0 && suggested == DomainEnums.StreamKind.HR_1HZ_CSV) {
                P2Dtos.ColumnCandidate mc = candidates.get(measIdx);
                if (mc.minValue() != null && mc.maxValue() != null && (mc.minValue() < 10.0 || mc.maxValue() > 300.0)) {
                    findings.add(warn("HR_OUT_OF_RANGE", mc.name(), "HR values fall outside typical [10, 300] bpm bounds.", "Verify the selected measurement column is heart rate in bpm."));
                }
            }

            evidence.put("columns", candidates);
            evidence.put("timing", timing);
            Integer rateHz = estHz != null && estHz > 0 ? Math.max(1, (int) Math.round(estHz)) : 1;
            return new InspectionResult(
                    DomainEnums.DetectedFileFormat.CSV, suggested, conf, mapping, worstStatus(findings),
                    rateHz, covDur, null, covStart, covEnd, detectedTz,
                    detectedTz == null ? "No timezone/offset found inside CSV timestamps." : null,
                    candidates, null, timing, findings, evidence
            );
        } catch (CsvLineTooLongException ex) {
            findings.add(error("CSV_LINE_TOO_LONG", "rows",
                    "CSV line exceeds maximum length limit (" + MAX_CSV_LINE_CHARS + " characters).",
                    "Split or wrap oversized lines before uploading."));
            return csvError(findings, evidence);
        } catch (IOException ex) {
            findings.add(error("CSV_ENCODING_ERROR", "file", "File is not valid UTF-8 CSV.", "Re-export as UTF-8 encoded CSV."));
            return csvError(findings, evidence);
        }
    }

    private static InspectionResult csvError(List<P2Dtos.ValidationFinding> findings, Map<String, Object> evidence) {
        return new InspectionResult(
                DomainEnums.DetectedFileFormat.CSV, null, DomainEnums.DetectionConfidence.AMBIGUOUS,
                DomainEnums.MappingStatus.REJECTED, DomainEnums.ValidationStatus.ERROR,
                null, null, null, null, null, null, null, List.of(), null, null, findings, evidence
        );
    }

    private static InspectionResult unsupported(String code, String msg, String remediation) {
        return new InspectionResult(
                DomainEnums.DetectedFileFormat.UNKNOWN, null, DomainEnums.DetectionConfidence.UNSUPPORTED,
                DomainEnums.MappingStatus.UNSUPPORTED, DomainEnums.ValidationStatus.ERROR,
                null, null, null, null, null, null, null, List.of(), null, null,
                List.of(error(code, "file", msg, remediation)), Map.of()
        );
    }

    private record ParsedTimestamp(double seconds, String format, String timezone, boolean rolledOver, double rolloverOffsetS, Double rawTimeOfDay, Instant anchorInstant) {}

    private static ParsedTimestamp parseTimestamp(String raw, Double prevTod, double rolloverOffset, Instant anchor) {
        if (raw == null || raw.isBlank()) return null;
        try {
            double v = Double.parseDouble(raw);
            return Double.isFinite(v) && v >= 0.0 ? new ParsedTimestamp(v, "RELATIVE_SECONDS", null, false, 0.0, null, null) : null;
        } catch (NumberFormatException ignored) {}
        try {
            OffsetDateTime odt = OffsetDateTime.parse(raw);
            Instant inst = odt.toInstant();
            Instant base = anchor != null ? anchor : inst;
            double rel = (inst.toEpochMilli() - base.toEpochMilli()) / 1000.0;
            return new ParsedTimestamp(rel, "ISO_8601_OFFSET", odt.getOffset().toString(), false, 0.0, null, base);
        } catch (DateTimeParseException ignored) {}
        try {
            LocalDateTime ldt = LocalDateTime.parse(raw.replace(' ', 'T'));
            Instant inst = ldt.toInstant(ZoneOffset.UTC);
            Instant base = anchor != null ? anchor : inst;
            double rel = (inst.toEpochMilli() - base.toEpochMilli()) / 1000.0;
            return new ParsedTimestamp(rel, "ISO_8601_LOCAL", null, false, 0.0, null, base);
        } catch (DateTimeParseException ignored) {}
        try {
            LocalTime lt = LocalTime.parse(raw);
            double tod = lt.toSecondOfDay() + lt.getNano() / 1_000_000_000.0;
            boolean rolled = prevTod != null && tod + 3600.0 < prevTod;
            double nextOffset = rolled ? rolloverOffset + 86_400.0 : rolloverOffset;
            return new ParsedTimestamp(tod + nextOffset, "TIME_OF_DAY_HHMMSS", null, rolled, nextOffset, tod, null);
        } catch (DateTimeParseException ignored) {}
        return null;
    }

    private static String classifyColumnHeader(String name, double min, double max, double numRatio, List<String[]> preview, int colIdx) {
        String low = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9_]+", "_");
        if (TIME_HINTS.contains(low) || low.contains("time") || low.startsWith("t_rel") || low.contains("elapsed")) {
            return "TIMESTAMP";
        }
        if (SPO2_HINTS.contains(low) || low.contains("spo2") || low.contains("sao2") || low.contains("oxim")) {
            return "SPO2";
        }
        if (HR_HINTS.contains(low) || low.contains("heart") || low.equals("bpm") || low.contains("pulse")) {
            return "HR";
        }
        for (String[] row : preview) {
            if (colIdx < row.length) {
                String tok = row[colIdx].trim().replaceAll("^\"|\"$", "");
                if (parseTimestamp(tok, null, 0.0, null) != null && !looksNumeric(tok)) {
                    return "TIMESTAMP";
                }
            }
        }
        return numRatio >= 0.8 ? "NUMERIC" : "TEXT";
    }

    private static String inferUnit(String colName, String role) {
        String low = colName.toLowerCase(Locale.ROOT);
        if (low.contains("pct") || low.contains("%") || "SPO2".equals(role)) return "%";
        if (low.contains("bpm") || "HR".equals(role)) return "bpm";
        if (low.contains("_s") || low.contains("sec") || "TIMESTAMP".equals(role)) return "s";
        if (low.contains("hz")) return "Hz";
        return null;
    }

    private static String stripLineEnding(String line) {
        int end = line.length();
        while (end > 0 && (line.charAt(end - 1) == '\r' || line.charAt(end - 1) == '\n')) {
            end--;
        }
        return line.substring(0, end);
    }

    private static String readBoundedLine(BufferedReader reader) throws IOException {
        StringBuilder sb = new StringBuilder(128);
        int ch;
        while ((ch = reader.read()) != -1) {
            if (ch == '\n') {
                return sb.toString();
            }
            if (ch == '\r') {
                reader.mark(1);
                int next = reader.read();
                if (next != '\n' && next != -1) {
                    reader.reset();
                }
                return sb.toString();
            }
            sb.append((char) ch);
            if (sb.length() > MAX_CSV_LINE_CHARS) {
                throw new CsvLineTooLongException(MAX_CSV_LINE_CHARS);
            }
        }
        return sb.length() == 0 ? null : sb.toString();
    }

    private static String[] splitCsvRecord(String line, String delimiter) {
        if (!",".equals(delimiter)) {
            String[] raw = line.split(java.util.regex.Pattern.quote(delimiter), -1);
            for (int i = 0; i < raw.length; i++) {
                raw[i] = raw[i].trim().replaceAll("^\"|\"$", "");
            }
            return raw;
        }
        List<String> fields = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inQuotes = false;
        boolean justClosedQuote = false;
        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length() && line.charAt(i + 1) == '"') {
                        current.append('"');
                        i++;
                    } else {
                        inQuotes = false;
                        justClosedQuote = true;
                    }
                } else {
                    current.append(c);
                }
            } else if (justClosedQuote) {
                if (c == ',') {
                    fields.add(current.toString());
                    current.setLength(0);
                    justClosedQuote = false;
                } else {
                    throw new IllegalArgumentException("Unexpected character after closing quote.");
                }
            } else if (c == '"') {
                if (current.length() != 0) {
                    throw new IllegalArgumentException("Unexpected quote inside unquoted field.");
                }
                inQuotes = true;
            } else if (c == ',') {
                fields.add(current.toString());
                current.setLength(0);
            } else {
                current.append(c);
            }
        }
        if (inQuotes) {
            throw new IllegalArgumentException("Unclosed quoted field.");
        }
        fields.add(current.toString());
        return fields.toArray(String[]::new);
    }

    private static boolean isAllBlankCells(String[] parts) {
        for (String p : parts) {
            if (!p.trim().isEmpty()) {
                return false;
            }
        }
        return true;
    }

    private static int resolveColumnIndex(List<P2Dtos.ColumnCandidate> cols, String overrideName, String targetRole) {
        if (overrideName != null && !overrideName.isBlank()) {
            String target = overrideName.trim();
            for (var c : cols) {
                if (c.name().equals(target)) return c.index();
            }
            for (var c : cols) {
                if (c.name().equalsIgnoreCase(target)) return c.index();
            }
            return -1;
        }
        for (var c : cols) {
            if (targetRole.equals(c.role())) return c.index();
        }
        return -1;
    }

    private static int resolveMeasurementIndex(List<P2Dtos.ColumnCandidate> cols, String overrideName, DomainEnums.StreamKind overrideKind, int tsIdx) {
        if (overrideName != null && !overrideName.isBlank()) {
            String target = overrideName.trim();
            for (var c : cols) {
                if (c.name().equals(target)) return c.index();
            }
            for (var c : cols) {
                if (c.name().equalsIgnoreCase(target)) return c.index();
            }
            return -1;
        }
        String prefer = overrideKind == DomainEnums.StreamKind.SPO2_1HZ_CSV ? "SPO2"
                : overrideKind == DomainEnums.StreamKind.HR_1HZ_CSV ? "HR" : null;
        if (prefer != null) {
            for (var c : cols) {
                if (prefer.equals(c.role()) && c.index() != tsIdx) return c.index();
            }
        }
        for (var c : cols) {
            if (("SPO2".equals(c.role()) || "HR".equals(c.role()) || "NUMERIC".equals(c.role())) && c.index() != tsIdx) {
                return c.index();
            }
        }
        return -1;
    }

    private static String detectDelimiter(String header) {
        int commas = countChar(header, ',');
        int semis = countChar(header, ';');
        int tabs = countChar(header, '\t');
        if (tabs > commas && tabs >= semis) return "\t";
        if (semis > commas) return ";";
        return ",";
    }

    private static int countChar(String s, char target) {
        int n = 0;
        for (int i = 0; i < s.length(); i++) if (s.charAt(i) == target) n++;
        return n;
    }

    private static boolean looksNumeric(String tok) {
        try {
            Double.parseDouble(tok);
            return true;
        } catch (NumberFormatException ex) {
            return false;
        }
    }

    private static byte[] readPrefixBytes(Path filePath, int n) {
        try (InputStream in = Files.newInputStream(filePath, StandardOpenOption.READ)) {
            byte[] buf = new byte[n];
            int total = 0;
            while (total < n) {
                int r = in.read(buf, total, n - total);
                if (r < 0) break;
                total += r;
            }
            if (total == n) return buf;
            byte[] trimmed = new byte[total];
            System.arraycopy(buf, 0, trimmed, 0, total);
            return trimmed;
        } catch (IOException ex) {
            return new byte[0];
        }
    }

    private static boolean looksBinaryMagic(byte[] p) {
        if (p.length >= 4 && p[0] == '%' && p[1] == 'P' && p[2] == 'D' && p[3] == 'F') return true; // PDF
        if (p.length >= 4 && p[0] == 'P' && p[1] == 'K' && p[2] == 3 && p[3] == 4) return true;     // ZIP/DOCX/XLSX
        if (p.length >= 4 && p[0] == (byte) 0x89 && p[1] == 'P' && p[2] == 'N' && p[3] == 'G') return true; // PNG
        if (p.length >= 3 && p[0] == (byte) 0xFF && p[1] == (byte) 0xD8 && p[2] == (byte) 0xFF) return true; // JPEG
        if (p.length >= 4 && p[0] == 0x7F && p[1] == 'E' && p[2] == 'L' && p[3] == 'F') return true; // ELF
        if (p.length >= 2 && p[0] == 'M' && p[1] == 'Z') return true;                                // PE/EXE
        if (p.length >= 2 && p[0] == 0x1F && p[1] == (byte) 0x8B) return true;                       // GZIP
        for (byte b : p) if (b == 0) return true;
        return false;
    }

    private static char firstNonWhitespaceChar(Path filePath) {
        try (InputStream in = Files.newInputStream(filePath, StandardOpenOption.READ)) {
            byte[] buf = new byte[256];
            int n = in.read(buf);
            if (n <= 0) return '\0';
            int start = 0;
            if (n >= 3 && (buf[0] & 0xFF) == 0xEF && (buf[1] & 0xFF) == 0xBB && (buf[2] & 0xFF) == 0xBF) {
                start = 3;
            }
            for (int i = start; i < n; i++) {
                char c = (char) (buf[i] & 0xFF);
                if (!Character.isWhitespace(c)) return c;
            }
            return '\0';
        } catch (IOException ex) {
            return '\0';
        }
    }

    private static ByteBuffer readExact(SeekableByteChannel ch, int n) throws IOException {
        ByteBuffer buf = ByteBuffer.allocate(n).order(ByteOrder.LITTLE_ENDIAN);
        while (buf.hasRemaining()) {
            if (ch.read(buf) < 0) throw new IOException("Unexpected EOF");
        }
        buf.flip();
        return buf;
    }

    private static String asciiTag(ByteBuffer buf, int offset) {
        byte[] bytes = new byte[4];
        for (int i = 0; i < 4; i++) bytes[i] = buf.get(offset + i);
        return new String(bytes, StandardCharsets.US_ASCII);
    }

    public static DomainEnums.ValidationStatus worstStatus(List<P2Dtos.ValidationFinding> findings) {
        boolean hasWarning = false, hasUnknown = false;
        for (var f : findings) {
            if (f.severity() == DomainEnums.ValidationStatus.ERROR) return DomainEnums.ValidationStatus.ERROR;
            if (f.severity() == DomainEnums.ValidationStatus.WARNING) hasWarning = true;
            if (f.severity() == DomainEnums.ValidationStatus.UNKNOWN) hasUnknown = true;
        }
        if (hasWarning) return DomainEnums.ValidationStatus.WARNING;
        if (hasUnknown) return DomainEnums.ValidationStatus.UNKNOWN;
        return DomainEnums.ValidationStatus.PASS;
    }

    private static P2Dtos.ValidationFinding error(String code, String field, String msg, String rem) {
        return new P2Dtos.ValidationFinding(code, DomainEnums.ValidationStatus.ERROR, field, msg, rem);
    }

    private static P2Dtos.ValidationFinding warn(String code, String field, String msg, String rem) {
        return new P2Dtos.ValidationFinding(code, DomainEnums.ValidationStatus.WARNING, field, msg, rem);
    }

    private static P2Dtos.ValidationFinding unknown(String code, String field, String msg, String rem) {
        return new P2Dtos.ValidationFinding(code, DomainEnums.ValidationStatus.UNKNOWN, field, msg, rem);
    }
}
