package dev.kansamu.boss;

import java.util.UUID;

/** Feedback for one announced action. Never learn from a spectator, another
 * player, an interrupted attack, or an incomplete observation. */
public final class AttackExchange<M> {
    public enum Result { NONE, MISSED, LANDED, PARRIED }

    private UUID target;
    private M move;
    private long deadline;
    private Result result=Result.NONE;

    public void begin(UUID id, M move, long deadline) {
        this.target=id;
        this.move=move;
        this.deadline=deadline;
        result=Result.MISSED;
    }

    public void landed(UUID id) {
        if (id.equals(target) && result!=Result.PARRIED) result=Result.LANDED;
    }

    public void parried(UUID id) {
        if (id.equals(target)) result=Result.PARRIED;
    }

    public void cancel() {
        target=null;
        move=null;
        result=Result.NONE;
    }

    public UUID target() { return target; }

    public Result finish(UUID id, M expected, long now) {
        Result outcome = id.equals(target) && expected==move && now==deadline ? result : Result.NONE;
        cancel();
        return outcome;
    }
}
