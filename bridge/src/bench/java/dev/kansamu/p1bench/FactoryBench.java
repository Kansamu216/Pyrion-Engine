package dev.kansamu.p1bench;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.CameraType;
import net.minecraft.client.CloudStatus;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.AccessibilityOnboardingScreen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.common.NeoForge;

@Mod("pyrion_bench")
public final class FactoryBench {
    public FactoryBench() {
        if (Boolean.getBoolean("pyrion.bench") && FMLEnvironment.dist == Dist.CLIENT) {
            new Run().register();
        }
    }

    private static final class Run {
        private enum Stage { TITLE, LOADING, BUILDING, SYNC, RUNNING, DONE }
        private static final long SEED = 20261221L;
        private static final Vec3 VIEW = new Vec3(0.5, -39.0, 35.5);
        private static final float YAW = 180, PITCH = 6;
        private final String world = "p1-factory-" + UUID.randomUUID();
        private Stage stage = Stage.TITLE;
        private long entered = System.nanoTime();
        private Path save, results;
        private IntegratedServer server;
        private CompletableFuture<FactoryScene> build;
        private FactoryScene scene;
        private BenchSamples samples;
        private int syncTicks;

        void register() {
            NeoForge.EVENT_BUS.addListener(this::tick);
            NeoForge.EVENT_BUS.addListener(this::beforeFrame);
            NeoForge.EVENT_BUS.addListener(this::afterFrame);
        }

        private void enter(Stage next) {
            stage = next;
            entered = System.nanoTime();
            System.out.println("[pyrion_bench] " + next);
        }

        private void tick(ClientTickEvent.Post event) {
            if (stage == Stage.DONE) return;
            Minecraft mc = Minecraft.getInstance();
            try {
                if (stage != Stage.RUNNING && System.nanoTime() - entered > 180_000_000_000L) {
                    throw new IllegalStateException("Timeout at " + stage + " screen=" + mc.screen);
                }
                if (stage == Stage.TITLE) {
                    // Never take over a session opened by quick play or an existing connection.
                    if (mc.level != null || mc.getSingleplayerServer() != null || mc.getConnection() != null) {
                        enter(Stage.DONE);
                        return;
                    }
                    if (mc.getOverlay() != null) return;
                    if (mc.screen instanceof AccessibilityOnboardingScreen || mc.screen instanceof TitleScreen) {
                        create(mc);
                    }
                    return;
                }
                if (stage == Stage.LOADING) {
                    if (mc.screen instanceof TitleScreen) throw new IllegalStateException("World creation failed");
                    if (mc.player == null || mc.level == null || mc.getSingleplayerServer() == null
                            || mc.screen != null || mc.getOverlay() != null) return;
                    server = mc.getSingleplayerServer();
                    checkWorld(server);
                    UUID playerId = mc.player.getUUID();
                    enter(Stage.BUILDING);
                    build = CompletableFuture.supplyAsync(() -> prepare(server, playerId), server);
                    return;
                }
                if (mc.getSingleplayerServer() != server || mc.level == null || mc.player == null) {
                    throw new IllegalStateException("Lost benchmark world");
                }
                if (stage == Stage.BUILDING && build.isDone()) {
                    scene = build.join();
                    enter(Stage.SYNC);
                }
                if (stage == Stage.SYNC && ++syncTicks % 20 == 0 && mc.screen == null && mc.getOverlay() == null) {
                    var audit = scene.inspect(mc.level, "sync", null);
                    System.out.println("[pyrion_bench] client " + audit);
                    if (audit.ready() && mc.player.isSpectator() && mc.player.position().distanceToSqr(VIEW) < 0.01) {
                        samples = new BenchSamples(results, scene);
                        enter(Stage.RUNNING);
                    } else if (syncTicks >= 1200) {
                        throw new IllegalStateException("Factory sync failed " + audit + " player=" + mc.player.position());
                    }
                }
                if (stage == Stage.RUNNING) samples.checkTimeout();
            } catch (Exception | LinkageError e) {
                fail(mc, e);
            }
        }

