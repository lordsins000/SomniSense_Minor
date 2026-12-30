package com.somnisense.advanced.service;

import com.somnisense.advanced.domain.ClinicalReportEntity;
import com.somnisense.advanced.web.P4Dtos;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Pure-Java deterministic PDF 1.4 generator for versioned clinical reports.
 *
 * <p>Requires zero external dependencies, emits reproducible byte output for identical report
 * snapshots (no wall-clock timestamps), uses standard Type1 fonts (/Helvetica, /Helvetica-Bold),
 * computes exact cross-reference byte offsets, and clearly separates clinician-entered conclusions
 * from optional model-generated research analysis provenance.
 */
@Component
public class ClinicalReportPdfGenerator {

    private static final int PAGE_WIDTH = 612;   // US Letter 8.5 in
    private static final int PAGE_HEIGHT = 792;  // US Letter 11 in
    private static final int MARGIN_X = 48;
    private static final int TOP_Y = 744;
    private static final int BOTTOM_Y = 54;
    private static final int MAX_CHARS_BODY = 76;
    private static final int MAX_CHARS_MONO = 80;

    public record GeneratedPdf(byte[] bytes, String sha256Hex, long byteSize) {
    }

    public record ApprovalContext(
            String statusLabel,
            String approvedBySubject,
            Instant approvedAt,
            String approvalAttestation
    ) {
    }

    private record Line(String text, String fontKey, int size, int leading) {
    }

    public GeneratedPdf generate(
            ClinicalReportEntity report,
            List<P4Dtos.ClinicalReportAssetSnapshotItem> assets,
            P4Dtos.ClinicalReportAiSnapshotDto aiSnapshot,
            String reportSha256
    ) {
        return generate(
                report,
                assets,
                aiSnapshot,
                reportSha256,
                new ApprovalContext(
                        report.getReportStatus().name(),
                        report.getApprovedBySubject(),
                        report.getApprovedAt(),
                        report.getApprovalAttestation()
                )
        );
    }

