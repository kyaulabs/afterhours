package net.kyaulabs.hexagens.client;

import java.util.List;
import java.util.Map;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;

/** The lower half of the bench shows the recipe and controls for the last design pointed at. */
final class HexBenchPanel {
    private final Minecraft game;
    private int selected = 0;
    private int hovered = -1;
    private long hoverSince;
    private Map<Item,Integer> ingredients = HexBenchMenu.materials(Hex.THREAT);

    private HexBenchPanel(Minecraft game) {
        this.game = game;
    }

    static void register() {
        ScreenEvents.AFTER_INIT.register((game,screen,width,height) -> {
            if (screen instanceof ContainerScreen chest && chest.getMenu().getRowCount() == 5
                    && chest.getTitle().equals(Hexagens.BENCH.getName())) {
                var panel = new HexBenchPanel(game);
                ScreenEvents.afterForeground(screen).register(panel::draw);
            }
        });
    }

    private void draw(Screen screen, GuiGraphicsExtractor g, int mx, int my, float partial) {
        if (game.player == null) return;
        int left = (screen.width-176)/2, top = (screen.height-204)/2;
        int dx = mx-left-7, dy = my-top-17;
        int index = -1;
        if (dx >= 0 && dx < 162 && dy >= 0 && dy < 54) {
            int slot = (dy/18)*9 + dx/18;
            if (slot == WyrmheartCrucible.BENCH_SLOT || VoidHunt.atSlot(slot) != null || slot < Hex.values().length || slot >= 18 && slot < 18 + HexSuit.upgrades.size()) index = slot;
        }
        if (index != hovered) {
            hovered = index;
            hoverSince = System.nanoTime();
        }
        // Crossing another row on the way to an ingredient should keep the chosen recipe in view.
        if (index >= 0 && index != selected && System.nanoTime()-hoverSince >= 180_000_000L) {
            selected = index;
            if (index == WyrmheartCrucible.BENCH_SLOT) ingredients = WyrmheartCrucible.materials();
            else if (index < Hex.values().length) ingredients = HexBenchMenu.materials(Hex.values()[index]);
            else if (VoidHunt.atSlot(index) != null) ingredients = VoidHunt.atSlot(index).ingredients();
            else ingredients = Map.of();
        }
        int x = left+7, y = top+70;
        g.fill(x,y,x+162,y+38,0xffc6c6c6);
        if (selected >= 18 && selected < 18 + HexSuit.upgrades.size()) {
            String part = HexSuit.upgrades.get(selected-18);
            boolean head = part.equals("silk_lining") || part.equals("vein_follower");
            g.text(game.font,"Fits",x+1,y+8,0xff404040,false);
            int ax=x+28;
            for (var slot : List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET)) {
                if (head && slot!=EquipmentSlot.CHEST) continue;
                var armor=Hexagens.SUIT.get(slot).getDefaultInstance();
                g.item(armor,ax,y+4);
                if (mx>=ax && mx<ax+16 && my>=y+4 && my<y+20) g.setTooltipForNextFrame(game.font,armor.getHoverName(),mx,my);
                ax+=18;
            }
            return;
        }
        var hunt = VoidHunt.atSlot(selected);
        var hex = selected < Hex.values().length ? Hex.values()[selected] : null;
        Item result = hex != null ? Hexagens.MODULES.get(hex) : hunt != null ? hunt.summonItem : Hexagens.CRUCIBLE.asItem();
        g.item(result.getDefaultInstance(),x+1,y);
        g.text(game.font,"Ingredients",x+21,y+4,0xff404040,false);
        int ix = x+1;
        var inv = game.player.getInventory();
        for (var entry : ingredients.entrySet()) {
            var stack = entry.getKey().getDefaultInstance();
            int need = entry.getValue();
            int have = inv.getNonEquipmentItems().stream().filter(s -> s.is(entry.getKey())).mapToInt(s -> s.getCount()).sum();
            boolean enough = have >= need;
            g.fill(ix,y+17,ix+30,y+35,enough ? 0xffa9bca6 : 0xffbfb1a6);
            g.item(stack,ix+1,y+18);
            g.text(game.font,"×"+need,ix+17,y+22,0xff303030,false);
            if (mx >= ix && mx < ix+30 && my >= y+17 && my < y+35)
                g.setComponentTooltipForNextFrame(game.font,List.of(stack.getHoverName(),
                        Component.literal(enough ? "Have "+have+" · Need "+need : "Missing "+(need-have)+" · Have "+have)),mx,my);
            ix += 32;
        }
        if (hex == null) return;
        int ax=x+140;
        g.text(game.font,"Fits",ax,y+4,0xff404040,false);
        var target=Hexagens.SUIT.get(hex.slot).getDefaultInstance();
        g.item(target,ax,y+18);
        if (mx>=ax && mx<ax+16 && my>=y+17 && my<y+35) g.setTooltipForNextFrame(game.font,target.getHoverName(),mx,my);
    }
}
