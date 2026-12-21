package dev.kansamu.p1bench;

import dev.kansamu.p1.Kinetics;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Arrays;
import java.util.Locale;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;

/** All state and calls into the rendering backend stay on the client thread. */
final class BenchSamples {
    private static final long SECOND = 1_000_000_000L;
    private static final int MIN_FRAMES = 300;
    private static final boolean VERIFY = Boolean.getBoolean("pyrion.verify");
    private static final String[] PHASES = VERIFY ? new String[]{"warmA","A1","A2"} :
            new String[]{"warmA", "warmB", "A1", "B1", "B2", "A2"};
    private static final String HEADER = "phase,enabled,frame,frame_ns,game_tick,stats\n";
    private final Path dir;
    private final FactoryScene scene;
    private final long[] times = new long[262144];
    private final StringBuilder buffer = new StringBuilder(8 * 1024 * 1024);
    private int totalFrames;
    private long sampleStart;
    private int index = -1, count, warmFrames, width, height;
    private String phase, boundaryRow;
    private boolean enabled, measuring;
    private long started = System.nanoTime(), last, quietSince;

    BenchSamples(Path dir, FactoryScene scene) throws IOException {
        this.dir = dir;
        this.scene = scene;
        Files.writeString(dir.resolve("frames.csv"), HEADER);
        Files.writeString(dir.resolve("warmup.csv"), HEADER);
        Files.writeString(dir.resolve("components.csv"), "phase,x,y,z,type,rpm,expected_abs_rpm\n");
        Files.writeString(dir.resolve("summary.csv"),
                "phase,enabled,warm_frames,frames,width,height,fps,mean_ms,p50_ms,p95_ms,p99_ms,shafts,small,large,motors,moving\n");
    }

    void checkTimeout() {
        if (System.nanoTime() - started > 240 * SECOND) {
            throw new IllegalStateException("Timed out " + phase + " warm=" + warmFrames + " samples=" + count);
        }
    }

    private void selectNext() {
        phase = PHASES[++index];
        enabled = phase.contains("B");
        measuring = false;
        warmFrames = count = 0;
        last = quietSince = 0;
        System.out.println("[pyrion_bench] select " + phase + " enabled=" + enabled);
        if (!VERIFY) Kinetics.select(enabled);
        else if (index==0) Minecraft.getInstance().levelRenderer.allChanged(); // Remesh after all server edits have reached Sodium.
        started = System.nanoTime();
    }

    boolean onFrame(Minecraft mc, long now) throws IOException {
        var target = mc.getMainRenderTarget();
        if (index < 0) {
            width = target.width;
            height = target.height;
            audit(mc, "initial");
            selectNext();
            return false;
        }
        String stats = Kinetics.stats();
        if (target.width != width || target.height != height || mc.options.enableVsync().get()
                || mc.getWindow().getFramerateLimit() < 260) {
            throw new IllegalStateException("Resolution, vsync or frame limit changed");
        }
        long elapsed = now - last;
        boolean anchor = last == 0;
        last = now;
        if (measuring && anchor) {
            sampleStart = now;
            // Keep even this frame's stats, but defer the write until after the last sample.
            boundaryRow = phase + "," + enabled + ",0,," + mc.level.getGameTime() + "," + stats + "\n";
            return false;
        }
        int frame = measuring ? ++count : ++warmFrames;
        buffer.append(phase).append(',').append(enabled).append(',').append(frame).append(',');
        if (!anchor) buffer.append(elapsed);
        buffer.append(',').append(mc.level.getGameTime()).append(',').append(stats).append('\n');

        if (!measuring) {
            if (!mc.levelRenderer.hasRenderedAllSections()) quietSince = 0;
            else if (quietSince == 0) quietSince = now;
            boolean prime = phase.startsWith("warm");
            if (warmFrames < (prime ? 600 : 300) || now - started < (prime ? 20 : 10) * SECOND
                    || quietSince == 0 || now - quietSince < 2 * SECOND) return false;
            if (prime) {
                flush("warmup.csv");
                selectNext();
            } else {
                audit(mc, phase + "_start");
                System.out.println("[pyrion_bench] " + phase + " ready after " + warmFrames + " frames");
                // Flush before anchoring. The next Post supplies the time origin, never a sample.
                flush("warmup.csv");
                measuring = true;
                last = 0;
                started = System.nanoTime();
            }
            return false;
        }
        times[count - 1] = elapsed;
        if (count < MIN_FRAMES || now - sampleStart < 10 * SECOND) return false;
        totalFrames += count;

        // No disk writes, readbacks, sorting or full factory scans inside the timed window.
        Files.writeString(dir.resolve("warmup.csv"), boundaryRow, StandardOpenOption.APPEND);
        flush("frames.csv");
        var actual = audit(mc, phase + "_end");
        try (var image = Screenshot.takeScreenshot(target)) {
            image.writeToFile(dir.resolve(phase + ".png"));
        }
        summarize(actual);
        if (index + 1 < PHASES.length) {
            selectNext();
            return false;
        }
        Files.writeString(dir.resolve("DONE.txt"), (VERIFY?"Reference":"ABBA")+" complete, frames=" + totalFrames + "\n");
        return true;
    }

    private FactoryScene.Audit audit(Minecraft mc, String label) throws IOException {
        var rows = new StringBuilder(160 * 1024);
        var result = scene.inspect(mc.level, label, rows);
        Files.writeString(dir.resolve("components.csv"), rows, StandardOpenOption.APPEND);
        if (!result.ready()) throw new IllegalStateException(label + " " + result);
        return result;
    }

    private void flush(String file) throws IOException {
        Files.writeString(dir.resolve(file), buffer, StandardOpenOption.APPEND);
        buffer.setLength(0);
    }

    private void summarize(FactoryScene.Audit actual) throws IOException {
        Arrays.sort(times,0,count);
        double meanMs = Arrays.stream(times,0,count).average().orElseThrow() / 1e6;
        String row = String.format(Locale.ROOT, "%s,%b,%d,%d,%d,%d,%.3f,%.6f,%.6f,%.6f,%.6f,%d,%d,%d,%d,%d%n",
                phase, enabled, warmFrames, count, width, height, 1000.0 / meanMs, meanMs,
                times[(count-1)/2] / 1e6, times[(count * 95-1)/100] / 1e6, times[(count * 99-1)/100] / 1e6,
                actual.shafts(), actual.small(), actual.large(), actual.motors(), actual.moving());
        Files.writeString(dir.resolve("summary.csv"), row, StandardOpenOption.APPEND);
        System.out.print("[pyrion_bench] " + row);
    }
}
