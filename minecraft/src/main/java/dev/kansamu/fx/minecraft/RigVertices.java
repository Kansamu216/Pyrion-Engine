package dev.kansamu.fx.minecraft;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;

/** Captures a rigid part once during mesh baking. All storage is owned by the mesh. */
public class RigVertices implements VertexConsumer {
    private static final class Vertex {
        float x, y, z, u, v, normalX, normalY, normalZ;
        float r = 1, g = 1, b = 1, a = 1;
        int overlay, light;
    }

    private final ArrayList<Vertex> vertices = new ArrayList<>();
    private Vertex current;

    @Override public RigVertices addVertex(float x, float y, float z) {
        current = new Vertex();
        current.x = x;
        current.y = y;
        current.z = z;
        vertices.add(current);
        return this;
    }

    @Override public RigVertices setColor(int r, int g, int b, int a) {
        current.r = r / 255f;
        current.g = g / 255f;
        current.b = b / 255f;
        current.a = a / 255f;
        return this;
    }

    @Override public RigVertices setUv(float u, float v) {
        current.u = u;
        current.v = v;
        return this;
    }

    @Override public RigVertices setUv1(int u, int v) {
        current.overlay = (u & 65535) | (v << 16);
        return this;
    }

    @Override public RigVertices setUv2(int u, int v) {
        current.light = (u & 65535) | (v << 16);
        return this;
    }

    @Override public RigVertices setNormal(float x, float y, float z) {
        current.normalX = x;
        current.normalY = y;
        current.normalZ = z;
        return this;
    }

    // Drive meshes are white and receive the current world light and damage overlay at draw time.
    public void drawDrive(PoseStack.Pose pose, VertexConsumer out, int light, int overlay) {
        for (int i = 0; i < vertices.size(); i++) {
            var v = vertices.get(i);
            out.addVertex(pose.pose(), v.x, v.y, v.z).setColor(-1).setUv(v.u, v.v)
                    .setOverlay(overlay).setLight(light).setNormal(pose, v.normalX, v.normalY, v.normalZ);
        }
    }

    public int vertexCount() { return vertices.size(); }
    public float x(int i) { return vertices.get(i).x; }
    public float y(int i) { return vertices.get(i).y; }
    public float z(int i) { return vertices.get(i).z; }
    public float r(int i) { return vertices.get(i).r; }
    public float g(int i) { return vertices.get(i).g; }
    public float b(int i) { return vertices.get(i).b; }
    public float a(int i) { return vertices.get(i).a; }
    public float u(int i) { return vertices.get(i).u; }
    public float v(int i) { return vertices.get(i).v; }
    public int overlay(int i) { return vertices.get(i).overlay; }
    public int light(int i) { return vertices.get(i).light; }
    public float normalX(int i) { return vertices.get(i).normalX; }
    public float normalY(int i) { return vertices.get(i).normalY; }
    public float normalZ(int i) { return vertices.get(i).normalZ; }
}
