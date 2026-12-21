package dev.kansamu.fx.minecraft;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.ArrayList;
import java.util.Objects;

/**
 * One render-thread stream per actor. The frame token must be unique by identity.
 * Commands are stable mesh keys or immutable attachment data, never live render buffers.
 * Poses returned to consumers are read-only. Copying preserves vanilla's normal trust bit.
 */
public final class PosePalette<K> {
    private final ArrayList<K> keys = new ArrayList<>();
    private final ArrayList<PoseStack.Pose> poses = new ArrayList<>();
    private Object token;
    private PoseStack.Pose root;
    private int tick;
    private float partial;
    private boolean ready;

    public boolean matches(Object frame, int tick, float partial, PoseStack.Pose root) {
        return ready && token == frame && this.tick == tick && this.partial == partial
                && this.root.pose().equals(root.pose()) && this.root.normal().equals(root.normal());
    }

    public void begin(Object frame, int tick, float partial, PoseStack.Pose root) {
        ready = false;
        keys.clear();
        poses.clear();
        token = Objects.requireNonNull(frame);
        this.tick = tick;
        this.partial = partial;
        this.root = root.copy();
    }

    public void add(K key, PoseStack.Pose pose) {
        if (ready || token == null) throw new IllegalStateException("No open pose recording");
        keys.add(Objects.requireNonNull(key));
        poses.add(pose.copy());
    }

    public void finish() {
        if (token == null || ready || keys.isEmpty()) throw new IllegalStateException("Invalid pose recording");
        ready = true;
    }

    public int size() { return keys.size(); }
    public K key(int i) { return keys.get(i); }
    public PoseStack.Pose pose(int i) { return poses.get(i); }
}
