package dev.kansamu.fx;

/** Right-handed local coordinates. No host object or matrix is retained. */
public record FxPoint(double x, double y, double z) {
    public static final FxPoint ZERO = new FxPoint(0,0,0);
    public static final FxPoint X = new FxPoint(1,0,0);
    public static final FxPoint Y = new FxPoint(0,1,0);
    public static final FxPoint Z = new FxPoint(0,0,1);
    public FxPoint {
        if (!(Double.isFinite(x) && Double.isFinite(y) && Double.isFinite(z)))
            throw new IllegalArgumentException("Non-finite point");
    }
    public FxPoint add(FxPoint v) { return new FxPoint(x+v.x, y+v.y, z+v.z); }
    public FxPoint scale(double s) { return new FxPoint(x*s,y*s,z*s); }
    public double length() { return Math.sqrt(x*x+y*y+z*z); }
}
