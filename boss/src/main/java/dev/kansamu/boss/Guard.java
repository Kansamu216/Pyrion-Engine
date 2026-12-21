package dev.kansamu.boss;

/** Directional posture checks, with all distances measured from the centre of the actor. */
public record Guard(double reach, double rearHalfAngle, int parryTicks) {
    public Guard {
        if (!(reach > 0 && rearHalfAngle > 0 && rearHalfAngle < Math.PI) || parryTicks < 1)
            throw new IllegalArgumentException("Guard parameters");
    }

    public boolean behind(double x, double z, double facing) {
        double distance = Math.hypot(x, z);
        return distance > 0 && distance <= reach &&
                x * Math.sin(facing) + z * Math.cos(facing) < -distance * Math.cos(rearHalfAngle);
    }

    public boolean parried(boolean blocking, int raisedTicks, double facingDot) {
        return blocking && raisedTicks >= 0 && raisedTicks <= parryTicks && facingDot >= .5;
    }
}
