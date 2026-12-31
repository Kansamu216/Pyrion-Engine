package dev.kansamu.rendering.a;

import java.util.Arrays;

public final class PassBinding {
    private final SharedFrame frame;
    private final PassKind pass;
    private final int programId;
    private final int framebufferId;
    private final float[] view;
    private final float[] projection;
    private final FrameLifecycle lifecycle;

    public PassBinding(SharedFrame frame, PassKind pass, int programId, int framebufferId,
                       float[] view, float[] projection) {
        this(frame, pass, programId, framebufferId, view, projection, null);
    }

    PassBinding(SharedFrame frame, PassKind pass, int programId, int framebufferId,
                float[] view, float[] projection, FrameLifecycle lifecycle) {
        if (view.length != 16 || projection.length != 16) {
            throw new IllegalArgumentException("4x4 matrices required");
        }
        this.frame = frame;
        this.pass = pass;
        this.programId = programId;
        this.framebufferId = framebufferId;
        this.view = view.clone();
        this.projection = projection.clone();
        this.lifecycle = lifecycle;
    }

    public SharedFrame frame() {
        return frame;
    }

    public PassKind pass() {
        return pass;
    }

    public int programId() {
        return programId;
    }

    public int framebufferId() {
        return framebufferId;
    }

    public long instanceMirrorRevision() {
        return frame.instanceMirrorRevision();
    }

    public long poseRevision() {
        return frame.poseRevision();
    }

    public float[] view() {
        return view.clone();
    }

    public float[] projection() {
        return projection.clone();
    }

    public void verifyFor(SharedFrame expected) {
        if (lifecycle != null) {
            lifecycle.verifyActive(expected);
        }
        if (frame != expected || frame.frameId() != expected.frameId()
                || frame.lightRevision() != expected.lightRevision()
                || frame.instanceMirrorRevision() != expected.instanceMirrorRevision()
                || frame.poseRevision() != expected.poseRevision()) {
            throw new IllegalStateException("pass is using a stale frame snapshot");
        }
    }

    void verifyRead(FrameLifecycle.PassRead read) {
        if (lifecycle != read.lifecycle() || frame != read.frame() || pass != read.pass()) {
            throw new IllegalStateException("pass binding does not match the frame read");
        }
        read.verifyFor(frame);
    }

    public boolean hasIndependentGlStateFrom(PassBinding other) {
        return programId != other.programId || framebufferId != other.framebufferId
                || !Arrays.equals(view, other.view) || !Arrays.equals(projection, other.projection);
    }
}
