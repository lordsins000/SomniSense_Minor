package com.somnisense.advanced.storage;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.somnisense.advanced.config.AppProperties;
import com.somnisense.advanced.web.ApiExceptions;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class AtomicFilesystemPromotionTest {

    @TempDir Path root;

    private AppProperties props() {
        return new AppProperties(new AppProperties.StorageProperties(root.toString(), 8_000_000, 8_000_000), null, null, null);
    }

    private static String sha(byte[] bytes) throws Exception {
        return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
    }

    private static String key(String suffix) {
        return "sessions/" + UUID.randomUUID() + "/runs/" + suffix;
    }

    private BlobStoragePort.StagedBlob staged(LocalFilesystemBlobStorageAdapter storage, byte[] bytes) {
        return storage.stageValidatedStream(new ByteArrayInputStream(bytes), 8_000_000, ignored -> 4000);
    }

    @Test
    void promotesWithAtomicMoveAndRemovesVerifiedStagingKey() throws Exception {
        var storage = new LocalFilesystemBlobStorageAdapter(props());
        byte[] bytes = "atomic-payload".getBytes(StandardCharsets.UTF_8);
        String stage = key("attempts/attempt.npz");
        String canonical = key("canonical.npz");
        storage.commitStagedBlob(staged(storage, bytes), stage);

        storage.promoteVerifiedBlob(stage, canonical, sha(bytes));

        assertThat(storage.exists(stage)).isFalse();
        assertThat(Files.readAllBytes(storage.resolveSafeContainedPath(canonical))).containsExactly(bytes);
    }

    @Test
    void unsupportedAtomicReplacementPreservesStagingAndExistingCanonical() throws Exception {
        var storage = new LocalFilesystemBlobStorageAdapter(props());
        byte[] oldBytes = "old-canonical".getBytes(StandardCharsets.UTF_8);
        byte[] newBytes = "new-verified-staging".getBytes(StandardCharsets.UTF_8);
        String stage = key("attempts/attempt.npz");
        String canonical = key("canonical.npz");
        storage.commitStagedBlob(staged(storage, oldBytes), canonical);
        storage.commitStagedBlob(staged(storage, newBytes), stage);
        var failing = new LocalFilesystemBlobStorageAdapter(props(), (source, target, options) -> {
            throw new AtomicMoveNotSupportedException(source.toString(), target.toString(), "injected unsupported atomic replacement");
        });

        assertThatThrownBy(() -> failing.promoteVerifiedBlob(stage, canonical, sha(newBytes)))
                .isInstanceOf(ApiExceptions.StorageFailureException.class);

        assertThat(Files.readAllBytes(storage.resolveSafeContainedPath(canonical))).containsExactly(oldBytes);
        assertThat(Files.readAllBytes(storage.resolveSafeContainedPath(stage))).containsExactly(newBytes);
        assertThat(storage.verifySha256(stage, sha(newBytes))).isTrue();
    }

    /** Exercises the @TempDir filesystem provider only; this is not a provider-independent guarantee. */
    @Test
    void concurrentReadersSeeOnlyWholeOldOrNewCanonicalPayload() throws Exception {
        byte[] oldBytes = new byte[1_000_000];
        byte[] newBytes = new byte[1_000_000];
        java.util.Arrays.fill(oldBytes, (byte) 'A');
        java.util.Arrays.fill(newBytes, (byte) 'B');
        var setup = new LocalFilesystemBlobStorageAdapter(props());
        String stage = key("attempts/large.npz");
        String canonical = key("large-canonical.npz");
        setup.commitStagedBlob(staged(setup, oldBytes), canonical);
        setup.commitStagedBlob(staged(setup, newBytes), stage);

        CountDownLatch moveEntered = new CountDownLatch(1);
        CountDownLatch permitMove = new CountDownLatch(1);
        CountDownLatch readerSampledWhileMoveHeld = new CountDownLatch(1);
        AtomicBoolean promotionFinished = new AtomicBoolean(false);
        java.util.concurrent.atomic.AtomicReference<byte[]> heldMoveObservation = new java.util.concurrent.atomic.AtomicReference<>();
        var promoting = new LocalFilesystemBlobStorageAdapter(props(), (source, target, options) -> {
            moveEntered.countDown();
            try {
                if (!permitMove.await(10, TimeUnit.SECONDS)) throw new java.io.IOException("test move timed out");
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                throw new java.io.IOException("test move interrupted", ex);
            }
            return Files.move(source, target, options);
        });
        ExecutorService executor = Executors.newFixedThreadPool(2);
        try {
            Future<?> promotion = executor.submit(() -> {
                try {
                    promoting.promoteVerifiedBlob(stage, canonical, sha(newBytes));
                    return null;
                } finally {
                    promotionFinished.set(true);
                }
            });
            assertThat(moveEntered.await(10, TimeUnit.SECONDS)).isTrue();
            Future<byte[]> reader = executor.submit(() -> {
                byte[] held = Files.readAllBytes(setup.resolveSafeContainedPath(canonical));
                heldMoveObservation.set(held);
                readerSampledWhileMoveHeld.countDown();
                while (!promotionFinished.get()) {
                    byte[] current = Files.readAllBytes(setup.resolveSafeContainedPath(canonical));
                    if (!java.util.Arrays.equals(current, oldBytes) && !java.util.Arrays.equals(current, newBytes)) {
                        throw new AssertionError("Reader observed missing or partial canonical bytes");
                    }
                }
                return held;
            });
            assertThat(readerSampledWhileMoveHeld.await(10, TimeUnit.SECONDS)).isTrue();
            assertThat(permitMove.getCount()).isEqualTo(1);
            assertThat(heldMoveObservation.get()).containsExactly(oldBytes);
            assertThat(Files.readAllBytes(setup.resolveSafeContainedPath(canonical))).containsExactly(oldBytes);

            permitMove.countDown();
            promotion.get(10, TimeUnit.SECONDS);
            assertThat(reader.get(10, TimeUnit.SECONDS)).containsExactly(oldBytes);
            assertThat(Files.readAllBytes(setup.resolveSafeContainedPath(canonical))).containsExactly(newBytes);
        } finally {
            permitMove.countDown();
            executor.shutdown();
            if (!executor.awaitTermination(10, TimeUnit.SECONDS)) {
                executor.shutdownNow();
                assertThat(executor.awaitTermination(10, TimeUnit.SECONDS)).isTrue();
            }
        }
    }

    @Test
    void transientReplacementContentionRetriesAtomicallyAndExhaustionFailsClosed() throws Exception {
        var setup = new LocalFilesystemBlobStorageAdapter(props());
        byte[] oldBytes = "old-canonical-ntfs".getBytes(StandardCharsets.UTF_8);
        byte[] newBytes = "new-staged-ntfs".getBytes(StandardCharsets.UTF_8);
        String stage = key("attempts/ntfs-retry.npz");
        String canonical = key("ntfs-canonical.npz");
        setup.commitStagedBlob(staged(setup, oldBytes), canonical);
        setup.commitStagedBlob(staged(setup, newBytes), stage);

        java.util.concurrent.atomic.AtomicInteger transientAttempts = new java.util.concurrent.atomic.AtomicInteger();
        var transientContentionAdapter = new LocalFilesystemBlobStorageAdapter(props(), (source, target, options) -> {
            assertThat(java.util.Arrays.asList(options))
                    .containsExactlyInAnyOrder(
                            java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                            java.nio.file.StandardCopyOption.ATOMIC_MOVE
                    );
            if (transientAttempts.incrementAndGet() <= 3) {
                throw new java.nio.file.AccessDeniedException(source.toString(), target.toString(), "simulated NTFS sharing lock");
            }
            return Files.move(source, target, options);
        });
        transientContentionAdapter.promoteVerifiedBlob(stage, canonical, sha(newBytes));
        assertThat(transientAttempts.get()).isEqualTo(4);
        assertThat(Files.readAllBytes(setup.resolveSafeContainedPath(canonical))).containsExactly(newBytes);

        byte[] thirdBytes = "third-staged-ntfs".getBytes(StandardCharsets.UTF_8);
        String stage2 = key("attempts/ntfs-exhaust.npz");
        setup.commitStagedBlob(staged(setup, thirdBytes), stage2);
        java.util.concurrent.atomic.AtomicInteger exhaustedAttempts = new java.util.concurrent.atomic.AtomicInteger();
        var exhaustedAdapter = new LocalFilesystemBlobStorageAdapter(props(), (source, target, options) -> {
            exhaustedAttempts.incrementAndGet();
            throw new java.nio.file.AccessDeniedException(source.toString(), target.toString(), "persistent NTFS sharing lock");
        });
        assertThatThrownBy(() -> exhaustedAdapter.promoteVerifiedBlob(stage2, canonical, sha(thirdBytes)))
                .isInstanceOf(ApiExceptions.StorageFailureException.class);
        assertThat(exhaustedAttempts.get()).isEqualTo(24);
        assertThat(Files.readAllBytes(setup.resolveSafeContainedPath(canonical))).containsExactly(newBytes);
        assertThat(Files.readAllBytes(setup.resolveSafeContainedPath(stage2))).containsExactly(thirdBytes);
    }

    @Test
    void storageFailurePreservesOriginalIoCauseAndDoesNotLeakThroughHttpHandler() throws Exception {
        var setup = new LocalFilesystemBlobStorageAdapter(props());
        byte[] payload = "cause-chain-payload".getBytes(StandardCharsets.UTF_8);
        String digest = sha(payload);

        // 1. promoteVerifiedBlob preserves AtomicMoveNotSupportedException
        String stage1 = key("attempts/cause-atomic.npz");
        String canonical1 = key("cause-atomic.npz");
        setup.commitStagedBlob(staged(setup, payload), stage1);
        var atomicEx = new AtomicMoveNotSupportedException("C:\\secret\\src.npz", "C:\\secret\\dst.npz", "secret-atomic-detail");
        var atomicAdapter = new LocalFilesystemBlobStorageAdapter(props(), (s, t, o) -> { throw atomicEx; });
        assertThatThrownBy(() -> atomicAdapter.promoteVerifiedBlob(stage1, canonical1, digest))
                .isInstanceOf(ApiExceptions.StorageFailureException.class)
                .hasMessage("Failed to promote verified artifact into canonical location.")
                .hasCauseReference(atomicEx);

        // 2. promoteVerifiedBlob preserves FileSystemException (exact class)
        String stage2 = key("attempts/cause-fs.npz");
        String canonical2 = key("cause-fs.npz");
        setup.commitStagedBlob(staged(setup, payload), stage2);
        var fsEx = new java.nio.file.FileSystemException("C:\\secret\\src.npz", "C:\\secret\\dst.npz", "secret-sharing-detail");
        var fsAdapter = new LocalFilesystemBlobStorageAdapter(props(), (s, t, o) -> { throw fsEx; });
        assertThatThrownBy(() -> fsAdapter.promoteVerifiedBlob(stage2, canonical2, digest))
                .isInstanceOf(ApiExceptions.StorageFailureException.class)
                .hasMessage("Failed to promote verified artifact into canonical location.")
                .hasCauseReference(fsEx);

        // 3. promoteVerifiedBlob preserves AccessDeniedException (with existing canonical target -> exhausted retries)
        setup.commitStagedBlob(staged(setup, payload), canonical2);
        var accessEx = new java.nio.file.AccessDeniedException("C:\\secret\\patient.wav", "C:\\secret\\canonical.npz", "secret-acl-detail");
        var accessAdapter = new LocalFilesystemBlobStorageAdapter(props(), (s, t, o) -> { throw accessEx; });
        Throwable promotedErr = org.assertj.core.api.Assertions.catchThrowable(
                () -> accessAdapter.promoteVerifiedBlob(stage2, canonical2, digest));
        assertThat(promotedErr)
                .isInstanceOf(ApiExceptions.StorageFailureException.class)
                .hasMessage("Failed to promote verified artifact into canonical location.")
                .hasCauseReference(accessEx);

        // 4. commitStagedBlob preserves AccessDeniedException
        var commitAccessEx = new java.nio.file.AccessDeniedException("C:\\secret\\ingest.tmp", "C:\\secret\\asset.wav", "secret-commit-acl");
        var commitAdapter = new LocalFilesystemBlobStorageAdapter(props(), (s, t, o) -> { throw commitAccessEx; });
        BlobStoragePort.StagedBlob stagedBlob = staged(setup, payload);
        try {
            assertThatThrownBy(() -> commitAdapter.commitStagedBlob(stagedBlob, key("commit-cause.npz")))
                    .isInstanceOf(ApiExceptions.StorageFailureException.class)
                    .hasMessage("Failed to commit validated stream asset.")
                    .hasCauseReference(commitAccessEx);
        } finally {
            setup.discardStagedBlob(stagedBlob);
        }

        // 5. GlobalExceptionHandler does not expose cause, OS details, filesystem paths, or stack traces
        var handler = new com.somnisense.advanced.web.GlobalExceptionHandler();
        var req = new org.springframework.mock.web.MockHttpServletRequest("POST", "/api/v1/sessions/test/runs");
        var pd = handler.handleApiProblem((ApiExceptions.ApiProblemException) promotedErr, req);
        assertThat(pd.getStatus()).isEqualTo(500);
        assertThat(pd.getTitle()).isEqualTo("STORAGE_IO_ERROR");
        assertThat(pd.getProperties()).containsEntry("errorCode", "STORAGE_IO_ERROR");
        assertThat(pd.getDetail()).isEqualTo("Failed to promote verified artifact into canonical location.");
        String serialized = pd.toString();
        assertThat(serialized)
                .doesNotContain("secret")
                .doesNotContain("patient.wav")
                .doesNotContain("AccessDeniedException")
                .doesNotContain("C:\\");
    }
}
