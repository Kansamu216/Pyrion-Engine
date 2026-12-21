package dev.kansamu.instances;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.util.Arrays;
import java.util.BitSet;

/** Render thread storage for one mesh/material. Handles survive swap removal. */
public final class RotorBatch {
    public static final int STRIDE = 64;
    private ByteBuffer data;
    private Slot[] keys;
    private final BitSet dirty = new BitSet();
    private int size;

    public RotorBatch(int initial) {
        if (initial <= 0) throw new IllegalArgumentException("initial capacity");
        data = allocate(initial);
        keys = new Slot[initial];
    }
    private static ByteBuffer allocate(int n) {
        return ByteBuffer.allocateDirect(Math.multiplyExact(n, STRIDE)).order(ByteOrder.nativeOrder());
    }
    public int size() { return size; }
    public int capacity() { return keys.length; }

    public final class Slot {
        private int index;
        private Slot(int index) { this.index = index; }
        public void update(float x, float y, float z, float speed, float ax, float ay, float az, float angle,
                           float qx, float qy, float qz, float qw, int argb, int light, int overlay) {
            if (index < 0) throw new IllegalStateException("removed rotor");
            int p = index * STRIDE;
            data.putFloat(p,x).putFloat(p+4,y).putFloat(p+8,z).putFloat(p+12,speed);
            data.putFloat(p+16,ax).putFloat(p+20,ay).putFloat(p+24,az).putFloat(p+28,angle);
            data.putFloat(p+32,qx).putFloat(p+36,qy).putFloat(p+40,qz).putFloat(p+44,qw);
            data.putInt(p+48,argb).putInt(p+52,light).putInt(p+56,overlay).putInt(p+60,0);
            dirty.set(index);
        }
        public void remove() {
            if (index < 0) return;
            int tail = --size;
            if (tail != index) {
                data.put(index*STRIDE, data, tail*STRIDE, STRIDE);
                keys[index] = keys[tail];
                keys[index].index = index;
                dirty.set(index);
            }
            dirty.clear(tail);
            keys[tail] = null;
            index = -1;
        }
    }

    public Slot add() {
        if (size == keys.length) {
            var next = allocate(Math.multiplyExact(2, size));
            next.put(0,data,0,size*STRIDE);
            data = next;
            keys = Arrays.copyOf(keys, size*2);
        }
        var slot = new Slot(size);
        keys[size++] = slot;
        slot.update(0,0,0,0,0,1,0,0,0,0,0,1,-1,0,0);
        return slot;
    }

    public interface Upload { void send(int byteOffset, ByteBuffer bytes); }

    /** Exactly one consuming GPU buffer per batch. Preserve dirty flags if the upload fails. */
    int upload(boolean orphaned, Upload send) {
        if (orphaned) dirty.set(0,size);
        int bytes = 0;
        for (int i = dirty.nextSetBit(0); i >= 0;) {
            int end = dirty.nextClearBit(i);
            int count = (end-i)*STRIDE;
            send.send(i*STRIDE, data.slice(i*STRIDE,count).asReadOnlyBuffer().order(ByteOrder.nativeOrder()));
            bytes += count;
            i = dirty.nextSetBit(end);
        }
        dirty.clear();
        return bytes;
    }
}
