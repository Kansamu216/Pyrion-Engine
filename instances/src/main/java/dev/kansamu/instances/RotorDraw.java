package dev.kansamu.instances;

import static org.lwjgl.opengl.GL33C.*;

/**
 * A static indexed triangle mesh and one GPU stream per mesh/material group.
 * The caller owns the GL context, target, depth/blend state, shader and uniforms.
 * Attribute 0 = position, 1 = UV, 2 = normal, 3..6 = RotorBatch instance data.
 */
public final class RotorDraw implements AutoCloseable {
    private final int vao, geometry, elements, stream, indexCount;
    private int allocated;
    private RotorBatch bound;
    private boolean closed;

    public RotorDraw(float[] xyzUvNormal, int[] triangles) {
        if (xyzUvNormal.length % 8 != 0 || triangles.length == 0 || triangles.length % 3 != 0)
            throw new IllegalArgumentException("indexed triangles required");
        for (int i : triangles) if (i < 0 || i >= xyzUvNormal.length/8) throw new IllegalArgumentException("index");
        indexCount = triangles.length;
        int previous = glGetInteger(GL_VERTEX_ARRAY_BINDING), previousBuffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        vao = glGenVertexArrays();
        geometry = glGenBuffers();
        elements = glGenBuffers();
        stream = glGenBuffers();
        try {
            glBindVertexArray(vao);
            glBindBuffer(GL_ELEMENT_ARRAY_BUFFER, elements);
            glBufferData(GL_ELEMENT_ARRAY_BUFFER, triangles, GL_STATIC_DRAW);
            glBindBuffer(GL_ARRAY_BUFFER, geometry);
            glBufferData(GL_ARRAY_BUFFER, xyzUvNormal, GL_STATIC_DRAW);
            glVertexAttribPointer(0,3,GL_FLOAT,false,32,0);
            glVertexAttribPointer(1,2,GL_FLOAT,false,32,12);
            glVertexAttribPointer(2,3,GL_FLOAT,false,32,20);
            glBindBuffer(GL_ARRAY_BUFFER, stream);
            for (int i=3; i<6; i++) glVertexAttribPointer(i,4,GL_FLOAT,false,RotorBatch.STRIDE,16L*(i-3));
            glVertexAttribIPointer(6,4,GL_UNSIGNED_INT,RotorBatch.STRIDE,48);
            for (int i=0; i<7; i++) {
                glEnableVertexAttribArray(i);
                if (i>=3) glVertexAttribDivisor(i,1);
            }
        } catch (RuntimeException failure) {
            close();
            throw failure;
        } finally {
            glBindVertexArray(previous);
            glBindBuffer(GL_ARRAY_BUFFER, previousBuffer);
        }
    }

    /** Return bytes of changed instance data sent to the driver. Zero for steady rotation. */
    public int draw(RotorBatch batch) {
        if (closed) throw new IllegalStateException("closed");
        if (batch.size() == 0) return 0;
        int previous = glGetInteger(GL_VERTEX_ARRAY_BINDING), previousBuffer = glGetInteger(GL_ARRAY_BUFFER_BINDING);
        try {
            glBindVertexArray(vao);
            glBindBuffer(GL_ARRAY_BUFFER, stream);
            boolean grow = allocated < batch.capacity();
            if (grow) glBufferData(GL_ARRAY_BUFFER, (long) batch.capacity()*RotorBatch.STRIDE, GL_DYNAMIC_DRAW);
            int updated = batch.upload(grow || bound != batch, (offset, data) -> glBufferSubData(GL_ARRAY_BUFFER,offset,data));
            bound = batch;
            allocated = Math.max(allocated, batch.capacity());
            glDrawElementsInstanced(GL_TRIANGLES,indexCount,GL_UNSIGNED_INT,0L,batch.size());
            return updated;
        } finally {
            glBindVertexArray(previous);
            glBindBuffer(GL_ARRAY_BUFFER,previousBuffer);
        }
    }

    @Override public void close() {
        if (!closed) {
            glDeleteVertexArrays(vao);
            glDeleteBuffers(geometry);
            glDeleteBuffers(elements);
            glDeleteBuffers(stream);
            bound = null;
            closed = true;
        }
    }
}
