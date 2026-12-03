package net.kyaulabs.hexagens;

import net.minecraft.core.BlockPos;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;

/** Place both cells of a machine or restore the previous world state. */
abstract class PairedBlockItem extends BlockItem {
    PairedBlockItem(Block block, Properties properties) { super(block, properties); }

    protected final boolean placePair(BlockPlaceContext ctx, BlockState state, BlockPos second, BlockState extension) {
        var level = ctx.getLevel();
        var player = ctx.getPlayer();
        if (!level.isInWorldBounds(second) || !level.getWorldBorder().isWithinBounds(second)
                || !level.hasChunkAt(second) || player != null && (!level.mayInteract(player, second)
                || !player.mayUseItemAt(second, ctx.getClickedFace(), ctx.getItemInHand()))) return false;
        var former = level.getBlockState(second);
        if (!former.canBeReplaced(BlockPlaceContext.at(ctx, second, ctx.getClickedFace()))
                || !level.isUnobstructed(extension, second, player == null ? CollisionContext.empty() : CollisionContext.of(player))) return false;
        if (!level.setBlock(second, extension, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE)) return false;
        if (!super.placeBlock(ctx, state)) {
            level.setBlock(second, former, Block.UPDATE_ALL);
            return false;
        }
        level.updateNeighborsAt(second, state.getBlock(), null);
        return true;
    }
}
