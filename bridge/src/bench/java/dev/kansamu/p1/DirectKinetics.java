package dev.kansamu.p1;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllPartialModels;
import com.simibubi.create.content.kinetics.simpleRelays.BracketedKineticBlockEntity;
import com.simibubi.create.content.kinetics.simpleRelays.BracketedKineticBlockEntityRenderer;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import dev.engine_room.flywheel.lib.model.baked.EmptyVirtualBlockGetter;
import dev.engine_room.flywheel.lib.util.ShadersModHelper;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import net.createmod.catnip.client.render.model.BakedModelBufferer;
import net.createmod.catnip.render.CachedBuffers;
import net.createmod.catnip.render.MutableTemplateMesh;
import net.createmod.catnip.render.ShadeSeparatingSuperByteBuffer;
import net.createmod.catnip.render.SuperByteBuffer;
import net.createmod.catnip.render.TemplateMesh;
import net.createmod.ponder.mixin.client.accessor.RenderSystemAccessor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.BlockRenderDispatcher;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.FastColor;
import net.minecraft.world.level.block.state.BlockState;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/** Render-thread cache. The dispatcher replaces the renderer on resource reload. */
public final class DirectKinetics extends BracketedKineticBlockEntityRenderer {
    private final BlockRenderDispatcher blocks;
    private final IdentityHashMap<BlockState, Parts> cache = new IdentityHashMap<>();
    private final Transform transform = new Transform();

    public DirectKinetics(BlockEntityRendererProvider.Context context) {
        super(context);
        blocks = context.getBlockRenderDispatcher();
        LogUtils.getLogger().info("P1 Create direct renderer installed");
    }

    @Override
    protected void renderSafe(BracketedKineticBlockEntity be, float partialTick, PoseStack pose,
                              MultiBufferSource buffers, int light, int overlay) {
        var level = be.getLevel();
        if (!Kinetics.useDirect(be)) {
            if (!VisualizationManager.supportsVisualization(level)) Kinetics.baseline(ShadersModHelper.isRenderingShadowPass());
            super.renderSafe(be, partialTick, pose, buffers, light, overlay);
            return;
        }

        BlockState state = be.getBlockState();
        Parts parts = cache.get(state);
        if (parts == null) {
            parts = bake(be, state);
            cache.put(state, parts);
        }
        if (parts == Parts.FALLBACK) {
            super.renderSafe(be, partialTick, pose, buffers, light, overlay);
            return;
        }

        // Iris supplies a different pose and consumer for its shadow pass. Never skip or replay a pass.
        boolean shadow = ShadersModHelper.isRenderingShadowPass();
        float angle = getAngleForBe(be, be.getBlockPos(), parts.axis);
        float shaftAngle = parts.shaft == null ? 0 : getAngleForLargeCogShaft(be, parts.axis);
        transform.prepareLighting();
        VertexConsumer out = buffers.getBuffer(parts.layer);
        parts.body.draw(transform, pose.last(), be, parts.axis, angle, light, out);
        if (parts.shaft != null)
            parts.shaft.draw(transform, pose.last(), be, parts.axis, shaftAngle, light, out);
        Kinetics.direct(be, shadow);
    }

    private record Parts(Direction.Axis axis, RenderType layer, Geometry body, Geometry shaft) {
        static final Parts FALLBACK = new Parts(null, null, null, null);
    }

    private Parts bake(BracketedKineticBlockEntity be, BlockState state) {
        try {
            if (AllBlocks.LARGE_COGWHEEL.has(state)) {
                var axis = getRotationAxisOf(be);
                var direction = Direction.fromAxisAndDirection(axis, Direction.AxisDirection.POSITIVE);
                var facing = CachedBuffers.rotateToFaceVertical(direction);
                Geometry body = Geometry.bake(AllPartialModels.SHAFTLESS_LARGE_COGWHEEL.get(), state, facing.get());
                Geometry shaft = Geometry.bake(AllPartialModels.COGWHEEL_SHAFT.get(), state, facing.get());
                if (body != null && shaft != null)
                    return new Parts(axis, RenderType.solid(), body, shaft);
            } else if (AllBlocks.SHAFT.has(state) || AllBlocks.COGWHEEL.has(state)) {
                // The blockstate already includes the full X/Y/Z orientation.
                Geometry body = Geometry.bake(blocks.getBlockModel(state), state, new PoseStack());
                if (body != null)
                    return new Parts(getRotationAxisOf(be), getRenderType(be, state), body, null);
            }
        } catch (RuntimeException ex) {
            // Only preparation may fall back. Retrying after emission would duplicate partial quads.
            LogUtils.getLogger().warn("Using Create BER after kinetic mesh bake failed for {}", state, ex);
        }
        return Parts.FALLBACK;
    }

    // Reuse Create's centered rotation and its private stress/debug tint logic without replaying a mesh.
    @SuppressWarnings("unchecked") // Catnip's inherited fluent methods narrow generic return types.
    private static final class Transform extends ShadeSeparatingSuperByteBuffer {
        final Matrix4f position = new Matrix4f();
        final Matrix3f normal = new Matrix3f();
        final Vector3f light0 = new Vector3f(), light1 = new Vector3f();
        boolean diffuse;
        float red = 1, green = 1, blue = 1, unshaded;

