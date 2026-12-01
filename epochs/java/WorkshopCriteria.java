package net.kyaulabs.afterhours;

import com.jaquadro.minecraft.storagedrawers.block.tile.BlockEntityController;
import me.jddev0.ep.block.entity.base.EnergyStorageBlockEntity;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.advancements.triggers.EnterBlockTrigger;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Items;

public final class WorkshopCriteria implements ModInitializer {
    public static final EnterBlockTrigger POWERED = new EnterBlockTrigger();
    private static final EnterBlockTrigger INSPECT = new EnterBlockTrigger();
    private static final Identifier UNCHARGER = Identifier.parse("energizedpower:minecart_uncharger");

    @Override
    public void onInitialize() {
        Registry.register(BuiltInRegistries.TRIGGER_TYPES, Identifier.parse("afterhours_epochs:meter_powered"), POWERED);
        Registry.register(BuiltInRegistries.TRIGGER_TYPES, Identifier.parse("afterhours_epochs:inspect_workshop"), INSPECT);
        UseBlockCallback.EVENT.register((player, level, hand, hit) -> {
            if (player instanceof ServerPlayer owner && !owner.isSpectator() && hand == InteractionHand.MAIN_HAND
                    && owner.getMainHandItem().isEmpty()) {
                var pos = hit.getBlockPos();
                var tile = level.getBlockEntity(pos);
                var state = level.getBlockState(pos);
                if ((tile instanceof EnergyStorageBlockEntity<?> machine && machine.getEnergy() > 0
                        && UNCHARGER.equals(BuiltInRegistries.BLOCK.getKey(state.getBlock())))
                        || (tile instanceof BlockEntityController controller && receivedCopper(controller))) {
                    INSPECT.trigger(owner, state);
                }
            }
            return InteractionResult.PASS;
        });
    }

    private static boolean receivedCopper(BlockEntityController controller) {
        int needed = 8;
        for (int i = 0; i < controller.getDrawerCount(); i++) {
            var drawer = controller.getDrawer(i);
            if (drawer != null && drawer.getStoredItemPrototype().is(Items.COPPER_INGOT)) {
                needed -= drawer.getStoredItemCount();
                if (needed <= 0) return true;
            }
        }
        return false;
    }
}
