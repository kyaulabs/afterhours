package net.kyaulabs.relics.client;

import java.util.ArrayList;
import java.util.Comparator;
import net.kyaulabs.relics.FieldNotes;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;

/** Native book navigation and narration, including a linked index by landscape. */
public final class FieldBook {
    static void open(Minecraft game, FieldNotes.Pages notes) {
        game.gui.setScreen(new BookViewScreen(contents(notes)));
    }

    public static BookViewScreen.BookAccess contents(FieldNotes.Pages notes) {
        var pages = new ArrayList<Component>();
        var index = Component.translatable("echoes.contents").withStyle(ChatFormatting.BOLD).append("\n");
        pages.add(Component.translatable("echoes.notes").withStyle(ChatFormatting.DARK_RED)
                .append("\n\n").append(Component.translatable("echoes.count", notes.seen().size(), FieldNotes.SITES.size(), notes.copied().size()))
                .append("\n\n").append(Component.translatable("echoes.guide")).append("\n\n").append(link("echoes.contents", 2)));
        pages.add(index);
        var sites = FieldNotes.SITES.entrySet().stream().sorted(Comparator.comparing(e -> e.getValue())).toList();
        String previous = "";
        var section = Component.empty();
        for (var entry : sites) {
            String site = entry.getKey(), region = entry.getValue();
            if (!region.equals(previous)) {
                index.append("\n").append(link("echoes.section." + region, pages.size() + 1));
                section = Component.empty().append(link("echoes.contents", 2)).append("\n\n")
                        .append(Component.translatable("echoes.region", Component.translatable("echoes.region." + region))).append("\n");
                pages.add(section);
                previous = region;
            }
            section.append("\n").append(link("echoes.site." + site, pages.size() + 1));
            String status = notes.copied().contains(site) ? "echoes.copied" : notes.seen().contains(site) ? "echoes.seen" : "echoes.unseen";
            pages.add(Component.empty().append(FieldNotes.title(site).copy().withStyle(ChatFormatting.DARK_RED))
                    .append("\n").append(Component.translatable(status).withStyle(ChatFormatting.DARK_GREEN))
                    .append("\n\n").append(Component.translatable("echoes.hint." + site))
                    .append("\n\n").append(link("echoes.contents", 2)));
        }
        if (notes.seen().size() == FieldNotes.SITES.size()) {
            index.append("\n").append(link("echoes.meridian_title", pages.size() + 1));
            pages.add(Component.translatable("echoes.meridian_title").withStyle(ChatFormatting.DARK_PURPLE)
                    .append("\n\n").append(Component.translatable("echoes.bearing", notes.x(), notes.z()))
                    .append("\n\n").append(Component.translatable(notes.legendary() ? "echoes.recover" : "echoes.glimmer"))
                    .append("\n\n").append(link("echoes.contents", 2)));
        }
        return new BookViewScreen.BookAccess(pages);
    }

    private static Component link(String key, int page) {
        return Component.translatable(key).withStyle(style -> style.withBold(false).withUnderlined(true)
                .withColor(ChatFormatting.DARK_BLUE).withClickEvent(new ClickEvent.ChangePage(page)));
    }
}
