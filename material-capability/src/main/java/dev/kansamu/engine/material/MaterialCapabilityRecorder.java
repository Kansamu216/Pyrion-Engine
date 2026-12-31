package dev.kansamu.engine.material;

import java.util.EnumMap;
import java.util.Map;
import java.util.Objects;

/**
 * Render-thread friendly recorder for draw-level capability observations.
 *
 * <p>The recorder is synchronized so a diagnostic command can safely read a
 * snapshot while a development render is updating it. It intentionally stores
 * observations only. It does not decide whether a shader pack is compatible.</p>
 */
public final class MaterialCapabilityRecorder {
    private final EnumMap<MaterialPass, PassData> passes = new EnumMap<>(MaterialPass.class);
    private long totalDrawCount;
    private long totalFailureCount;

    public MaterialCapabilityRecorder() {
        for (MaterialPass pass : MaterialPass.values()) {
            passes.put(pass, new PassData());
        }
    }

    public synchronized void recordDraw(
            MaterialPass pass,
            MaterialCapability capability,
            MaterialCapabilityState state,
            MaterialReasonCode reason
    ) {
        Objects.requireNonNull(pass, "pass");
        Objects.requireNonNull(capability, "capability");
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(reason, "reason");

        PassData data = passes.get(pass);
        data.drawCount++;
        totalDrawCount++;
        data.capabilities.put(capability, new MaterialCapabilityStatus(state, reason));
        increment(data.reasonCounts, reason);
        data.lastReason = reason;
        if (state == MaterialCapabilityState.FAILED) {
            data.failedDrawCount++;
            totalFailureCount++;
        }
    }

    public synchronized void recordFailure(MaterialPass pass, MaterialReasonCode reason) {
        Objects.requireNonNull(pass, "pass");
        Objects.requireNonNull(reason, "reason");
        if (reason == MaterialReasonCode.NONE) {
            throw new IllegalArgumentException("A failure must have a reason code");
        }

        PassData data = passes.get(pass);
        data.failedDrawCount++;
        totalFailureCount++;
        data.lastReason = reason;
        increment(data.reasonCounts, reason);
        data.capabilities.put(
                MaterialCapability.DRAW_FLAGS,
                new MaterialCapabilityStatus(MaterialCapabilityState.FAILED, reason)
        );
    }

    public synchronized MaterialCapabilityStatus status(MaterialPass pass, MaterialCapability capability) {
        Objects.requireNonNull(pass, "pass");
        Objects.requireNonNull(capability, "capability");
        return passes.get(pass).capabilities.getOrDefault(capability, MaterialCapabilityStatus.absent());
    }

    public synchronized MaterialCapabilitySnapshot snapshot() {
        EnumMap<MaterialPass, MaterialPassSnapshot> passSnapshots = new EnumMap<>(MaterialPass.class);
        for (Map.Entry<MaterialPass, PassData> entry : passes.entrySet()) {
            PassData data = entry.getValue();
            passSnapshots.put(entry.getKey(), new MaterialPassSnapshot(
                    data.drawCount,
                    data.failedDrawCount,
                    data.lastReason,
                    data.capabilities,
                    data.reasonCounts
            ));
        }
        return new MaterialCapabilitySnapshot(totalDrawCount, totalFailureCount, passSnapshots);
    }

    public synchronized String structuredSummary() {
        StringBuilder out = new StringBuilder(256);
        out.append("{\"materialCapability\":{")
                .append("\"draws\":").append(totalDrawCount)
                .append(",\"failures\":").append(totalFailureCount);
        for (MaterialPass pass : MaterialPass.values()) {
            PassData data = passes.get(pass);
            out.append(",\"").append(pass.name().toLowerCase()).append("\":{")
                    .append("\"draws\":").append(data.drawCount)
                    .append(",\"failures\":").append(data.failedDrawCount)
                    .append(",\"lastReason\":\"").append(data.lastReason.name()).append("\"")
                    .append(",\"capabilities\":{");
            boolean firstCapability = true;
            for (MaterialCapability capability : MaterialCapability.values()) {
                if (!firstCapability) {
                    out.append(',');
                }
                firstCapability = false;
                MaterialCapabilityStatus status = data.capabilities.getOrDefault(
                        capability, MaterialCapabilityStatus.absent());
                out.append("\"").append(capability.name()).append("\":{\"state\":\"")
                        .append(status.state().name()).append("\",\"reason\":\"")
                        .append(status.reason().name()).append("\"}");
            }
            out.append("},\"reasons\":{");
            boolean firstReason = true;
            for (Map.Entry<MaterialReasonCode, Long> reason : data.reasonCounts.entrySet()) {
                if (!firstReason) {
                    out.append(',');
                }
                firstReason = false;
                out.append("\"").append(reason.getKey().name()).append("\":").append(reason.getValue());
            }
            out.append("}}");
        }
        return out.append("}}").toString();
    }

    public synchronized void reset() {
        totalDrawCount = 0;
        totalFailureCount = 0;
        for (PassData data : passes.values()) {
            data.drawCount = 0;
            data.failedDrawCount = 0;
            data.lastReason = MaterialReasonCode.NONE;
            data.capabilities.clear();
            data.reasonCounts.clear();
        }
    }

    private static void increment(EnumMap<MaterialReasonCode, Long> counts, MaterialReasonCode reason) {
        counts.merge(reason, 1L, Long::sum);
    }

    private static final class PassData {
        private long drawCount;
        private long failedDrawCount;
        private MaterialReasonCode lastReason = MaterialReasonCode.NONE;
        private final EnumMap<MaterialCapability, MaterialCapabilityStatus> capabilities =
                new EnumMap<>(MaterialCapability.class);
        private final EnumMap<MaterialReasonCode, Long> reasonCounts =
                new EnumMap<>(MaterialReasonCode.class);
    }
}
