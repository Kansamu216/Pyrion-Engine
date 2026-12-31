package dev.kansamu.rendering.a;

public final class FallbackPolicy {
    private FallbackPolicy() {
    }

    public static BackendMode choose(RenderCapabilities capabilities, boolean compileFailure,
                                      boolean runtimeFailure) {
        if (!capabilities.shaderPackActive() || !capabilities.irisLoaded()
                || !capabilities.sodiumLoaded()) {
            return BackendMode.FLYWHEEL_NATIVE;
        }
        if (!capabilities.shaderPackCompatible() || compileFailure || runtimeFailure
                || capabilities.lowQuality()) {
            return BackendMode.DIRECT_ENTITIES;
        }
        if (!capabilities.instancingSupported()) {
            return BackendMode.DIRECT_ENTITIES;
        }
        return BackendMode.PYRION_IRIS;
    }
}
