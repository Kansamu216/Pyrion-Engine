package dev.kansamu.boss;

/** Short, server-side memory for one visible opponent. Angles are measured in world space. */
public final class CombatRead {
    private long last = Long.MIN_VALUE;
    private double range, bearing, retreat, orbit;
    private double lastX, lastZ, velocityX, velocityZ;
    private int shield, healing;

    public record Habit(double retreat, double orbit, int shieldTicks, int healingTicks, double lateral) {
        public Habit(double retreat, double orbit, int shieldTicks, int healingTicks) {
            this(retreat,orbit,shieldTicks,healingTicks,0);
        }
        public boolean recovering() { return healingTicks >= 6 && healingTicks <= 21; }
        public boolean bracing() { return shieldTicks >= 18; }
        public boolean withdrawing() { return retreat >= 1.65; }
        public boolean circling() { return Math.abs(orbit) >= .73; }
    }

    /** Compare both samples from the observer's current position. A boss
     * sidestep or lunge must not look like the player dodged or rushed in. */
    public Habit observeTarget(long tick, double selfX, double selfZ, double x, double z,
                               boolean blocking, boolean restoring) {
        if (tick==last) return habit();
        if (last!=Long.MIN_VALUE && tick==last+1) {
            range=Math.hypot(lastX-selfX,lastZ-selfZ);
            bearing=Math.atan2(lastX-selfX,lastZ-selfZ);
            velocityX=.65*velocityX+.35*(x-lastX);
            velocityZ=.65*velocityZ+.35*(z-lastZ);
        } else {
            velocityX=velocityZ=0;
        }
        lastX=x;
        lastZ=z;
        return observe(tick,Math.hypot(x-selfX,z-selfZ),Math.atan2(x-selfX,z-selfZ),blocking,restoring);
    }

    public double velocityX() { return velocityX; }
    public double velocityZ() { return velocityZ; }

    public Habit observe(long tick, double distance, double angle, boolean blocking, boolean restoring) {
        if (last != Long.MIN_VALUE && tick == last) return habit();
        if (last == Long.MIN_VALUE || tick != last + 1) {
            shield = healing = 0;
            retreat = orbit = 0;
        } else {
            // Weight recent movement more heavily. A teleport is not a dodge.
            double delta = Math.IEEEremainder(angle - bearing, 2 * Math.PI);
            retreat = Math.abs(distance-range) > 1 ? 0 : retreat * .92 + distance-range;
            orbit = Math.abs(delta) > .65 ? 0 : orbit * .92 + delta;
        }
        last = tick;
        range = distance;
        bearing = angle;
        shield = blocking ? Math.min(60,shield+1) : 0;
        healing = restoring ? Math.min(60,healing+1) : 0;
        return habit();
    }

    private Habit habit() {
        double side=velocityX*Math.cos(bearing)-velocityZ*Math.sin(bearing);
        return new Habit(retreat,orbit,shield,healing,Math.abs(side)>.6 ? 0 : side);
    }
}
