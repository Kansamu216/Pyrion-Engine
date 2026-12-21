package dev.kansamu.link.iris.mixin.flw;

import dev.engine_room.flywheel.backend.engine.MeshPool;
import dev.kansamu.link.iris.backend.IrisInternalVertex;
import dev.kansamu.link.iris.backend.ShaderMeshPool;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(value=MeshPool.PooledMesh.class, remap=false)
abstract class PooledStride {
    @Shadow @Final private MeshPool this$0;
    @Shadow public abstract int vertexCount();

    @Inject(method="byteSize", at=@At("HEAD"), cancellable=true)
    private void pyrion$size(CallbackInfoReturnable<Integer> out) {
        if (this$0 instanceof ShaderMeshPool)
            out.setReturnValue(Math.multiplyExact(vertexCount(), IrisInternalVertex.EXT_STRIDE));
    }
}
