import java.nio.file.Files;
import java.util.List;
import com.mojang.blaze3d.platform.InputConstants;
import com.terraformersmc.modmenu.gui.ModsScreen;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.kyaulabs.afterhours.client.WorkshopMenu;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.client.gui.screens.LoadingOverlay;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;

/** Exercise the original title widgets and enter a disposable world through the branded loader. */
public final class MenuProbe implements ClientModInitializer {
    private int stage, ticks, arrivalFrames, bootFrames;
    private boolean sawOverlay;

    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(game -> {
            try { step(game); } catch (Throwable e) { e.printStackTrace(); game.stop(); }
        });
    }

    private static void capture(Minecraft game, String subject) {
        Screenshot.grab(game.gameDirectory, "menu-" + subject + ".png", game.gameRenderer.mainRenderTarget(),
                1, result -> System.out.println("Menu screenshot " + result.getString()));
    }

    private void step(Minecraft game) {
        if (game.gui.overlay() instanceof LoadingOverlay) {
            if (stage == 0 && ++bootFrames == 16) capture(game, "startup");
            if (stage == 2 && ++ticks == 20) {
                capture(game, "reload");
                sawOverlay = true;
            }
            return;
        }
        if (game.gui.screen() instanceof LevelLoadingScreen && ++arrivalFrames == 4) capture(game, "terrain");
        if (stage == 3 && game.level != null && game.player != null && game.gui.screen() == null && ++ticks > 24) {
            var files = game.gameDirectory.toPath().resolve("screenshots");
            if (!Files.isRegularFile(files.resolve("menu-terrain.png"))) throw new IllegalStateException("Missing terrain capture");
            System.out.println("AFTERHOURS_MENU_OK");
            game.stop();
            return;
        }
        if (stage == 1 && game.gui.screen() instanceof ModsScreen mods) {
            mods.onClose();
            stage = 2;
            ticks = 0;
            game.reloadResourcePacks();
            return;
        }
        if (!(game.gui.screen() instanceof TitleScreen title)) return;
        if (stage == 0 && ticks == 5) game.mouseHandler.onMove(game.getWindow().handle(), 2, 2, 0, 0);
        if (++ticks < 48) return;
        if (stage == 0) {
            var controls = title.children().stream().filter(AbstractWidget.class::isInstance).map(AbstractWidget.class::cast).toList();
            var single = controls.stream().filter(w -> w.getMessage().getString().equals(Component.translatable("menu.singleplayer").getString())).findFirst().orElseThrow();
            int center = single.getX() + single.getWidth() / 2;
            if (center != WorkshopMenu.menuCenter(title.width)) throw new IllegalStateException("Singleplayer column " + center);
            for (var w : controls) {
                if (w.visible && (w.getX() < 0 || w.getRight() > title.width || w.getY() < 0 || w.getBottom() > title.height))
                    throw new IllegalStateException("Clipped menu control " + w.getMessage().getString());
            }
            var names = controls.stream().map(w -> w.getMessage().getString()).toList();
            for (String expected : List.of("Mods", "Options", "Quit", "Multiplayer", "Accessibility", "Language"))
                if (names.stream().noneMatch(s -> s.contains(expected))) throw new IllegalStateException("Missing " + expected + " in " + names);
            var mods = controls.stream().filter(w -> w.getMessage().getString().contains("Mods")).findFirst().orElseThrow();
            if (ticks == 48) {
                capture(game, "title");
                title.setFocused(mods);
                return;
            }
            if (ticks < 52) return;
            if (!mods.isFocused()) throw new IllegalStateException("Mods button lost keyboard focus");
            capture(game, "focus");
            if (!title.keyPressed(new KeyEvent(InputConstants.KEY_RETURN, InputConstants.KEYCODE_RETURN, 0)))
                throw new IllegalStateException("Enter did not open Mods");
            stage = 1;
        } else if (stage == 2) {
            if (!sawOverlay) throw new IllegalStateException("Resource reload never rendered");
            stage = 3;
            ticks = 0;
            game.createWorldOpenFlows().createFreshLevel("AfterHoursQA", MinecraftServer.DEMO_SETTINGS,
                    WorldOptions.DEMO_OPTIONS, WorldPresets::createNormalWorldDimensions, title);
        }
    }
}
