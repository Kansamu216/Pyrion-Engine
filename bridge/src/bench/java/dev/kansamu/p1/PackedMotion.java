package dev.kansamu.p1;

import com.simibubi.create.content.kinetics.base.RotatingInstance;
import dev.engine_room.flywheel.api.instance.InstanceType;
import dev.engine_room.flywheel.api.layout.FloatRepr;
import dev.engine_room.flywheel.api.layout.LayoutBuilder;
import dev.engine_room.flywheel.api.layout.UnsignedIntegerRepr;
import dev.engine_room.flywheel.lib.instance.SimpleInstanceType;
import net.minecraft.resources.ResourceLocation;
import org.joml.Quaternionf;
import java.util.concurrent.atomic.AtomicInteger;

import static org.lwjgl.system.MemoryUtil.*;

/** Shared with Iris's Flywheel pipeline. The host owns visibility, pass state and draw submission. */
final class PackedMotion {
    static final AtomicInteger writes = new AtomicInteger();
    private static final ThreadLocal<Quaternionf> scratch = ThreadLocal.withInitial(Quaternionf::new);
    private static final boolean record = Boolean.getBoolean("pyrion.bench");
    static final InstanceType<RotatingInstance> TYPE = SimpleInstanceType.<RotatingInstance>builder(RotatingInstance::new)
            .layout(LayoutBuilder.create()
                    .vector("pivotRate", FloatRepr.FLOAT, 4)
                    .vector("restPose", FloatRepr.NORMALIZED_SHORT, 4)
                    .vector("spinAxis", FloatRepr.NORMALIZED_BYTE, 4)
                    .vector("tint", FloatRepr.NORMALIZED_UNSIGNED_BYTE, 4)
                    .vector("pLight", UnsignedIntegerRepr.UNSIGNED_SHORT, 2)
                    .vector("pOverlay", UnsignedIntegerRepr.UNSIGNED_SHORT, 2)
                    .build())
            .writer(PackedMotion::write)
            .vertexShader(ResourceLocation.fromNamespaceAndPath("pyrion_kinetics","instance/motion.vert"))
            .cullShader(ResourceLocation.fromNamespaceAndPath("pyrion_kinetics","instance/bounds.glsl"))
            .build();

    private static short pack(float f) { return (short)Math.round(Math.clamp(f,-1f,1f)*32767f); }
    private static void write(long p, RotatingInstance r) {
        if (record) writes.incrementAndGet();
        memPutFloat(p,r.x+.5f);
        memPutFloat(p+4,r.y+.5f);
        memPutFloat(p+8,r.z+.5f);
        memPutFloat(p+12,r.rotationalSpeed);
        Quaternionf rot=scratch.get().rotationAxis((float)Math.toRadians(r.rotationOffset),
                r.rotationAxisX,r.rotationAxisY,r.rotationAxisZ).mul(r.rotation).normalize();
        memPutShort(p+16,pack(rot.x)); memPutShort(p+18,pack(rot.y));
        memPutShort(p+20,pack(rot.z)); memPutShort(p+22,pack(rot.w));
        memPutByte(p+24,r.rotationAxisX); memPutByte(p+25,r.rotationAxisY);
        memPutByte(p+26,r.rotationAxisZ); memPutByte(p+27,(byte)0);
        memPutByte(p+28,r.red); memPutByte(p+29,r.green);
        memPutByte(p+30,r.blue); memPutByte(p+31,r.alpha);
        memPutInt(p+32,r.light);
        memPutInt(p+36,r.overlay);
    }
}
