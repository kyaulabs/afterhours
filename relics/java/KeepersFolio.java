package net.kyaulabs.relics;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.Level;

final class KeepersFolio extends Item {
    KeepersFolio(Properties properties) { super(properties.rarity(Rarity.EPIC)); }
    @Override public boolean isFoil(ItemStack stack) { return true; }

    @Override public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer owner) {
            if (Meridian.has(owner, "meridian")) {
                owner.openMenu(new SimpleMenuProvider((id, inventory, reader) ->
                        ChestMenu.threeRows(id, inventory, reader.getEnderChestInventory()), Component.translatable("container.enderchest")));
                Echoes.OPENED_FOLIO.trigger(owner, net.minecraft.world.level.block.Blocks.ENDER_CHEST.defaultBlockState());
            } else owner.sendOverlayMessage(Component.translatable("echoes.folio_closed"));
        }
        return InteractionResult.SUCCESS;
    }
}
