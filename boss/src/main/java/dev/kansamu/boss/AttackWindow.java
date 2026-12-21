package dev.kansamu.boss;

/** One local tick domain. The renderer can seek freely without firing game events. */
public record AttackWindow(int warning, int impact, int end) {
    public AttackWindow {
        if (warning < 0 || impact < warning || end <= impact) throw new IllegalArgumentException("Invalid attack window");
    }

    public static float age(long now, long start, float partial, int duration) {
        return Math.clamp((now - start) + partial, 0f, (float)duration);
    }

    public boolean live(double age) { return age >= impact && age < end; }
    public boolean warningAt(double age) { return age >= warning && age < impact; }
    public int span() { return end - impact; }
    public float offset(float age) { return age - impact; }
    public float charge(float age) {
        return age >= impact ? 1 : Math.max(0, (age-warning)/Math.max(1,impact-warning));
    }

    /** Marks in (previous,current], including coincident warning and impact. Reset previous per cast. */
    public static final int WARN = 1, HIT = 2, EXIT = 4;
    public int crossed(double previous, double current) {
        if (!(current > previous)) return 0;
        return (previous < warning && current >= warning ? WARN : 0)
                | (previous < impact && current >= impact ? HIT : 0)
                | (previous < end && current >= end ? EXIT : 0);
    }
}
