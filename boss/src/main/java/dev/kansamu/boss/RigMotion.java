package dev.kansamu.boss;

/** Stateless rig sampling, radians. Angles act on a vector in X, Y, Z order.
 * Author revolutions as their own channel, then blend local joint orientations. */
public final class RigMotion {
    private RigMotion() {}

    public record Angles(float x, float y, float z) {}
    public record Bend(double shoulder, double elbow) {}

    /** Triangulate the arm in its bend plane. Clamp unreachable targets to the nearest pose. */
    public static Bend reach(double upper, double lower, double distance) {
        if (!(upper>0 && lower>0 && distance>=0 && Double.isFinite(upper+lower+distance)))
            throw new IllegalArgumentException("Invalid bone lengths");
        double d = Math.clamp(distance, Math.abs(upper-lower), upper+lower);
        double bend = Math.acos(Math.clamp((d*d-upper*upper-lower*lower)/(2*upper*lower),-1,1));
        double swing = Math.atan2(lower*Math.sin(bend),upper+lower*Math.cos(bend));
        return new Bend(swing,bend);
    }

    /** Zero velocity and acceleration at both ends of a crossfade. */
    public static float weight(float time,float start,float end) {
        if (!(end>start)) throw new IllegalArgumentException("Invalid fade range");
        float u=Math.clamp((time-start)/(end-start),0,1);
        return Math.clamp(u*u*u*(10+u*(6*u-15)),0f,1f);
    }

    /** Short damped continuation of a keyed motion, independent of render history. */
    public static float follow(Curve.Track track,float t,float delay,float overshoot) {
        float value=track.at(t-delay);
        return value+overshoot*(value-track.at(t-2*delay));
    }

    private record Rotation(double x,double y,double z,double w) {
        static Rotation from(Angles r) {
            double sx=Math.sin(.5*r.x),cx=Math.cos(.5*r.x);
            double sy=Math.sin(.5*r.y),cy=Math.cos(.5*r.y);
            double sz=Math.sin(.5*r.z),cz=Math.cos(.5*r.z);
            return new Rotation(sx*cy*cz-cx*sy*sz,cx*sy*cz+sx*cy*sz,
                    cx*cy*sz-sx*sy*cz,cx*cy*cz+sx*sy*sz);
        }

        Angles angles() {
            double n=x*x+y*y+z*z+w*w;
            double s=Math.clamp(2*(w*y-z*x)/n,-1,1);
            if (Math.abs(s)>1-1e-12)
                return new Angles((float)(2*Math.atan2(x,w)),(float)Math.copySign(Math.PI/2,s),0);
            return new Angles((float)Math.atan2(2*(w*x+y*z),n-2*(x*x+y*y)),(float)Math.asin(s),
                    (float)Math.atan2(2*(w*z+x*y),n-2*(y*y+z*z)));
        }
    }

    public static Angles blend(Angles from,Angles to,float amount) {
        if (amount<=0) return from;
        if (amount>=1) return to;
        var a=Rotation.from(from);
        var b=Rotation.from(to);
        double dot=a.x*b.x+a.y*b.y+a.z*b.z+a.w*b.w;
        double l=1-amount,r=amount;
        if (Math.abs(dot)<.9995) {
            double angle=Math.acos(Math.abs(dot)),inv=1/Math.sin(angle);
            l=Math.sin((1-amount)*angle)*inv;
            r=Math.sin(amount*angle)*inv;
        }
        if (dot<0) r=-r;
        return new Rotation(l*a.x+r*b.x,l*a.y+r*b.y,l*a.z+r*b.z,l*a.w+r*b.w).angles();
    }
}
