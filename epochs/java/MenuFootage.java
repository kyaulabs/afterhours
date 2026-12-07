package net.kyaulabs.afterhours.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.renderpearl.api.textures.FilterMode;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.concurrent.ThreadLocalRandom;
import java.util.zip.ZipInputStream;
import javax.imageio.ImageIO;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;

/** Streams one silent background at menu resolution, using one texture on the render thread. */
public final class MenuFootage {
    private static final String ASSETS = "/assets/afterhours_epochs/textures/gui/workshop/loops/";
    private static final List<String> SCENES = List.of("void", "scarlet-mountains", "foundry");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath("afterhours_epochs", "menu_footage");
    private static final long FRAME_NANOS = 50_000_000L;
    private static final Executor DECODER = Executors.newSingleThreadExecutor(task -> {
        var thread = new Thread(task, "AfterHours menu footage");
        thread.setDaemon(true);
        return thread;
    });

    private static final String SCENE = selectScene();
    private CompletableFuture<List<byte[]>> clip;
    private CompletableFuture<NativeImage> pending;
    private DynamicTexture texture;
    private int pendingIndex;
    private int displayedIndex = -1;
    private long start;
    private boolean unavailable;

    private static String selectScene() {
        var available = SCENES.stream().filter(name -> MenuFootage.class.getResource(ASSETS + name + ".zip") != null).toList();
        String selection = System.getProperty("afterhours.menuScene");
        if (selection != null && available.contains(selection)) return selection;
        return available.isEmpty() ? null : available.get(ThreadLocalRandom.current().nextInt(available.size()));
    }

    public boolean draw(GuiGraphicsExtractor graphics) {
        if (SCENE == null || unavailable) return false;
        if (clip == null) clip = CompletableFuture.supplyAsync(MenuFootage::loadClip, DECODER);
        if (!clip.isDone()) return false;

        try {
            if (pending != null && pending.isDone()) {
                var image = pending.join();
                pending = null;
                if (texture == null) {
                    texture = new FilmTexture(image);
                    Minecraft.getInstance().getTextureManager().register(TEXTURE, texture);
                    start = System.nanoTime();
                } else {
                    texture.setPixels(image);
                    texture.upload();
                }
                displayedIndex = pendingIndex;
            }

            var frames = clip.join();
            boolean still = Minecraft.getInstance().options.panoramaSpeed().get() == 0.0;
            int next = texture == null || still ? 0 : (int) (((System.nanoTime() - start) / FRAME_NANOS) % frames.size());
            if (pending == null && next != displayedIndex) {
                pendingIndex = next;
                pending = CompletableFuture.supplyAsync(() -> decode(frames.get(next)), DECODER);
            }
        } catch (CompletionException failure) {
            System.getLogger(MenuFootage.class.getName()).log(System.Logger.Level.WARNING,
                    "Could not play the AfterHours menu background", failure.getCause());
            unavailable = true;
            close();
        }
        if (texture == null) return false;

        int width = graphics.guiWidth(), height = graphics.guiHeight();
        int imageWidth = texture.getPixels().getWidth(), imageHeight = texture.getPixels().getHeight();
        float scale = Math.max((float) width / imageWidth, (float) height / imageHeight);
        int cropWidth = Math.min(imageWidth, Math.round(width / scale));
        int cropHeight = Math.min(imageHeight, Math.round(height / scale));
        // Keep the subject to the right of the controls when the window crops the shot.
        graphics.blit(RenderPipelines.GUI_TEXTURED, TEXTURE, 0, 0, (imageWidth - cropWidth) * .72f,
                (imageHeight - cropHeight) * .5f, width, height, cropWidth, cropHeight, imageWidth, imageHeight);
        return true;
    }

    public void close() {
        if (pending != null) {
            pending.thenAccept(NativeImage::close);
            pending = null;
        }
        if (texture != null) {
            Minecraft.getInstance().getTextureManager().release(TEXTURE);
            texture = null;
        }
        displayedIndex = -1;
    }

    private static List<byte[]> loadClip() {
        try (var source = MenuFootage.class.getResourceAsStream(ASSETS + SCENE + ".zip")) {
            if (source == null) throw new IOException("Missing footage " + SCENE);
            try (var zip = new ZipInputStream(source)) {
                var frames = new ArrayList<byte[]>();
                for (var entry = zip.getNextEntry(); entry != null; entry = zip.getNextEntry()) {
                    if (entry.isDirectory() || !entry.getName().endsWith(".jpg")) throw new IOException("Unexpected footage frame " + entry.getName());
                    frames.add(zip.readAllBytes());
                }
                if (frames.isEmpty()) throw new IOException("No frames in " + SCENE);
                return frames;
            }
        } catch (IOException failure) {
            throw new CompletionException(failure);
        }
    }

    private static NativeImage decode(byte[] encoded) {
        try {
            var image = ImageIO.read(new ByteArrayInputStream(encoded));
            if (image == null) throw new IOException("Unreadable footage frame");
            int width = image.getWidth(), height = image.getHeight();
            int[] colors = image.getRGB(0, 0, width, height, null, 0, width);
            var pixels = new NativeImage(width, height, false);
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) pixels.setPixel(x, y, colors[y * width + x]);
            }
            return pixels;
        } catch (IOException failure) {
            throw new CompletionException(failure);
        }
    }

    private static final class FilmTexture extends DynamicTexture {
        FilmTexture(NativeImage image) {
            super(() -> "AfterHours menu footage", image);
            sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
        }
    }
}