        private void create(Minecraft mc) throws IOException {
            Path game = mc.gameDirectory.toPath().toRealPath();
            Path saves = mc.getLevelSource().getBaseDir().toRealPath();
            String scenario = System.getProperty("pyrion.scene");
            if (game.getParent() == null || game.endsWith(".minecraft") || !saves.equals(game.resolve("saves"))
                    || (scenario != null && (!game.endsWith(scenario) || !game.getParent().endsWith("p1-runs")))) {
                throw new IOException("Refusing non-isolated game directory " + game);
            }
            try (var entries = Files.list(saves)) {
                if (entries.findAny().isPresent()) throw new IOException("Refusing nonempty " + saves);
            }
            // Both creates must be exclusive. No existing world is opened, reused or deleted.
            results = Files.createDirectory(game.resolve("p1-results"));
            save = Files.createDirectory(saves.resolve(world));
            System.out.println("[pyrion_bench] " + save + " -> " + results);

            if (mc.screen instanceof AccessibilityOnboardingScreen onboarding) onboarding.onClose();
            if (!(mc.screen instanceof TitleScreen)) throw new IllegalStateException("Expected title screen");
            var opt = mc.options;
            opt.pauseOnLostFocus = false;
            opt.hideGui = true;
            opt.renderDistance().set(8);
            opt.simulationDistance().set(6);
            opt.setCameraType(CameraType.FIRST_PERSON);
            opt.fov().set(68);
            opt.fovEffectScale().set(0.0);
            opt.bobView().set(false);
            opt.cloudStatus().set(CloudStatus.OFF);
            opt.enableVsync().set(false);
            opt.framerateLimit().set(260); // Minecraft skips limitDisplayFPS at 260.
            mc.getWindow().updateVsync(false);
            mc.getWindow().setFramerateLimit(260);

            var rules = new GameRules();
            rules.getRule(GameRules.RULE_DAYLIGHT).set(false, null);
            rules.getRule(GameRules.RULE_WEATHER_CYCLE).set(false, null);
            rules.getRule(GameRules.RULE_DOMOBSPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_DO_TRADER_SPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_DO_PATROL_SPAWNING).set(false, null);
            rules.getRule(GameRules.RULE_RANDOMTICKING).set(0, null);
            var settings = new LevelSettings(world, GameType.SPECTATOR, false, Difficulty.PEACEFUL,
                    true, rules, WorldDataConfiguration.DEFAULT);
            enter(Stage.LOADING);
            mc.createWorldOpenFlows().createFreshLevel(world, settings, new WorldOptions(SEED, false, false),
                    access -> access.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT)
                            .value().createWorldDimensions(), mc.screen);
        }

        private void checkWorld(IntegratedServer current) throws IOException {
            if (current.isPublished() || !current.getWorldPath(LevelResource.ROOT).toRealPath().equals(save)
                    || !world.equals(current.getWorldData().getLevelName())) {
                throw new IOException("Refusing unexpected world");
            }
        }

        private FactoryScene prepare(IntegratedServer current, UUID playerId) {
            try {
                checkWorld(current);
            } catch (IOException e) {
                throw new IllegalStateException(e);
            }
            var level = current.overworld();
            var player = current.getPlayerList().getPlayer(playerId);
            if (player == null || player.serverLevel() != level || current.getPlayerCount() != 1
                    || !(level.getChunkSource().getGenerator() instanceof FlatLevelSource)) {
                throw new IllegalStateException("Expected one player in a flat overworld");
            }
            level.setDayTime(6000);
            level.setWeatherParameters(1_000_000, 0, false, false);
            player.setGameMode(GameType.SPECTATOR);
            player.teleportTo(level, VIEW.x, VIEW.y, VIEW.z, YAW, PITCH);
            return FactoryScene.build(level);
        }

        private void beforeFrame(RenderFrameEvent.Pre event) {
            if (stage != Stage.RUNNING) return;
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.getSingleplayerServer() == server) {
                mc.player.setDeltaMovement(Vec3.ZERO);
                mc.player.moveTo(VIEW, YAW, PITCH);
            }
        }

        private void afterFrame(RenderFrameEvent.Post event) {
            if (stage != Stage.RUNNING) return;
            long now = System.nanoTime();
            Minecraft mc = Minecraft.getInstance();
            try {
                if (mc.getSingleplayerServer() != server || mc.level == null || mc.player == null
                        || mc.screen != null || mc.getOverlay() != null || mc.isPaused() || !mc.player.isSpectator()) {
                    throw new IllegalStateException("Benchmark interrupted");
                }
                if (samples.onFrame(mc, now)) {
                    enter(Stage.DONE);
                    mc.stop();
                }
            } catch (Exception | LinkageError e) {
                fail(mc, e);
            }
        }

        private void fail(Minecraft mc, Throwable error) {
            String reason = "[pyrion_bench] FAILED at " + stage + " " + error;
            System.err.println(reason);
            error.printStackTrace();
            enter(Stage.DONE);
            if (results != null) {
                try {
                    Files.writeString(results.resolve("FAILED.txt"), reason + "\n");
                } catch (IOException e) {
                    e.printStackTrace();
                }
            }
            if (mc.level == null || (server != null && mc.getSingleplayerServer() == server
                    && world.equals(server.getWorldData().getLevelName()))) mc.stop();
        }
    }
}
