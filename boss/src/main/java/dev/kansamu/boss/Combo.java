package dev.kansamu.boss;

import java.util.List;
import java.util.Objects;

/** A cast consists of ordered, non-overlapping hits. Angles are radians relative to the locked aim. */
public record Combo<K>(int duration, List<Beat<K>> beats) implements Encounter.Move {
    public record Beat<K>(K kind, Cue cue, double angle) {
        public Beat {
            Objects.requireNonNull(kind);
            Objects.requireNonNull(cue);
            if (!Double.isFinite(angle)) throw new IllegalArgumentException("Beat rotation");
        }

        public boolean hits(double age, double x, double z, double height, double facing) {
            double sin = Math.sin(facing + angle), cos = Math.cos(facing + angle);
            return cue.hits(age, x*cos - z*sin, x*sin + z*cos, height);
        }

        /** Intersect the part of an arc crossed since the previous simulation sample. */
        public boolean swept(double x, double z, double facing, int direction, double from, double to) {
            var arc = (Pattern.Arc)cue.shape();
            double bearing = Math.IEEEremainder(Math.atan2(x,z)-facing-angle,2*Math.PI);
            double along = (1-direction*bearing/arc.halfAngle())*.5;
            double margin = Math.atan2(.47,Math.hypot(x,z))/(2*arc.halfAngle());
            return along>=from-margin && along<=to+margin;
        }

        /** Wind up, hold, then release through the impact, with independent recovery. */
        public float swing(float age, int rise, int release, int recover) {
            int start = cue.warning(), hit = cue.impact();
            float draw = Curve.ease(age, start, Math.min(start + rise, hit - release));
            float strike = Curve.ease(age, hit - release, hit + 1);
            float settle = Curve.ease(age, hit + 1, hit + 1 + recover);
            return (draw - 2 * strike) * (1 - settle);
        }
    }

    public Combo {
        beats = List.copyOf(beats);
        if (duration < 0) throw new IllegalArgumentException("Negative duration");
        int previousEnd = 0, previousPulse = -1;
        for (var beat : beats) {
            Cue cue = beat.cue();
            if (cue.warning() < previousEnd || cue.end() > duration || cue.pulse() <= previousPulse)
                throw new IllegalArgumentException("Overlapping or unordered beats");
            previousEnd = cue.end();
            previousPulse = cue.pulse();
        }
    }

    public Beat<K> active(double age) {
        for (var beat : beats) if (beat.cue().visible(age)) return beat;
        return null;
    }

    /** A different finish can only be chosen in the gap after identical, completed beats. */
    boolean canContinueAs(Combo<?> next, long age) {
        int count = Math.min(beats.size(), next.beats.size());
        for (int i = 0; i < count; i++) {
            var current = beats.get(i);
            var replacement = next.beats.get(i);
            if (age < current.cue().warning() && age < replacement.cue().warning()) return i > 0;
            if (age < current.cue().end() || !current.equals(replacement)) return false;
        }
        // An opener can also end in normal recovery if the player escapes.
        return count>0 && count<next.beats.size() && age<duration && age<next.beats.get(count).cue().warning();
    }
}
