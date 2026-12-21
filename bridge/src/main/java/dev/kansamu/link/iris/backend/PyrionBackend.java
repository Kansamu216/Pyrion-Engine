package dev.kansamu.link.iris.backend;

import dev.engine_room.flywheel.api.backend.Backend;
import dev.engine_room.flywheel.backend.engine.EngineImpl;
import dev.engine_room.flywheel.backend.gl.GlCompat;
import dev.engine_room.flywheel.lib.backend.SimpleBackend;
import dev.engine_room.flywheel.lib.util.ShadersModHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.fml.ModList;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/** Registered at client mod construction. Resolve GL features only on the render thread. */
public final class PyrionBackend {
    public static final Logger LOGGER = LoggerFactory.getLogger("Pyrion/Iris");
    public static Backend INSTANCING;
    // Render thread only. Each instance mirror has one same-sized GPU allocation.
    static long mirrorBytes, savedSectionBytes;
    public static long mirrorBytes() { return mirrorBytes; }
    public static long savedSectionBytes() { return savedSectionBytes; }
    private PyrionBackend() {}

    public static void install() {
        if (INSTANCING != null) return;
        var id = ResourceLocation.fromNamespaceAndPath("pyrion", "iris_instancing");
        INSTANCING = SimpleBackend.builder()
                .priority(1500)
                .supported(() -> isUsingExtendedVertexFormat() && GlCompat.SUPPORTS_INSTANCING
                        && IrisInstancingPrograms.allLoaded())
                .engineFactory(level -> new EngineImpl(level, new WorkshopDraws(IrisInstancingPrograms.get()), 256))
                .register(id);
        LOGGER.info("Registered {} for Create's Flywheel", id);
    }

    public static boolean isUsingExtendedVertexFormat() { return ShadersModHelper.isShaderPackInUse(); }
    public static boolean isSableLoaded() { return ModList.get().isLoaded("sable"); }
}
