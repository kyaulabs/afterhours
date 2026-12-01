package net.kyaulabs.relics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.redstone.Orientation;
import net.minecraft.world.phys.BlockHitResult;

/** One short dispatch pulse, then wait for a fresh rising edge at the rear contact. */
public class SequenceRelay extends HorizontalDirectionalBlock {
    public static final IntegerProperty STEP = IntegerProperty.create("step", 0, 3);
    public static final BooleanProperty RETURN = BooleanProperty.create("return_high");
    public static final BooleanProperty PROVEN = BooleanProperty.create("proven");
    private static final int STOPPED = 0, SEND = 1, WAIT = 2, REARM = 3;

    SequenceRelay(Properties properties) {
        super(properties);
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(STEP, STOPPED)
                .setValue(RETURN, false).setValue(PROVEN, false));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, STEP, RETURN, PROVEN);
    }

    @Override protected boolean isSignalSource(BlockState state) { return true; }
    @Override protected int getSignal(BlockState state, BlockGetter world, BlockPos pos, Direction side) {
        return state.getValue(STEP) == SEND && side == state.getValue(FACING).getOpposite() ? 15 : 0;
    }

    private static boolean rearHigh(Level level, BlockPos pos, Direction front) {
        var back = front.getOpposite();
        return level.getSignal(pos.relative(back), back) > 0;
    }

    private void dispatch(ServerLevel level, BlockPos pos, BlockState state) {
        var front = state.getValue(FACING);
        var next = state.setValue(STEP, SEND).setValue(RETURN, rearHigh(level, pos, front));
        if (level.getBlockEntity(pos) instanceof CargoLedger ledger) ledger.onDispatch(level, front);
        level.setBlockAndUpdate(pos, next);
        level.scheduleTick(pos, this, 3);
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        if (!player.mayBuild() || !level.mayInteract(player, pos)) return InteractionResult.PASS;
        if (level instanceof ServerLevel server && player instanceof ServerPlayer owner) {
            if (state.getValue(STEP) == STOPPED) {
                dispatch(server, pos, state);
                owner.sendOverlayMessage(Component.translatable("echoes.sending"));
            } else {
                level.setBlockAndUpdate(pos, state.setValue(STEP, STOPPED));
                owner.sendOverlayMessage(Component.translatable("echoes.stopped"));
            }
        }
        return InteractionResult.SUCCESS;
    }

    @Override protected void neighborChanged(BlockState state, Level world, BlockPos pos, Block block, Orientation orientation, boolean moving) {
        if (!(world instanceof ServerLevel level)) return;
        var front = state.getValue(FACING);
        boolean high = rearHigh(level, pos, front);
        if (high == state.getValue(RETURN)) return;
        var next = state.setValue(RETURN, high);
        if (high && state.getValue(STEP) == WAIT) {
            next = next.setValue(STEP, REARM);
            // The archive checks that a real batch arrived since the dispatch.
            // Where the player ran the return wire is immaterial.
            if (level.getBlockEntity(pos) instanceof CargoLedger ledger && ledger.delivered(level, front))
                next = next.setValue(PROVEN, true);
        }
        level.setBlockAndUpdate(pos, next);
        if (next.getValue(STEP) == REARM && !high) level.scheduleTick(pos, this, 8);
    }

    @Override protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
        int step = state.getValue(STEP);
        if (step == SEND) level.setBlockAndUpdate(pos, state.setValue(STEP, WAIT));
        if (step == REARM && !rearHigh(level, pos, state.getValue(FACING))) dispatch(level, pos, state);
    }
}
