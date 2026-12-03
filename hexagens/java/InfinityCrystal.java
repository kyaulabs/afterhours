package net.kyaulabs.hexagens;

import java.util.List;
import mcjty.deepresonance.modules.core.CoreModule;
import mcjty.deepresonance.modules.core.data.Crystal;
import mcjty.deepresonance.modules.generator.block.EnergyCollectorTileEntity;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.context.*;
import net.minecraft.world.phys.BlockHitResult;

final class InfinityCrystal extends Item {
    // DR tracks charge, purity, strength and efficiency separately. Keeping purity at 100
    // preserves native radiation behavior; the Infinity tier doubles capacity and throughput.
    static final Crystal RESONANCE = new Crystal(100, 100, 200, 200);
    InfinityCrystal(Properties p) {
        super(p.component(DataComponents.LORE, new ItemLore(List.of(
                Hex.line("Crouch-use on the side of an Energy Collector."), Hex.amount("512 E/t")))));
    }

    @Override public InteractionResult useOn(UseOnContext context) {
        var player = context.getPlayer();
        var level = context.getLevel();
        var pos = context.getClickedPos();
        if (player == null || !context.isSecondaryUseActive() || !context.getClickedFace().getAxis().isHorizontal()
                || !(level.getBlockEntity(pos) instanceof EnergyCollectorTileEntity)) return InteractionResult.PASS;
        if (player instanceof ServerPlayer p && !p.isCreative() && !Hexagens.has(p,"afterhours_epochs:vector_drive")) {
            Hexagens.say(p,"Wind the Vector drive before mounting Infinity Crystals.");
            return InteractionResult.FAIL;
        }
        var nativeBlock = (BlockItem)BuiltInRegistries.ITEM.getValue(Identifier.parse("deepresonance:resonating_crystal_generated"));
        var resonator = new ItemStack(nativeBlock);
        resonator.set(CoreModule.ITEM_CRYSTAL_DATA.get(), RESONANCE);
        resonator.set(DataComponents.CUSTOM_NAME, Component.literal("Resonating Infinity Crystal"));
        var hit = new BlockHitResult(context.getClickLocation(),context.getClickedFace(),pos,context.isInside());
        var placement = new BlockPlaceContext(player,context.getHand(),resonator,hit);
        if (!level.mayInteract(player,placement.getClickedPos())) return InteractionResult.FAIL;
        var result = nativeBlock.place(placement);
        if (result.consumesAction()) {
            context.getItemInHand().consume(1,player);
            if (player instanceof ServerPlayer p) VoidHunt.record(p,"crystal_current");
        }
        return result;
    }
}
