package dev.kansamu.rendering.a;

import java.util.List;

public record PassPlan(
        PassKind pass,
        BackendMode backend,
        boolean usesOit,
        boolean backToFrontSorted,
        List<DrawItem> items
) {
    public PassPlan {
        items = List.copyOf(items);
    }
}
