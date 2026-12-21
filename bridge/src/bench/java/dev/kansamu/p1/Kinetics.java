package dev.kansamu.p1;

import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlockEntityTypes;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.kinetics.simpleRelays.BracketedKineticBlockEntity;
import com.simibubi.create.foundation.render.AllInstanceTypes;
import dev.engine_room.flywheel.api.backend.Backend;
import dev.engine_room.flywheel.api.backend.BackendManager;
import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.instance.InstanceType;
import dev.engine_room.flywheel.api.instance.Instancer;
import dev.engine_room.flywheel.api.instance.InstancerProvider;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.api.visual.BlockEntityVisual;
import dev.engine_room.flywheel.api.visualization.*;
import dev.engine_room.flywheel.lib.util.ShadersModHelper;
import dev.kansamu.instances.CreateRotors;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Vec3i;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.*;
import net.neoforged.neoforge.common.NeoForge;
import org.lwjgl.opengl.GL;
import java.util.concurrent.ConcurrentHashMap;

/** Ownership changes only on a full renderer rebuild. Other visual types and embeddings retain their provider. */
@Mod(value="pyrion_bench", dist=Dist.CLIENT)
public final class Kinetics {
    // Opt in to measuring the CPU compatibility route against an active shader-aware Flywheel backend.
    private static final boolean COMPARE_DIRECT = Boolean.getBoolean("pyrion.forceDirect");
    private static final boolean PACKED = Boolean.getBoolean("pyrion.packed");
    private static volatile boolean shaderPack;
    private static boolean replaceShaderVisual(BracketedKineticBlockEntity be) {
        return COMPARE_DIRECT && enabled && shaderPack && be.getLevel()==Minecraft.getInstance().level
                && eligible(be);
    }
    private static boolean eligible(BracketedKineticBlockEntity be) {
        var block=be.getBlockState().getBlock();
        return AllBlocks.SHAFT.is(block) || AllBlocks.COGWHEEL.is(block) || AllBlocks.LARGE_COGWHEEL.is(block);
    }
    static boolean useDirect(BracketedKineticBlockEntity be) {
        return enabled && be.getLevel()==Minecraft.getInstance().level &&
                (!VisualizationManager.supportsVisualization(be.getLevel()) || (wired && replaceShaderVisual(be)));
    }
    // In the forced comparison only, leave the geometry to the regular block entity pass.
    private static final BlockEntityVisual<BracketedKineticBlockEntity> DIRECT = new BlockEntityVisual<>() {
        public void update(float partialTick) {}
        public void delete() {}
        public void collectCrumblingInstances(java.util.function.Consumer<Instance> sink) {}
    };
    private static volatile boolean enabled = !Boolean.getBoolean("pyrion.bench") && !Boolean.getBoolean("pyrion.disable");
    private static volatile boolean gpu;
    private static final ConcurrentHashMap<Model, Group> groups = new ConcurrentHashMap<>();
    private static CreateRotors rotors;
    private static RotorPass pass;
    private static int submitted, draws, bytes, direct, shadow, baseline, baseShadow;
    static void baseline(boolean depthPass) {
        if (depthPass) baseShadow++; else baseline++;
    }
    private static boolean wired;

    public Kinetics(IEventBus bus) {
        if (Boolean.getBoolean("pyrion.verify")) return;
        bus.addListener(EventPriority.LOWEST, Kinetics::setup);
        NeoForge.EVENT_BUS.addListener(Kinetics::begin);
        NeoForge.EVENT_BUS.addListener(Kinetics::render);
        NeoForge.EVENT_BUS.addListener(Kinetics::leave);
        bus.addListener(Kinetics::reload);
    }
    static boolean enabled() { return enabled; }
    public static void select(boolean on) {
        enabled=on;
        if (PACKED) PackedMotion.writes.set(0);
        var mc=Minecraft.getInstance();
        if (mc.level!=null) mc.levelRenderer.allChanged();
        LogUtils.getLogger().info("P1 selection={} {}", on, stats());
    }
    static void direct(BlockEntity be, boolean depthPass) {
        if (depthPass) shadow++; else direct++;
    }
    public static String stats() {
        var level=Minecraft.getInstance().level;
        var manager=level==null?null:VisualizationManager.get(level);
        return "flw="+Backend.REGISTRY.getId(BackendManager.currentBackend())+"|pack="+ShadersModHelper.isShaderPackInUse()
            +"|gpu="+submitted+"|draws="+draws+"|upload="+bytes+"|direct="+direct+"|shadow="+shadow
            +"|visual="+(manager==null?0:manager.blockEntities().visualCount())+"|baseline="+baseline+"|baseShadow="+baseShadow
            +"|packedWrites="+(PACKED?PackedMotion.writes.get():0);
    }
    private static void setup(FMLClientSetupEvent event) {
        // Registrate still writes the provider during parallel client setup. Wait for its barrier.
        event.enqueueWork(() -> {
            net.minecraft.client.renderer.blockentity.BlockEntityRenderers.register(
                    AllBlockEntityTypes.BRACKETED_KINETIC.get(), DirectKinetics::new);
            install();
        });
    }
    private static void install() {
        if (wired) return;
        var type=AllBlockEntityTypes.BRACKETED_KINETIC.get();
        var original=VisualizerRegistry.getVisualizer(type);
        if (original==null) return;
        rotors=new CreateRotors(AllInstanceTypes.ROTATING);
        VisualizerRegistry.setVisualizer(type,new BlockEntityVisualizer<BracketedKineticBlockEntity>() {
            @Override public BlockEntityVisual<? super BracketedKineticBlockEntity> createVisual(
                    VisualizationContext context, BracketedKineticBlockEntity be, float partial) {
                if (!(context instanceof VisualEmbedding) && replaceShaderVisual(be)) return DIRECT;
                if (enabled && (shaderPack ? PACKED : gpu) && be.getLevel()==Minecraft.getInstance().level
                        && !(context instanceof VisualEmbedding) && eligible(be)) {
                    context=new Routed(context, shaderPack);
                }
                return original.createVisual(context,be,partial);
            }
            @Override public boolean skipVanillaRender(BracketedKineticBlockEntity be) {
                return !replaceShaderVisual(be) && original.skipVanillaRender(be);
            }
        });
        wired=true;
        LogUtils.getLogger().info("P1 attached Create BRACKETED_KINETIC provider");
    }

