// Adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face. See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.backend;

import dev.engine_room.flywheel.backend.compile.core.Compilation;
import dev.engine_room.flywheel.backend.compile.core.ShaderResult;
import dev.engine_room.flywheel.backend.gl.shader.ShaderType;
import dev.kansamu.link.iris.mixin.flw.FlwCompilationAccessor;

public class IrisCompilation extends Compilation {
    private final FlwCompilationAccessor compilationAccessor;
    public IrisCompilation()
    {
        compilationAccessor=(FlwCompilationAccessor)this;
    }

    @Override
    public ShaderResult compile(ShaderType shaderType, String name) {
        String source = this.compilationAccessor.getFullSource().toString();
        String shaderName = name + "." + shaderType.extension;
        FlwCompilationAccessor.invokeDumpSource(source, shaderName);
        return ShaderResult.success(new IntermediateGlShader(source, shaderType, name), "");
    }
}
