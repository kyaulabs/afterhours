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
            slots.add(27+ARMOR.indexOf(piece));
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
        int slotId=slots.get(ticks/HOLD_TICKS);
        var slot=bench.getSlot(slotId);
        var stack=slot.getItem();
        if (stack.isEmpty()) {
            if (ticks>0) throw new IllegalStateException("Missing gallery stack "+slotId);
            return false;
        }
        if (slotId<17 && stack.get(DataComponents.LORE)==null) throw new IllegalStateException("Missing Hex description");
        var window=game.getWindow();
        // Vanilla 9 by 3 chest dimensions, including the player's inventory.
        int x=(screen.width-176)/2+slot.x+8, y=(screen.height-(114+3*18))/2+slot.y+8;
        game.mouseHandler.onMove(window.handle(),x*window.getScreenWidth()/(double)screen.width,
                y*window.getScreenHeight()/(double)screen.height,0,0);
        if (ticks%HOLD_TICKS==Math.min(35,HOLD_TICKS/2)) {
            String key=BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
            Screenshot.grab(game.gameDirectory,"hexagen-tooltip-"+key+".png",game.gameRenderer.mainRenderTarget(),1,c->{});
            System.out.println("AFTERHOURS_HEX_TOOLTIP "+key);
        }
        return ++ticks==slots.size()*HOLD_TICKS;
    }
}
