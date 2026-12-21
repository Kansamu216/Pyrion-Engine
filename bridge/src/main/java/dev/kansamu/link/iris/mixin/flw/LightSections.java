package dev.kansamu.link.iris.mixin.flw;

import dev.engine_room.flywheel.backend.engine.instancing.InstancedLight;
import dev.engine_room.flywheel.backend.gl.buffer.GlBuffer;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value=InstancedLight.class, remap=false)
public interface LightSections {
    @Accessor("sections") GlBuffer pyrion$sections();
}
