package dev.kansamu.link;

import java.util.List;
import java.util.Set;
import net.neoforged.fml.loading.LoadingModList;
import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

/** Decide before any Iris type is resolved. A second shadow dispatcher would double-draw every machine. */
public final class IrisGate implements IMixinConfigPlugin {
    private boolean active, create, ponder;
    @Override public void onLoad(String packageName) {
        var mods = LoadingModList.get();
        create = mods.getModFileById("create") != null;
        ponder = mods.getModFileById("ponder") != null;
        active = mods.getModFileById("iris") != null && mods.getModFileById("sodium") != null
                && mods.getModFileById("irisflw") == null;
    }
    @Override public boolean shouldApplyMixin(String target, String mixin) {
        if (!active) return false;
        if (mixin.endsWith(".MixinCreateClientEvents")) return create;
        if (mixin.endsWith(".MixinNeoForgePonderClient")) return ponder;
        return true;
    }
    @Override public List<String> getMixins() { return null; }
    @Override public String getRefMapperConfig() { return null; }
    @Override public void acceptTargets(Set<String> own, Set<String> other) {}
    @Override public void preApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
    @Override public void postApply(String target, ClassNode node, String mixin, IMixinInfo info) {}
}

