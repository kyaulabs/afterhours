import net.fabricmc.api.ClientModInitializer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Local test entry point. The release archive never includes this mod. */
public class WorldProbe implements ClientModInitializer {
    private boolean started;
    private boolean journalSeen;
    private boolean echoesStarted;
    private int liftViewSeconds;
    private volatile AtlasProbe atlas;
    private boolean atlasStarted;
    private volatile boolean stopping;
    private final JournalProbe journal = new JournalProbe();
    private EpochProbe epochs;
    private int seconds;
    private long nextSample;

    @Override
    public void onInitializeClient() {
        CinemaProbe.register();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents.END_CLIENT_TICK.register(game -> {
            if (atlas == null) return;
            try {
                atlas.client(game);
                if (atlas.checkBook(game)) {
                    System.out.println("AFTERHOURS_WORLD_OK");
                    game.stop();
                }
            } catch (Throwable e) { e.printStackTrace(); game.stop(); }
        });
        net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents.END_SERVER_TICK.register(server -> {
            if (epochs == null) return;
            try {
                epochs.echoes.tick();
                if (atlas != null) atlas.tick();
            } catch (Throwable failure) {
                failure.printStackTrace();
                var game = Minecraft.getInstance();
                game.execute(game::stop);
            }
        });
        Thread.startVirtualThread(() -> {
            try {
                while (true) {
                    Thread.sleep(1000);
                    Minecraft game = Minecraft.getInstance();
                    if (game != null) {
                        game.execute(() -> checkWorld(game));
                    }
                }
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
        });
    }

    private void checkWorld(Minecraft game) {
        if (stopping || atlasStarted) return;
        if (!started && game.gui.screen() instanceof TitleScreen title) {
            started = true;
            game.createWorldOpenFlows().createFreshLevel("AfterHoursQA", MinecraftServer.DEMO_SETTINGS,
                WorldOptions.DEMO_OPTIONS, WorldPresets::createNormalWorldDimensions, title);
            return;
        }
        if (game.player != null && seconds >= 3 && !journalSeen) {
            try {
                if (epochs != null) epochs.markLamps(game);
                if (journal.visit(game)) {
                    PowerReadoutProbe.read(game);
                    journalSeen = true;
                    System.out.println("AFTERHOURS_JOURNAL_OK");
                    if (Boolean.getBoolean("afterhours.journalOnly")) { stopping=true; game.stop(); return; }
                }
            } catch (RuntimeException | java.io.IOException e) {
                e.printStackTrace();
                game.stop();
                return;
            }
        }
        if (game.level == null || game.player == null || game.gui.screen() != null) {
            return;
        }
        long now = System.nanoTime();
        if (now < nextSample) {
            return;
        }
        nextSample = now + 800_000_000L;
        seconds++;
        if (seconds >= 85 && journalSeen && !echoesStarted) {
            echoesStarted = true;
            game.getSingleplayerServer().execute(() -> {
                try {
                    epochs.echoes.start();
                } catch (Throwable failure) {
                    failure.printStackTrace();
                    game.execute(game::stop);
                }
            });
        }
        if (seconds == 8 || (seconds >= 42 && !journalSeen)) {
            boolean setup = seconds == 8;
            boolean collect = seconds == 42;
            var server = game.getSingleplayerServer();
            server.execute(() -> {
                if (stopping || !server.isRunning()) return;
                try {
                    if (setup) {
                        epochs = new EpochProbe(server);
                        epochs.run();
                    } else if (collect) {
                        epochs.collectWorkshopOutput();
                    } else {
                        epochs.advanceWorkshop();
                    }
                } catch (Throwable failure) {
                    stopping = true;
                    failure.printStackTrace();
                    game.execute(game::stop);
                }
            });
        }
        if (seconds == 45) {
            var server = game.getSingleplayerServer();
            server.execute(() -> server.getCommands().performPrefixedCommand(
                server.createCommandSourceStack(), "weather rain"));
        }
        if ((seconds >= 25 && seconds < 45) || (seconds >= 65 && seconds < 85)) {
            System.out.printf("AFTERHOURS_SAMPLE %s %d %dx%d %d %d%n",
                seconds < 45 ? "clear" : "rain", game.getFps(),
                game.getWindow().getWidth(), game.getWindow().getHeight(),
                game.options.renderDistance().get(), game.options.simulationDistance().get());
        }
        if (seconds >= 84 && journalSeen && epochs != null && epochs.echoes.finished) {
            liftViewSeconds++;
            if (!game.gui.hud.isHidden()) game.gui.hud.toggle();
            if (liftViewSeconds == 3)
                net.minecraft.client.Screenshot.grab(game.gameDirectory, "ore-lift.png", game.gameRenderer.mainRenderTarget(),
                        1, result -> System.out.println("Ore lift screenshot " + result.getString()));
            if (liftViewSeconds >= 5) {
                atlasStarted = true;
                if (game.gui.hud.isHidden()) game.gui.hud.toggle();
                var server = game.getSingleplayerServer();
                server.execute(() -> {
                    try { atlas = new AtlasProbe(server.getPlayerList().getPlayers().getFirst()); }
                    catch (Throwable failure) { failure.printStackTrace(); game.execute(game::stop); }
                });
            }
        } else if (seconds == 160) {
            System.err.println("Workshop or journal did not finish before the smoke deadline");
            game.stop();
        }
    }
}
