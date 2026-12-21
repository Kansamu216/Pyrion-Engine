// Adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face. See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.mixin.flw.vertex;

import com.mojang.blaze3d.vertex.MeshData;
import dev.engine_room.flywheel.lib.memory.MemoryBlock;
import dev.engine_room.flywheel.lib.model.SimpleQuadMesh;
import org.lwjgl.system.MemoryUtil;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import dev.kansamu.link.iris.backend.PyrionBackend;
import dev.kansamu.link.iris.backend.model.IrisExtVertexView;
import dev.kansamu.link.iris.backend.model.IrisVertexReader;

import java.nio.ByteBuffer;

@Mixin(targets = "dev.engine_room.flywheel.lib.model.baked.MeshHelper", remap = false)
public class MixinMeshHelper {
    @Inject(method = "blockVerticesToMesh", remap = false, at = @At("HEAD"), cancellable = true)
    private static void pyrion$blockVerticesToMesh(MeshData data, String meshDescriptor, CallbackInfoReturnable<SimpleQuadMesh> cir)
    {
        if(PyrionBackend.isUsingExtendedVertexFormat())
        {
            MeshData.DrawState drawState = data.drawState();
            int vertexCount = drawState.vertexCount();
            if (drawState.format() != net.irisshaders.iris.vertices.IrisVertexFormats.TERRAIN) return;
            if (vertexCount < 0 || (long)vertexCount * IrisVertexReader.STRIDE > data.vertexBuffer().remaining())
                throw new IllegalArgumentException("Truncated Iris terrain buffer");
            IrisExtVertexView vertexView = new IrisExtVertexView();
            long dstStride = vertexView.stride();
            ByteBuffer src = data.vertexBuffer();
            MemoryBlock dst = MemoryBlock.mallocTracked((long)vertexCount * dstStride);
            long srcPtr = MemoryUtil.memAddress(src);
            long dstPtr = dst.ptr();

            vertexView.ptr(dstPtr);
            vertexView.vertexCount(vertexCount);
            vertexView.nativeMemoryOwner(dst);

            var vertexReader = new IrisVertexReader(srcPtr, vertexCount);
            vertexReader.writeAll(vertexView);
            vertexView.readAllExtended(vertexReader);

            cir.setReturnValue(new SimpleQuadMesh(vertexView, meshDescriptor));
        }
    }
}
