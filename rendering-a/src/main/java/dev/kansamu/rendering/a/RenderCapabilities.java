package dev.kansamu.rendering.a;

public record RenderCapabilities(
        boolean irisLoaded,
        boolean sodiumLoaded,
        boolean flywheelLoaded,
        boolean shaderPackActive,
        boolean shaderPackCompatible,
        boolean instancingSupported,
        boolean oitSupported,
        boolean lowQuality
) {
}
