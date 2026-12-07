package net.kyaulabs.afterhours.mixin;

import eu.pb4.sgui.api.containerwrappers.AbstractWrapperMenu;
import eu.pb4.sgui.api.containerwrappers.SlotBasedWrapperMenu;
import eu.pb4.sgui.api.gui.GuiLike;
import net.kyaulabs.afterhours.GraveRecovery;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.inventory.MenuType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

@Mixin(value = SlotBasedWrapperMenu.class, remap = false)
abstract class GraveMenuMixin extends AbstractWrapperMenu {
    protected GraveMenuMixin(MenuType<?> type, int id, GuiLike gui) { super(type, id, gui); }

    @Override
    public void clicked(int slot, int button, ContainerInput input, Player actor) {
        if (actor instanceof ServerPlayer player && getBackingGui() instanceof GraveGuiAccess view
                && view.afterhours$grave().isOwner(player)) {
            var grave = view.afterhours$grave();
            int stored = GraveRecovery.remainingItems(grave);
            int held = afterhours$heldItems(player, this);
            super.clicked(slot, button, input, actor);
            if (afterhours$heldItems(player, this) > held) GraveRecovery.checkTransfer(grave, player, stored);
        } else {
            super.clicked(slot, button, input, actor);
        }
    }

    @Unique
    private static int afterhours$heldItems(ServerPlayer player, AbstractContainerMenu menu) {
        int count = menu.getCarried().getCount();
        var inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) count += inventory.getItem(i).getCount();
        return count;
    }
}
