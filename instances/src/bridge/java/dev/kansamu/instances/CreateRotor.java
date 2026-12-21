package dev.kansamu.instances;

import com.simibubi.create.content.kinetics.base.RotatingInstance;

/** Adapter for Create 6.0.11. Read at a synchronized frame boundary. Never retain the visual. */
public final class CreateRotor {
    private CreateRotor() {}
    public static void copy(RotatingInstance r, RotorBatch.Slot slot) {
        var q = r.rotation;
        int argb = (r.alpha & 255)<<24 | (r.red & 255)<<16 | (r.green & 255)<<8 | (r.blue & 255);
        slot.update(r.x,r.y,r.z,r.rotationalSpeed,r.rotationAxisX/127f,r.rotationAxisY/127f,
                r.rotationAxisZ/127f,r.rotationOffset,q.x,q.y,q.z,q.w,argb,r.light,r.overlay);
    }
}