    private record Routed(VisualizationContext delegate, boolean packed) implements VisualizationContext, InstancerProvider {
        @Override public Vec3i renderOrigin() { return delegate.renderOrigin(); }
        @Override public VisualEmbedding createEmbedding(Vec3i origin) { return delegate.createEmbedding(origin); }
        @Override public InstancerProvider instancerProvider() { return this; }
        @SuppressWarnings("unchecked")
        @Override public <I extends Instance> Instancer<I> instancer(InstanceType<I> type,Model model,int bias) {
            if (type==AllInstanceTypes.ROTATING && bias==0 && RotorPass.accepts(model)) {
                if (packed) return (Instancer<I>) delegate.instancerProvider().instancer(PackedMotion.TYPE, model, bias);
                return (Instancer<I>) groups.computeIfAbsent(model,k->new Group()).instances;
            }
            return delegate.instancerProvider().instancer(type,model,bias);
        }
    }

    private static final class Group {
        final CreateRotors.Group instances=rotors.new Group();
        dev.kansamu.instances.RotorDraw draw;
    }

    private static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((net.minecraft.server.packs.resources.ResourceManagerReloadListener) manager -> reset());
    }
    private static void leave(ClientPlayerNetworkEvent.LoggingOut event) { reset(); }
    private static void reset() {
        gpu=false;
        groups.values().forEach(g->{ if (g.draw!=null) g.draw.close(); });
        groups.clear();
        if (pass!=null) pass.close();
        pass=null;
        if(wired) rotors=new CreateRotors(AllInstanceTypes.ROTATING);
    }
    private static boolean failed;
    private static void begin(RenderFrameEvent.Pre event) {
        submitted=draws=bytes=direct=shadow=baseline=baseShadow=0;
        var mc=Minecraft.getInstance();
        shaderPack=ShadersModHelper.isShaderPackInUse();
        if (mc.level==null || failed || shaderPack || !GL.getCapabilities().OpenGL33) return;
        if(!wired) install();
        if(!wired || pass!=null) return;
        try {
            pass=new RotorPass();
            gpu=true;
        } catch (Exception e) {
            failed=true;
            LogUtils.getLogger().warn("P1 shader unavailable, leaving visuals to Flywheel",e);
        }
    }
    private static void render(RenderLevelStageEvent event) {
        if (event.getStage()!=RenderLevelStageEvent.Stage.AFTER_BLOCK_ENTITIES || !gpu || groups.isEmpty()
                || ShadersModHelper.isShaderPackInUse() || ShadersModHelper.isRenderingShadowPass()) return;
        var mc=Minecraft.getInstance();
        var manager=VisualizationManager.get(mc.level);
        if (manager==null) return;
        rotors.drain();
        if (!enabled) return;
        try {
            pass.begin(event,manager.renderOrigin());
            for(var entry:groups.entrySet()) {
                var g=entry.getValue();
                var batch=g.instances.batch();
                if(batch.size()==0) continue;
                if(g.draw==null) g.draw=RotorPass.bake(entry.getKey());
                bytes+=g.draw.draw(batch);
                submitted+=batch.size();
                draws++;
            }
        } catch (RuntimeException e) {
            gpu=false;
            failed=true;
            LogUtils.getLogger().error("P1 drawing failed, rebuilding original visuals",e);
            mc.tell(mc.levelRenderer::allChanged);
        } finally { pass.end(); }
    }
}
