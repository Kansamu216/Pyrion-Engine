package dev.kansamu.boss;

import java.util.HashMap;
import java.util.Map;

/** Short-lived result history for one opponent. Cancelled actions have no outcome. */
public final class AttackMemory<M> {
    private record Result(long tick, int misses) {}
    private final Map<M,Result> results=new HashMap<>();
    private final int retention;

    public AttackMemory(int retention) {
        this.retention=retention;
    }

    public void finish(M action, long tick, boolean landed) {
        int misses=landed ? 0 : Math.min(3,misses(action,tick)+1);
        results.put(action,new Result(tick,misses));
    }

    public int misses(M action, long tick) {
        var last=results.get(action);
        return last==null || tick-last.tick()>=retention ? 0 : last.misses();
    }
}
