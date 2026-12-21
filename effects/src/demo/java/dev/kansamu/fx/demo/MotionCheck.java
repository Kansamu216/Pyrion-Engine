package dev.kansamu.fx.demo;

import dev.kansamu.fx.*;

/** Replaying the score at different refresh rates must not alter the pose at any shared instant. */
public final class MotionCheck {
    static void check(boolean ok) { if(!ok)throw new AssertionError("Invalid gesture"); }

    private static void pixelGeometry() {
        var budget = new FxBudget(7);
        var fields = new FxFields(budget,1,FxFields.Style.PIXEL);
        var center = new FxPoint(-1,2,4);
        fields.band(FxFields.Material.SECTOR,center,FxPoint.X,FxPoint.Z,FxPoint.ZERO,
                0,4.9,-1.68,3.36,0xffad3c,.9,.62,55.25,.25);
        fields.shard(center,.08,.12,.68,0x40fbff,1);
        fields.shard(center,.08,.12,.68,0x40fbff,1);
        int[] counts = new int[4];
        fields.flush((p,u,v,ink) -> {
            int id=ink.shaderId();
            check(id>=0 && id<=32767 && (id&8)!=0);
            if ((id&7)==FxFields.Material.SECTOR.ordinal()) {
                check(Math.abs(u-(p.x()-center.x()))<.00001 && Math.abs(v-(p.z()-center.z()))<.00001);
                check(Math.abs((id>>4)/64.0-4.9)<.008);
                check(Math.abs((ink.erosion()>>7)*Math.TAU/255.0-3.36)<.013);
                check((ink.erosion()&127)==32 && ink.clock()==7072);
                counts[0]++;
            } else {
                check((id&7)==FxFields.Material.STAR.ordinal() && (id>>4)>0);
                counts[id>>4]++;
            }
        });
        check(java.util.Arrays.equals(counts,new int[]{4,8,8,8}) && fields.empty());
        // A full ring changes topology to reduce overdraw. Its texture coordinates must still
        // be local block distances. A small budget falls back to the same art on one quad.
        for (int stride : new int[]{1,2,4}) {
            var b=new FxBudget(32);
            b.reset(stride);
            var ring=new FxFields(b,1,FxFields.Style.PIXEL);
            ring.band(FxFields.Material.FOAM,center,FxPoint.X,FxPoint.Z,FxPoint.ZERO,
                    8.4,10,0,Math.TAU,0x22fafa,1,0,45,0);
            int[] vertices={0};
            ring.flush((p,u,v,ink) -> {
                check(Math.abs(Math.hypot(p.x()-center.x(),p.z()-center.z())-Math.hypot(u,v))<.00001);
                check((ink.erosion()>>7)==255 && (ink.shaderId()>>4)==640);
                vertices[0]++;
            });
            check(vertices[0]==(stride==1 ? 128 : 4));
        }
        System.out.println("Pixel grid, radius, angle, full prism admission and ring LOD verified");
    }

    public static void main(String[] args) {
        pixelGeometry();
        for (FxGesture g : new FxGesture[]{FxGesture.sweep(new FxPulse(0,17,27,35)),
                FxGesture.impact(new FxPulse(0,18,32,48))}) {
            var p=g.timing();
            check(g.at(p.warn()).turn()==0 && g.at(p.end()).turn()==1);
            check(g.at(p.end()).light()==0 && g.at(p.end()).effort()==0);
            double peak=0;
            for (int frame=0;frame<=360;frame++) {
                float t=frame/6f;
                var pose=g.at(t);
                check(Float.isFinite(pose.turn()) && Math.abs(pose.effort())<=1);
                check(pose.light()>=0 && pose.light()<=1);
                if(t>=p.hit() && t<p.release())peak=Math.max(peak,pose.light());
                if(frame%4==0) {
                    check(pose.equals(g.at(frame/4*20f/30)));
                    check(pose.equals(g.at(frame/2*20f/60)));
                }
            }
            check(peak>.99);
            for(float mark : new float[]{p.hit(),p.release()}) {
                var l=g.at(mark-.001f); var r=g.at(mark+.001f);
                check(Math.abs(l.turn()-r.turn())<.002f && Math.abs(l.effort()-r.effort())<.004f);
            }
        }
        System.out.println("Gesture curves verified at 30, 60 and 120 fps");
    }
}
