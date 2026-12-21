// Adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face. See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.mixin.iris;

import net.irisshaders.iris.gl.blending.AlphaTest;
import net.irisshaders.iris.shaderpack.properties.ProgramDirectives;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import dev.kansamu.link.iris.accessors.ProgramDirectivesAccessor;

import java.util.Optional;

@Mixin(value = ProgramDirectives.class,remap = false)
public class MixinProgramDirectives implements ProgramDirectivesAccessor {
    @Unique
    private AlphaTest flwAlphaTestOverride;

    @Override
    public void setFlwAlphaTestOverride(AlphaTest alphaTest) {
        flwAlphaTestOverride = alphaTest;
    }

    @Inject(method = "getAlphaTestOverride", at = @At("HEAD"), cancellable = true)
    private void injectAlphaTestOverride(CallbackInfoReturnable<Optional<AlphaTest>> cir){
        if (flwAlphaTestOverride!=null)
            cir.setReturnValue(Optional.of(flwAlphaTestOverride));
    }
}
