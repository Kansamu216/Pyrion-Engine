// Adapted from Iris Flywheel Compat (MIT), copyright (c) 2022 Red Face. See META-INF/licenses/iris-flywheel-compat.txt.
package dev.kansamu.link.iris.backend;

import dev.engine_room.flywheel.backend.Samplers;
import dev.engine_room.flywheel.backend.compile.Pipeline;
import dev.engine_room.flywheel.backend.compile.component.BufferTextureInstanceComponent;
import dev.engine_room.flywheel.lib.util.ResourceUtil;

public class IrisFlwPipelines {
    public static final Pipeline IRIS_INSTANCING = Pipeline.builder().compilerMarker("iris_instancing")
            .vertexMain(ResourceUtil.rl("internal/pyrion_iris/main.vert"))
            .fragmentMain(ResourceUtil.rl("internal/pyrion_iris/main.frag"))
            .assembler(BufferTextureInstanceComponent::new)
            .onLink(program -> {
                program.setSamplerBinding("_flw_instances", Samplers.INSTANCE_BUFFER);
                program.setSamplerBinding("_flw_lightLut", Samplers.LIGHT_LUT);
                program.setSamplerBinding("_flw_lightSections", Samplers.LIGHT_SECTIONS);
            })
            .build();
}