        Transform() {
            super(new TemplateMesh(0));
        }

        @Override
        public SuperByteBuffer color(float r, float g, float b, float a) {
            red = r;
            green = g;
            blue = b;
            return this;
        }

        void prepareLighting() {
            diffuse = !ShadersModHelper.isShaderPackInUse();
            if (diffuse) {
                var lights = RenderSystemAccessor.catnip$getShaderLightDirections();
                light0.set(lights[0]).normalize();
                light1.set(lights[1]).normalize();
                unshaded = brightness(light0.y, light1.y);
            }
        }

        private static float brightness(float a, float b) {
            return Math.min(1f, (Math.max(0f, a) + Math.max(0f, b)) * .6f + .4f);
        }

        void set(PoseStack.Pose pose, BracketedKineticBlockEntity be, Direction.Axis axis, float angle, int light) {
            getTransforms().setIdentity();
            kineticRotationTransform(this, be, axis, angle, light);
            var local = getTransforms().last();
            position.set(pose.pose()).mul(local.pose());
            normal.set(pose.normal()).mul(local.normal());
        }
    }

    private record Point(Vector3f source, Vector3f transformed) {
        Point(Vector3f source) { this(source, new Vector3f()); }
    }

    private record Material(int normal, int abgr, int light, boolean shade) {}

    private static final class Surface {
        final Material material;
        final Vector3f normal;
        final Vector3f transformed = new Vector3f();
        final float r, g, b;
        int argb, packedLight;

        Surface(Material material) {
            this.material = material;
            int n = material.normal;
            normal = new Vector3f((byte) n / 127f, (byte) (n >>> 8) / 127f, (byte) (n >>> 16) / 127f);
            r = FastColor.ABGR32.red(material.abgr) / 255f;
            g = FastColor.ABGR32.green(material.abgr) / 255f;
            b = FastColor.ABGR32.blue(material.abgr) / 255f;
        }

        void update(Transform t, int light) {
            t.normal.transform(normal, transformed);
            float shade = 1f;
            if (t.diffuse)
                shade = material.shade ? Transform.brightness(t.light0.dot(transformed), t.light1.dot(transformed))
                                       : t.unshaded;
            argb = FastColor.ARGB32.color(material.abgr >>> 24, (int) (r * t.red * shade * 255f),
                    (int) (g * t.green * shade * 255f), (int) (b * t.blue * shade * 255f));
            packedLight = SuperByteBuffer.maxLight(material.light, light);
        }
    }

    private record Vertex(Vector3f position, Surface surface, float u, float v, int overlay) {}

    private record Geometry(Point[] points, Surface[] surfaces, Vertex[] vertices) {
        static Geometry bake(BakedModel model, BlockState state, PoseStack orientation) {
            if (model == null || model == Minecraft.getInstance().getModelManager().getMissingModel())
                return null;
            var points = new HashMap<Vector3f, Point>();
            var surfaces = new HashMap<Material, Surface>();
            var vertices = new ArrayList<Vertex>();
            // Same virtual tessellation as Catnip's SuperBufferFactory. The static bracket stays in the chunk.
            BakedModelBufferer.bufferModel(model, BlockPos.ZERO, EmptyVirtualBlockGetter.FULL_DARK, state,
                    orientation, (layer, shade, data) -> {
                        var mesh = new MutableTemplateMesh(data);
                        for (int i = 0; i < mesh.vertexCount(); i++) {
                            var xyz = new Vector3f(mesh.x(i), mesh.y(i), mesh.z(i));
                            var point = points.computeIfAbsent(xyz, Point::new);
                            // Only the low three bytes encode the signed normal. Ignore vertex padding.
                            var key = new Material(mesh.normal(i) & 0xffffff, mesh.color(i), mesh.light(i), shade);
                            var surface = surfaces.computeIfAbsent(key, Surface::new);
                            vertices.add(new Vertex(point.transformed, surface, mesh.u(i), mesh.v(i), mesh.overlay(i)));
                        }
                    });
            if (vertices.isEmpty() || vertices.size() % 4 != 0) return null;
            return new Geometry(points.values().toArray(Point[]::new), surfaces.values().toArray(Surface[]::new),
                    vertices.toArray(Vertex[]::new));
        }

        void draw(Transform t, PoseStack.Pose pose, BracketedKineticBlockEntity be, Direction.Axis axis,
                  float angle, int light, VertexConsumer out) {
            t.set(pose, be, axis, angle, light);
            for (Point point : points)
                t.position.transformPosition(point.source, point.transformed);
            for (Surface surface : surfaces)
                surface.update(t, light);
            // Preserve quad order, UV seams and winding for Iris material IDs, normals and tangents.
            for (Vertex vertex : vertices) {
                Vector3f p = vertex.position;
                Surface s = vertex.surface;
                Vector3f n = s.transformed;
                out.addVertex(p.x, p.y, p.z, s.argb, vertex.u, vertex.v, vertex.overlay, s.packedLight, n.x, n.y, n.z);
            }
        }
    }
}
