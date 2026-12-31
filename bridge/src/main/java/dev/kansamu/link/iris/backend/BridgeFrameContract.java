package dev.kansamu.link.iris.backend;

import dev.kansamu.rendering.a.FrameLifecycle;
import dev.kansamu.rendering.a.PassKind;
import dev.kansamu.rendering.a.SharedFrame;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;

/**
 * Render-thread bridge for the CPU-only shared-frame contract.
 *
 * <p>This wrapper records the frame metadata used by both Iris passes. It does
 * not inspect or validate OpenGL state.</p>
 */
public final class BridgeFrameContract {
    private static long nextFrameId;
    private static long instanceRevision;
    private static long poseRevision;
    private static long lightRevision;
    private static PoseRevisionSource poseRevisionSource;
    private static PoseRevisionSource pendingPoseRevisionSource;
    private static boolean poseRevisionSourceChangePending;
    private static Prepared prepared;
    private static Active active;

    private BridgeFrameContract() {
    }

    public static void prepareShadow(Camera camera, float partialTick) {
        if (active == null && prepared == null) {
            syncPoseRevision();
            prepareShadowSnapshot(Prepared.from(camera, partialTick));
        }
    }

    public static void prepareMain(Camera camera, float partialTick) {
        resetAtMainBoundary();
        syncPoseRevision();
        prepared = Prepared.from(camera, partialTick);
    }

    /**
     * Installs the source for real pose revisions. Passing {@code null} removes
     * the source and restores the legacy instance-write fallback.
     *
     * <p>If a host changes the source during an active frame, the new source is
     * applied after that frame ends. The active frame keeps its original source.
     * A source is sampled again at every frame boundary and pass read so a real
     * pose update invalidates an already-open shared frame.</p>
     */
    public static void setPoseRevisionSource(PoseRevisionSource source) {
        if (active != null) {
            pendingPoseRevisionSource = source;
            poseRevisionSourceChangePending = true;
            return;
        }
        installPoseRevisionSource(source);
    }

    /**
     * Returns the current pose revision after sampling the installed source.
     * This is intended for bridge diagnostics and CPU-only contract checks.
     */
    public static long poseRevision() {
        syncPoseRevision();
        return poseRevision;
    }

    /**
     * Records an instance mirror write. With a pose source installed, the
     * instance write does not imply a pose update.
     */
    public static void noteInstanceMirrorWrite() {
        instanceRevision++;
        if (poseRevisionSource == null) {
            poseRevision++;
        } else {
            syncPoseRevision();
        }
    }

    public static void noteLightWrite() {
        lightRevision++;
    }

    public static FrameLifecycle.PassRead read(PassKind pass) {
        syncPoseRevision();
        if (active == null) {
            active = open(pass);
        }
        if (active.instanceRevision != instanceRevision
                || active.poseRevision != poseRevision
                || active.lightRevision != lightRevision) {
            throw new IllegalStateException("shared frame revisions changed during rendering");
        }
        return active.read(pass);
    }

    public static void finishFrame() {
        try {
            if (active != null && active.mainRead) {
                active.lifecycle.endFrame();
            }
        } finally {
            active = null;
            prepared = null;
            applyPendingPoseRevisionSource();
        }
    }

    private static Active open(PassKind firstPass) {
        if (prepared == null) {
            throw new IllegalStateException("shared frame was not prepared at the client render boundary");
        }
        var frame = new SharedFrame(
                ++nextFrameId,
                prepared.cameraX,
                prepared.cameraY,
                prepared.cameraZ,
                prepared.partialTick,
                lightRevision,
                instanceRevision,
                poseRevision
        );
        var lifecycle = firstPass == PassKind.MAIN
                ? FrameLifecycle.openMain(frame)
                : FrameLifecycle.open(frame);
        return new Active(frame, lifecycle, lightRevision, instanceRevision, poseRevision);
    }

    private static void syncPoseRevision() {
        if (poseRevisionSource == null) {
            return;
        }
        poseRevision = readPoseRevision(poseRevisionSource);
    }

    private static void installPoseRevisionSource(PoseRevisionSource source) {
        if (source == null) {
            poseRevisionSource = null;
            return;
        }
        poseRevision = readPoseRevision(source);
        poseRevisionSource = source;
    }

    private static void prepareShadowSnapshot(Prepared next) {
        if (active == null && prepared == null) {
            prepared = next;
        }
    }

    static void prepareMainBoundaryForTest(double cameraX, double cameraY, double cameraZ,
                                           float partialTick) {
        resetAtMainBoundary();
        syncPoseRevision();
        prepared = new Prepared(cameraX, cameraY, cameraZ, partialTick);
    }

    static void prepareShadowSnapshotForTest(double cameraX, double cameraY, double cameraZ,
                                             float partialTick) {
        prepareShadowSnapshot(new Prepared(cameraX, cameraY, cameraZ, partialTick));
    }

    private static void resetAtMainBoundary() {
        active = null;
        prepared = null;
        applyPendingPoseRevisionSource();
    }

    private static void applyPendingPoseRevisionSource() {
        if (!poseRevisionSourceChangePending) {
            return;
        }
        PoseRevisionSource source = pendingPoseRevisionSource;
        pendingPoseRevisionSource = null;
        poseRevisionSourceChangePending = false;
        installPoseRevisionSource(source);
    }

    private static long readPoseRevision(PoseRevisionSource source) {
        long current = source.revision();
        if (current < 0) {
            throw new IllegalStateException("pose revision source returned a negative revision");
        }
        return current;
    }

    private record Prepared(double cameraX, double cameraY, double cameraZ, float partialTick) {
        private static Prepared from(Camera camera, float partialTick) {
            Vec3 position = camera.getPosition();
            return new Prepared(position.x, position.y, position.z, partialTick);
        }
    }

    private static final class Active {
        private final SharedFrame frame;
        private final FrameLifecycle lifecycle;
        private final long lightRevision;
        private final long instanceRevision;
        private final long poseRevision;
        private boolean mainRead;

        private Active(SharedFrame frame, FrameLifecycle lifecycle,
                       long lightRevision, long instanceRevision, long poseRevision) {
            this.frame = frame;
            this.lifecycle = lifecycle;
            this.lightRevision = lightRevision;
            this.instanceRevision = instanceRevision;
            this.poseRevision = poseRevision;
            this.mainRead = false;
        }

        private FrameLifecycle.PassRead read(PassKind pass) {
            var read = lifecycle.read(pass);
            if (pass == PassKind.MAIN) {
                mainRead = true;
            }
            read.verifyFor(frame);
            return read;
        }
    }
}
