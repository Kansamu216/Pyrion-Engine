package dev.kansamu.boss;

/** Server collision and client outlines consume the same boss-local shapes. Forward is +Z. */
public sealed interface Pattern {
    boolean contains(double x, double z);
    void trace(Line sink);

    @FunctionalInterface interface Line {
        void segment(double x, double z, double endX, double endZ);
    }

    record Arc(double inner, double outer, double halfAngle) implements Pattern {
        public Arc {
            if (!(inner >= 0 && outer > inner && halfAngle > 0 && halfAngle <= Math.PI))
                throw new IllegalArgumentException("Arc bounds");
        }
        public Arc(double inner, double outer) { this(inner, outer, Math.PI); }
        public boolean contains(double x, double z) {
            double d = x*x + z*z;
            return d >= inner*inner && d <= outer*outer && Math.abs(Math.atan2(x,z)) <= halfAngle;
        }
        public void trace(Line sink) {
            int count = Math.max(12, (int)Math.ceil(halfAngle * 20));
            for (int i=0; i<count; i++) {
                double a = halfAngle * (2.0*i/count - 1);
                double b = halfAngle * (2.0*(i+1)/count - 1);
                double x = Math.sin(a), z = Math.cos(a), u = Math.sin(b), v = Math.cos(b);
                sink.segment(x*outer, z*outer, u*outer, v*outer);
                if (inner > 0) sink.segment(x*inner, z*inner, u*inner, v*inner);
            }
            if (halfAngle < Math.PI) {
                double x = Math.sin(halfAngle), z = Math.cos(halfAngle);
                sink.segment(x*inner, z*inner, x*outer, z*outer);
                sink.segment(-x*inner, z*inner, -x*outer, z*outer);
            }
        }
    }

    record Strip(double x, double z, double endX, double endZ, double width) implements Pattern {
        public Strip {
            if (!(width > 0 && Math.hypot(endX-x,endZ-z) > 0)) throw new IllegalArgumentException("Strip bounds");
        }
        public boolean contains(double px, double pz) {
            double dx = endX-x, dz = endZ-z;
            double dot = (px-x)*dx + (pz-z)*dz;
            return dot >= 0 && dot <= dx*dx + dz*dz &&
                    Math.abs((px-x)*dz - (pz-z)*dx) <= width*.5*Math.hypot(dx,dz);
        }
        public void trace(Line sink) {
            double scale = width*.5/Math.hypot(endX-x,endZ-z);
            double u = scale*(endZ-z), v = scale*(x-endX);
            sink.segment(x+u,z+v,endX+u,endZ+v);
            sink.segment(x-u,z-v,endX-u,endZ-v);
            sink.segment(x+u,z+v,x-u,z-v);
            sink.segment(endX+u,endZ+v,endX-u,endZ-v);
        }
    }
}
