package dev.kansamu.instances;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import org.lwjgl.BufferUtils;

/** PYR1 is big-endian. Only the local attributes and palette go to the GPU. */
record SkinFrame(int bones, float[] palette, ByteBuffer mesh, float[] expected) {
    static final int STRIDE = 28;
    static final int TEXELS = 7;

    int vertices() { return expected.length / 6; }

    static SkinFrame read(Path path, int maxTexels) throws IOException {
        long size = Files.size(path);
        try (var in = new DataInputStream(new BufferedInputStream(Files.newInputStream(path)))) {
            if (in.readInt() != 0x50595231) throw new IOException("Expected PYR1 magic");
            int bones = in.readInt();
            if (bones <= 0 || bones > maxTexels / TEXELS)
                throw new IOException("Invalid bone count or GL texture buffer limit exceeded: " + bones);
            // Each bone has 25 floats and a count. Each vertex has 12 floats.
            long bytes = size - 8 - 104L * bones;
            if (bytes <= 0 || bytes % 48 != 0 || bytes / 48 > Integer.MAX_VALUE / STRIDE)
                throw new IOException("Invalid or unsupported PYR1 frame size: " + size);
            int total = (int) (bytes / 48);
            float[] palette = new float[Math.multiplyExact(bones, TEXELS * 4)];
            ByteBuffer mesh = BufferUtils.createByteBuffer(total * STRIDE);
            float[] expected = new float[total * 6];
            int vertex = 0;
            for (int b = 0; b < bones; b++) {
                int base = b * TEXELS * 4;
                for (int i = 0; i < 16; i++) palette[base + i] = finite(in);
                // Preserve JOML column order, padding each mat3 column to RGBA.
                for (int c = 0; c < 3; c++)
                    for (int r = 0; r < 3; r++)
                        palette[base + 16 + c * 4 + r] = finite(in);
                int count = in.readInt();
                if (count < 0 || count > total - vertex)
                    throw new IOException("Bad vertex count at bone " + b + ": " + count);
                for (int i = 0; i < count; i++, vertex++) {
                    for (int j = 0; j < 6; j++) mesh.putFloat(finite(in));
                    mesh.putInt(b);
                    for (int j = 0; j < 6; j++) expected[vertex * 6 + j] = finite(in);
                }
            }
            if (vertex != total || in.read() != -1) throw new IOException("Inconsistent PYR1 length");
            return new SkinFrame(bones, palette, mesh.flip(), expected);
        }
    }

    private static float finite(DataInputStream in) throws IOException {
        float value = in.readFloat();
        if (!Float.isFinite(value)) throw new IOException("Non-finite PYR1 float");
        return value;
    }
}
