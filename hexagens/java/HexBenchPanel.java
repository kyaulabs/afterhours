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
    private int selected = -1;
    private int hovered = -1;
    private long hoverSince;
    private Map<Item,Integer> ingredients = Map.of();

    private HexBenchPanel(Minecraft game) {
        this.game = game;
    }

    static void register() {
        ScreenEvents.AFTER_INIT.register((game,screen,width,height) -> {
            if (screen instanceof ContainerScreen chest && chest.getMenu().getRowCount() == 6
                    && chest.getTitle().equals(Hexagens.BENCH.getName())) {
                var panel = new HexBenchPanel(game);
                ScreenEvents.afterForeground(screen).register(panel::draw);
            }
        });
    }

    private void draw(Screen screen, GuiGraphicsExtractor g, int mx, int my, float partial) {
        if (game.player == null) return;
        int left = (screen.width-176)/2, top = (screen.height-222)/2;
        int dx = mx-left-7, dy = my-top-17;
        int index = -1;
        if (dx >= 0 && dx < 162 && dy >= 0 && dy < 54) {
            int slot = (dy/18)*9 + dx/18;
            if (slot < Hex.values().length || slot >= 18 && slot < 18 + HexSuit.upgrades.size()) index = slot;
        }
        if (index != hovered) {
            hovered = index;
            hoverSince = System.nanoTime();
        }
        // Crossing another row on the way to an ingredient should keep the chosen recipe in view.
        if (index >= 0 && index != selected && (selected < 0 || System.nanoTime()-hoverSince >= 180_000_000L)) {
            selected = index;
            ingredients = index < Hex.values().length ? HexBenchMenu.materials(Hex.values()[index]) : Map.of();
        }
        int x = left+7, y = top+70;
        g.fill(x,y,x+162,y+56,0xffc6c6c6);
        if (selected < 0) {
            g.text(game.font,"Point at a Hex to see its recipe.",x+1,y+8,0xff404040,false);
            return;
        }
        if (selected >= 18) {
            String part = HexSuit.upgrades.get(selected-18);
            boolean head = part.equals("silk_lining") || part.equals("vein_follower");
            g.text(game.font,"Hold",x+1,y+8,0xff404040,false);
            int ax=x+28;
            for (var slot : List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET)) {
                if (head && slot!=EquipmentSlot.CHEST) continue;
                var armor=Hexagens.SUIT.get(slot).getDefaultInstance();
                g.item(armor,ax,y+4);
                if (mx>=ax && mx<ax+16 && my>=y+4 && my<y+20) g.setTooltipForNextFrame(game.font,armor.getHoverName(),mx,my);
                ax+=18;
            }
            g.text(game.font,"Click the upgrade to fit or remove.",x+1,y+28,0xff404040,false);
            return;
        }
        var hex = Hex.values()[selected];
        g.item(Hexagens.MODULES.get(hex).getDefaultInstance(),x+1,y);
        g.text(game.font,"Ingredients",x+21,y+4,0xff404040,false);
        int ix = x+1;
        var inv = game.player.getInventory();
        for (var entry : ingredients.entrySet()) {
            var stack = entry.getKey().getDefaultInstance();
            int need = entry.getValue();
            int have = inv.getNonEquipmentItems().stream().filter(s -> s.is(entry.getKey())).mapToInt(s -> s.getCount()).sum();
            boolean enough = have >= need;
            g.fill(ix,y+14,ix+34,y+32,enough ? 0xffa9bca6 : 0xffbfb1a6);
            g.item(stack,ix+1,y+15);
            g.text(game.font,"×"+need,ix+18,y+19,0xff303030,false);
            if (mx >= ix && mx < ix+34 && my >= y+14 && my < y+32)
                g.setComponentTooltipForNextFrame(game.font,List.of(stack.getHoverName(),
                        Component.literal(enough ? "Have "+have+" · Need "+need : "Missing "+(need-have)+" · Have "+have)),mx,my);
            ix += 38;
        }
        var armor = HexSuit.piece(game.player,hex.slot);
        boolean fitted = (HexSuit.get(armor,"installed") & hex.bit()) != 0;
        g.text(game.font,"Left-click",x+1,y+35,0xff404040,false);
        g.text(game.font,"Craft",x+1,y+46,0xff252525,false);
        int right=x+69;
        String action=fitted ? "Remove from" : "Fit to";
        g.text(game.font,"Right-click",right,y+35,0xff404040,false);
        g.text(game.font,action,right,y+46,0xff252525,false);
        var target=Hexagens.SUIT.get(hex.slot).getDefaultInstance();
        int ax=right+game.font.width(action)+4;
        g.item(target,ax,y+40);
        if (mx>=ax && mx<ax+16 && my>=y+40 && my<y+56) g.setTooltipForNextFrame(game.font,target.getHoverName(),mx,my);
    }
}
