package dev.kansamu.fx;

/** Per-frame quad limits. Independent allowances reserve room for nearby interactions. */
public final class FxBudget {
    private final int capacity;
    private int remaining;
    private int stride = 1;

    public FxBudget(int capacity) {
        if (capacity <= 0) throw new IllegalArgumentException("Positive capacity required");
        this.capacity = capacity;
        remaining = capacity;
    }

    public void reset(int stride) {
        this.stride = Math.clamp(stride, 1, 4);
        remaining = capacity / this.stride;
    }

    public int stride() { return stride; }

    public boolean reserve(int quads) {
        if (quads <= 0 || quads > remaining) return false;
        remaining -= quads;
        return true;
    }
}
