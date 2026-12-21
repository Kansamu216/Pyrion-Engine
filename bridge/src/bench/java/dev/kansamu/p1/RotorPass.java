package dev.kansamu.p1;

import com.mojang.blaze3d.systems.RenderSystem;
import dev.engine_room.flywheel.api.material.Transparency;
import dev.engine_room.flywheel.api.model.Model;
import dev.engine_room.flywheel.lib.memory.MemoryBlock;
import dev.engine_room.flywheel.lib.model.QuadIndexSequence;
import dev.engine_room.flywheel.lib.vertex.FullVertexView;
import dev.kansamu.instances.RotorDraw;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Objects;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.Vec3i;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import static org.lwjgl.opengl.GL33C.*;

/** Opaque atlas geometry only. Runs after Flywheel's workers have joined. */
final class RotorPass implements AutoCloseable {
    private final int program;
    private final int matrix,time,eye,fog,range;
    private final float[] transform = new float[16];
    private int oldProgram,oldUnit,oldAtlas,oldLight,oldDepth,oldLayer;
    private boolean cull,blend,depth,mask;
    private boolean saved;

    static boolean accepts(Model model) {
        if (model.meshes().isEmpty()) return false;
        for(var part:model.meshes()) {
            var mesh=part.mesh();
            var mat=part.material();
            if (mesh.vertexCount()<=0 || mesh.vertexCount()%4!=0 || mesh.indexSequence()!=QuadIndexSequence.INSTANCE ||
                    !TextureAtlas.LOCATION_BLOCKS.equals(mat.texture()) || mat.transparency()!=Transparency.OPAQUE) return false;
        }
        return true;
    }
    static RotorDraw bake(Model model) {
        int count=0;
        for(var p:model.meshes()) count+=p.mesh().vertexCount();
        float[] vertices=new float[count*8];
        int[] indices=new int[count/4*6];
        int offset=0;
        for(var part:model.meshes()) {
            var mesh=part.mesh();
            var memory=MemoryBlock.malloc(FullVertexView.STRIDE*mesh.vertexCount());
            try {
                var view=new FullVertexView();
                view.load(memory);
                mesh.write(view);
                for(int i=0;i<mesh.vertexCount();i++) {
                    vertices[offset++]=view.x(i); vertices[offset++]=view.y(i); vertices[offset++]=view.z(i);
                    vertices[offset++]=view.u(i); vertices[offset++]=view.v(i);
                    vertices[offset++]=view.normalX(i); vertices[offset++]=view.normalY(i); vertices[offset++]=view.normalZ(i);
                }
            } finally { memory.free(); }
        }
        for(int i=0,k=0;i<count;i+=4) {
            indices[k++]=i;indices[k++]=i+1;indices[k++]=i+2;
            indices[k++]=i+2;indices[k++]=i+3;indices[k++]=i;
        }
        return new RotorDraw(vertices,indices);
    }

    RotorPass() throws IOException {
        program=glCreateProgram();
        try {
            attach(GL_VERTEX_SHADER,"rotor.vert");
            attach(GL_FRAGMENT_SHADER,"kinetic.frag");
            glLinkProgram(program);
            if(glGetProgrami(program,GL_LINK_STATUS)==0)throw new IllegalStateException(glGetProgramInfoLog(program));
            matrix=uniform("clipFromWorld"); time=uniform("seconds");
            eye=uniform("eye"); fog=uniform("fogColor"); range=uniform("fogLimits");
            int prior=glGetInteger(GL_CURRENT_PROGRAM);
            try {
                glUseProgram(program);
                glUniform1i(uniform("atlas"),0);
                glUniform1i(uniform("lightmap"),2);
            } finally { glUseProgram(prior); }
        } catch (IOException|RuntimeException e) { close(); throw e; }
    }
    private void attach(int type,String path) throws IOException {
        try (var in=Objects.requireNonNull(RotorDraw.class.getResourceAsStream(path),path)) {
            int shader=glCreateShader(type);
            try {
                glShaderSource(shader,new String(in.readAllBytes(),StandardCharsets.UTF_8));
                glCompileShader(shader);
                if(glGetShaderi(shader,GL_COMPILE_STATUS)==0)throw new IllegalStateException(glGetShaderInfoLog(shader));
                glAttachShader(program,shader);
            } finally { glDeleteShader(shader); }
        }
    }
    private int uniform(String name) {
        int location=glGetUniformLocation(program,name);
        if(location<0) throw new IllegalStateException(name);
        return location;
    }
    void begin(RenderLevelStageEvent event,Vec3i origin) {
        var mc=Minecraft.getInstance();
        oldLayer=RenderSystem.getShaderTexture(2);
        mc.gameRenderer.lightTexture().turnOnLightLayer();
        int light=RenderSystem.getShaderTexture(2);
        var texture=mc.getTextureManager().getTexture(TextureAtlas.LOCATION_BLOCKS);
        oldProgram=glGetInteger(GL_CURRENT_PROGRAM);
        oldUnit=glGetInteger(GL_ACTIVE_TEXTURE);
        glActiveTexture(GL_TEXTURE0); oldAtlas=glGetInteger(GL_TEXTURE_BINDING_2D);
        glActiveTexture(GL_TEXTURE2); oldLight=glGetInteger(GL_TEXTURE_BINDING_2D);
        oldDepth=glGetInteger(GL_DEPTH_FUNC);
        cull=glIsEnabled(GL_CULL_FACE); blend=glIsEnabled(GL_BLEND); depth=glIsEnabled(GL_DEPTH_TEST);
        mask=glGetBoolean(GL_DEPTH_WRITEMASK);
        saved=true;
        glBindTexture(GL_TEXTURE_2D,light);
        glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D,texture.getId());
        glEnable(GL_DEPTH_TEST); glDepthMask(true); glDepthFunc(GL_LEQUAL);
        glEnable(GL_CULL_FACE); glDisable(GL_BLEND);
        glUseProgram(program);
        var camera=event.getCamera().getPosition();
        float x=(float)(camera.x-origin.getX()),y=(float)(camera.y-origin.getY()),z=(float)(camera.z-origin.getZ());
        var m=new Matrix4f(event.getProjectionMatrix()).mul(event.getModelViewMatrix()).translate(-x,-y,-z);
        glUniformMatrix4fv(matrix,false,m.get(transform));
        glUniform3f(eye,x,y,z);
        glUniform1f(time,(event.getRenderTick()+event.getPartialTick().getGameTimeDeltaPartialTick(false))/20f);
        glUniform4fv(fog,RenderSystem.getShaderFogColor());
        glUniform3f(range,RenderSystem.getShaderFogStart(),RenderSystem.getShaderFogEnd(),RenderSystem.getShaderFogShape().getIndex());
    }
    private static void restore(int flag,boolean enabled) { if(enabled)glEnable(flag); else glDisable(flag); }
    void end() {
        if(!saved)return;
        glUseProgram(oldProgram);
        glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D,oldAtlas);
        glActiveTexture(GL_TEXTURE2); glBindTexture(GL_TEXTURE_2D,oldLight);
        glActiveTexture(oldUnit);
        restore(GL_CULL_FACE,cull);restore(GL_BLEND,blend);restore(GL_DEPTH_TEST,depth);
        glDepthMask(mask);glDepthFunc(oldDepth);
        RenderSystem.setShaderTexture(2,oldLayer);
        saved=false;
    }
    @Override public void close() { glDeleteProgram(program); }
}
