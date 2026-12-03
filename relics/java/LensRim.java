package net.kyaulabs.relics.client;

import net.kyaulabs.relics.Echoes;
import net.kyaulabs.relics.WitnessLens;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Copper corner inlays follow the square vanilla spyglass bezel as the scope settles. */
public final class LensRim {
    public static boolean raised() {
        var game = Minecraft.getInstance();
        return game.player != null && game.options.getCameraType().isFirstPerson() && game.player.isUsingItem()
                && game.player.getUseItem().is(Echoes.LENS);
    }

    public static void draw(GuiGraphicsExtractor g, float scale) {
        var game = Minecraft.getInstance();
        var player = game.player;
        if (player == null || !player.getUseItem().is(Echoes.LENS)) return;
        float ticks = player.getTicksUsingItem(game.getDeltaTracker().getGameTimeDeltaPartialTick(false));
        float focus = Math.clamp(ticks / WitnessLens.FOCUS_TICKS, 0, 1);
        int size = (int)(Math.min(g.guiWidth(), g.guiHeight()) * scale);
        int half = Math.round(size * .427f), cx = g.guiWidth() / 2, cy = g.guiHeight() / 2;
        int arm = Math.max(3, Math.round(size * (.045f + .10f * focus)));
        int glow = (Math.round(17 + 48 * focus) << 24) | 0xE9A04E;
        int brass = (Math.round(110 + 130 * focus) << 24) | 0xF1BD72;
        for (int i = 0; i < 4; i++) {
            int dx = (i & 1) == 0 ? 1 : -1, dy = i < 2 ? 1 : -1;
            int x = cx - dx * half, y = cy - dy * half;
            line(g, x, y, x + dx * arm, y, 2, glow);
            line(g, x, y, x, y + dy * arm, 2, glow);
            line(g, x, y, x + dx * arm, y, 0, brass);
            line(g, x, y, x, y + dy * arm, 0, brass);
        }
        int outer = (size + 1) / 2;
        for (int side : new int[]{-1, 1}) {
            for (int i = 0; i < 3; i++) {
                float strength = Math.clamp((focus - i * .22f) * 3, 0, 1);
                if (strength == 0) continue;
                double phase = (ticks / 25.0 + i * .37 + (side > 0 ? .23 : 0)) % 1.0;
                double shimmer = strength * Math.sin(Math.PI * phase);
                int travel = Math.max(4, Math.round(size * .035f));
                int x = cx + side * (outer + 3 + (int)(travel * (.35 + phase)));
                int y = cy + (int)(size * ((i - 1) * .19 + (side * .025) - (phase - .5) * .085));
                int radius = Math.max(1, (int)Math.round(size * .012 * shimmer));
                int halo = ((int)(shimmer * 75) << 24) | 0xE59948;
                int light = ((int)(shimmer * 250) << 24) | 0xFFDC91;
                line(g, x - 1, y, x + 1, y, 1, halo);
                line(g, x - radius, y, x + radius, y, 0, light);
                line(g, x, y - radius, x, y + radius, 0, light);
                g.fill(x, y, x + 1, y + 1, ((int)(shimmer * 255) << 24) | 0xFFF8DC);
            }
        }
    }

    private static void line(GuiGraphicsExtractor g, int x, int y, int endX, int endY, int pad, int color) {
        g.fill(Math.min(x, endX) - pad, Math.min(y, endY) - pad,
                Math.max(x, endX) + 1 + pad, Math.max(y, endY) + 1 + pad, color);
    }
    private LensRim() {}
}
