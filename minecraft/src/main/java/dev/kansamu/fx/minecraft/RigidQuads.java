package dev.kansamu.fx.minecraft;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.Arrays;
import org.joml.Vector3f;
import org.joml.Vector3fc;

/**
 * Immutable draw list for baked white box meshes with flat normals. Retains face order,
 * atlas coordinates, emissive light and overlays. Only closed, opaque boxes are eligible
 * for hidden face removal. Never use the player's view to cull a shadow pass.
 */
public final class RigidQuads {
    private final RigVertices source;
    private final int[] exterior;
    private final boolean solid;
    private final float radius;

    /** The caller transfers ownership of a finished mesh, six quads per closed box. */
    public RigidQuads(RigVertices source, boolean opaqueBoxes) {
        this.source = source;
        int n = source.vertexCount();
        if ((n & 3) != 0) throw new IllegalArgumentException("Incomplete quad");
        solid = opaqueBoxes && n % 24 == 0;
        float r2 = 0;
        for (int i=0;i<n;i++) {
            float x=source.x(i), y=source.y(i), z=source.z(i);
            r2 = Math.max(r2, x*x+y*y+z*z);
        }
        radius=(float)Math.sqrt(r2);
        int[] kept = new int[n/4];
        int count=0;
        Box[] boxes = solid ? bounds(source) : null;
        for (int i=0;i<n;i+=4) {
            if (solid && hidden(boxes,i)) continue;
            kept[count++]=i;
        }
        exterior = Arrays.copyOf(kept,count);
    }

    public int vertices() { return source.vertexCount(); }
    public int exteriorVertices() { return exterior.length*4; }

    private record Box(float[] min,float[] max) {}

    // Do not use an enclosing AABB as an occluder for a rotated box (e.g. a gear spoke).
    private static Box[] bounds(RigVertices mesh) {
        var result=new Box[mesh.vertexCount()/24];
        for (int box=0;box<result.length;box++) {
            int start=24*box;
            float[] min={Float.MAX_VALUE,Float.MAX_VALUE,Float.MAX_VALUE};
            float[] max={-Float.MAX_VALUE,-Float.MAX_VALUE,-Float.MAX_VALUE};
            for (int i=start;i<start+24;i++) {
                min[0]=Math.min(min[0],mesh.x(i)); max[0]=Math.max(max[0],mesh.x(i));
                min[1]=Math.min(min[1],mesh.y(i)); max[1]=Math.max(max[1],mesh.y(i));
                min[2]=Math.min(min[2],mesh.z(i)); max[2]=Math.max(max[2],mesh.z(i));
            }
            int corners=0;
            for (int i=start;i<start+24;i++) {
                float x=mesh.x(i),y=mesh.y(i),z=mesh.z(i);
                if ((x!=min[0] && x!=max[0]) || (y!=min[1] && y!=max[1]) || (z!=min[2] && z!=max[2])) {
                    corners=0;
                    break;
                }
                corners |= 1 << ((x==min[0]?1:0) | (y==min[1]?2:0) | (z==min[2]?4:0));
            }
            if (corners==255) result[box]=new Box(min,max);
        }
        return result;
    }

    private boolean hidden(Box[] boxes,int i) {
        int box=i/24;
        Box own=boxes[box];
        if (own==null) return false;
        int axis=source.normalX(i)!=0 ? 0 : source.normalY(i)!=0 ? 1 : 2;
        float normal=axis==0?source.normalX(i):axis==1?source.normalY(i):source.normalZ(i);
        float plane=normal>0?own.max[axis]:own.min[axis];
        int u=(axis+1)%3,v=(axis+2)%3;
        for (Box b:boxes) {
            if (b==null || b==own || b.min[u]>own.min[u] || b.max[u]<own.max[u]
                    || b.min[v]>own.min[v] || b.max[v]<own.max[v]) continue;
            if (normal>0 ? b.min[axis]<=plane && b.max[axis]>plane
                         : b.min[axis]<plane && b.max[axis]>=plane) return true;
        }
        return false;
    }

    /** Reuse one scratch object per renderer. Eye is in the coordinate space after pose. */
    public static final class Writer {
        private final Vector3f point=new Vector3f(), normal=new Vector3f();

        /** Null eye selects two-sided exterior faces for shadows and other non-camera passes. */
        public int draw(RigidQuads mesh, PoseStack.Pose pose, VertexConsumer out, Vector3fc eye) {
            var m=pose.pose();
            var src=mesh.source;
            boolean facing=eye!=null && mesh.solid;
            boolean all=false;
            if (facing) {
                // Bound the transformed radius conservatively even for nonuniform scale.
                float scale2=m.m00()*m.m00()+m.m01()*m.m01()+m.m02()*m.m02()
                        +m.m10()*m.m10()+m.m11()*m.m11()+m.m12()*m.m12()
                        +m.m20()*m.m20()+m.m21()*m.m21()+m.m22()*m.m22();
                float reach=mesh.radius*(float)Math.sqrt(scale2)+.25f;
                all=!(eye.distanceSquared(m.m30(),m.m31(),m.m32())>reach*reach);
                facing=!all;
            }
            int end=all?src.vertexCount()/4:mesh.exterior.length;
            int written=0;
            for (int f=0;f<end;f++) {
                int i=all?f*4:mesh.exterior[f];
                pose.transformNormal(src.normalX(i),src.normalY(i),src.normalZ(i),normal);
                m.transformPosition(src.x(i),src.y(i),src.z(i),point);
                if (facing && normal.dot(point.x-eye.x(),point.y-eye.y(),point.z-eye.z())>.001f) continue;
                for (int j=i;j<i+4;j++) {
                    if (j!=i) m.transformPosition(src.x(j),src.y(j),src.z(j),point);
                    out.addVertex(point.x,point.y,point.z,-1,src.u(j),src.v(j),
                            src.overlay(j),src.light(j),normal.x,normal.y,normal.z);
                }
                written+=4;
            }
            return written;
        }
    }
}
