package dev.kansamu.fx.minecraft;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import dev.kansamu.fx.FxBatch;
import dev.kansamu.fx.FxBudget;
import dev.kansamu.fx.FxClip;
import java.util.function.DoubleFunction;
import java.util.function.Function;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.Sheets;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/** Draw in the caller's local units. Use a translated, uniformly scaled pose and pass any local yaw. */
public final class FxCanvas implements FxClip.Sink<ResourceLocation> {
    private final PoseStack pose;
    private final VertexConsumer vertices;
    private final FxBudget budget;
    private final Quaternionf facing;
    private final Function<ResourceLocation, TextureAtlasSprite> atlas;
    private final int stride;

    public FxCanvas(PoseStack pose, MultiBufferSource buffers, FxBudget budget, float yawDegrees, double distanceSq) {
        this.pose = pose;
        this.budget = budget;
        this.stride = Math.min(4, budget.stride() * (distanceSq > 24 * 24 ? 2 : 1));
        var client = Minecraft.getInstance();
        facing = Axis.YP.rotationDegrees(-yawDegrees).mul(client.gameRenderer.getMainCamera().rotation());
        atlas = client.getTextureAtlas(TextureAtlas.LOCATION_BLOCKS);
        // Defer until the opaque meshes have written depth, including instanced moving parts.
        vertices = buffers.getBuffer(Sheets.translucentCullBlockSheet());
    }

    /** One material switch per placement. Neither pass writes depth. Eye is local to this pose. */
    public static void submit(FxBatch batch, ResourceLocation surface, ResourceLocation profile,
                              PoseStack stack, MultiBufferSource buffers, Vec3 eye,
                              double nearSq, double farSq) {
        if (!(farSq > nearSq && nearSq >= 0)) throw new IllegalArgumentException("Invalid eye fade");
        var transform = stack.last();
        batch.flush((pass, count) -> {
            boolean glow = pass == FxBatch.Pass.ADDITIVE;
            var out = buffers.getBuffer(glow ? RenderType.eyes(profile)
                    : RenderType.entityTranslucentEmissive(surface, false));
            return (x, y, z, u, v, argb) -> {
                float fade = FxClip.ease((float)((eye.distanceToSqr(x, y, z) - nearSq) / (farSq - nearSq)));
                // The additive blend reads RGB even if vertex alpha is zero.
                int color = glow ? 0xff000000 | FxRadiance.intensity(argb, fade)
                        : Math.round((argb >>> 24) * fade) << 24 | (argb & 0xffffff);
                out.addVertex(transform.pose(), x, y, z).setColor(color).setUv(u, v)
                        .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                        .setNormal(transform, 0, 1, 0);
            };
        });
    }

    public int stride() { return stride; }

    /** A decal on a local vertical face. The caller orients its +Z normal toward the viewer. */
    public void face(ResourceLocation id, double x, double y, double z, float width, float height,
                     int rgb, float opacity) {
        if (opacity < .008f || width <= 0 || height <= 0 || !budget.reserve(1)) return;
        var texture = atlas.apply(id);
        int color = tint(rgb, opacity);
        float left = (float) x - width * .5f, right = left + width;
        float bottom = (float) y, top = bottom + height;
        vertex(texture, left, bottom, (float) z, 0, 1, color);
        vertex(texture, right, bottom, (float) z, 1, 1, color);
        vertex(texture, right, top, (float) z, 1, 0, color);
        vertex(texture, left, top, (float) z, 0, 0, color);
    }

    public void light(ResourceLocation sprite, double x, double y, double z, float size, int rgb, float opacity) {
        draw(sprite, false, x, y, z, size, 0, rgb, opacity);
    }

    @Override public void draw(ResourceLocation id, boolean horizontal, double x, double y, double z,
                               float diameter, float angle, int rgb, float opacity) {
        if (opacity < .008f || diameter <= 0 || !budget.reserve(1)) return;
        var texture = atlas.apply(id);
        int color = tint(rgb, opacity);
        float r = diameter * .5f;
        pose.pushPose();
        pose.translate(x, y, z);
        if (horizontal) pose.mulPose(Axis.XP.rotationDegrees(-90));
        else pose.mulPose(facing);
        if (angle != 0) pose.mulPose(Axis.ZP.rotation(angle));
        vertex(texture, -r, -r, 0, 0, 1, color);
        vertex(texture, r, -r, 0, 1, 1, color);
        vertex(texture, r, r, 0, 1, 0, color);
        vertex(texture, -r, r, 0, 0, 0, color);
        pose.popPose();
    }

    /** A tapered strip with a shared edge at every sample. Reserve it as a whole to avoid broken paths. */
    public void ribbon(ResourceLocation id, DoubleFunction<Vec3> curve, double tail, double head,
                       float width, int rgb, float opacity) {
        int segments = Math.max(6, 20 / stride);
        if (head <= tail || opacity < .008f || !budget.reserve(segments)) return;
        var texture = atlas.apply(id);
        var normal = new Vec3(new Vector3f(0, 0, 1).rotate(facing));
        double step = (head - tail) / segments;
        Vec3 point = curve.apply(tail);
        Vec3 left = point;
        Vec3 right = point;
        int previous = rgb;
        for (int i = 1; i <= segments; i++) {
            float t = (float) i / segments;
            Vec3 next = curve.apply(tail + step * i);
            Vec3 side = normal.cross(next.subtract(point)).normalize().scale(.5 * width * Math.sqrt(t));
            Vec3 a = next.subtract(side);
            Vec3 b = next.add(side);
            int color = tint(rgb, opacity * t);
            corner(texture, left, 0, 0, previous);
            corner(texture, a, 1, 0, color);
            corner(texture, b, 1, 1, color);
            corner(texture, right, 0, 1, previous);
            point = next;
            left = a;
            right = b;
            previous = color;
        }
    }

    private static int tint(int rgb, float opacity) {
        return Math.round(Math.min(1, opacity) * 255) << 24 | (rgb & 0xffffff);
    }

    private void corner(TextureAtlasSprite texture, Vec3 point, float u, float v, int color) {
        vertex(texture, (float) point.x, (float) point.y, (float) point.z, u, v, color);
    }

    private void vertex(TextureAtlasSprite texture, float x, float y, float z, float u, float v, int color) {
        var transform = pose.last();
        vertices.addVertex(transform.pose(), x, y, z).setColor(color)
                .setUv(texture.getU(.01f + .98f * u), texture.getV(.01f + .98f * v))
                .setOverlay(OverlayTexture.NO_OVERLAY).setLight(LightTexture.FULL_BRIGHT)
                .setNormal(transform, 0, 0, 1);
    }
}
