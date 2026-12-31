package dev.kansamu.engine.material;

/**
 * Process-local development diagnostics used by the bridge and its command.
 */
public final class MaterialCapabilityDiagnostics {
    private static final MaterialCapabilityRecorder RECORDER = new MaterialCapabilityRecorder();

    private MaterialCapabilityDiagnostics() {
    }

    public static MaterialCapabilityRecorder recorder() {
        return RECORDER;
    }

    public static void recordDraw(
            boolean shadow,
            MaterialCapabilityState state,
            MaterialReasonCode reason
    ) {
        RECORDER.recordDraw(
                MaterialPass.fromShadow(shadow),
                MaterialCapability.DRAW_FLAGS,
                state,
                reason
        );
    }

    public static void recordFailure(boolean shadow, MaterialReasonCode reason) {
        RECORDER.recordFailure(MaterialPass.fromShadow(shadow), reason);
    }

    public static String structuredSummary() {
        return RECORDER.structuredSummary();
    }

    public static void reset() {
        RECORDER.reset();
    }
}
