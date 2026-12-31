package dev.kansamu.link;

import com.mojang.logging.LogUtils;
import dev.engine_room.flywheel.api.backend.Backend;
import dev.engine_room.flywheel.api.backend.BackendManager;
import dev.engine_room.flywheel.api.visualization.VisualizationManager;
import dev.engine_room.flywheel.lib.util.ShadersModHelper;
import net.minecraft.client.Minecraft;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;
import dev.kansamu.engine.material.MaterialCapabilityDiagnostics;

/** Install the optional shader bridge before Flywheel freezes its backend registry. */
@Mod(value="pyrion_kinetics",dist=Dist.CLIENT)
public final class FlywheelLink {
    private State last;
    private int ticks;
    public FlywheelLink() {
        var mods = ModList.get();
        if (mods.isLoaded("irisflw")) {
            LogUtils.getLogger().info("Pyrion defers to Iris Flywheel Compat");
        } else if (mods.isLoaded("iris") && mods.isLoaded("sodium")) {
            dev.kansamu.link.iris.backend.PyrionBackend.install();
        }
        NeoForge.EVENT_BUS.addListener(this::poll);
        NeoForge.EVENT_BUS.addListener(this::commands);
    }

    public record State(String backend, boolean shader, boolean visualizing, boolean compat) {
        public String status() {
            if (!visualizing) {
                if (shader && !compat) return "光影已开启，实例化未启用。请检查 Pyrion 后端和着色器日志。";
                return "当前世界未启用 Flywheel 加速。请检查后端设置和着色器日志。";
            }
            if (shader && backend.equals("pyrion:iris_instancing")) return "Pyrion 光影实例化已启用";
            if (shader && backend.equals("irisflw:iris_instancing")) return "Iris Flywheel Compat 光影实例化已启用";
            return shader ? "Flywheel 工作中，光影路径尚未验证" : "Flywheel 已启用";
        }
    }

    public static State current() {
        var level=Minecraft.getInstance().level;
        return new State(String.valueOf(Backend.REGISTRY.getId(BackendManager.currentBackend())),
                ShadersModHelper.isShaderPackInUse(),
                level!=null && BackendManager.isBackendOn() && VisualizationManager.supportsVisualization(level),
                ModList.get().isLoaded("irisflw"));
    }

    private void poll(ClientTickEvent.Post event) {
        if (++ticks < 40) return;
        ticks=0;
        if (Minecraft.getInstance().level==null) { last=null; return; }
        var state=current();
        if (!state.equals(last)) {
            LogUtils.getLogger().info("Pyrion Link {} {}",state,state.status());
            last=state;
        }
    }

    private void commands(RegisterClientCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("pyrionrender").executes(context -> {
            var state=current();
            context.getSource().sendSuccess(() -> Component.literal(state.backend()+" · "+state.status()),false);
            context.getSource().sendSuccess(() -> Component.literal(MaterialCapabilityDiagnostics.structuredSummary()), false);
            return state.visualizing()?1:0;
        }));
    }
}
