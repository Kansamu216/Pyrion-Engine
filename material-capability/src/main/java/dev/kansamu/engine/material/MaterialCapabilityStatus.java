package dev.kansamu.engine.material;

import java.util.Objects;

public record MaterialCapabilityStatus(
        MaterialCapabilityState state,
        MaterialReasonCode reason
) {
    public MaterialCapabilityStatus {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(reason, "reason");
    }

    public static MaterialCapabilityStatus absent() {
        return new MaterialCapabilityStatus(MaterialCapabilityState.ABSENT, MaterialReasonCode.NONE);
    }
}
