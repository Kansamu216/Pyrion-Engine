package dev.kansamu.fx.minecraft;

import com.mojang.blaze3d.vertex.PoseStack;
import org.joml.Vector3f;

/** CPU-only regression fixture. No window, texture atlas or GPU required. */
public final class RigidQuadsCheck {
    private static void box(RigVertices v,float x,float size,float angle) {
        for (int axis=0;axis<3;axis++) for(int sign : new int[]{-1,1}) {
            var normal=new Vector3f().setComponent(axis,sign).rotateZ(angle);
            for(int corner=0;corner<4;corner++) {
                var p=new Vector3f().setComponent(axis,sign*size)
                        .setComponent((axis+1)%3,corner==0 || corner==3 ? -size : size)
                        .setComponent((axis+2)%3,corner<2 ? -size : size)
                        .rotateZ(angle).add(x,0,0);
                v.addVertex(p.x,p.y,p.z,-1,0,0,0,0x00f00090,normal.x,normal.y,normal.z);
            }
        }
    }

    private static void require(boolean ok,String why) {
        if (!ok) throw new AssertionError(why);
    }

    public static void main(String[] args) {
        var palette=new PosePalette<String>();
        var root=new PoseStack();
        var frame=new Object();
        palette.begin(frame,31,.75f,root.last());
        root.pushPose();
        root.scale(2,1,3);
        root.translate(1,0,0);
        palette.add("leg",root.last());
        root.translate(5,0,0);
        root.popPose();
        require(!palette.matches(frame,31,.75f,root.last()),"incomplete pose");
        palette.finish();
        require(palette.matches(frame,31,.75f,root.last()) && palette.size()==1
                && palette.pose(0).pose().m30()==2 && palette.key(0).equals("leg"),"snapshot isolation");
        require(palette.pose(0).transformNormal(1,0,0,new Vector3f()).x==1,"normal trust");
        require(!palette.matches(new Object(),31,.75f,root.last())
                && !palette.matches(frame,32,.75f,root.last())
                && !palette.matches(frame,31,.5f,root.last()),"stale pose");
        root.translate(0,0,1);
        require(!palette.matches(frame,31,.75f,root.last()),"different camera");
        palette.begin(frame,31,.75f,root.last());
        require(palette.size()==0,"old attachments cleared");
        var v=new RigVertices();
        box(v,0,1,0);
        box(v,2,1,0);
        var solid=new RigidQuads(v,true);
        var cutout=new RigidQuads(v,false);
        var pose=new PoseStack();
        var writer=new RigidQuads.Writer();
        var eye=new Vector3f(0,0,20);
        require(solid.exteriorVertices()==40,"shared contact");
        require(writer.draw(solid,pose.last(),new RigVertices(),null)==40,"shadow silhouette");
        require(writer.draw(solid,pose.last(),new RigVertices(),new Vector3f())==48,"inside");
        require(writer.draw(cutout,pose.last(),new RigVertices(),eye)==48,"alpha");
        var out=new RigVertices();
        require(writer.draw(solid,pose.last(),out,eye)==8,"perspective front faces");
        require(out.normalZ(0)==1 && out.light(0)==0x00f00090,"normal and warm light");
        pose.scale(1,2,.5f);
        require(writer.draw(solid,pose.last(),new RigVertices(),eye)==8,"nonuniform scale");
        var rotated=new RigVertices();
        box(rotated,0,1,.46f);
        box(rotated,0,.6f,0);
        require(new RigidQuads(rotated,true).exteriorVertices()==48,"rotated bounds");
        var partial=new RigVertices();
        box(partial,0,1,0);
        box(partial,1.5f,.5f,0);
        require(new RigidQuads(partial,true).exteriorVertices()==44,"partial overlap");
        System.out.println("RigidQuads passed: contact, shadow, inside, alpha, orientation, scale, light, rotated, partial");
    }
}
