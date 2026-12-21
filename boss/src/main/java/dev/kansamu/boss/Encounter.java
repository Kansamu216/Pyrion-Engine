package dev.kansamu.boss;

import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;

/** One server-side instance per fight. All times use integral simulation ticks. */
public final class Encounter<M extends Enum<M> & Encounter.Move> {
    public interface Move {
        int duration();
    }

    public interface ChainedMove extends Move {
        Combo<?> combo();
        @Override default int duration() { return combo().duration(); }
    }

    /** Units of focus can be broken by distinct hits or by a single strong counter. */
    public record BreakRule<M>(M channel, M stagger, int focus, int hitInterval) {
        public BreakRule {
            Objects.requireNonNull(channel);
            Objects.requireNonNull(stagger);
            if (channel == stagger || focus <= 0 || hitInterval < 0) throw new IllegalArgumentException("Break rule");
        }
    }

    public enum Counter { MISSED, WEAKENED, BROKEN }

    public record Threshold<M>(double fraction, M transition) {
        public Threshold {
            if (!(fraction > 0 && fraction < 1)) throw new IllegalArgumentException("health fraction");
            Objects.requireNonNull(transition);
        }
    }

    public record Frame<M>(int phase, M move, long start, float yaw, boolean transforming) {
        public float age(long tick, float partial) {
            return Math.max(0, tick - start + partial);
        }
    }

    private final List<Threshold<M>> thresholds;
    private final Set<UUID> contacts = new HashSet<>();
    private final M idle;
    private Frame<M> frame;
    private long lastTick = Long.MIN_VALUE;
    private int pulse;
    private int pressure;
    private long nextHit;

    public int pressure() { return pressure; }

    public Counter counter(BreakRule<M> rule, long tick, int power) {
        if (frame.move() != rule.channel() || tick < frame.start() || tick - frame.start() >= frame.move().duration()
                || power <= 0 || rule.stagger().duration() <= 0) return Counter.MISSED;
        if (power < rule.focus()) {
            if (tick < nextHit) return Counter.MISSED;
            nextHit = tick + rule.hitInterval();
        }
        if (power < rule.focus() - pressure) {
            pressure += power;
            return Counter.WEAKENED;
        }
        enter(rule.stagger(), tick, frame.yaw(), frame.phase(), false);
        return Counter.BROKEN;
    }

    public Encounter(M idle, List<Threshold<M>> stages) {
        this.idle = Objects.requireNonNull(idle);
        thresholds = List.copyOf(stages);
        double previous = 1;
        for (var stage : thresholds) {
            if (stage.fraction() >= previous || stage.transition() == idle || stage.transition().duration() <= 0)
                throw new IllegalArgumentException("Invalid phase order or transition");
            previous = stage.fraction();
        }
        restore(0);
    }

    public Frame<M> frame() { return frame; }

    /** Loading a world preserves progress but discards unannounced damage windows. */
    public void restore(int phase) {
        enter(idle, 0, 0, Math.clamp(phase, 0, thresholds.size()), false);
        lastTick = Long.MIN_VALUE;
    }

    public double nextThreshold() {
        return frame.phase() < thresholds.size() ? thresholds.get(frame.phase()).fraction() : 0;
    }

    public void cancel(long tick) {
        enter(idle, tick, frame.yaw(), frame.phase(), false);
    }

    /** A parry or a positional counter must still match the exact cast the defender saw. */
    public boolean interrupt(Frame<M> expected, long tick, M result) {
        if (expected != frame || frame.transforming() || frame.move() == idle || result == idle
                || tick < frame.start() || tick - frame.start() >= frame.move().duration() || result.duration() <= 0) return false;
        enter(result, tick, frame.yaw(), frame.phase(), false);
        return true;
    }

    public boolean cast(M move, long tick, float yaw) {
        if (frame.move() != idle || move == idle || move.duration() <= 0 || !Float.isFinite(yaw)) return false;
        enter(move, tick, yaw, frame.phase(), false);
        return true;
    }

    /** Only the current cast can turn. Its clock, paid hits and break progress stay intact. */
    public boolean steer(Frame<M> expected, float yaw) {
        if (expected!=frame || frame.move()==idle || frame.transforming() || !Float.isFinite(yaw)) return false;
        frame=new Frame<>(frame.phase(),frame.move(),frame.start(),yaw,false);
        return true;
    }

    /** Replace only future beats. Retain the cast clock, contact ownership and current heading. */
    public boolean branch(Frame<M> expected, long tick, M result) {
        if (expected != frame || tick != lastTick || frame.transforming() || frame.move() == idle
                || result == idle || result == frame.move()
                || !(frame.move() instanceof ChainedMove current) || !(result instanceof ChainedMove next)
                || !current.combo().canContinueAs(next.combo(), tick - frame.start())) return false;
        frame = new Frame<>(frame.phase(), result, frame.start(), frame.yaw(), false);
        return true;
    }

    private void enter(M move, long tick, float yaw, int phase, boolean transforming) {
        contacts.clear();
        pulse = 0;
        pressure = 0;
        nextHit = tick;
        frame = new Frame<>(phase, move, tick, yaw, transforming);
    }

    /** Health gates take priority over old attack events. A transition runs once per threshold. */
    public boolean advance(long tick, double healthFraction) {
        if (tick <= lastTick) return false;
        lastTick = tick;
        if (frame.move() != idle && tick - frame.start() >= frame.move().duration()) cancel(tick);
        int phase = frame.phase();
        if (!frame.transforming() && phase < thresholds.size() && healthFraction <= thresholds.get(phase).fraction()) {
            enter(thresholds.get(phase).transition(), tick, frame.yaw(), phase + 1, true);
        }
        return true;
    }

    /** Pulse indices increase within a cast. Repeated collision samples cannot double-hit. */
    public boolean contact(int index, UUID player) {
        if (frame.move() == idle || index < pulse) return false;
        if (frame.transforming()) {
            // A phase change cancels previous hits. Only a live beat authored
            // on the transition itself can spend a contact during that change.
            if (!(frame.move() instanceof ChainedMove change)) return false;
            long age = lastTick - frame.start();
            var beat = change.combo().active(age);
            if (beat == null || beat.cue().pulse() != index || !beat.cue().live(age)) return false;
        }
        if (index > pulse) {
            contacts.clear();
            pulse = index;
        }
        return contacts.add(player);
    }
}
