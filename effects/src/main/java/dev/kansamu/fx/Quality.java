package dev.kansamu.fx;

public enum Quality {
    AUTO(0, 0, 1), LOW(14, 32, 3), BALANCED(24, 48, 2), HIGH(36, 72, 1), ULTRA(0, 0, 1);

    private final int near, far;
    public final int stride;

    Quality(int near, int far, int stride) {
        this.near = near;
        this.far = far;
        this.stride = stride;
    }

    public int detail(double distanceSq, int previous) {
        if (this == ULTRA || this == AUTO) return 0;
        // Hysteresis prevents recreating instances at every small camera movement.
        int outer = far - (previous == 2 ? 3 : 0);
        int inner = near - (previous > 0 ? 3 : 0);
        return distanceSq >= outer * outer ? 2 : distanceSq >= inner * inner ? 1 : 0;
    }

    public int intervalMillis(int detail) {
        if (detail == 0) return 0;
        return switch (this) {
            case LOW -> detail == 2 ? 66 : 33;
            case BALANCED -> detail == 2 ? 33 : 16;
            case HIGH -> detail == 2 ? 16 : 0;
            default -> 0;
        };
    }
}
