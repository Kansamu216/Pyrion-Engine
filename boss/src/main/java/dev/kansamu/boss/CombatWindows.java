package dev.kansamu.boss;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Per-defender contact spacing and a single counter opportunity, shared by
 * all bodies of one encounter. A blocked contact never spends a counter. */
public final class CombatWindows {
    private record Window(long protectedUntil, long counterUntil) {}
    private final Map<UUID,Window> windows = new HashMap<>();

    public void reset() { windows.clear(); }

    public boolean protectedAt(UUID id, long now) {
        var w=windows.get(id);
        return w!=null && now<w.protectedUntil;
    }

    public boolean canCounter(UUID id, long now) {
        var w=windows.get(id);
        return w!=null && now<w.counterUntil;
    }

    public void contact(UUID id, long now, int grace, int counter) {
        windows.values().removeIf(w -> w.protectedUntil<=now && w.counterUntil<=now);
        var old=windows.get(id);
        windows.put(id,new Window(Math.max(now+grace,old==null ? now : old.protectedUntil),
                Math.max(now+counter,old==null ? now : old.counterUntil)));
    }

    public void spent(UUID id) {
        windows.computeIfPresent(id,(key,w) -> new Window(w.protectedUntil,Long.MIN_VALUE));
    }
}