    public GeneratedPdf generate(
            ClinicalReportEntity report,
            List<P4Dtos.ClinicalReportAssetSnapshotItem> assets,
            P4Dtos.ClinicalReportAiSnapshotDto aiSnapshot,
            String reportSha256,
            ApprovalContext approvalContext
    ) {
        List<Line> lines = new ArrayList<>();
        addLine(lines, "SOMNISENSE ADVANCED — CLINICAL SLEEP STUDY REPORT", "F2", 13, 18);
        addLine(lines, "Report Status: " + approvalContext.statusLabel() + "   |   Version: v" + report.getVersionNumber(), "F2", 10, 14);
        addLine(lines, "Report ID: " + report.getReportId(), "F3", 8, 12);
        addLine(lines, "Content SHA-256: " + safe(reportSha256), "F3", 8, 12);
        addBlank(lines, 6);

        addSectionHeader(lines, "1. STUDY & PATIENT IDENTIFIERS (PSEUDONYMOUS)");
        addKeyValue(lines, "Patient Pseudonym", report.getPatient().getPatientPseudonym());
        addKeyValue(lines, "Cohort Origin", report.getPatient().getCohortOrigin().name());
        addKeyValue(lines, "Study Session ID", report.getSession().getSessionId().toString());
        addKeyValue(lines, "Study Title", safe(report.getSession().getStudyTitle(), "Untitled Study"));
        addKeyValue(lines, "Study Type", report.getSession().getStudyType().name());
        addKeyValue(lines, "Recording Start", formatInstant(report.getSession().getRecordingStartedAt()));
        addKeyValue(lines, "Recording Timezone", safe(report.getSession().getRecordingTimezone(), "Not specified"));
        addKeyValue(lines, "Report Title", report.getReportTitle());
        addBlank(lines, 6);

        addSectionHeader(lines, "2. CLINICIAN-ENTERED ASSESSMENT & CONCLUSIONS");
        addParagraphBlock(lines, "Clinical Indication", safe(report.getClinicalIndication(), "None entered."));
        addParagraphBlock(lines, "Study Findings & Clinical Notes", safe(report.getStudyFindingsNotes(), "None entered."));
        addParagraphBlock(lines, "Clinician Conclusion", safe(report.getClinicianConclusion(), "None entered."));
        addParagraphBlock(lines, "Recommendations", safe(report.getRecommendations(), "None entered."));
        addParagraphBlock(lines, "Patient-Facing Summary", safe(report.getPatientFacingSummary(), "None entered."));
        addKeyValue(lines, "AI Review Disposition",
                report.getAiReviewDisposition() != null ? report.getAiReviewDisposition().name() : "NOT_SPECIFIED");
        addBlank(lines, 6);

        addSectionHeader(lines, "3. MODEL-GENERATED RESEARCH ANALYSIS PROVENANCE (NOT A DIAGNOSIS)");
        if (aiSnapshot == null) {
            addWrapped(lines, "No AI prediction run is attached to this report version (model runtime bundle may not be provisioned). All conclusions above are clinician-entered only.", "F1", 9, 12, MAX_CHARS_BODY);
        } else {
            addKeyValue(lines, "Prediction Run ID", safe(aiSnapshot.runId()));
            addKeyValue(lines, "Model Tag", safe(aiSnapshot.modelTag()));
            addKeyValue(lines, "Model Bundle SHA-256", safe(aiSnapshot.modelBundleSha256()));
            addKeyValue(lines, "Technical Job Status", safe(aiSnapshot.jobStatus()));
            addKeyValue(lines, "Operating Regime", safe(aiSnapshot.operatingRegime()));
            addKeyValue(lines, "Calibration Status", safe(aiSnapshot.calibrationStatus()));
            addKeyValue(lines, "Sync Contract", safe(aiSnapshot.syncContractUsed()));
            addKeyValue(lines, "Output NPZ SHA-256", safe(aiSnapshot.outputNpzSha256()));
            addKeyValue(lines, "Completed At", formatInstant(aiSnapshot.completedAt()));
            addWrapped(lines, "Notice: Model outputs are investigational research decision-support data only and never constitute an independent diagnosis or automatic clinical approval.", "F1", 8, 11, MAX_CHARS_BODY);
        }
        addBlank(lines, 6);

        addSectionHeader(lines, "4. LINKED IMMUTABLE RECORDING ASSET MANIFEST");
        if (assets == null || assets.isEmpty()) {
            addWrapped(lines, "No recording asset snapshots were attached at report creation time.", "F1", 9, 12, MAX_CHARS_BODY);
        } else {
            for (P4Dtos.ClinicalReportAssetSnapshotItem a : assets) {
                addWrapped(lines,
                        "- " + safe(a.streamKind(), "UNMAPPED") + " v" + a.versionNumber()
                                + " | " + safe(a.originalFilename()) + " (" + a.byteSize() + " bytes)",
                        "F1", 9, 12, MAX_CHARS_BODY);
                addWrapped(lines, "  SHA-256: " + safe(a.sha256Hex()) + " | VersionID: " + a.assetVersionId(),
                        "F3", 7, 10, MAX_CHARS_MONO);
            }
        }
        addBlank(lines, 6);

        addSectionHeader(lines, "5. APPROVAL & RELEASE ATTRIBUTION");
        addKeyValue(lines, "Created By", report.getCreatedBySubject());
        addKeyValue(lines, "Created At", formatInstant(report.getCreatedAt()));
        addKeyValue(lines, "Approved By", safe(approvalContext.approvedBySubject(), "Not yet approved"));
        addKeyValue(lines, "Approved At", formatInstant(approvalContext.approvedAt()));
        if (approvalContext.approvalAttestation() != null && !approvalContext.approvalAttestation().isBlank()) {
            addParagraphBlock(lines, "Approval Attestation", approvalContext.approvalAttestation());
        }
        addKeyValue(lines, "Released By", safe(report.getReleasedBySubject(), "Not released"));
        addKeyValue(lines, "Released At", formatInstant(report.getReleasedAt()));
        addBlank(lines, 8);
        addWrapped(lines,
                "IMPORTANT: This report reflects clinician review within the SOMNISENSE ADVANCED platform. Any AI research metadata is clearly segregated in Section 3. Do not overwrite approved or released versions; corrections require a new version.",
                "F1", 8, 11, MAX_CHARS_BODY);

        List<List<Line>> pages = paginate(lines);
        Instant docTimestamp = approvalContext.approvedAt() != null ? approvalContext.approvedAt() : report.getCreatedAt();
        byte[] pdfBytes = renderPdf14(pages, report.getReportTitle(), docTimestamp);
        String sha = sha256Hex(pdfBytes);
        return new GeneratedPdf(pdfBytes, sha, pdfBytes.length);
    }

