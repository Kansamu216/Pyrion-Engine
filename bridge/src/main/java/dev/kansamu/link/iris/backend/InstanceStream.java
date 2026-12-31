package dev.kansamu.link.iris.backend;

import dev.engine_room.flywheel.api.instance.Instance;
import dev.engine_room.flywheel.api.instance.InstanceWriter;
import dev.engine_room.flywheel.backend.engine.InstancerKey;
import dev.engine_room.flywheel.backend.engine.instancing.InstancedDraw;
import dev.engine_room.flywheel.backend.engine.instancing.InstancedInstancer;
import dev.engine_room.flywheel.backend.gl.TextureBuffer;
import dev.engine_room.flywheel.backend.gl.buffer.GlBuffer;
import dev.engine_room.flywheel.backend.gl.buffer.GlBufferUsage;
import dev.engine_room.flywheel.lib.math.MoreMath;
import dev.engine_room.flywheel.lib.memory.MemoryBlock;
import org.lwjgl.opengl.GL31C;

/** Reuse the CPU mirror across dirty runs, passes and frames. The texture always points at this owner's VBO. */
final class InstanceStream<I extends Instance> extends InstancedInstancer<I> {
    private final int stride;
    private final InstanceWriter<I> writer;
    private final PassStats stats;
    private GlBuffer gpu;
    private TextureBuffer texture;
    private MemoryBlock mirror;
    private int capacity;
    private boolean attached;

    InstanceStream(InstancerKey<I> key, Recreate<I> recreate, PassStats stats) {
        super(key, recreate);
        this.stats = stats;
        stride = MoreMath.align16(key.type().layout().byteSize());
        writer = key.type().writer();
    }

    @Override public void init() {
        if (gpu != null) return;
        gpu = new GlBuffer(GlBufferUsage.DYNAMIC_DRAW);
        texture = new TextureBuffer();
    }

    @Override public void updateBuffer() {
        int n = instances.size();
        if (gpu == null || n == 0 || changed.isEmpty()) return;
        BridgeFrameContract.noteInstanceMirrorWrite();
        if (n > capacity) {
            int newCapacity = Math.addExact(n, Math.max(16, n / 2));
            MemoryBlock next = MemoryBlock.calloc(newCapacity, stride);
            PyrionBackend.mirrorBytes += (long)(newCapacity - capacity) * stride;
            if (mirror != null) mirror.free();
            mirror = next;
            capacity = newCapacity;
            write(0,n);
            gpu.upload(mirror);
            attached = false;
            stats.upload(1, mirror.size(), mirror.size());
        } else {
            int start = changed.nextSetBit(0);
            while (start >= 0 && start < n) {
                int index = start, end, runs = 0;
                long changedBytes = 0;
                do {
                    end = Math.min(n, changed.nextClearBit(index));
                    write(index, end);
                    changedBytes += (long)stride * (end-index);
                    runs++;
                    index = changed.nextSetBit(end);
                    // Gaps are never re-encoded. Their previous, still-current contents live in the mirror.
                } while (index >= 0 && index < n && (long)(index-end)*stride <= 256);
                long offset = (long)stride * start;
                long bytes = (long)stride * (end-start);
                gpu.uploadSpan(offset, mirror.ptr()+offset, bytes);
                stats.upload(runs, changedBytes, bytes);
                start = index;
            }
        }
        changed.clear();
    }

    private void write(int from, int end) {
        long ptr = mirror.ptr() + (long)from * stride;
        for (int i=from; i<end; i++, ptr+=stride) writer.write(ptr, instances.get(i));
    }

    @Override public boolean needsToGrow(long bytes) { return bytes > (long)capacity * stride; }

    @Override public void bind(TextureBuffer ignored) {
        if (!attached) {
            texture.bind(gpu.handle());
            attached = true;
        } else GL31C.glBindTexture(GL31C.GL_TEXTURE_BUFFER, texture.handle());
    }

    @Override public void delete() {
        if (gpu == null) return;
        draws().forEach(InstancedDraw::delete);
        texture.delete();
        gpu.delete();
        if (mirror != null) mirror.free();
        mirror = null;
        PyrionBackend.mirrorBytes -= (long)capacity * stride;
        gpu = null;
        texture = null;
        capacity = 0;
        attached = false;
    }
}
