package dev.kansamu.fx.minecraft;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import dev.kansamu.fx.FxClip;
import dev.kansamu.fx.FxCurve;
import dev.kansamu.fx.FxEmitter;
import dev.kansamu.fx.FxMotion;
import java.io.Reader;
import java.util.function.Function;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.GsonHelper;

/** JSON timelines share an atlas with the host's block textures. Sprites are resolved after stitching. */
public final class FxLibrary implements ResourceManagerReloadListener {
    private final String namespace;
    private record Catalog(Map<ResourceLocation, FxClip<ResourceLocation>> clips,
                           Map<ResourceLocation, FxMotion> motions) {}
    private volatile Catalog catalog = new Catalog(Map.of(), Map.of());

    public FxMotion motion(ResourceLocation id) {
        return catalog.motions.getOrDefault(id, FxMotion.DEFAULT);
    }

    public FxLibrary(String namespace) {
        this.namespace = namespace;
    }

    public void play(ResourceLocation id, FxCanvas canvas, float time, float opacity) {
        var clip = catalog.clips.get(id);
        if (clip != null) clip.play(time, opacity, canvas.stride(), canvas);
    }

    static FxCurve curve(JsonObject layer, String key) {
        if (!layer.has(key)) return null;
        var pairs = GsonHelper.getAsJsonArray(layer, key);
        if (pairs.size() > 32) throw new IllegalArgumentException("Too many keys in " + key);
        float[] keys = new float[pairs.size() * 2];
        for (int i = 0; i < pairs.size(); i++) {
            var pair = pairs.get(i).getAsJsonArray();
            if (pair.size() != 2) throw new IllegalArgumentException("Expected [time,value] in " + key);
            keys[i * 2] = GsonHelper.convertToFloat(pair.get(0), key);
            keys[i * 2 + 1] = GsonHelper.convertToFloat(pair.get(1), key);
        }
        return new FxCurve(keys);
    }

    public static FxMotion readMotion(Reader reader) {
        var obj = JsonParser.parseReader(reader).getAsJsonObject();
        var emit = GsonHelper.getAsJsonObject(obj, "emitter");
        var emitter = new FxEmitter(GsonHelper.getAsInt(emit, "count"), GsonHelper.getAsFloat(emit, "lifetime"),
                GsonHelper.getAsFloat(emit, "spread"), curve(emit, "opacity_curve"), curve(emit, "size_curve"));
        return new FxMotion(curve(obj, "trail"), curve(obj, "flash"), emitter,
                GsonHelper.getAsFloat(obj, "duration"), GsonHelper.getAsFloat(obj, "gain", 1));
    }

    public static FxClip<ResourceLocation> readClip(Reader reader) {
        var layers = new ArrayList<FxClip.Layer<ResourceLocation>>();
        for (var element : JsonParser.parseReader(reader).getAsJsonArray()) {
            var obj = element.getAsJsonObject();
            var kind = FxClip.Kind.valueOf(GsonHelper.getAsString(obj, "kind").toUpperCase(Locale.ROOT));
            var sprite = ResourceLocation.parse(GsonHelper.getAsString(obj, "sprite"));
            var color = GsonHelper.getAsString(obj, "color");
            if (!color.matches("#[0-9A-Fa-f]{6}")) throw new IllegalArgumentException("Expected #RRGGBB");
            float size = GsonHelper.getAsFloat(obj, "size");
            layers.add(new FxClip.Layer<>(kind, sprite, Integer.parseInt(color.substring(1), 16),
                    GsonHelper.getAsFloat(obj, "start", 0), GsonHelper.getAsFloat(obj, "end", 1),
                    GsonHelper.getAsFloat(obj, "alpha", 1), size, GsonHelper.getAsFloat(obj, "end_size", size),
                    GsonHelper.getAsFloat(obj, "y", 0), GsonHelper.getAsFloat(obj, "rise", 0),
                    GsonHelper.getAsFloat(obj, "radius", 0), GsonHelper.getAsFloat(obj, "turns", 0),
                    GsonHelper.getAsInt(obj, "count", 1),
                    curve(obj, "opacity_curve"), curve(obj, "size_curve")));
        }
        return new FxClip<>(layers);
    }

    private <T> Map<ResourceLocation, T> load(ResourceManager resources, String folder, Map<ResourceLocation, T> previous,
                                               Function<Reader, T> decode) {
        var next = new HashMap<ResourceLocation, T>();
        var files = resources.listResources(folder,
                id -> id.getNamespace().equals(namespace) && id.getPath().endsWith(".json"));
        files.forEach((file, resource) -> {
            String path = file.getPath();
            var id = file.withPath(path.substring(folder.length() + 1, path.length() - 5));
            try (var reader = resource.openAsReader()) {
                next.put(id, decode.apply(reader));
            } catch (IOException | RuntimeException problem) {
                LogUtils.getLogger().warn("Could not load effect {}", file, problem);
                if (previous.containsKey(id)) next.put(id, previous.get(id));
            }
        });
        return Map.copyOf(next);
    }

    @Override public void onResourceManagerReload(ResourceManager resources) {
        var before = catalog;
        var clips = load(resources, "fx", before.clips, FxLibrary::readClip);
        var motions = load(resources, "fx_motion", before.motions, FxLibrary::readMotion);
        catalog = new Catalog(clips, motions);
        LogUtils.getLogger().info("Loaded {} effect timelines and {} motion profiles for {}",
                clips.size(), motions.size(), namespace);
    }
}