    /**
     * Generates a dedicated patient-safe PDF 1.4 artifact omitting internal clinician notes,
     * clinical indication, AI review disposition, model provenance, and asset manifests (H-1).
     */
    public GeneratedPdf generatePatientSafePdf(
            ClinicalReportEntity report,
            String reportSha256,
            ApprovalContext approvalContext
    ) {
        List<Line> lines = new ArrayList<>();
        addLine(lines, "SOMNISENSE ADVANCED — PATIENT CLINICAL REPORT", "F2", 13, 18);
        addLine(lines, "Status: " + approvalContext.statusLabel() + "   |   Version: v" + report.getVersionNumber(), "F2", 10, 14);
        addLine(lines, "Report ID: " + report.getReportId(), "F3", 8, 12);
        addLine(lines, "Report Integrity SHA-256: " + safe(reportSha256), "F3", 8, 12);
        addBlank(lines, 8);

        addSectionHeader(lines, "1. STUDY OVERVIEW");
        addKeyValue(lines, "Patient Reference", report.getPatient().getPatientPseudonym());
        addKeyValue(lines, "Study Title", safe(report.getSession().getStudyTitle(), "Sleep Study"));
        addKeyValue(lines, "Study Type", report.getSession().getStudyType().name());
        addKeyValue(lines, "Recording Date (UTC)", formatInstant(report.getSession().getRecordingStartedAt()));
        addKeyValue(lines, "Report Title", report.getReportTitle());
        addBlank(lines, 8);

        addSectionHeader(lines, "2. CLINICIAN SUMMARY FOR YOU");
        addParagraphBlock(lines, "Summary", safe(report.getPatientFacingSummary(), "No additional patient summary provided."));
        addParagraphBlock(lines, "Clinician Conclusion", safe(report.getClinicianConclusion(), "None entered."));
        addParagraphBlock(lines, "Recommendations", safe(report.getRecommendations(), "Follow up with your care team."));
        addBlank(lines, 8);

        addSectionHeader(lines, "3. CLINICIAN APPROVAL");
        addKeyValue(lines, "Approved By", safe(approvalContext.approvedBySubject(), "Not yet approved"));
        addKeyValue(lines, "Approved At (UTC)", formatInstant(approvalContext.approvedAt()));
        addBlank(lines, 8);

        addWrapped(lines,
                "NOTICE: This report was reviewed and explicitly released by an authorized clinician in SOMNISENSE ADVANCED. Internal research metadata and draft notes are excluded from this patient copy. Please contact your clinic with any medical questions.",
                "F1", 8, 11, MAX_CHARS_BODY);

        List<List<Line>> pages = paginate(lines);
        Instant docTimestamp = approvalContext.approvedAt() != null ? approvalContext.approvedAt() : report.getCreatedAt();
        byte[] pdfBytes = renderPdf14(pages, report.getReportTitle(), docTimestamp);
        return new GeneratedPdf(pdfBytes, sha256Hex(pdfBytes), pdfBytes.length);
    }

    private static List<List<Line>> paginate(List<Line> lines) {
        List<List<Line>> pages = new ArrayList<>();
        List<Line> current = new ArrayList<>();
        int y = TOP_Y;
        for (Line line : lines) {
            if (y - line.leading() < BOTTOM_Y && !current.isEmpty()) {
                pages.add(current);
                current = new ArrayList<>();
                y = TOP_Y;
            }
            current.add(line);
            y -= line.leading();
        }
        if (!current.isEmpty()) {
            pages.add(current);
        }
        if (pages.isEmpty()) {
            pages.add(List.of(new Line("Empty Report", "F1", 10, 14)));
        }
        return pages;
    }

