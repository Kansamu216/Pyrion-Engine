package dev.kansamu.link.iris.mixin.iris;

import com.mojang.blaze3d.shaders.Uniform;
import net.minecraft.client.renderer.ShaderInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ShaderInstance.class)
public interface MatrixAccess {
    @Mutable @Accessor("MODEL_VIEW_MATRIX") void pyrion$setModelView(Uniform matrix);
}
