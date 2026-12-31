package dev.kansamu.engine.material;

import java.util.Map;

public record MaterialPassSnapshot(
        long drawCount,
        long failedDrawCount,
        MaterialReasonCode lastReason,
        Map<MaterialCapability, MaterialCapabilityStatus> capabilities,
        Map<MaterialReasonCode, Long> reasonCounts
) {
    public MaterialPassSnapshot {
        capabilities = Map.copyOf(capabilities);
        reasonCounts = Map.copyOf(reasonCounts);
    }
}
