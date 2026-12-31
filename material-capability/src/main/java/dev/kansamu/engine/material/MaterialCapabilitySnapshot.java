package dev.kansamu.engine.material;

import java.util.Map;

public record MaterialCapabilitySnapshot(
        long totalDrawCount,
        long totalFailureCount,
        Map<MaterialPass, MaterialPassSnapshot> passes
) {
    public MaterialCapabilitySnapshot {
        passes = Map.copyOf(passes);
    }
}
