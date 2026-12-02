package net.kyaulabs.hexagens;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;

public final class HexWorkbench extends HorizontalDirectionalBlock {
    public static final BooleanProperty EXTENSION = BooleanProperty.create("extension");

    HexWorkbench(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH).setValue(EXTENSION, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, EXTENSION);
    }

    public static BlockPos partner(BlockPos pos, BlockState state) {
        Direction across = state.getValue(FACING).getCounterClockWise();
        return pos.relative(state.getValue(EXTENSION) ? across.getOpposite() : across);
    }

    static boolean paired(Level level, BlockPos pos, BlockState state) {
        return state.is(Hexagens.BENCH) && level.getBlockState(partner(pos, state)) == state.cycle(EXTENSION);
    }

    @Override public BlockState getStateForPlacement(BlockPlaceContext context) {
        return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
    }

    @Override protected BlockState mirror(BlockState state, Mirror mirror) {
        return mirror == Mirror.NONE ? state : super.mirror(state, mirror).cycle(EXTENSION);
    }

    // Removing the other half directly suppresses its loot for mining, explosions and creative removal.
    @Override protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        super.affectNeighborsAfterRemoval(state, level, pos, moved);
        if (!level.getBlockState(pos).is(this) && paired(level, pos, state)) {
            level.removeBlock(partner(pos, state), false);
        }
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!paired(level, pos, state)) return InteractionResult.FAIL;
        if (player instanceof ServerPlayer serverPlayer) {
            BlockPos primary = state.getValue(EXTENSION) ? partner(pos, state) : pos;
            serverPlayer.openMenu(new SimpleMenuProvider((id, inventory, owner) ->
                    new HexBenchMenu(id, inventory, primary), getName()));
        }
        return InteractionResult.SUCCESS;
    }

    public static final class Kit extends BlockItem {
        Kit(Block block, net.minecraft.world.item.Item.Properties properties) { super(block, properties); }

        @Override protected boolean placeBlock(BlockPlaceContext ctx, BlockState state) {
            var level = ctx.getLevel();
            var first = ctx.getClickedPos();
            var second = partner(first, state);
            var player = ctx.getPlayer();
            var extension = state.cycle(EXTENSION);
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
}
