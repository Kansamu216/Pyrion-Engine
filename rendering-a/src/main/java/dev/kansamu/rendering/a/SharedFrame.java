package dev.kansamu.rendering.a;

/**
 * Immutable data shared by all passes in one frame. Pass-specific matrices and
 * bindings remain outside this object so shadow rendering cannot accidentally
 * reuse the main-pass GL state.
 */
public record SharedFrame(
        long frameId,
        double cameraX,
        double cameraY,
        double cameraZ,
        float partialTick,
        long lightRevision,
        long instanceMirrorRevision,
        long poseRevision
) {
    public SharedFrame {
        if (frameId < 0 || !Float.isFinite(partialTick) || partialTick < 0 || partialTick > 1
                || lightRevision < 0 || instanceMirrorRevision < 0 || poseRevision < 0) {
            throw new IllegalArgumentException("invalid shared frame");
        }
    }
}
