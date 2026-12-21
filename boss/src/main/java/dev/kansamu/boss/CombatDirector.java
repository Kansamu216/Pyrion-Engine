package dev.kansamu.boss;

import java.util.UUID;

/** Server-side observation and commitment for one combatant. The encounter owns
 * the move list and telegraphs. All time values use game ticks. */
public final class CombatDirector {
    public enum Intent { BASE, CLOSE, FLUSH, INTERCEPT, PURSUE }
    public record Plan(Intent intent, UUID target, long until) {}
    public record Lead(double x, double y, double z) {
        public static final Lead NONE = new Lead(0,0,0);
    }

    private CombatRead read = new CombatRead();
    private CombatRead.Habit habit;
    private UUID watching;
    private long seen = Long.MIN_VALUE;
    private int samples;
    private boolean inReach, swimming;
    private double px, py, pz, vy;
    private Plan plan;

    public void reset() {
        forget();
        plan = null;
    }

    public void forget() {
        watching = null;
        samples = 0;
        habit = null;
        vy = 0;
        seen = Long.MIN_VALUE;
    }

    /** Supply only visible positions. Switching target or teleporting must
     * never transfer intent, shield time or velocity to a different player. */
    public void observe(long now, UUID id, double selfX, double selfZ, double x, double y, double z,
                        boolean blocking, boolean restoring, boolean inReach, boolean swimming) {
        if (now==seen && id.equals(watching)) return;
        double dx=x-px, dy=y-py, dz=z-pz;
        if (!id.equals(watching) || now!=seen+1 || dx*dx+dy*dy+dz*dz>1) {
            read = new CombatRead();
            samples = 0;
            vy = 0;
        } else vy = vy*.65 + dy*.35;
        habit = read.observeTarget(now,selfX,selfZ,x,z,blocking,restoring);
        this.inReach = inReach;
        this.swimming = swimming;
        px=x; py=y; pz=z;
        watching=id;
        seen=now;
        samples = Math.min(60,samples+1);
    }

    private Intent choose(long now) {
        if (seen!=now || samples<8) return Intent.BASE;
        if (habit.bracing()) return Intent.FLUSH;
        if (habit.circling() || Math.abs(habit.lateral())>.115 || swimming && Math.abs(vy)>.095)
            return Intent.INTERCEPT;
        if (habit.withdrawing() || !inReach && habit.recovering()) return Intent.PURSUE;
        return inReach ? Intent.CLOSE : Intent.BASE;
    }

    /** Commit once, then leave the windup, contact and recovery intact.
     * An identical special response cannot be chained on adjacent beats. */
    public Plan commit(long now, int duration) {
        if (duration<=0) throw new IllegalArgumentException("duration");
        if (plan!=null && now<plan.until) return plan;
        var intent=choose(now);
        if (plan!=null && plan.until==now && plan.intent==intent && intent!=Intent.CLOSE)
            intent=Intent.BASE;
        plan=new Plan(intent,seen==now ? watching : null,now+duration);
        return plan;
    }

    /** Sample once when a warning starts. The caller stores the resulting point. */
    public Lead lead(long now, double ticks, double maxDistance) {
        if (plan==null || now>=plan.until || now!=seen || samples<8 || !watching.equals(plan.target)
                || plan.intent!=Intent.INTERCEPT && plan.intent!=Intent.PURSUE) return Lead.NONE;
        double x=read.velocityX(), y=swimming ? vy : 0, z=read.velocityZ();
        double speed=Math.sqrt(x*x+y*y+z*z);
        if (speed<.025) return Lead.NONE;
        double scale=Math.min(ticks,maxDistance/speed);
        return new Lead(x*scale,y*scale,z*scale);
    }
}
