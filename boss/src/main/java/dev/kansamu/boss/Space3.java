package dev.kansamu.boss;

/** Local coordinates for airborne and submerged attacks. Positive pitch points down. */
public record Space3(double x, double y, double z) {
    public static Space3 forward(double yawDegrees, double pitchDegrees) {
        double yaw = Math.toRadians(yawDegrees);
        double pitch = Math.toRadians(pitchDegrees);
        return new Space3(-Math.sin(yaw) * Math.cos(pitch), -Math.sin(pitch), Math.cos(yaw) * Math.cos(pitch));
    }

    private double length() {
        double norm = Math.sqrt(x * x + y * y + z * z);
        if (!(norm > 0) || !Double.isFinite(norm)) throw new IllegalArgumentException("Missing direction");
        return norm;
    }

    /** Transform a displacement, keeping roll stable when looking vertically. */
    public Space3 local(double right, double forward, double up) {
        double length = length();
        double horizontal = Math.hypot(x, z);
        double cosine = horizontal < 1e-10 ? 1 : z / horizontal;
        double sine = horizontal < 1e-10 ? 0 : x / horizontal;
        double ground = (forward * horizontal - up * y) / length;
        return new Space3(cosine * right + sine * ground, (forward * y + up * horizontal) / length,
                -sine * right + cosine * ground);
    }

    /** Reuse planar cues, including their contact windows, in the plane of the weapon. */
    public boolean hits(Cue cue, double age, double dx, double dy, double dz) {
        double length = length();
        double horizontal = Math.hypot(x, z);
        double cosine = horizontal < 1e-10 ? 1 : z / horizontal;
        double sine = horizontal < 1e-10 ? 0 : x / horizontal;
        double ground = dx * sine + dz * cosine;
        return cue.hits(age, dx * cosine - dz * sine, (ground * horizontal + dy * y) / length,
                (dy * horizontal - ground * y) / length);
    }

    /** Point against a capsule swept from the previous position over a single tick. */
    public static boolean swept(double dx, double dy, double dz, double stepX, double stepY, double stepZ, double radius) {
        double span = stepX * stepX + stepY * stepY + stepZ * stepZ;
        double t = span == 0 ? 0 : Math.clamp((dx * stepX + dy * stepY + dz * stepZ) / span, 0, 1);
        dx -= stepX * t;
        dy -= stepY * t;
        dz -= stepZ * t;
        return radius >= 0 && dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    public boolean cone(double dx, double dy, double dz, double reach, double halfAngle) {
        double distance = Math.sqrt(dx * dx + dy * dy + dz * dz);
        return distance <= reach && x * dx + y * dy + z * dz >= distance * length() * Math.cos(halfAngle);
    }
}
