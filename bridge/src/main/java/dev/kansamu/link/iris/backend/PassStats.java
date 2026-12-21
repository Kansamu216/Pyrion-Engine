package dev.kansamu.link.iris.backend;

/** Lightweight counters. Only log in the isolated performance lab. */
final class PassStats {
    private static final boolean ENABLED = System.getProperty("pyrion.renderLab","").startsWith("millx");
    private boolean shadow;
    private long spans, uploads, dirtyBytes, sentBytes, shadowDraws, shadowBinds, mainDraws, mainBinds;
    private int frames;

    void begin(boolean inShadow) { shadow = inShadow; }
    void upload(int runs, long dirty, long sent) {
        if (!ENABLED) return;
        spans += runs;
        uploads++;
        dirtyBytes += dirty;
        sentBytes += sent;
    }
    void submit(boolean rebound) {
        if (!ENABLED) return;
        if (shadow) { shadowDraws++; if (rebound) shadowBinds++; }
        else { mainDraws++; if (rebound) mainBinds++; }
    }
    void finish() {
        if (!ENABLED || shadow || ++frames != 500) return;
        PyrionBackend.LOGGER.info("Pyrion 500 frames spans={} uploads={} dirty={} bytes={} mainDraws={} mainBinds={} shadowDraws={} shadowBinds={}",
                spans,uploads,dirtyBytes,sentBytes,mainDraws,mainBinds,shadowDraws,shadowBinds);
        frames=0;
        spans=uploads=dirtyBytes=sentBytes=mainDraws=mainBinds=shadowDraws=shadowBinds=0;
    }
}
