package dev.kansamu.fx.minecraft;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.logging.LogUtils;
import dev.kansamu.fx.FxFields;
import java.io.IOException;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.event.RegisterShadersEvent;

/** Client-only material binding. Model-view space is used for near fade and fog.
 * The host decides when to fall back to the basic effect path. */
public final class FxFieldShader extends RenderType {
    private static ShaderInstance program;
    private static final RenderType FIELD = create("pyrion_field", DefaultVertexFormat.NEW_ENTITY,
            VertexFormat.Mode.QUADS, 65536, false, false, CompositeState.builder()
                    .setShaderState(new ShaderStateShard(() -> program))
                    .setTransparencyState(ADDITIVE_TRANSPARENCY)
                    .setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));

    private FxFieldShader() {
        super("pyrion_field", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS,
                256, false, false, () -> {}, () -> {});
    }

    public static void register(RegisterShadersEvent event, ResourceLocation id) {
        program = null;
        try {
            var shader = new ShaderInstance(event.getResourceProvider(), id, DefaultVertexFormat.NEW_ENTITY);
            event.registerShader(shader, loaded -> program = loaded);
        } catch (IOException | RuntimeException failure) {
            LogUtils.getLogger().warn("Effect shader unavailable, retaining surface and trail passes", failure);
        }
    }

    public static boolean available() { return program != null; }

    public static void submit(FxFields fields, PoseStack stack, MultiBufferSource buffers) {
        if (fields.empty() || !available()) return;
        var out = buffers.getBuffer(FIELD);
        var pose = stack.last();
        fields.flush((p,u,v,paint) -> out.addVertex(pose.pose(), (float)p.x(), (float)p.y(), (float)p.z())
                .setColor(paint.argb()).setUv(u, v).setUv1(paint.shaderId(), paint.phase())
                .setUv2(paint.clock(), paint.erosion()).setNormal(pose, 0, 1, 0));
    }
}
