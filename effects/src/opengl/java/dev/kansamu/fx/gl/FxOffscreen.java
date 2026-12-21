package dev.kansamu.fx.gl;

import dev.kansamu.fx.FxFields;
import dev.kansamu.fx.FxPoint;
import java.util.function.UnaryOperator;
import java.io.IOException;
import java.nio.*;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL32C.*;

/** Offscreen harness for the actual GLSL pair, sharing model depth and the packed field attributes. */
public final class FxOffscreen implements AutoCloseable {
    private final int W,H;
    private final long window;
    private final int program, vbo, depth;
    private final ByteBuffer mesh = BufferUtils.createByteBuffer(1536*4*32);
    private final IntBuffer pixels;
    private final FloatBuffer z;
    private int maxQuads;
    private long lit;

    public FxOffscreen(int width, int height) throws IOException {
        W=width;
        H=height;
        pixels=BufferUtils.createIntBuffer(W*H);
        z=BufferUtils.createFloatBuffer(W*H);
        if (!glfwInit()) throw new IllegalStateException("GLFW unavailable");
        glfwWindowHint(GLFW_VISIBLE, GLFW_FALSE);
        glfwWindowHint(GLFW_FOCUSED, GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR, 3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR, 2);
        glfwWindowHint(GLFW_OPENGL_PROFILE, GLFW_OPENGL_CORE_PROFILE);
        window=glfwCreateWindow(16,16,"Field shader test",0,0);
        if(window==0) throw new IllegalStateException("No offscreen context");
        glfwMakeContextCurrent(window);
        GL.createCapabilities();
        program=glCreateProgram();
        attach(GL_VERTEX_SHADER,"tide_field.vsh");
        attach(GL_FRAGMENT_SHADER,"tide_field.fsh");
        String[] inputs={"Position","Color","UV0","UV1","UV2"};
        for(int i=0;i<inputs.length;i++) glBindAttribLocation(program,i,inputs[i]);
        glLinkProgram(program);
        if (glGetProgrami(program,GL_LINK_STATUS)==0) throw new IllegalStateException(glGetProgramInfoLog(program));
        glUseProgram(program);
        glUniformMatrix4fv(uniform("ModelViewMat"),false,new float[]{1,0,0,0,0,1,0,0,0,0,1,0,0,0,-32,1});
        glUniformMatrix4fv(uniform("ProjMat"),false,new float[]{1,0,0,0,0,1,0,0,0,0,-1f/32,0,0,0,-1,1});
        glUniform1f(uniform("FogStart"),64);
        glUniform1f(uniform("FogEnd"),128);
        glUniform4f(uniform("ColorModulator"),1,1,1,1);
        glBindFramebuffer(GL_FRAMEBUFFER,glGenFramebuffers());
        texture(GL_COLOR_ATTACHMENT0,GL_RGBA8,GL_RGBA);
        depth=texture(GL_DEPTH_ATTACHMENT,GL_DEPTH_COMPONENT32F,GL_DEPTH_COMPONENT);
        if(glCheckFramebufferStatus(GL_FRAMEBUFFER)!=GL_FRAMEBUFFER_COMPLETE)
            throw new IllegalStateException("Incomplete field framebuffer");
        glBindVertexArray(glGenVertexArrays());
        vbo=glGenBuffers();
        glBindBuffer(GL_ARRAY_BUFFER,vbo);
        glVertexAttribPointer(0,3,GL_FLOAT,false,32,0);
        glVertexAttribPointer(1,4,GL_UNSIGNED_BYTE,true,32,12);
        glVertexAttribPointer(2,2,GL_FLOAT,false,32,16);
        glVertexAttribIPointer(3,2,GL_SHORT,32,24);
        glVertexAttribIPointer(4,2,GL_SHORT,32,28);
        for(int i=0;i<5;i++) glEnableVertexAttribArray(i);
        var indices=BufferUtils.createIntBuffer(1536*6);
        for(int i=0;i<1536*4;i+=4) indices.put(i).put(i+1).put(i+2).put(i+2).put(i+3).put(i);
        glBindBuffer(GL_ELEMENT_ARRAY_BUFFER,glGenBuffers());
        glBufferData(GL_ELEMENT_ARRAY_BUFFER,indices.flip(),GL_STATIC_DRAW);
        glViewport(0,0,W,H);
        glEnable(GL_BLEND);
        glBlendFunc(GL_ONE,GL_ONE);
        glEnable(GL_DEPTH_TEST);
        glDepthMask(false);
        glDepthFunc(GL_LEQUAL);
        System.out.println("Review GLSL linked "+glGetString(GL_VERSION));
    }

