package dev.kansamu.boss;

import java.util.Arrays;
import dev.kansamu.boss.RigMotion.Angles;

/**
 * One playback instance per actor. Sample in ticks, in a local +Z forward frame.
 * Mix the animated hierarchy and foot goals first, then solve support and IK.
 * The render clock is independent of move age (which may reset on a branch).
 */
public final class BodyMotion {
    public record Joint(float x,float y,float z,Angles rotation) {
        private Joint mix(Joint b,float w) {
            return new Joint(x+w*(b.x-x),y+w*(b.y-y),z+w*(b.z-z),RigMotion.blend(rotation,b.rotation,w));
        }
    }
    public record Foot(float x,float lift,float z,float yaw,float pitch,float load) {}
    public record Support(float x,float z,float weight) {}

    private static final class Contact {
        double x,z;
        float yaw,dx,dz,twist;
        double release;
        boolean down;
        Foot result;
    }
    private final Contact[] contacts;
    private final Joint[] last,previous,source,velocities;
    private double time=Double.NaN,fadeStart,dt,rootX,rootZ,cos,sin;
    private float heading,unit,duration;
    private Object clip;
    private boolean duplicate;

    public BodyMotion(int joints,int feet) {
        contacts=new Contact[feet];
        Arrays.setAll(contacts,i->new Contact());
        last=new Joint[joints+feet];
        previous=new Joint[last.length];
        source=new Joint[last.length];
        velocities=new Joint[last.length];
    }

    public void begin(Object action,double clock,float fade,double x,double z,float yaw,float blocksPerUnit) {
        if (!(fade>0 && blocksPerUnit>0 && Double.isFinite(clock))) throw new IllegalArgumentException();
        double delta=clock-time;
        duplicate=delta==0 && action==clip;
        if (duplicate) return; // Direct, instanced and translucent passes can share a sample.
        if (!Double.isFinite(delta) || delta<0 || delta>3 || Math.hypot(x-rootX,z-rootZ)>4) {
            Arrays.fill(last,null);
            Arrays.fill(previous,null);
            Arrays.fill(source,null);
            for (var c:contacts) { c.down=false; c.release=Double.NEGATIVE_INFINITY; }
            duration=0;
        } else if (action!=clip) {
            fadeStart=time;
            duration=fade;
            for (int i=0;i<last.length;i++) {
                Joint a=previous[i],b=last[i];
                source[i]=b;
                if (a!=null && b!=null && dt>.001) {
                    // Carry the outgoing tangent for a short, bounded follow-through.
                    velocities[i]=new Joint(speed(a.x,b.x),speed(a.y,b.y),speed(a.z,b.z),
                            new Angles(rate(a.rotation.x(),b.rotation.x()),rate(a.rotation.y(),b.rotation.y()),
                                    rate(a.rotation.z(),b.rotation.z())));
                } else velocities[i]=null;
            }
        }
        clip=action;
        dt=delta;
        time=clock;
        rootX=x; rootZ=z; heading=yaw; unit=blocksPerUnit;
        cos=Math.cos(yaw); sin=Math.sin(yaw);
    }
    private float speed(float a,float b) { return (float)Math.clamp((b-a)/dt,-1.8,1.8); }
    private float rate(float a,float b) {
        return (float)Math.clamp(Math.IEEEremainder(b-a,2*Math.PI)/dt,-.24,.24);
    }

    /** Local rotations in XYZ application order. Use separate joints for unwrapped spin. */
    public Joint joint(int index,float x,float y,float z,float rx,float ry,float rz) {
        if (duplicate && last[index]!=null) return last[index];
        Joint pose=new Joint(x,y,z,new Angles(rx,ry,rz));
        float age=(float)(time-fadeStart);
        var a=source[index];
        if (a!=null && age<duration) {
            var v=velocities[index];
            if (v!=null) {
                float d=(float)(1.4*(1-Math.exp(-age/1.4)));
                a=new Joint(a.x+d*v.x,a.y+d*v.y,a.z+d*v.z,new Angles(a.rotation.x()+d*v.rotation.x(),
                        a.rotation.y()+d*v.rotation.y(),a.rotation.z()+d*v.rotation.z()));
            }
            pose=a.mix(pose,RigMotion.weight(age,0,duration));
        }
        previous[index]=last[index];
        return last[index]=pose;
    }

    /** Anchor the sole in world space. Unload on toe-off and release smoothly on overreach. */
    public Foot foot(int index,float x,float lift,float z,float yaw,float pitch,boolean free,float reach) {
        var c=contacts[index];
        if (duplicate && c.result!=null) return c.result;
        Joint goal=joint(last.length-contacts.length+index,x,lift,z,pitch,yaw,0);
        x=goal.x; lift=Math.max(0,goal.y); z=goal.z; yaw=goal.rotation.y(); pitch=goal.rotation.x();
        boolean down=!free && lift<.02f;
        if (down && !c.down) {
            c.x=rootX+unit*(cos*x+sin*z);
            c.z=rootZ+unit*(cos*z-sin*x);
            c.yaw=yaw+heading;
        }
        if (down) {
            double dx=(c.x-rootX)/unit,dz=(c.z-rootZ)/unit;
            c.dx=(float)(cos*dx-sin*dz)-x;
            c.dz=(float)(cos*dz+sin*dx)-z;
            c.twist=(float)Math.IEEEremainder(c.yaw-heading-yaw,Math.PI*2);
            float loss=RigMotion.weight((float)Math.hypot(c.dx,c.dz),reach*.55f,reach);
            c.dx*=1-loss; c.dz*=1-loss; c.twist*=1-loss;
            if (loss>=1) down=false;
        } else if (c.down) c.release=time;
        c.down=down;
        float hold=down ? 1 : 1-RigMotion.weight((float)(time-c.release),0,1.85f);
        float load=free ? 0 : 1-RigMotion.weight(lift,0,1.8f);
        return c.result=new Foot(x+c.dx*hold,lift,z+c.dz*hold,yaw+c.twist*hold,pitch,load);
    }

    public record Stride(float forward,float lift) {}

    /** The stance travels backwards at ground speed. During recovery the foot passes
     * the body and decelerates into contact with the same ground-relative velocity. */
    public static Stride stride(float turns,float stance,float length) {
        if (!(stance>0 && stance<1)) throw new IllegalArgumentException();
        float phase=turns-(float)Math.floor(turns);
        float u=Math.clamp((phase-stance)/(1-stance),0,1);
        float rise=4*u*(1-u);
        return new Stride(length*(.5f*stance-phase+RigMotion.weight(u,0,1)),rise*rise);
    }

    /** Project the load onto the weighted contact centroid, fading to zero in flight. */
    public Support support() {
        float x=0,z=0,w=0;
        for (var c:contacts) {
            Foot p=c.result;
            x+=p.x*p.load; z+=p.z*p.load; w+=p.load;
        }
        return new Support(x/Math.max(w,1),z/Math.max(w,1),w);
    }
}
