package net.kyaulabs.relics;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;

/** Rotation of the structure also rotates the coordinate system of its memory. */
final class WitnessStone extends HorizontalDirectionalBlock {
    final String site;

    WitnessStone(String site, Properties properties) {
        super(properties);
        this.site = site;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.EAST));
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING);
    }
}
