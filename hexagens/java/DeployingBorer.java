package net.kyaulabs.hexagens;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.*;

/** A scheduled four-second deployment. Chunk saves and tracking players keep the current joint pose. */
public final class DeployingBorer extends Block implements EntityBlock {
    public static final int INTERVAL = 4, DURATION = 80;
    public static final IntegerProperty STAGE = IntegerProperty.create("stage",0,DURATION/INTERVAL-1);
    private static final VoxelShape PAD = Block.box(-2,0,1,18,8,15);
    private static final VoxelShape RISING = Block.box(-4,0,1,20,15,15);
    private static final VoxelShape RAISED = Shapes.or(Block.box(-5,0,1,21,16,15),Block.box(3,16,3,13,24,13));

    DeployingBorer(Properties props) {
        super(props);
        registerDefaultState(stateDefinition.any().setValue(STAGE,0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> definition) {
        definition.add(STAGE);
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Hinges(pos,state); }
    @Override protected VoxelShape getShape(BlockState state, BlockGetter world, BlockPos pos, CollisionContext context) {
        int tick=state.getValue(STAGE)*INTERVAL;
        return tick<20 ? PAD : tick<44 ? RISING : RAISED;
    }
    @Override protected void tick(BlockState state, ServerLevel world, BlockPos pos, RandomSource random) {
        if (!world.getBlockState(pos.below()).is(Blocks.BEDROCK)) {
            world.removeBlock(pos,false);
            Block.popResource(world,pos,new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Hexagens.id("bedrock_borer"))));
            return;
        }
        int next=state.getValue(STAGE)+1;
        switch (next*INTERVAL) {
            case 8 -> world.playSound(null,pos,SoundEvents.IRON_TRAPDOOR_OPEN,SoundSource.BLOCKS,.7f,.65f);
            case 24 -> world.playSound(null,pos,SoundEvents.PISTON_EXTEND,SoundSource.BLOCKS,.85f,.65f);
            case 48 -> world.playSound(null,pos,SoundEvents.PISTON_EXTEND,SoundSource.BLOCKS,.65f,.85f);
            case 68 -> world.playSound(null,pos,SoundEvents.PISTON_CONTRACT,SoundSource.BLOCKS,.65f,.72f);
            case 76 -> world.playSound(null,pos,SoundEvents.IRON_TRAPDOOR_CLOSE,SoundSource.BLOCKS,.75f,.75f);
        }
        if (next*INTERVAL == DURATION) {
            BedrockBorer.startCut(world,pos);
            return;
        }
        world.setBlock(pos,state.setValue(STAGE,next),Block.UPDATE_CLIENTS);
        world.scheduleTick(pos,this,INTERVAL);
    }

    public static final class Hinges extends BlockEntity {
        private int seen=-1;
        private long stageTick;
        public Hinges(BlockPos pos, BlockState state) { super(Hexagens.BORER_HINGES,pos,state); }
        public float animationTick(float partial) {
            int stage=getBlockState().getValue(STAGE);
            long now=getLevel().getGameTime();
            if (seen!=stage) { seen=stage; stageTick=now; }
            return stage*INTERVAL + Math.clamp(now-stageTick+partial,0f,(float)INTERVAL);
        }
    }
}
