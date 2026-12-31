// Adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face. See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.mixin.iris;


import com.mojang.blaze3d.vertex.VertexFormat;
import com.google.common.collect.ImmutableSet;
import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.gl.image.ImageHolder;
import net.irisshaders.iris.gl.sampler.SamplerHolder;
import net.irisshaders.iris.gl.state.FogMode;
import net.irisshaders.iris.pipeline.IrisRenderingPipeline;
import net.irisshaders.iris.shaderpack.programs.ProgramSet;
import net.irisshaders.iris.shaderpack.programs.ProgramSource;
import net.irisshaders.iris.shaderpack.loading.ProgramId;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.gen.Invoker;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import dev.kansamu.link.iris.accessors.IrisRenderingPipelineAccessor;

import java.io.IOException;
import java.util.function.Supplier;

@Mixin(IrisRenderingPipeline.class)
public abstract class MixinIrisRenderingPipeline implements IrisRenderingPipelineAccessor {

    @Unique
    private ProgramSet programSet;

    @Override
    public ProgramSet getProgramSet(){
        return programSet;
    }

    @Inject(method = "<init>",at = @At("TAIL"),remap = false)
    public void initSet(ProgramSet set, CallbackInfo callbackInfo){
        programSet = set;
    }

    @Inject(method = "addGbufferOrShadowSamplers", at = @At("TAIL"), remap = false)
    private void addFlywheelExternalSamplers(SamplerHolder samplers, ImageHolder images,
                                             Supplier<ImmutableSet<Integer>> flipped,
                                             boolean isShadowPass, boolean hasTexture,
                                             boolean hasLightmap, boolean hasOverlay,
                                             CallbackInfo callbackInfo) {
        samplers.addExternalSampler(
                dev.engine_room.flywheel.backend.Samplers.INSTANCE_BUFFER.number,
                "_flw_instances"
        );
        samplers.addExternalSampler(
                dev.engine_room.flywheel.backend.Samplers.LIGHT_LUT.number,
                "_flw_lightLut"
        );
        samplers.addExternalSampler(
                dev.engine_room.flywheel.backend.Samplers.LIGHT_SECTIONS.number,
                "_flw_lightSections"
        );
    }


    @Invoker(remap = false)
    @Override
    public abstract ShaderInstance callCreateShader(String name, ProgramSource source, ProgramId programId, AlphaTest fallbackAlpha,
                                                    VertexFormat vertexFormat, FogMode fogMode,
                                                    boolean isIntensity, boolean isFullbright, boolean isGlint,
                                                    boolean isText, boolean isIE) throws IOException;

    @Invoker(remap = false)
    @Override
    public abstract ShaderInstance callCreateShadowShader(String name, ProgramSource source, ProgramId programId, AlphaTest fallbackAlpha,
                                                          VertexFormat vertexFormat, boolean isIntensity, boolean isFullbright,
                                                          boolean isText, boolean isIE) throws IOException;
}
