// Flywheel submission adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face.
// See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.backend;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.engine_room.flywheel.api.backend.Engine;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.material.Transparency;
import dev.engine_room.flywheel.backend.Samplers;
import dev.engine_room.flywheel.backend.compile.ContextShader;
import dev.engine_room.flywheel.backend.compile.PipelineCompiler.OitMode;
import dev.engine_room.flywheel.backend.engine.*;
import dev.engine_room.flywheel.backend.engine.embed.EnvironmentStorage;
import dev.engine_room.flywheel.backend.engine.indirect.OitFramebuffer;
import dev.engine_room.flywheel.backend.engine.instancing.*;
import dev.engine_room.flywheel.backend.engine.uniform.Uniforms;
import dev.engine_room.flywheel.backend.gl.TextureBuffer;
import dev.engine_room.flywheel.backend.gl.array.GlVertexArray;
import dev.engine_room.flywheel.lib.material.SimpleMaterial;
import dev.kansamu.link.iris.flywheel.IrisFlwCompatGlProgramBase;
import dev.kansamu.engine.material.MaterialCapabilityDiagnostics;
import dev.kansamu.engine.material.MaterialCapabilityState;
import dev.kansamu.engine.material.MaterialReasonCode;
import dev.kansamu.rendering.a.PassKind;
import net.irisshaders.iris.api.v0.IrisApi;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.model.ModelBakery;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** A world owns its own draw lists and buffers. Only linked programs survive across world renderers. */
final class WorkshopDraws extends DrawManager<InstancedInstancer<?>> {
    private static final Comparator<InstancedDraw> ORDER = Comparator.comparing(InstancedDraw::bias)
            .thenComparing(InstancedDraw::indexOfMeshInModel)
            .thenComparing(InstancedDraw::material, MaterialRenderState.COMPARATOR);
    private final List<InstancedDraw> solid = new ArrayList<>();
    private final List<InstancedDraw> translucent = new ArrayList<>();
    private final ShaderMeshPool pool = new ShaderMeshPool();
    private final GlVertexArray vao = GlVertexArray.create();
    private final TextureBuffer instances = new TextureBuffer();
    private final InstancedLight light = new InstancedLight();
    private final IrisInstancingPrograms programs;
    private final PassStats stats = new PassStats();
    private OitFramebuffer oit;
    private boolean added;
    private boolean reportedMain, reportedShadow;

    WorkshopDraws(IrisInstancingPrograms programs) {
        pool.bind(vao);
        this.programs = programs;
        programs.acquire();
    }

    @Override protected <I extends Instance> InstancedInstancer<I> create(InstancerKey<I> key) {
        return new InstanceStream<>(key, new AbstractInstancer.Recreate<>(key, this), stats);
    }

    @Override protected <I extends Instance> void initialize(InstancerKey<I> key, InstancedInstancer<?> owner) {
        owner.init();
        var group = new GroupKey<>(key.type(), key.environment());
        int index = 0;
        for (var part : key.model().meshes()) {
            var draw = new InstancedDraw(owner, pool.alloc(part.mesh()), group, part.material(), key.bias(), index++);
            var queue = part.material().transparency() == Transparency.ORDER_INDEPENDENT ? translucent : solid;
            queue.add(draw);
            owner.addDrawCall(draw);
            added = true;
        }
    }

    @Override public void render(LightStorage lighting, EnvironmentStorage environments) {
        super.render(lighting, environments);
        instancers.values().removeIf(owner -> {
            if (owner.instanceCount() > 0) {
                owner.updateBuffer();
                return false;
            }
            owner.delete();
            return true;
        });
        solid.removeIf(InstancedDraw::deleted);
        translucent.removeIf(InstancedDraw::deleted);
        if (added) {
            solid.sort(ORDER);
            translucent.sort(ORDER);
            added = false;
        }
        pool.flush();
        SectionUpload.flush(light, lighting);
        boolean shadow = IrisApi.getInstance().isRenderingShadowPass();
        BridgeFrameContract.read(shadow ? PassKind.SHADOW : PassKind.MAIN);
        if (solid.isEmpty() && translucent.isEmpty()) return;

        stats.begin(shadow);
        Uniforms.bindAll();
        vao.bindForDraw();
        TextureBinder.bindLightAndOverlay();
        try {
            light.bind();
            submit(solid, OitMode.OFF, shadow);
            if (!translucent.isEmpty()) composite(shadow);
            stats.finish();
            if (shadow ? !reportedShadow : !reportedMain) {
                PyrionBackend.LOGGER.info("Submitted {} groups in {} pass", solid.size()+translucent.size(),
                        shadow ? "shadow" : "main");
                if (shadow) reportedShadow = true;
                else reportedMain = true;
            }
        } finally {
            MaterialRenderState.reset();
            TextureBinder.resetLightAndOverlay();
        }
    }

