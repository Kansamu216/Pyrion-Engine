package dev.kansamu.link.iris.mixin.flw;

import dev.engine_room.flywheel.backend.engine.LightStorage;
import java.util.BitSet;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value=LightStorage.class, remap=false)
public interface LightChanges {
    @Accessor("changed") BitSet pyrion$changed();
}
