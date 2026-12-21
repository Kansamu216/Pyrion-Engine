package dev.kansamu.link.iris.mixin.flw;

import dev.engine_room.flywheel.backend.engine.IndexPool;
import dev.engine_room.flywheel.backend.engine.MeshPool;
import dev.engine_room.flywheel.backend.gl.buffer.GlBuffer;
import dev.engine_room.flywheel.lib.vertex.VertexView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(value=MeshPool.class, remap=false)
public interface PoolAccess {
    @Mutable @Accessor("vertexView") void pyrion$vertices(VertexView view);
    @Accessor("indexPool") IndexPool pyrion$indices();
    @Accessor("vbo") GlBuffer pyrion$buffer();
}
