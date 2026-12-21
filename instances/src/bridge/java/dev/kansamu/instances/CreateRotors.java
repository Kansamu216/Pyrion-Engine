package dev.kansamu.instances;

import com.simibubi.create.content.kinetics.base.RotatingInstance;
import dev.engine_room.flywheel.api.instance.InstanceHandle;
import dev.engine_room.flywheel.api.instance.InstanceType;
import dev.engine_room.flywheel.api.instance.Instancer;
import java.util.ArrayDeque;

/**
 * Rotors belonging to one engine may move between its mesh groups. Updates are queued
 * by visuals. Drain once after visual workers join, before any render pass reads the batches.
 */
public final class CreateRotors {
    private final InstanceType<RotatingInstance> type;
    private final ArrayDeque<Handle> changes = new ArrayDeque<>();

    public CreateRotors(InstanceType<RotatingInstance> type) { this.type = type; }

    public final class Group implements Instancer<RotatingInstance> {
        private final RotorBatch batch = new RotorBatch(16);
        public RotorBatch batch() { return batch; }

        @Override public RotatingInstance createInstance() {
            var h = new Handle(this);
            h.setChanged();
            return h.value;
        }

        @Override public void stealInstance(RotatingInstance instance) {
            if (!(instance.handle() instanceof Handle h) || h.owner() != CreateRotors.this || h.value != instance)
                throw new IllegalArgumentException("foreign renderer handle");
            synchronized (CreateRotors.this) {
                if (h.deleted || h.target == this) return;
                h.target = this;
                h.queue();
            }
        }
    }

    private final class Handle implements InstanceHandle {
        private final RotatingInstance value = new RotatingInstance(type,this);
        private Group target, current;
        private RotorBatch.Slot slot;
        private boolean queued, deleted;
        private volatile boolean visible = true;
        Handle(Group group) { target = group; }
        CreateRotors owner() { return CreateRotors.this; }
        void queue() {
            if (!queued) {
                queued = true;
                changes.addLast(this);
            }
        }
        @Override public void setChanged() {
            synchronized (CreateRotors.this) { if (!deleted && visible) queue(); }
        }
        @Override public void setDeleted() {
            synchronized (CreateRotors.this) {
                if (deleted) return;
                deleted = true;
                visible = false;
                target = null;
                queue();
            }
        }
        @Override public void setVisible(boolean show) {
            synchronized (CreateRotors.this) {
                if (deleted || visible == show) return;
                visible = show;
                queue();
            }
        }
        @Override public boolean isVisible() { return visible; }
        void apply() {
            if (slot != null && (!visible || current != target)) {
                slot.remove();
                slot = null;
                current = null;
            }
            if (visible) {
                if (slot == null) slot = (current = target).batch.add();
                CreateRotor.copy(value,slot);
            }
            queued = false;
        }
    }

    public synchronized int drain() {
        int count = changes.size();
        while (!changes.isEmpty()) {
            changes.getFirst().apply();
            changes.removeFirst();
        }
        return count;
    }
}
