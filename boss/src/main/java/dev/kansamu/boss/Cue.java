package dev.kansamu.boss;

/** Tick interval [impact, end). All geometry is expressed in local blocks. */
public record Cue(int pulse, int warning, int impact, int end, Pattern shape,
                  float damage, double clearance) {
    public Cue {
        if (pulse < 0 || warning < 0 || impact < warning || end <= impact || shape == null
                || !(damage >= 0) || !(clearance > 0)) throw new IllegalArgumentException("Invalid cue");
    }
    public AttackWindow window() { return new AttackWindow(warning,impact,end); }
    public boolean live(double age) { return age >= impact && age < end; }
    public boolean visible(double age) { return age >= warning && age < end; }
    public boolean hits(double age, double right, double forward, double height) {
        return live(age) && Math.abs(height) < clearance && shape.contains(right, forward);
    }
    public double progress(double age) {
        return Math.clamp((age-warning) / Math.max(1,impact-warning), 0, 1);
    }
}
