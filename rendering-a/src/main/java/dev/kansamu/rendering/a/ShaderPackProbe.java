package dev.kansamu.rendering.a;

import java.util.Locale;
import java.util.Set;

public final class ShaderPackProbe {
    private ShaderPackProbe() {
    }

    public static RenderCapabilities detect(Set<String> mods, boolean shaderPackActive,
                                             String irisVersion, String sodiumVersion,
                                             String flywheelVersion, String packName,
                                             boolean lowQuality) {
        boolean iris = mods.contains("iris");
        boolean sodium = mods.contains("sodium");
        boolean flywheel = mods.contains("flywheel");
        boolean irisFlywheelCompat = mods.contains("irisflw");
        boolean versionsKnown = irisVersion.startsWith("1.8.")
                && sodiumVersion.startsWith("0.6.")
                && flywheelVersion.startsWith("1.0.");
        boolean packKnown = packName != null && !packName.isBlank()
                && !packName.toLowerCase(Locale.ROOT).contains("legacy");
        boolean compatible = shaderPackActive && iris && sodium && flywheel
                && !irisFlywheelCompat && versionsKnown && packKnown;
        boolean instancing = compatible && !lowQuality;
        boolean oit = compatible && !lowQuality;
        return new RenderCapabilities(iris, sodium, flywheel, shaderPackActive, compatible,
                instancing, oit, lowQuality);
    }
}