    private static byte[] renderPdf14(List<List<Line>> pages, String title, Instant timestamp) {
        // Object layout:
        // 1: Catalog
        // 2: Pages
        // 3: Font F1 (Helvetica)
        // 4: Font F2 (Helvetica-Bold)
        // 5: Font F3 (Courier)
        // 6: Info
        // Then per page i: pageObjId = 7 + i*2, contentObjId = 8 + i*2
        int totalPages = pages.size();
        int totalObjects = 6 + totalPages * 2;
        List<byte[]> objectBodies = new ArrayList<>(totalObjects);

        objectBodies.add(ascii("<< /Type /Catalog /Pages 2 0 R >>"));

        StringBuilder kids = new StringBuilder();
        for (int i = 0; i < totalPages; i++) {
            if (i > 0) kids.append(' ');
            kids.append(7 + i * 2).append(" 0 R");
        }
        objectBodies.add(ascii("<< /Type /Pages /Kids [ " + kids + " ] /Count " + totalPages + " >>"));
        objectBodies.add(ascii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>"));
        objectBodies.add(ascii("<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica-Bold >>"));
        objectBodies.add(ascii("<< /Type /Font /Subtype /Type1 /BaseFont /Courier >>"));

        String pdfDate = formatPdfDate(timestamp != null ? timestamp : Instant.EPOCH);
        objectBodies.add(ascii("<< /Title (" + pdfEscape(title) + ") /Producer (SOMNISENSE ADVANCED P4 PDF1.4) /CreationDate (" + pdfDate + ") /ModDate (" + pdfDate + ") >>"));

        for (int i = 0; i < totalPages; i++) {
            int contentId = 8 + i * 2;
            String pageDict = "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 " + PAGE_WIDTH + " " + PAGE_HEIGHT + "] "
                    + "/Resources << /Font << /F1 3 0 R /F2 4 0 R /F3 5 0 R >> >> "
                    + "/Contents " + contentId + " 0 R >>";
            objectBodies.add(ascii(pageDict));

            StringBuilder stream = new StringBuilder();
            stream.append("BT\n");
            int y = TOP_Y;
            for (Line line : pages.get(i)) {
                if (!line.text().isEmpty()) {
                    stream.append('/').append(line.fontKey()).append(' ').append(line.size()).append(" Tf\n");
                    stream.append("1 0 0 1 ").append(MARGIN_X).append(' ').append(y).append(" Tm\n");
                    stream.append('(').append(pdfEscape(line.text())).append(") Tj\n");
                }
                y -= line.leading();
            }
            // Footer with page numbering
            stream.append("/F1 8 Tf\n");
            stream.append("1 0 0 1 ").append(MARGIN_X).append(" 32 Tm\n");
            stream.append("(SOMNISENSE ADVANCED - Page ").append(i + 1).append(" of ").append(totalPages).append(") Tj\n");
            stream.append("ET\n");
            byte[] streamBytes = ascii(stream.toString());
            ByteArrayOutputStream obj = new ByteArrayOutputStream();
            writeAscii(obj, "<< /Length " + streamBytes.length + " >>\nstream\n");
            obj.writeBytes(streamBytes);
            writeAscii(obj, "endstream");
            objectBodies.add(obj.toByteArray());
        }

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        writeAscii(out, "%PDF-1.4\n");
        // Binary comment marker per PDF spec
        out.writeBytes(new byte[]{'%', (byte) 0xE2, (byte) 0xE3, (byte) 0xCF, (byte) 0xD3, '\n'});

        long[] offsets = new long[totalObjects + 1];
        for (int i = 0; i < totalObjects; i++) {
            offsets[i + 1] = out.size();
            writeAscii(out, (i + 1) + " 0 obj\n");
            out.writeBytes(objectBodies.get(i));
            writeAscii(out, "\nendobj\n");
        }

        long xrefOffset = out.size();
        writeAscii(out, "xref\n0 " + (totalObjects + 1) + "\n");
        writeAscii(out, "0000000000 65535 f \n");
        for (int i = 1; i <= totalObjects; i++) {
            writeAscii(out, String.format(Locale.ROOT, "%010d 00000 n \n", offsets[i]));
        }
        writeAscii(out, "trailer\n<< /Size " + (totalObjects + 1) + " /Root 1 0 R /Info 6 0 R >>\n");
        writeAscii(out, "startxref\n" + xrefOffset + "\n%%EOF\n");
        return out.toByteArray();
    }

    private static void addSectionHeader(List<Line> lines, String title) {
        addLine(lines, title, "F2", 10, 15);
    }

    private static void addKeyValue(List<Line> lines, String label, String value) {
        addWrapped(lines, label + ": " + safe(value), "F1", 9, 12, MAX_CHARS_BODY);
    }

    private static void addParagraphBlock(List<Line> lines, String label, String text) {
        addLine(lines, label + ":", "F2", 9, 12);
        addWrapped(lines, text, "F1", 9, 12, MAX_CHARS_BODY);
        addBlank(lines, 4);
    }

    private static void addBlank(List<Line> lines, int height) {
        lines.add(new Line("", "F1", 8, height));
    }

    private static void addLine(List<Line> lines, String text, String fontKey, int size, int leading) {
        lines.add(new Line(sanitizeAscii(text), fontKey, size, leading));
    }

    private static void addWrapped(List<Line> lines, String text, String fontKey, int size, int leading, int maxChars) {
        String clean = sanitizeAscii(text);
        for (String paragraph : clean.split("\n", -1)) {
            if (paragraph.isBlank()) {
                addBlank(lines, 6);
                continue;
            }
            int idx = 0;
            while (idx < paragraph.length()) {
                int end = Math.min(idx + maxChars, paragraph.length());
                if (end < paragraph.length()) {
                    int lastSpace = paragraph.lastIndexOf(' ', end);
                    if (lastSpace > idx + maxChars / 3) {
                        end = lastSpace;
                    }
                }
                lines.add(new Line(paragraph.substring(idx, end).trim(), fontKey, size, leading));
                idx = end;
                while (idx < paragraph.length() && paragraph.charAt(idx) == ' ') {
                    idx++;
                }
            }
        }
    }

    private static String sanitizeAscii(String raw) {
        if (raw == null) return "";
        String normalized = raw
                .replace("\r\n", "\n")
                .replace('\r', '\n')
                .replace("\t", "    ")
                .replace("\u2014", "-")
                .replace("\u2013", "-")
                .replace("\u2212", "-")
                .replace('\u2018', '\'')
                .replace('\u2019', '\'')
                .replace('\u201C', '"')
                .replace('\u201D', '"')
                .replace("\u2022", "-")
                .replace("\u2026", "...")
                .replace("\u2082", "2")
                .replace("\u2264", "<=")
                .replace("\u2265", ">=")
                .replace("\u00B1", "+/-")
                .replace("\u00B5", "u")
                .replace("\u03BC", "u")
                .replace("\u00B0", " deg")
                .replace("\u00D7", "x");
        StringBuilder sb = new StringBuilder(normalized.length());
        for (int i = 0; i < normalized.length(); i++) {
            char c = normalized.charAt(i);
            if (c == '\n' || (c >= 0x20 && c <= 0x7E)) {
                sb.append(c);
            } else {
                sb.append('?');
            }
        }
        return sb.toString();
    }

    private static String pdfEscape(String raw) {
        String clean = sanitizeAscii(raw).replace('\n', ' ');
        return clean.replace("\\", "\\\\").replace("(", "\\(").replace(")", "\\)");
    }

    private static String formatPdfDate(Instant instant) {
        String iso = instant.toString(); // yyyy-MM-ddTHH:mm:ss...Z
        String digits = iso.replaceAll("[^0-9]", "");
        String pad = digits.length() >= 14 ? digits.substring(0, 14) : (digits + "00000000000000").substring(0, 14);
        return "D:" + pad + "Z";
    }

    private static String formatInstant(Instant instant) {
        return instant != null ? instant.toString() : "Not set";
    }

    private static String safe(Object o) {
        return safe(o != null ? o.toString() : null, "None");
    }

    private static String safe(String s, String fallback) {
        return (s != null && !s.isBlank()) ? s : fallback;
    }

    private static byte[] ascii(String s) {
        return s.getBytes(StandardCharsets.ISO_8859_1);
    }

    private static void writeAscii(ByteArrayOutputStream out, String s) {
        out.writeBytes(ascii(s));
    }

    public static String sha256Hex(byte[] bytes) {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(md.digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 not available", ex);
        }
    }
}