    private int uniform(String name) {
        int i=glGetUniformLocation(program,name);
        if(i<0) throw new IllegalArgumentException("Missing uniform "+name);
        return i;
    }

    private void attach(int kind,String file) throws IOException {
        int shader=glCreateShader(kind);
        try(var in=FxOffscreen.class.getResourceAsStream("/assets/pyrion/shaders/core/"+file)) {
            if(in==null)throw new IOException("Missing shader "+file);
            glShaderSource(shader,new String(in.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8));
        }
        glCompileShader(shader);
        if(glGetShaderi(shader,GL_COMPILE_STATUS)==0)
            throw new IllegalStateException(file+" "+glGetShaderInfoLog(shader));
        glAttachShader(program,shader);
        glDeleteShader(shader);
    }

    private int texture(int attachment,int format,int component) {
        int tex=glGenTextures();
        glBindTexture(GL_TEXTURE_2D,tex);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MIN_FILTER,GL_NEAREST);
        glTexParameteri(GL_TEXTURE_2D,GL_TEXTURE_MAG_FILTER,GL_NEAREST);
        glTexImage2D(GL_TEXTURE_2D,0,format,W,H,0,component,GL_FLOAT,0L);
        glFramebufferTexture2D(GL_FRAMEBUFFER,attachment,GL_TEXTURE_2D,tex,0);
        return tex;
    }

    /** Project local points to [-1,1] in X/Y (Y down) and [-32,32] along the view normal. */
    public void record(FxFields fields, UnaryOperator<FxPoint> project) {
        fields.flush((p,u,v,style)->{
            var q=project.apply(p);
            if(mesh.remaining()<32)throw new IllegalStateException("Exceeded 1536 field quads per frame");
            mesh.putFloat((float)q.x()).putFloat((float)q.y()).putFloat((float)q.z());
            int c=style.argb();
            mesh.put((byte)(c>>16)).put((byte)(c>>8)).put((byte)c).put((byte)(c>>24));
            mesh.putFloat(u).putFloat(v).putShort((short)style.shaderId()).putShort((short)style.phase())
                .putShort((short)style.clock()).putShort((short)style.erosion());
        });
    }

    public void composite(int[] rgb, float[] modelDepth) {
        if(rgb.length!=W*H || modelDepth.length!=W*H)throw new IllegalArgumentException("Target size mismatch");
        if(mesh.position()==0)return;
        int quads=mesh.position()/128;
        maxQuads=Math.max(maxQuads,quads);
        glClear(GL_COLOR_BUFFER_BIT);
        z.clear();
        for(float d:modelDepth) z.put(Math.min(1,.5f-d/64));
        glBindTexture(GL_TEXTURE_2D,depth);
        glTexSubImage2D(GL_TEXTURE_2D,0,0,0,W,H,GL_DEPTH_COMPONENT,GL_FLOAT,z.flip());
        glBindBuffer(GL_ARRAY_BUFFER,vbo);
        glBufferData(GL_ARRAY_BUFFER,mesh.flip(),GL_STREAM_DRAW);
        glDrawElements(GL_TRIANGLES,quads*6,GL_UNSIGNED_INT,0L);
        mesh.clear();
        glReadPixels(0,0,W,H,GL_BGRA,GL_UNSIGNED_BYTE,pixels);
        int error=glGetError();
        if(error!=GL_NO_ERROR) throw new IllegalStateException("Field GL error "+error);
        for(int i=0;i<W*H;i++) {
            int src=pixels.get(i)&0xffffff;
            if(src==0)continue;
            lit++;
            int dst=rgb[i];
            rgb[i]=Math.min(255,(dst>>16&255)+(src>>16))<<16
                    | Math.min(255,(dst>>8&255)+(src>>8&255))<<8 | Math.min(255,(dst&255)+(src&255));
        }
    }

    public long shadedPixels() { return lit; }

    @Override public void close() {
        glfwDestroyWindow(window);
        glfwTerminate();
        System.out.println("Review GLSL peak quads="+maxQuads+" shaded pixels="+lit);

    }
}
