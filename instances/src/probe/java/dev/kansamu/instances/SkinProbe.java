package dev.kansamu.instances;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.lwjgl.opengl.GL;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Single-weight skinning with transform feedback, in a dedicated hidden context. */
public final class SkinProbe implements AutoCloseable {
    private static final int WARMUP = 16, SAMPLES = 64;
    private static final double POS_EPS = 1e-4, NORMAL_EPS = 1e-5;
    private static final String VERTEX = """
        #version 330 core
        layout(location=0) in vec3 position;
        layout(location=1) in vec3 normal;
        layout(location=2) in int bone;
        uniform samplerBuffer palette;
        out vec3 worldPos;
        out vec3 worldNormal;
        void main() {
            int i = bone * 7;
            mat4 m = mat4(texelFetch(palette,i), texelFetch(palette,i+1),
                          texelFetch(palette,i+2), texelFetch(palette,i+3));
            mat3 n = mat3(texelFetch(palette,i+4).xyz, texelFetch(palette,i+5).xyz,
                          texelFetch(palette,i+6).xyz);
            worldPos = (m * vec4(position,1.0)).xyz;
            worldNormal = normalize(n * normal);
            gl_Position = vec4(worldPos,1.0);
        }
        """;

    private final int program = glCreateProgram(), vao = glGenVertexArrays();
    private final int mesh = glGenBuffers(), bones = glGenBuffers(), feedback = glGenBuffers();
    private final int texture = glGenTextures();
    private final int[] queries = new int[SAMPLES];
    private ByteBuffer previousMesh;

    private SkinProbe() {
        int shader = glCreateShader(GL_VERTEX_SHADER);
        glShaderSource(shader, VERTEX);
        glCompileShader(shader);
        if (glGetShaderi(shader, GL_COMPILE_STATUS) == 0)
            throw new IllegalStateException(glGetShaderInfoLog(shader));
        glAttachShader(program, shader);
        glDeleteShader(shader);
        glTransformFeedbackVaryings(program, new String[]{"worldPos", "worldNormal"}, GL_INTERLEAVED_ATTRIBS);
        glLinkProgram(program);
        if (glGetProgrami(program, GL_LINK_STATUS) == 0)
            throw new IllegalStateException(glGetProgramInfoLog(program));
        glUseProgram(program);
        glActiveTexture(GL_TEXTURE0);
        glBindTexture(GL_TEXTURE_BUFFER, texture);
        glUniform1i(glGetUniformLocation(program, "palette"), 0);
        glBindBuffer(GL_TEXTURE_BUFFER, bones);
        glBindVertexArray(vao);
        glBindBuffer(GL_ARRAY_BUFFER, mesh);
        glVertexAttribPointer(0, 3, GL_FLOAT, false, SkinFrame.STRIDE, 0L);
        glVertexAttribPointer(1, 3, GL_FLOAT, false, SkinFrame.STRIDE, 12L);
        glVertexAttribIPointer(2, 1, GL_INT, SkinFrame.STRIDE, 24L);
        for (int i = 0; i < 3; i++) glEnableVertexAttribArray(i);
        glEnable(GL_RASTERIZER_DISCARD);
        glGenQueries(queries);
        if (glGetQueryi(GL_TIME_ELAPSED, GL_QUERY_COUNTER_BITS) == 0)
            throw new IllegalStateException("No elapsed-time query bits");
        checkGl("setup");
    }

    private static void checkGl(String stage) {
        int err = glGetError();
        if (err != GL_NO_ERROR) throw new IllegalStateException(stage + " GL error 0x" + Integer.toHexString(err));
    }

    private static void draw(int vertices) {
        glBeginTransformFeedback(GL_POINTS);
        glDrawArrays(GL_POINTS, 0, vertices);
        glEndTransformFeedback();
    }

    private long[] benchmark(int vertices) {
        for (int i = 0; i < WARMUP; i++) draw(vertices);
        glFinish();
        for (int query : queries) {
            glBeginQuery(GL_TIME_ELAPSED, query);
            draw(vertices);
            glEndQuery(GL_TIME_ELAPSED);
        }
        long[] ns = new long[SAMPLES];
        for (int i = 0; i < ns.length; i++) ns[i] = glGetQueryObjectui64(queries[i], GL_QUERY_RESULT);
        Arrays.sort(ns);
        checkGl("timer");
        return ns;
    }

