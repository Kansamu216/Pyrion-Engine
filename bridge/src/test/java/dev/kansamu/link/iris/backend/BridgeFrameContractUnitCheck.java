package dev.kansamu.link.iris.backend;

import dev.kansamu.rendering.a.PassKind;

import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.util.concurrent.atomic.AtomicInteger;

/** CPU-only checks for independent pose revisions and legacy fallback behavior. */
public final class BridgeFrameContractUnitCheck {
    public static void main(String[] args) {
        sourceControlsPoseRevision();
        legacyFallbackRemainsAvailable();
        invalidSourceRevisionFailsSafely();
        readsPoseSourceOnceWhenOpeningFrame();
        shadowPreparationKeepsMainBoundary();
        sourceChangeIsDeferredUntilFrameEnds();
        mainBoundaryRecoversAfterAbandonedFrame();
        BridgeFrameContract.setPoseRevisionSource(null);
        System.out.println("BridgeFrameContract passed: independent pose source and fallback");
    }

    private static void sourceControlsPoseRevision() {
        long[] sourceRevision = {17};
        BridgeFrameContract.setPoseRevisionSource(() -> sourceRevision[0]);
        require(BridgeFrameContract.poseRevision() == 17, "source revision must be sampled");

        BridgeFrameContract.noteInstanceMirrorWrite();
        require(BridgeFrameContract.poseRevision() == 17,
                "instance writes must not advance a supplied pose source");

        sourceRevision[0] = 18;
        require(BridgeFrameContract.poseRevision() == 18,
                "a real source update must become the bridge revision");
    }

    private static void legacyFallbackRemainsAvailable() {
        BridgeFrameContract.setPoseRevisionSource(null);
        long before = BridgeFrameContract.poseRevision();
        BridgeFrameContract.noteInstanceMirrorWrite();
        require(BridgeFrameContract.poseRevision() == before + 1,
                "missing pose source must retain the legacy fallback");
    }

    private static void invalidSourceRevisionFailsSafely() {
        boolean failed = false;
        try {
            BridgeFrameContract.setPoseRevisionSource(() -> -1);
        } catch (IllegalStateException expected) {
            failed = true;
        }
        require(failed, "negative source revisions must be rejected");
        BridgeFrameContract.setPoseRevisionSource(null);
    }

    private static void mainBoundaryRecoversAfterAbandonedFrame() {
        BridgeFrameContract.setPoseRevisionSource(() -> 53);
        setPrepared(1.0, 2.0, 3.0, 0.25f);
        BridgeFrameContract.read(PassKind.MAIN);

        BridgeFrameContract.prepareMainBoundaryForTest(41.0, 42.0, 43.0, 0.75f);
        BridgeFrameContract.read(PassKind.MAIN);
        SharedFrameView frame = activeFrame();
        require(frame.cameraX == 41.0 && frame.cameraY == 42.0 && frame.cameraZ == 43.0
                        && frame.partialTick == 0.75f,
                "a new main boundary must discard an abandoned active frame");
        BridgeFrameContract.finishFrame();
        BridgeFrameContract.setPoseRevisionSource(null);
    }

    private static void readsPoseSourceOnceWhenOpeningFrame() {
        AtomicInteger reads = new AtomicInteger();
        BridgeFrameContract.setPoseRevisionSource(() -> {
            reads.incrementAndGet();
            return 23;
        });
        setPrepared(0.0, 0.0, 0.0, 0.5f);

        reads.set(0);
        BridgeFrameContract.read(PassKind.MAIN);
        require(reads.get() == 1,
                "opening a frame must sample the pose source once after preparation");
        BridgeFrameContract.finishFrame();
        BridgeFrameContract.setPoseRevisionSource(null);
    }

    private static void shadowPreparationKeepsMainBoundary() {
        setPrepared(11.0, 12.0, 13.0, 0.25f);
        BridgeFrameContract.prepareShadowSnapshotForTest(21.0, 22.0, 23.0, 0.75f);
        BridgeFrameContract.read(PassKind.MAIN);
        SharedFrameView frame = activeFrame();
        require(frame.cameraX == 11.0 && frame.cameraY == 12.0 && frame.cameraZ == 13.0
                        && frame.partialTick == 0.25f,
                "shadow preparation must not replace an already prepared main boundary");
        BridgeFrameContract.finishFrame();
    }

    private static void sourceChangeIsDeferredUntilFrameEnds() {
        BridgeFrameContract.setPoseRevisionSource(() -> 31);
        setPrepared(0.0, 0.0, 0.0, 0.5f);
        BridgeFrameContract.read(PassKind.MAIN);

        BridgeFrameContract.setPoseRevisionSource(() -> 47);
        require(BridgeFrameContract.poseRevision() == 31,
                "an active frame must retain its original pose source");

        BridgeFrameContract.finishFrame();
        require(BridgeFrameContract.poseRevision() == 47,
                "a deferred pose source must become active after the frame ends");
        BridgeFrameContract.setPoseRevisionSource(null);
    }

    private static void setPrepared(double x, double y, double z, float partialTick) {
        try {
            Field prepared = BridgeFrameContract.class.getDeclaredField("prepared");
            prepared.setAccessible(true);
            Class<?> type = Class.forName(
                    "dev.kansamu.link.iris.backend.BridgeFrameContract$Prepared");
            Constructor<?> constructor = type.getDeclaredConstructor(
                    double.class, double.class, double.class, float.class);
            constructor.setAccessible(true);
            prepared.set(null, constructor.newInstance(x, y, z, partialTick));
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("unable to prepare a CPU-only active frame", exception);
        }
    }

    private static SharedFrameView activeFrame() {
        try {
            Field active = BridgeFrameContract.class.getDeclaredField("active");
            active.setAccessible(true);
            Object value = active.get(null);
            Field frame = value.getClass().getDeclaredField("frame");
            frame.setAccessible(true);
            Object shared = frame.get(value);
            Class<?> type = shared.getClass();
            return new SharedFrameView(
                    (double) type.getMethod("cameraX").invoke(shared),
                    (double) type.getMethod("cameraY").invoke(shared),
                    (double) type.getMethod("cameraZ").invoke(shared),
                    (float) type.getMethod("partialTick").invoke(shared)
            );
        } catch (ReflectiveOperationException exception) {
            throw new AssertionError("unable to inspect the active CPU-only frame", exception);
        }
    }

    private record SharedFrameView(double cameraX, double cameraY, double cameraZ, float partialTick) {
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