    private void submit(List<InstancedDraw> queue, OitMode mode, boolean shadow) {
        // Limit reuse to adjacent compatible draws. Never share transforms across embedded structures.
        IrisFlwCompatGlProgramBase bound = null;
        GroupKey<?> group = null;
        dev.engine_room.flywheel.api.material.Material state = null;
        try {
            for (var draw : queue) {
                var material = draw.material();
                MaterialCapabilityDiagnostics.recordDraw(
                        shadow,
                        MaterialCapabilityState.ABSENT,
                        MaterialReasonCode.FLAGS_DISABLED
                );
                boolean reuse = bound != null && material == state && group.equals(draw.groupKey);
                if (!reuse) {
                    if (bound != null) { bound.clear(); bound = null; }
                    group = draw.groupKey;
                    state = material;
                    var environment = group.environment();
                    var program = programs.get(group.instanceType(), environment.contextShader(), material, mode, shadow);
                    requireLinked(program);
                    program.setAdditionUniform(material, draw.mesh().baseVertex(), 0);
                    program.bind();
                    bound = program;
                    environment.setupDraw(program);
                    if (mode == OitMode.OFF) MaterialRenderState.setup(material);
                    else MaterialRenderState.setupOit(material);
                    Samplers.INSTANCE_BUFFER.makeActive();
                } else {
                    ((dev.kansamu.link.iris.flywheel.IrisFlwCompatGlProgram)bound).advanceMesh(draw.mesh().baseVertex());
                }
                stats.submit(!reuse);
                draw.render(instances);
            }
        } finally {
            if (bound != null) bound.clear();
        }
    }

    private static void requireLinked(IrisFlwCompatGlProgramBase program) {
        if (program == null || program == IrisFlwCompatGlProgramBase.Invalid.INSTANCE) {
            throw new IllegalStateException("Missing Iris program. Rebuild with fallback to avoid invisible machines.");
        }
    }

    private void composite(boolean shadow) {
        if (oit == null) oit = new OitFramebuffer(programs.oitPrograms());
        oit.prepare();
        oit.depthRange();
        submit(translucent, OitMode.DEPTH_RANGE, shadow);
        oit.renderTransmittance();
        submit(translucent, OitMode.GENERATE_COEFFICIENTS, shadow);
        oit.renderDepthFromTransmittance();
        vao.bindForDraw();
        oit.accumulate();
        submit(translucent, OitMode.EVALUATE, shadow);
        oit.composite();
    }

    @Override public void renderCrumbling(List<Engine.CrumblingBlock> blocks) {
        var groups = doCrumblingSort(blocks, handle -> handle instanceof InstancedInstancer<?> i ? i : null);
        if (groups.isEmpty()) return;
        var material = SimpleMaterial.builder();
        Uniforms.bindAll();
        vao.bindForDraw();
        TextureBinder.bindLightAndOverlay();
        try {
            for (var group : groups.entrySet()) for (var stage : group.getValue().int2ObjectEntrySet()) {
                var texture = ModelBakery.BREAKING_LOCATIONS.get(stage.getIntKey());
                for (var entry : stage.getValue()) for (var draw : entry.getFirst().draws()) {
                    MaterialCapabilityDiagnostics.recordDraw(
                            IrisApi.getInstance().isRenderingShadowPass(),
                            MaterialCapabilityState.ABSENT,
                            MaterialReasonCode.FLAGS_DISABLED
                    );
                    CommonCrumbling.applyCrumblingProperties(material, draw.material());
                    var program = programs.get(group.getKey().instanceType(), ContextShader.CRUMBLING,
                            material, OitMode.OFF, IrisApi.getInstance().isRenderingShadowPass());
                    requireLinked(program);
                    program.setAdditionUniform(material, draw.mesh().baseVertex(), entry.getSecond().index);
                    program.bind();
                    try {
                        MaterialRenderState.setup(material);
                        Samplers.CRUMBLING.makeActive();
                        TextureBinder.bind(texture);
                        RenderSystem.setShaderTexture(0, texture);
                        RenderSystem.disableBlend();
                        Samplers.INSTANCE_BUFFER.makeActive();
                        draw.renderOne(instances);
                    } finally {
                        program.clear();
                    }
                }
            }
        } finally {
            MaterialRenderState.reset();
            TextureBinder.resetLightAndOverlay();
        }
    }

    @Override public void triggerFallback() {
        if (IrisInstancingPrograms.get() != programs) return;
        MaterialCapabilityDiagnostics.recordFailure(
                IrisApi.getInstance().isRenderingShadowPass(),
                MaterialReasonCode.RUNTIME_FAILURE
        );
        PyrionBackend.LOGGER.error("Retiring Pyrion shader backend until the next resource reload");
        IrisInstancingPrograms.kill();
        Minecraft.getInstance().levelRenderer.allChanged();
    }

    @Override public MeshPool meshPool() { return pool; }

    @Override public void delete() {
        instancers.values().forEach(InstancedInstancer::delete);
        solid.forEach(InstancedDraw::delete);
        translucent.forEach(InstancedDraw::delete);
        solid.clear();
        translucent.clear();
        pool.delete();
        instances.delete();
        vao.delete();
        light.delete();
        if (oit != null) oit.delete();
        programs.release();
        super.delete();
    }
}