    private boolean replay(Path file, SkinFrame frame) {
        long meshBytes = 0;
        if (!frame.mesh().equals(previousMesh)) {
            glBufferData(GL_ARRAY_BUFFER, frame.mesh(), GL_STATIC_DRAW);
            meshBytes = frame.mesh().remaining();
            previousMesh = frame.mesh();
        }
        long paletteBytes = 4L * frame.palette().length;
        glBufferData(GL_TEXTURE_BUFFER, frame.palette(), GL_STREAM_DRAW);
        glTexBuffer(GL_TEXTURE_BUFFER, GL_RGBA32F, bones);
        glBindBuffer(GL_TRANSFORM_FEEDBACK_BUFFER, feedback);
        glBufferData(GL_TRANSFORM_FEEDBACK_BUFFER, 4L * frame.expected().length, GL_STREAM_READ);
        glBindBufferBase(GL_TRANSFORM_FEEDBACK_BUFFER, 0, feedback);
        checkGl("upload");

        long[] ns = benchmark(frame.vertices());
        float[] actual = new float[frame.expected().length];
        glGetBufferSubData(GL_TRANSFORM_FEEDBACK_BUFFER, 0L, actual);
        checkGl("feedback");
        double maxPos = 0, maxNormal = 0;
        int failed = 0;
        for (int v = 0; v < frame.vertices(); v++) {
            double pos = maxError(frame.expected(), actual, v * 6);
            double normal = maxError(frame.expected(), actual, v * 6 + 3);
            maxPos = Math.max(maxPos, pos);
            maxNormal = Math.max(maxNormal, normal);
            if (pos > POS_EPS || normal > NORMAL_EPS) {
                if (failed++ == 0) {
                    System.err.printf("file=%s firstMismatch vertex=%d bone=%d expected=%s actual=%s%n",
                            file, v, frame.mesh().getInt(v * SkinFrame.STRIDE + 24),
                            Arrays.toString(Arrays.copyOfRange(frame.expected(), v * 6, v * 6 + 6)),
                            Arrays.toString(Arrays.copyOfRange(actual, v * 6, v * 6 + 6)));
                }
            }
        }
        System.out.printf(Locale.ROOT, "file=%s bones=%d vertices=%d meshUploadBytes=%d paletteUploadBytes=%d "
                        + "totalUploadBytes=%d gpuP50Us=%.3f gpuP95Us=%.3f maxPosAbs=%.8g maxNormalAbs=%.8g "
                        + "failedVertices=%d %s%n",
                file, frame.bones(), frame.vertices(), meshBytes, paletteBytes, meshBytes + paletteBytes,
                ns[SAMPLES / 2 - 1] / 1e3, ns[(int) Math.ceil(SAMPLES * .95) - 1] / 1e3,
                maxPos, maxNormal, failed, failed == 0 ? "PASS" : "FAIL");
        return failed == 0;
    }

    private static double maxError(float[] expected, float[] actual, int offset) {
        double max = 0;
        for (int i = offset; i < offset + 3; i++) {
            if (!Float.isFinite(actual[i])) return Double.POSITIVE_INFINITY;
            max = Math.max(max, Math.abs((double) actual[i] - expected[i]));
        }
        return max;
    }

    @Override public void close() {
        glUseProgram(0);
        glDeleteProgram(program);
        glDeleteQueries(queries);
        glDeleteVertexArrays(vao);
        glDeleteTextures(texture);
        glDeleteBuffers(mesh);
        glDeleteBuffers(bones);
        glDeleteBuffers(feedback);
    }

    private static boolean isSkin(Path file) {
        return Files.isRegularFile(file) && file.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".skin");
    }

    private static List<Path> inputs(String[] args) throws IOException {
        List<Path> paths = new ArrayList<>();
        for (String arg : args) {
            Path path = Path.of(arg);
            if (Files.isDirectory(path)) {
                try (var entries = Files.list(path)) {
                    paths.addAll(entries.filter(SkinProbe::isSkin).sorted().toList());
                }
            } else if (isSkin(path)) paths.add(path);
            else throw new IOException("Expected directory or .skin file: " + path);
        }
        if (paths.isEmpty()) throw new IOException("No .skin files. Use -PskinDir=<directory> or --args=<files>");
        return paths;
    }

    public static void main(String[] args) throws IOException {
        List<Path> files = inputs(args);
        if (!glfwInit()) throw new IllegalStateException("GLFW initialization failed");
        long window = 0;
        try {
            glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
            glfwWindowHint(GLFW_FOCUSED, GLFW_FALSE);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
            glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 3);
            glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
            glfwWindowHint(GLFW_OPENGL_FORWARD_COMPAT, GLFW_TRUE);
            window = glfwCreateWindow(1, 1, "PYR1 skin probe", 0, 0);
            if (window == 0) throw new IllegalStateException("Hidden OpenGL 3.3 context unavailable");
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            int maxTexels = glGetInteger(GL_MAX_TEXTURE_BUFFER_SIZE);
            System.out.println(glGetString(GL_RENDERER) + " / " + glGetString(GL_VERSION));
            System.out.println("GL_TIME_ELAPSED GPU skin + transform feedback only (NOT a full frame). "
                    + "Excludes upload and readback. warmup=" + WARMUP + " samples=" + SAMPLES
                    + " posAbsTol=" + POS_EPS + " normalAbsTol=" + NORMAL_EPS);
            int failed = 0;
            try (var probe = new SkinProbe()) {
                for (Path path : files) {
                    try {
                        if (!probe.replay(path, SkinFrame.read(path, maxTexels))) failed++;
                    } catch (IOException e) {
                        throw new IOException("Cannot decode " + path + ": " + e, e);
                    }
                }
            }
            System.out.printf("frames=%d failedFrames=%d%n", files.size(), failed);
            if (failed != 0) throw new IllegalStateException("Skin validation failed");
        } finally {
            if (window != 0) glfwDestroyWindow(window);
            glfwTerminate();
        }
    }
}
