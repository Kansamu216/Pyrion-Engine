package dev.kansamu.engine.material;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Source-contract check for the frozen Iris 52-byte vertex layout.
 *
 * <p>This is intentionally a development check. It does not load Iris or
 * compile GLSL, and it does not make a runtime compatibility claim.</p>
 */
public final class MaterialVertexLayoutUnitCheck {
    private MaterialVertexLayoutUnitCheck() {
    }

    public static void main(String[] args) throws IOException {
        Path root = Path.of(System.getProperty("pyrion.engine.root", "."));
        String internalVertex = read(root.resolve(
                "bridge/src/main/java/dev/kansamu/link/iris/backend/IrisInternalVertex.java"));
        String reader = read(root.resolve(
                "bridge/src/main/java/dev/kansamu/link/iris/backend/model/IrisVertexReader.java"));
        String view = read(root.resolve(
                "bridge/src/main/java/dev/kansamu/link/iris/backend/model/IrisExtVertexView.java"));
        String vertexInput = read(root.resolve(
                "bridge/src/main/glsl/flywheel/flywheel/internal/pyrion_iris/vertex_ext_input.vert"));

        require(internalVertex, ".vector(\"mc_Entity\", FloatRepr.SHORT, 2) // 52",
                "mc_Entity remains the final 4 bytes");
        require(internalVertex, "public static final int EXT_STRIDE = EXT_LAYOUT.byteSize()",
                "extended stride is derived from the layout");
        require(reader, "public static long STRIDE = IrisVertexFormats.TERRAIN.getVertexSize()",
                "Iris reader stride remains source-defined");
        for (String offset : new String[]{" + 32L", " + 36L", " + 40L", " + 44L", " + 48L", " + 50L"}) {
            require(view, offset, "extended vertex offset " + offset.trim());
        }
        require(vertexInput, "layout(location = 5) in ivec4 _flw_aExtended",
                "extended attribute location");
        require(vertexInput, "layout(location = 6) in vec2 _flw_v_mc_Entity",
                "mc_Entity attribute location");

        System.out.println("Material vertex layout unit check passed: 52-byte contract intact");
    }

    private static String read(Path path) throws IOException {
        if (!Files.isRegularFile(path)) {
            throw new AssertionError("Missing layout contract file: " + path);
        }
        return Files.readString(path);
    }

    private static void require(String source, String expected, String label) {
        if (!source.contains(expected)) {
            throw new AssertionError(label + " missing source fragment: " + expected);
        }
    }
}
