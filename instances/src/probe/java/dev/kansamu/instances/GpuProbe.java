package dev.kansamu.instances;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import org.lwjgl.BufferUtils;
import org.lwjgl.opengl.GL;
import static org.lwjgl.glfw.GLFW.*;
import static org.lwjgl.opengl.GL33C.*;

/** Standalone synthetic workload. The timer covers draw + driver completion, not a Minecraft frame. */
public final class GpuProbe {
    static final int SIDE=64, SIZE=SIDE*16;
    interface Scene {
        RotorBatch batch();
        void put(int i, int location);
        void remove(int i);
        default void sync() {}
    }
    static void require(boolean ok,String what) { if(!ok) throw new AssertionError(what); }
    private static void attach(int program,int type,String text) {
        int shader=glCreateShader(type);
        glShaderSource(shader,text);
        glCompileShader(shader);
        if (glGetShaderi(shader,GL_COMPILE_STATUS)==0) throw new IllegalStateException(glGetShaderInfoLog(shader));
        glAttachShader(program,shader);
        glDeleteShader(shader);
    }
    private static void checkPicture(boolean vertical) {
        var pixels=BufferUtils.createByteBuffer(SIZE*SIZE*4);
        glReadPixels(0,0,SIZE,SIZE,GL_RGBA,GL_UNSIGNED_BYTE,pixels);
        for(int y=8;y<SIZE;y+=16) for(int x=8;x<SIZE;x+=16) {
            int i=(x+SIZE*y)*4;
            require((pixels.get(i)&255)==240 && (pixels.get(i+1)&255)==151,"instance color/coverage");
            require((pixels.get(i+4*4)!=0) != vertical,"horizontal extent");
            require((pixels.get(i+4*SIZE*4)!=0) == vertical,"vertical extent");
        }
    }
    public static void main(String[] args) throws Exception {
        run(new Scene() {
            final RotorBatch batch = new RotorBatch(8);
            final RotorBatch.Slot[] slots = new RotorBatch.Slot[SIDE*SIDE];
            public RotorBatch batch() { return batch; }
            public void put(int i,int location) {
                if (slots[i] == null) slots[i] = batch.add();
                slots[i].update(location%SIDE,location/SIDE,0,90,0,0,1,0,0,0,0,1,0xfff0973a,0,0);
            }
            public void remove(int i) { slots[i].remove(); slots[i]=null; }
        });
    }
    static void run(Scene scene) throws Exception {
        var batch = scene.batch();
        for (int i=0;i<SIDE*SIDE;i++) scene.put(i,i);
        scene.sync();
        require(batch.size()==SIDE*SIDE, "group count");
        require(glfwInit(),"GLFW");
        glfwWindowHint(GLFW_VISIBLE,GLFW_FALSE);
        glfwWindowHint(GLFW_FOCUSED,GLFW_FALSE);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MAJOR,3);
        glfwWindowHint(GLFW_CONTEXT_VERSION_MINOR,3);
        glfwWindowHint(GLFW_OPENGL_PROFILE,GLFW_OPENGL_CORE_PROFILE);
        long window=glfwCreateWindow(SIZE,SIZE,"Pyrion hidden GPU test",0,0);
        try {
            require(window!=0,"context");
            glfwMakeContextCurrent(window);
            GL.createCapabilities();
            System.out.println(glGetString(GL_RENDERER)+" / "+glGetString(GL_VERSION));
            int fbo=glGenFramebuffers(), target=glGenRenderbuffers();
            glBindFramebuffer(GL_FRAMEBUFFER,fbo);
            glBindRenderbuffer(GL_RENDERBUFFER,target);
            glRenderbufferStorage(GL_RENDERBUFFER,GL_RGBA8,SIZE,SIZE);
            glFramebufferRenderbuffer(GL_FRAMEBUFFER,GL_COLOR_ATTACHMENT0,GL_RENDERBUFFER,target);
            require(glCheckFramebufferStatus(GL_FRAMEBUFFER)==GL_FRAMEBUFFER_COMPLETE,"target");
            glViewport(0,0,SIZE,SIZE);
            int program=glCreateProgram();
            try (var in=GpuProbe.class.getResourceAsStream("rotor.vert")) {
                attach(program,GL_VERTEX_SHADER,new String(in.readAllBytes(), StandardCharsets.UTF_8));
            }
            attach(program,GL_FRAGMENT_SHADER,"#version 330 core\nin vec4 color; out vec4 pixel; void main(){ pixel=color; }");
            glLinkProgram(program);
            require(glGetProgrami(program,GL_LINK_STATUS)!=0,glGetProgramInfoLog(program));
            glUseProgram(program);
            int clock=glGetUniformLocation(program,"seconds");
            glUniformMatrix4fv(glGetUniformLocation(program,"clipFromWorld"),false,
                new float[]{2f/SIDE,0,0,0,0,2f/SIDE,0,0,0,0,1,0,-1,-1,0,1});
            float[] vertices={.1f,.39f,.5f,0,0,0,0,1, .9f,.39f,.5f,1,0,0,0,1,
                              .9f,.61f,.5f,1,1,0,0,1, .1f,.61f,.5f,0,1,0,0,1};
            try(var renderer=new RotorDraw(vertices,new int[]{0,1,2,2,3,0})) {
                for(int i=0;i<2;i++){
                    glClear(GL_COLOR_BUFFER_BIT);
                    glUniform1f(clock,i);
                    require(renderer.draw(batch)==(i==0 ? batch.size()*RotorBatch.STRIDE : 0),"upload");
                    checkPicture(i==1);
                }
                long[] samples=new long[300];
                for(int i=-80;i<samples.length;i++) {
                    glClear(GL_COLOR_BUFFER_BIT);
                    long start=System.nanoTime();
                    glUniform1f(clock,i/60f);
                    require(renderer.draw(batch)==0,"stale data");
                    glFinish();
                    if(i>=0)samples[i]=System.nanoTime()-start;
                }
                Arrays.sort(samples);
                System.out.printf("rotors=%d calls=1 firstBytes=%d steadyBytes=0 300 samples incl glFinish (us) p50=%.2f p95=%.2f p99=%.2f%n",
                        batch.size(), batch.size()*RotorBatch.STRIDE,samples[149]/1e3,samples[284]/1e3,samples[296]/1e3);
                scene.remove(5);
                scene.sync();
                require(renderer.draw(batch)==64,"swap removal");
                scene.put(SIDE*SIDE-1,5);
                scene.sync();
                require(renderer.draw(batch)==64,"relocated handle");
                scene.put(5,SIDE*SIDE-1);
                scene.sync();
                require(renderer.draw(batch)==64,"one addition");
                glClear(GL_COLOR_BUFFER_BIT);
                glUniform1f(clock,0);
                require(renderer.draw(batch)==0,"final upload");
                checkPicture(false);
            }
            require(glGetError()==GL_NO_ERROR,"GL error");
            glDeleteProgram(program);
            glDeleteFramebuffers(fbo);
            glDeleteRenderbuffers(target);
            System.out.println("All 4096 pixel locations, rotation, changed ranges and slot relocation passed");
        } finally {
            if(window!=0)glfwDestroyWindow(window);
            glfwTerminate();
        }
    }
}
