package dev.kansamu.link.iris.backend;

import dev.engine_room.flywheel.backend.engine.MeshPool;
import dev.engine_room.flywheel.backend.gl.array.GlVertexArray;
import dev.kansamu.link.iris.mixin.flw.PoolAccess;

/** Keep the vertex layout local to this pool, including while a shader reload retires old engines. */
public final class ShaderMeshPool extends MeshPool {
    public ShaderMeshPool() {
        ((PoolAccess)(Object)this).pyrion$vertices(IrisInternalVertex.createVertexView());
    }
    @Override public void bind(GlVertexArray vao) {
        PoolAccess access = (PoolAccess)(Object)this;
        access.pyrion$indices().bind(vao);
        vao.bindVertexBuffer(0, access.pyrion$buffer().handle(), 0L, IrisInternalVertex.EXT_STRIDE);
        vao.bindAttributes(0, 0, IrisInternalVertex.EXT_ATTRIBUTES);
    }
}
