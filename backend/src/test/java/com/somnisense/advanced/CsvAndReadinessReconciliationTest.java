package com.somnisense.advanced;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.somnisense.advanced.domain.DomainEnums;
import com.somnisense.advanced.domain.ModelVersionEntity;
import com.somnisense.advanced.domain.PatientEntity;
import com.somnisense.advanced.domain.RecordingSessionEntity;
import com.somnisense.advanced.repository.ModelVersionRepository;
import com.somnisense.advanced.service.ModelRuntimeReadinessService;
import com.somnisense.advanced.service.RecordingInspectorService;
import com.somnisense.advanced.service.StreamValidator;
import com.somnisense.advanced.service.StudyReadinessService;
import com.somnisense.advanced.web.ApiExceptions;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.test.util.ReflectionTestUtils;
import tools.jackson.databind.ObjectMapper;

class CsvAndReadinessReconciliationTest {

    @TempDir
    Path tempDir;

    private final ObjectMapper mapper = new ObjectMapper();
    private final RecordingInspectorService inspector = new RecordingInspectorService(mapper);
    private final StreamValidator validator = new StreamValidator(mapper);

    @Test
    void spo2CsvContractMatchesBetweenInspectorAndStreamValidator() throws Exception {
        // 1. Valid UTF-8 CSV with BOM and missing token -> accepted by BOTH inspector & StreamValidator
        Path validBom = tempDir.resolve("spo2_bom.csv");
        Files.write(validBom, "\uFEFFt_rel_s,spo2_pct\n0,97.2\n1,NaN\n2,96.0\n".getBytes(StandardCharsets.UTF_8));
        var rValid = inspector.inspectFile(validBom);
        assertThat(rValid.suggestedStreamKind()).isEqualTo(DomainEnums.StreamKind.SPO2_1HZ_CSV);
        assertThat(rValid.validationStatus()).isNotEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, validBom).csvRowCount()).isEqualTo(3L);

        // 2. Non-comma (tab) SpO2 CSV -> rejected by BOTH inspector (ERROR) and StreamValidator
        Path tabSpo2 = tempDir.resolve("spo2_tab.tsv");
        Files.writeString(tabSpo2, "t_rel_s\tspo2_pct\n0\t97\n1\t96\n");
        var rTab = inspector.inspectFile(tabSpo2);
        assertThat(rTab.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(rTab.findings()).anyMatch(f -> "CSV_NON_COMMA_DELIMITER_UNSUPPORTED".equals(f.code()));
        assertThatThrownBy(() -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, tabSpo2))
                .isInstanceOf(ApiExceptions.InvalidStreamException.class);

        // 3. Semicolon SpO2 CSV -> rejected by BOTH
        Path semiSpo2 = tempDir.resolve("spo2_semi.csv");
        Files.writeString(semiSpo2, "t_rel_s;spo2_pct\n0;97\n1;96\n");
        var rSemi = inspector.inspectFile(semiSpo2);
        assertThat(rSemi.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(rSemi.findings()).anyMatch(f -> "CSV_NON_COMMA_DELIMITER_UNSUPPORTED".equals(f.code()));
        assertThatThrownBy(() -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, semiSpo2))
                .isInstanceOf(ApiExceptions.InvalidStreamException.class);

        // 4. ISO-8601 SpO2 CSV -> rejected by BOTH
        Path isoSpo2 = tempDir.resolve("spo2_iso.csv");
        Files.writeString(isoSpo2, "timestamp,spo2_pct\n2026-12-26T10:00:00Z,97\n2026-12-26T10:00:01Z,96\n");
        var rIso = inspector.inspectFile(isoSpo2);
        assertThat(rIso.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(rIso.findings()).anyMatch(f -> "CSV_NON_RELATIVE_TIMESTAMP_UNSUPPORTED".equals(f.code()));
        assertThatThrownBy(() -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, isoSpo2))
                .isInstanceOf(ApiExceptions.InvalidStreamException.class);

        // 5. Duplicate timestamp SpO2 CSV -> rejected by BOTH
        Path dupSpo2 = tempDir.resolve("spo2_dup.csv");
        Files.writeString(dupSpo2, "t_rel_s,spo2_pct\n0,97\n1,96\n1,95\n");
        var rDup = inspector.inspectFile(dupSpo2);
        assertThat(rDup.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(rDup.findings()).anyMatch(f -> "CSV_DUPLICATE_TIMESTAMPS_UNSUPPORTED".equals(f.code()));
        assertThatThrownBy(() -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, dupSpo2))
                .isInstanceOf(ApiExceptions.InvalidStreamException.class);

        // 6. Malformed row & non-numeric value SpO2 CSV -> rejected by BOTH
        Path badVal = tempDir.resolve("spo2_badval.csv");
        Files.writeString(badVal, "t_rel_s,spo2_pct\n0,97\n1,corrupt\n");
        var rBadVal = inspector.inspectFile(badVal);
        assertThat(rBadVal.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(rBadVal.findings()).anyMatch(f -> "CSV_NON_NUMERIC_MEASUREMENT".equals(f.code()));
        assertThatThrownBy(() -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, badVal))
                .isInstanceOf(ApiExceptions.InvalidStreamException.class);

        // 7. Reversed column order (SpO2 before timestamp) -> rejected by BOTH
        Path revCols = tempDir.resolve("spo2_rev.csv");
        Files.writeString(revCols, "spo2_pct,t_rel_s\n97,0\n96,1\n");
        var rRev = inspector.inspectFile(revCols);
        assertThat(rRev.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(rRev.findings()).anyMatch(f -> "CSV_TIMESTAMP_COLUMN_POSITION".equals(f.code()));
        assertThatThrownBy(() -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, revCols))
                .isInstanceOf(ApiExceptions.InvalidStreamException.class);

        // 8. Stored-only HR CSV with tab delimiter remains WARNING (readable, not consumed by P6B)
        Path hrTab = tempDir.resolve("hr_tab.tsv");
        Files.writeString(hrTab, "t_rel_s\thr_bpm\n0\t72\n1\t73\n");
        var rHr = inspector.inspectFile(hrTab);
        assertThat(rHr.suggestedStreamKind()).isEqualTo(DomainEnums.StreamKind.HR_1HZ_CSV);
        assertThat(rHr.validationStatus()).isEqualTo(DomainEnums.ValidationStatus.WARNING);
        assertThat(rHr.findings()).anyMatch(f -> "CSV_NON_COMMA_DELIMITER".equals(f.code()));

        // 9. Exact parity: "n/a" rejected by BOTH, >172799s rejected by BOTH, misplaced col 2 SpO2 rejected, quoted numerics accepted by BOTH
        Path naSlash = tempDir.resolve("spo2_naslash.csv");
        Files.writeString(naSlash, "t_rel_s,spo2_pct\n0,n/a\n1,96\n");
        assertThat(inspector.inspectFile(naSlash).validationStatus()).isEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThatThrownBy(() -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, naSlash))
                .isInstanceOf(ApiExceptions.InvalidStreamException.class);

        Path highTs = tempDir.resolve("spo2_high.csv");
        Files.writeString(highTs, "t_rel_s,spo2_pct\n0,97\n172800,96\n");
        assertThat(inspector.inspectFile(highTs).findings()).anyMatch(f -> "CSV_TIMESTAMP_OUT_OF_BOUNDS".equals(f.code()));
        assertThatThrownBy(() -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, highTs))
                .isInstanceOf(ApiExceptions.InvalidStreamException.class);

        Path extraCol = tempDir.resolve("spo2_extracol.csv");
        Files.writeString(extraCol, "t_rel_s,quality_flag,spo2_pct\n0,1,97\n1,1,96\n");
        assertThat(inspector.inspectFile(extraCol, DomainEnums.StreamKind.SPO2_1HZ_CSV, null, null).findings())
                .anyMatch(f -> "CSV_MEASUREMENT_COLUMN_POSITION".equals(f.code()));

        Path quoted = tempDir.resolve("spo2_quoted.csv");
        Files.writeString(quoted, "\"t_rel_s\",\"spo2_pct\"\n\"0\",\"97.2\"\n\"1\",\"96.0\"\n");
        assertThat(inspector.inspectFile(quoted).validationStatus()).isNotEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, quoted).csvRowCount()).isEqualTo(2L);

        // 10. Boundary [0, 100] accepted; <0 and >100 rejected independently by inspector AND StreamValidator
        Path boundary = tempDir.resolve("spo2_bounds.csv");
        Files.write(boundary, "\uFEFF\"t_rel_s\",\"spo2_pct\"\n\"0\",\"0\"\n\"1\",\"100\"\n\"2\",\"\"\n\"3\",\"nan\"\n\"4\",\"-\"\n\"5\",\"na\"\n\"6\",\"null\"\n\"7\",\"none\"\n".getBytes(StandardCharsets.UTF_8));
        assertThat(inspector.inspectFile(boundary).validationStatus()).isNotEqualTo(DomainEnums.ValidationStatus.ERROR);
        assertThat(validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, boundary).csvRowCount()).isEqualTo(8L);

        Path negSpo2 = tempDir.resolve("spo2_neg.csv");
        Files.writeString(negSpo2, "t_rel_s,spo2_pct\n0,-0.1\n1,97\n");
        assertThat(inspector.inspectFile(negSpo2).findings()).anyMatch(f -> "SPO2_OUT_OF_RANGE".equals(f.code()));
        assertThatThrownBy(() -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, negSpo2))
                .isInstanceOf(ApiExceptions.InvalidStreamException.class)
                .hasMessageContaining("[0, 100]");

        Path overSpo2 = tempDir.resolve("spo2_over.csv");
        Files.writeString(overSpo2, "t_rel_s,spo2_pct\n0,97\n1,100.1\n");
        assertThat(inspector.inspectFile(overSpo2).findings()).anyMatch(f -> "SPO2_OUT_OF_RANGE".equals(f.code()));
        assertThatThrownBy(() -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, overSpo2))
                .isInstanceOf(ApiExceptions.InvalidStreamException.class)
                .hasMessageContaining("[0, 100]");

        // 11. Empty header & quoted numeric header rejected by StreamValidator (and inspector when mapped to SpO2)
        Path emptyHdr = tempDir.resolve("spo2_emptyhdr.csv");
        Files.writeString(emptyHdr, "t_rel_s,spo2_pct,\"\"\n0,97,1\n");
        assertThat(inspector.inspectFile(emptyHdr, DomainEnums.StreamKind.SPO2_1HZ_CSV, null, null).findings())
                .anyMatch(f -> "CSV_EMPTY_HEADER_COLUMN".equals(f.code()));
        assertThatThrownBy(() -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, emptyHdr))
                .isInstanceOf(ApiExceptions.InvalidStreamException.class)
                .hasMessageContaining("empty column");

        Path numHdr = tempDir.resolve("spo2_numhdr.csv");
        Files.writeString(numHdr, "\"0\",\"spo2_pct\"\n\"1\",\"97\"\n");
        assertThat(inspector.inspectFile(numHdr, DomainEnums.StreamKind.SPO2_1HZ_CSV, null, null).findings())
                .anyMatch(f -> "CSV_MISSING_HEADER_UNSUPPORTED".equals(f.code()));
        assertThatThrownBy(() -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, numHdr))
                .isInstanceOf(ApiExceptions.InvalidStreamException.class)
                .hasMessageContaining("header");

        // 12. Invalid extra column rejected by both inspector AND StreamValidator; HR stored-only unaffected by [0,100]
        Path badExtra = tempDir.resolve("spo2_badextra.csv");
        Files.writeString(badExtra, "t_rel_s,spo2_pct,note\n0,97,ok\n1,96,1\n");
        assertThat(inspector.inspectFile(badExtra, DomainEnums.StreamKind.SPO2_1HZ_CSV, null, null).findings())
                .anyMatch(f -> "CSV_NON_NUMERIC_MEASUREMENT".equals(f.code()));
        assertThatThrownBy(() -> validator.inspectForFinalization(DomainEnums.StreamKind.SPO2_1HZ_CSV, badExtra))
                .isInstanceOf(ApiExceptions.InvalidStreamException.class);

        Path hr145 = tempDir.resolve("hr_145.csv");
        Files.writeString(hr145, "t_rel_s,hr_bpm\n0,145\n1,150\n");
        assertThat(validator.inspectForFinalization(DomainEnums.StreamKind.HR_1HZ_CSV, hr145).csvRowCount()).isEqualTo(2L);
    }

    @Test
    void studyReadinessAndInputContractReflectLiveRuntimeReadinessAndFailClosed() {
        ModelVersionRepository modelRepo = mock(ModelVersionRepository.class);
        ModelVersionEntity p6b = new ModelVersionEntity(
                StudyReadinessService.P6B_MODEL_TAG,
                "CausalCNN1D+DualPath",
                DomainEnums.CalibrationKind.platt,
                "a".repeat(64), "b".repeat(64), "manifest.json", true
        );
        when(modelRepo.findFirstByActiveForResearchTrueOrderByCreatedAtDesc()).thenReturn(Optional.of(p6b));

        ModelRuntimeReadinessService liveSvc = mock(ModelRuntimeReadinessService.class);
        StudyReadinessService svc = new StudyReadinessService(modelRepo, mapper);
        svc.setRuntimeReadinessService(liveSvc);

        // Live READY -> both input-contract & readiness report verified=true with live message
        when(liveSvc.evaluateReadiness()).thenReturn(new ModelRuntimeReadinessService.RuntimeReadinessResponse(
                true, DomainEnums.RuntimeReadinessStatus.READY,
                StudyReadinessService.P6B_MODEL_TAG, "a".repeat(64), "manifest.json",
                true, true, true, "Runtime bundle manifest and artifact SHA-256 digests verified."
        ));

        var liveContract = svc.getActiveInputContractWithLiveRuntime();
        assertThat(liveContract.runtimeBundleVerified()).isTrue();
        assertThat(liveContract.runtimeBundleNote()).contains("SHA-256 digests verified");

        UUID tenantId = UUID.randomUUID();
        PatientEntity patient = new PatientEntity("ADV_APSAA_8801", DomainEnums.CohortOrigin.APSAA_V2, tenantId);
        RecordingSessionEntity session = new RecordingSessionEntity(
                patient, "staff-1", DomainEnums.SyncContract.CONTRACT_A_RETROSPECTIVE, 1.0, 0.0, 60.0, tenantId);
        ReflectionTestUtils.setField(session, "sessionId", UUID.randomUUID());

        var baseReadiness = svc.evaluateReadiness(session, List.of(), List.of());
        assertThat(baseReadiness.runtimeBundleVerified()).isFalse(); // DB-only method stays pure
        var overlaid = svc.withLiveRuntime(baseReadiness);
        assertThat(overlaid.runtimeBundleVerified()).isTrue();
        assertThat(overlaid.runtimeBundleNote()).isEqualTo(liveContract.runtimeBundleNote());

        // Tag mismatch -> fail closed
        when(liveSvc.evaluateReadiness()).thenReturn(new ModelRuntimeReadinessService.RuntimeReadinessResponse(
                true, DomainEnums.RuntimeReadinessStatus.READY,
                "DIFFERENT_MODEL", "a".repeat(64), "manifest.json",
                true, true, true, "Other model"
        ));
        assertThat(svc.getActiveInputContractWithLiveRuntime().runtimeBundleVerified()).isFalse();
        assertThat(svc.withLiveRuntime(baseReadiness).runtimeBundleVerified()).isFalse();

        // Runtime probe exception -> fail closed
        when(liveSvc.evaluateReadiness()).thenThrow(new RuntimeException("FastAPI down"));
        assertThat(svc.getActiveInputContractWithLiveRuntime().runtimeBundleVerified()).isFalse();
        assertThat(svc.withLiveRuntime(baseReadiness).runtimeBundleVerified()).isFalse();
    }
}
