// Adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face. See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.accessors;

import net.irisshaders.iris.gl.blending.BlendModeOverride;
import net.irisshaders.iris.shaderpack.properties.ShaderProperties;

public interface ProgramSourceAccessor {
    ShaderProperties getShaderProperties();

    BlendModeOverride getBlendModeOverride();
}
