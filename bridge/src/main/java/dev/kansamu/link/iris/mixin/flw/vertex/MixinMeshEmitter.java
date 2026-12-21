// Adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face. See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.mixin.flw.vertex;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.engine_room.flywheel.api.material.Material;
import net.irisshaders.iris.vertices.BlockSensitiveBufferBuilder;
import org.jetbrains.annotations.UnknownNullability;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(targets = "dev.engine_room.flywheel.lib.model.baked.MeshEmitter", remap = false)
public abstract class MixinMeshEmitter implements VertexConsumer, BlockSensitiveBufferBuilder {

    @Shadow
    private BufferBuilder @UnknownNullability [] bufferBuilders = new BufferBuilder[1];
    @Shadow
    private int currentIndex = 0;

    @Unique
    private int pyrion$currentBlock = -1;
    @Unique
    private byte pyrion$currentRenderType = -1;
    @Unique
    private byte pyrion$blockEmission = 0;
    @Unique
    private int pyrion$currentLocalPosX;
    @Unique
    private int pyrion$currentLocalPosY;
    @Unique
    private int pyrion$currentLocalPosZ;

    @Inject(method = "getBuffer(Ldev/engine_room/flywheel/api/material/Material;)Lcom/mojang/blaze3d/vertex/BufferBuilder;", at = @At("TAIL"), require = 0)
    public void pyrion$getBuffer(Material material, CallbackInfoReturnable<BufferBuilder> cir)
    {
        if(cir.getReturnValue() instanceof BlockSensitiveBufferBuilder blockSensitiveBufferBuilder)
        {
            // new created buffer builder, need to beginBlock
            blockSensitiveBufferBuilder.beginBlock(this.pyrion$currentBlock, this.pyrion$currentRenderType, this.pyrion$blockEmission, this.pyrion$currentLocalPosX, this.pyrion$currentLocalPosY, this.pyrion$currentLocalPosZ);
        }
    }

    @Override
    public void beginBlock(int block, byte renderType, byte blockEmission, int localPosX, int localPosY, int localPosZ) {
        this.pyrion$currentBlock = block;
        this.pyrion$currentRenderType = renderType;
        this.pyrion$blockEmission = blockEmission;
        this.pyrion$currentLocalPosX = localPosX;
        this.pyrion$currentLocalPosY = localPosY;
        this.pyrion$currentLocalPosZ = localPosZ;

        for(int i = 0; i <= this.currentIndex; i++)
        {
            if(this.bufferBuilders[i] instanceof BlockSensitiveBufferBuilder blockSensitiveBufferBuilder)
            {
                blockSensitiveBufferBuilder.beginBlock(block, renderType, blockEmission, localPosX, localPosY, localPosZ);
            }
        }
    }

    @Override
    public void endBlock() {
        this.pyrion$currentBlock = -1;
        this.pyrion$currentRenderType = -1;
        this.pyrion$currentLocalPosX = 0;
        this.pyrion$currentLocalPosY = 0;
        this.pyrion$currentLocalPosZ = 0;

        for(int i = 0; i <= this.currentIndex; i++)
        {
            if(this.bufferBuilders[i] instanceof BlockSensitiveBufferBuilder blockSensitiveBufferBuilder)
            {
                blockSensitiveBufferBuilder.endBlock();
            }
        }
    }
}
