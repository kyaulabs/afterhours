import java.util.ArrayList;
import java.util.List;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.ItemStack;

/** Hover the real, server-populated workbench slots, using only the QA game's input handler. */
final class HexGalleryProbe {
    static final boolean ENABLED = Boolean.getBoolean("afterhours.showHexes");
    private static final int HOLD_TICKS=Math.max(30,Integer.getInteger("afterhours.galleryTicks",110));
    private static final List<EquipmentSlot> ARMOR = List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET);
    private final List<Integer> slots = new ArrayList<>();
    private int ticks;
    HexGalleryProbe() {
        for (var piece:ARMOR) {
            slots.add(45+ARMOR.indexOf(piece));
            for (var hex:Hex.values()) if (hex.slot==piece) slots.add(hex.ordinal());
        }
        for (int i=0;i<HexSuit.upgrades.size();i++) slots.add(18+i);
    }
    static void stock(ServerPlayer player) {
        for (int i=0;i<ARMOR.size();i++)
            player.getInventory().setItem(9+i,new ItemStack(Hexagens.SUIT.get(ARMOR.get(i))));
    }
    boolean tick(Minecraft game) {
        if (!(game.gui.screen() instanceof AbstractContainerScreen<?> screen)
                || !(screen.getMenu() instanceof ChestMenu bench)) return false;
        // Progress granted by the fixture would cover the first visor tooltips.
        game.gui.toastManager().clear();
        int left=(screen.width-176)/2, top=(screen.height-(114+bench.getRowCount()*18))/2;
        int preview=ticks-slots.size()*HOLD_TICKS;
        if (preview>=0) {
            var tether=bench.getSlot(Hex.TETHER.ordinal());
            // Hover the lead after its design. Both the item name and shortage must be readable.
            point(game,screen,preview<12 ? left+tether.x+8 : left+83,preview<12 ? top+tether.y+8 : top+96);
            if (preview==25) Screenshot.grab(game.gameDirectory,"hexagen-bench-ingredients.png",game.gameRenderer.mainRenderTarget(),1,c->{});
            ticks++;
            return preview>=30;
        }
        int slotId=slots.get(ticks/HOLD_TICKS);
        var slot=bench.getSlot(slotId);
        var stack=slot.getItem();
        if (stack.isEmpty()) {
            if (ticks>0) throw new IllegalStateException("Missing gallery stack "+slotId);
            return false;
        }
        if (slotId<Hex.values().length || slotId>=18 && slotId<22) {
            var lore=stack.get(DataComponents.LORE);
            var loose=stack.getItem().getDefaultInstance().get(DataComponents.LORE);
            int lines=slotId<Hex.values().length?2:1;
            if (lore==null || !lore.equals(loose) || lore.lines().size()!=lines
                    || lore.styledLines().stream().anyMatch(l -> l.getStyle().isItalic() || l.getStyle().getColor()==null
                    || l.getStyle().getColor().getValue()!=0xc0c0c0)
                    || lines==2 && !lore.lines().get(1).getString().contains(" E"))
                throw new IllegalStateException("Unreadable or inconsistent tooltip on "+stack);
            if (lines==2 && lore.lines().get(1).getSiblings().stream().noneMatch(l ->
                    l.getString().contains(" E") && l.getStyle().getColor()!=null && l.getStyle().getColor().getValue()==0x64e6e0))
                throw new IllegalStateException("Missing highlighted energy price on "+stack);
        }
        point(game,screen,left+slot.x+8,top+slot.y+8);
        if (ticks%HOLD_TICKS==Math.min(35,HOLD_TICKS/2)) {
            String key=BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            Screenshot.grab(game.gameDirectory,"hexagen-tooltip-"+key+".png",game.gameRenderer.mainRenderTarget(),1,c->{});
            System.out.println("AFTERHOURS_HEX_TOOLTIP "+key);
        }
        ticks++;
        return false;
    }

    private static void point(Minecraft game, AbstractContainerScreen<?> screen, int x, int y) {
        var window=game.getWindow();
        game.mouseHandler.onMove(window.handle(),x*window.getScreenWidth()/(double)screen.width,
                y*window.getScreenHeight()/(double)screen.height,0,0);
    }
}
