package dev.kansamu.fx;

import java.util.Arrays;

/**
 * One local placement, one surface texture and one light profile. Reuse between draws.
 * Each backend receives all alpha quads before all additive quads, regardless of authoring order.
 * The optional light budget cannot exhaust the separately bounded surface stream.
 */
public final class FxBatch {
    public enum Pass { SURFACE, ADDITIVE }

    @FunctionalInterface
    public interface Sink {
        void vertex(float x, float y, float z, float u, float v, int argb);
    }

    @FunctionalInterface
    public interface Backend {
        Sink begin(Pass pass, int quads);
    }

    private static final class Stream {
        private final int limit;
        private int count;
        private int[] colors = new int[256];
        private float[] data = new float[256 * 5];

        Stream(int maxQuads) { limit = Math.multiplyExact(maxQuads, 4); }

        void append(float x, float y, float z, float u, float v, int color) {
            if (count == limit) throw new IllegalStateException("Effect vertex limit exceeded");
            if (!(Float.isFinite(x) && Float.isFinite(y) && Float.isFinite(z)
                    && Float.isFinite(u) && Float.isFinite(v)))
                throw new IllegalArgumentException("Non-finite effect vertex");
            if (count == colors.length) {
                int length = Math.min(limit, count * 2);
                colors = Arrays.copyOf(colors, length);
                data = Arrays.copyOf(data, length * 5);
            }
            int offset = count * 5;
            data[offset] = x;
            data[offset + 1] = y;
            data[offset + 2] = z;
            data[offset + 3] = u;
            data[offset + 4] = v;
            colors[count++] = color;
        }

        void draw(Pass pass, Backend target) {
            if (count == 0) return;
            var out = target.begin(pass, count / 4);
            for (int i = 0, j = 0; i < count; i++, j += 5)
                out.vertex(data[j], data[j + 1], data[j + 2], data[j + 3], data[j + 4], colors[i]);
        }
    }

    private final Stream surface;
    private final Stream light;

    public FxBatch(int maxQuadsPerPass) {
        if (maxQuadsPerPass < 1 || maxQuadsPerPass > 65536)
            throw new IllegalArgumentException("Expected 1..65536 quads per pass");
        surface = new Stream(maxQuadsPerPass);
        light = new Stream(maxQuadsPerPass);
    }

    public void surface(float x, float y, float z, float u, float v, int argb) {
        surface.append(x, y, z, u, v, argb);
    }

    /** RGB already includes intensity. The profile supplies the remaining radial falloff. */
    public void light(float x, float y, float z, float u, float v, int rgb) {
        light.append(x, y, z, u, v, rgb | 0xff000000);
    }

    public void clear() { surface.count = light.count = 0; }

    public void flush(Backend target) {
        try {
            if (((surface.count | light.count) & 3) != 0)
                throw new IllegalStateException("Partial effect quad");
            surface.draw(Pass.SURFACE, target);
            light.draw(Pass.ADDITIVE, target);
        } finally {
            clear();
        }
    }
}
