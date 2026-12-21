package dev.kansamu.boss;

/** Continuous animation envelopes sampled against the shared attack clock. */
public final class Curve {
    private Curve() {}
    public static float ease(float time, float start, float end) {
        if (!(end > start)) throw new IllegalArgumentException("Keyframes must be ordered");
        float x = Math.clamp((time - start) / (end - start), 0f, 1f);
        return x*x*(3-2*x);
    }
    public static float hold(float time, float start, float peak, float release, float end) {
        return ease(time,start,peak) * (1 - ease(time,release,end));
    }

    /** Cubic keyframes. Carry speed across intermediate poses and brake at reversals. */
    public static final class Track {
        private final float[] time, value, slope;

        public Track(float... keys) {
            if (keys.length<4 || keys.length%2!=0) throw new IllegalArgumentException("Expected time/value pairs");
            int n=keys.length/2;
            time=new float[n];
            value=new float[n];
            slope=new float[n];
            float previous=0;
            for (int i=0;i<n;i++) {
                time[i]=keys[2*i];
                value[i]=keys[2*i+1];
                if (!Float.isFinite(time[i]) || !Float.isFinite(value[i]) || (i>0 && time[i]<=time[i-1]))
                    throw new IllegalArgumentException("Invalid motion keys");
                if (i==0) continue;
                float speed=(value[i]-value[i-1])/(time[i]-time[i-1]);
                if (previous*speed>0) slope[i-1]=2*previous*speed/(previous+speed);
                previous=speed;
            }
        }

        public float at(float t) {
            if (t<=time[0]) return value[0];
            int i=1;
            while (i<time.length && t>=time[i]) i++;
            if (i==time.length) return value[i-1];
            float dt=time[i]-time[i-1];
            float u=(t-time[i-1])/dt;
            float v=1-u;
            return value[i-1]+(value[i]-value[i-1])*u*u*(3-2*u)
                    +dt*u*v*(v*slope[i-1]-u*slope[i]);
        }
    }
}
