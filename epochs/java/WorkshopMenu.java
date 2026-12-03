package net.kyaulabs.afterhours.client;

import java.io.IOException;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.ReloadableTexture;
import net.minecraft.client.renderer.texture.TextureContents;
import net.minecraft.client.renderer.texture.TextureManager;
import net.minecraft.client.renderer.texture.MipmapStrategy;
import net.minecraft.client.resources.metadata.texture.TextureMetadataSection;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManager;
import com.mojang.blaze3d.platform.NativeImage;

public final class WorkshopMenu {
    private static final Identifier FOUNDRY = texture("foundry");
    private static final Identifier WORDMARK = texture("wordmark");
    private static final int ART_WIDTH = 1942, ART_HEIGHT = 809;
    private static final int WORDMARK_WIDTH = 1040, WORDMARK_HEIGHT = 264;

    private WorkshopMenu() {}

    private static Identifier texture(String name) {
        return Identifier.fromNamespaceAndPath("afterhours_epochs", "textures/gui/workshop/" + name + ".png");
    }

    // At cold start Minecraft has not mounted its resource packs or loaded its fonts yet.
    public static void registerWordmark(TextureManager textures) {
        textures.registerAndLoad(WORDMARK, new ReloadableTexture(WORDMARK) {
            @Override
            public TextureContents loadContents(ResourceManager resources) throws IOException {
                try (var input = WorkshopMenu.class.getResourceAsStream("/assets/afterhours_epochs/" + WORDMARK.getPath())) {
                    if (input == null) throw new IOException("Missing AfterHours wordmark");
                    return new TextureContents(NativeImage.read(input), new TextureMetadataSection(true, true, MipmapStrategy.MEAN, 0));
                }
            }
        });
    }

    public static void wordmark(GuiGraphicsExtractor g, int center, int top, int width, int color) {
        float scale = (float) width / WORDMARK_WIDTH;
        // Align the H to the requested top while allowing for the icon's shadow.
        g.blit(RenderPipelines.GUI_TEXTURED, WORDMARK, center - width / 2, top - Math.round(13 * scale), 0, 0,
                width, Math.round(WORDMARK_HEIGHT * scale), WORDMARK_WIDTH, WORDMARK_HEIGHT, WORDMARK_WIDTH, WORDMARK_HEIGHT, color);
    }

    public static int menuCenter(int width) {
        return width < 430 ? width / 2 : Math.max(136, width / 4);
    }

    public static void loadingBackdrop(GuiGraphicsExtractor g) {
        foundry(g);
        g.fill(0, 0, g.guiWidth(), g.guiHeight(), 0x9a101821);
    }

    public static void foundry(GuiGraphicsExtractor g) {
        int w = g.guiWidth(), h = g.guiHeight();
        float scale = Math.max((float)w / ART_WIDTH, (float)h / ART_HEIGHT);
        int cropW = Math.min(ART_WIDTH, Math.round(w / scale));
        int cropH = Math.min(ART_HEIGHT, Math.round(h / scale));
        // Keep the furnace in frame on 4:3 displays.
        g.blit(RenderPipelines.GUI_TEXTURED, FOUNDRY, 0, 0, (ART_WIDTH - cropW) * .72f, (ART_HEIGHT - cropH) * .5f,
                w, h, cropW, cropH, ART_WIDTH, ART_HEIGHT);
    }
}
