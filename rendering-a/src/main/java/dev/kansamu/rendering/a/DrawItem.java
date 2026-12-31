package dev.kansamu.rendering.a;

public record DrawItem(
        String id,
        RenderSource source,
        String material,
        TransparencyMode transparency,
        double cameraDepth,
        long stableOrder,
        boolean castsShadow,
        boolean instanceDataReady
) {
    public DrawItem {
        if (id == null || material == null || cameraDepth < 0 || stableOrder < 0) {
            throw new IllegalArgumentException("invalid draw item");
        }
    }
}
