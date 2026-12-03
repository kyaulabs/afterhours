package net.kyaulabs.relics;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Container;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Remember the manifest while a load is in flight, including across a chunk unload. */
public final class CargoLedger extends BlockEntity {
    static final class DispatchBox extends SequenceRelay implements EntityBlock {
        DispatchBox(Properties properties) { super(properties); }
        @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new CargoLedger(pos, state); }
    }

    private int sourceBefore = -1, landingBefore = -1;

    CargoLedger(BlockPos pos, BlockState state) { super(Echoes.LEDGER, pos, state); }

    void onDispatch(ServerLevel level, Direction front) {
        sourceBefore = count(level, worldPosition.relative(front));
        landingBefore = landing(level, front);
        setChanged();
    }

    boolean delivered(ServerLevel level, Direction front) {
        return sourceBefore > 0 && landingBefore >= 0
                && count(level, worldPosition.relative(front)) < sourceBefore && landing(level, front) > landingBefore;
    }

    private static int count(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof Container c ? c.countItem(Items.RAW_IRON) : 0;
    }

    private int landing(ServerLevel level, Direction front) {
        // Inventory can be rearranged on the raised deck. The proof belongs to
        // the delivery, so it does not depend on the original pair of hoppers.
        int total = 0;
        var side = front.getClockWise();
        for (int forward = 0; forward <= 4; forward++) {
            var row = worldPosition.above().relative(front, forward);
            for (int across = -2; across <= 2; across++) {
                var pos = row.relative(side, across);
                if (level.hasChunkAt(pos)) total += count(level, pos);
            }
        }
        return total;
    }

    @Override protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        sourceBefore = input.getIntOr("DispatchOre",-1);
        landingBefore = input.getIntOr("LandingOre",-1);
    }

    @Override protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("DispatchOre",sourceBefore);
        output.putInt("LandingOre",landingBefore);
    }
}
