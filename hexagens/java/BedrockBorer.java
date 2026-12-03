package net.kyaulabs.hexagens;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;

public final class BedrockBorer extends Block {
    private static final SoundEvent MOTOR = Registry.register(net.minecraft.core.registries.BuiltInRegistries.SOUND_EVENT,
            Hexagens.id("block.bedrock_borer.motor"),SoundEvent.createVariableRangeEvent(Hexagens.id("block.bedrock_borer.motor")));
    // Eight positions per revolution at four ticks per position: 37.5 RPM.
    private static final int STEP_TICKS = 4;
    private static final int LAST_STEP = 159;
    private static final IntegerProperty STEP = IntegerProperty.create("step", 0, LAST_STEP);
    BedrockBorer(Properties props){
        super(props);
        registerDefaultState(stateDefinition.any().setValue(STEP, 0));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(STEP);
    }
    private static final net.minecraft.world.phys.shapes.VoxelShape FRAME = net.minecraft.world.phys.shapes.Shapes.or(
            Block.box(-5.5,0,1,1,14,15),Block.box(15,0,1,21.5,14,15),
            Block.box(.25,12.7,1.7,15.75,18.9,14.3),Block.box(4.5,18.9,5,11.5,24,11));
    @Override protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state,
            net.minecraft.world.level.BlockGetter world,BlockPos pos,net.minecraft.world.phys.shapes.CollisionContext context) {
        return FRAME;
    }
    public static final class Tool extends Item {
        Tool(Item.Properties props){super(props);}
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var level=ctx.getLevel(); var bed=ctx.getClickedPos(); var drill=bed.above();
            if(ctx.getClickedFace()!=Direction.UP || !level.dimension().equals(Level.OVERWORLD)
                    || !level.getBlockState(bed).is(Blocks.BEDROCK) || bed.getY()>level.getMinY()+5
                    || !level.isEmptyBlock(drill) || !level.isEmptyBlock(drill.above())) return InteractionResult.FAIL;
            if(ctx.getPlayer() instanceof ServerPlayer p && level instanceof ServerLevel s) {
                if(!p.mayBuild() || !s.mayInteract(p,bed) || !s.mayInteract(p,drill)) return InteractionResult.FAIL;
                if(!BorePortal.hasFloorSpace(s,bed,false)){
                    Hexagens.say(p,"Clear two blocks of headroom over a flat 3×3 floor centered on the bedrock.");
                    return InteractionResult.FAIL;
                }
                if(!Hexagens.has(p,"afterhours_epochs:reactor_controls") && !p.isCreative()){
                    Hexagens.say(p,"Fit the reactor controls before operating the Borer."); return InteractionResult.FAIL;
                }
                if(!BorePortal.canPair(s,bed)) { Hexagens.say(p,"The far side of this bore is obstructed."); return InteractionResult.FAIL; }
                if(!s.setBlockAndUpdate(drill,Hexagens.FOLDED_BORER.defaultBlockState()))return InteractionResult.FAIL;
                ctx.getItemInHand().consume(1,p);
                s.playSound(null,drill,SoundEvents.IRON_TRAPDOOR_CLOSE,SoundSource.BLOCKS,.85f,.65f);
                s.scheduleTick(drill,Hexagens.FOLDED_BORER,DeployingBorer.INTERVAL);
            }
            return InteractionResult.SUCCESS;
        }
    }
    static void startCut(ServerLevel level, BlockPos pos) {
        level.setBlockAndUpdate(pos, Hexagens.DRILL.defaultBlockState());
        level.scheduleTick(pos, Hexagens.DRILL, STEP_TICKS);
    }
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        var bed=pos.below();
        int step = state.getValue(STEP);
        if (step < LAST_STEP && level.getBlockState(bed).is(Blocks.BEDROCK)) {
            level.setBlock(pos, state.setValue(STEP, step + 1), Block.UPDATE_CLIENTS);
            level.scheduleTick(pos, this, STEP_TICKS);
            if (step % 3 == 0) {
                var chips = new BlockParticleOption(ParticleTypes.BLOCK, Blocks.BEDROCK.defaultBlockState());
                level.sendParticles(chips, pos.getX()+.5, pos.getY()+.18, pos.getZ()+.5, 4, .22,.06,.22,.055);
            }
            if (step % 8 == 0) {
                level.playSound(null,pos,MOTOR,SoundSource.BLOCKS,.82f,1f);
                level.playSound(null,pos,SoundEvents.GRINDSTONE_USE,SoundSource.BLOCKS,.23f,.54f + .05f*step/LAST_STEP);
            }
            return;
        }
        if(level.getBlockState(bed).is(Blocks.BEDROCK) && BorePortal.pair(level,bed)) {
            level.removeBlock(pos,false);
            level.setBlockAndUpdate(bed,Hexagens.PORTAL.defaultBlockState());
            level.sendParticles(ParticleTypes.END_ROD,bed.getX()+.5,bed.getY()+1.1,bed.getZ()+.5,22,.35,.18,.35,.035);
            level.playSound(null,pos,SoundEvents.END_PORTAL_SPAWN,SoundSource.BLOCKS,.45f,1.2f);
        } else {
            level.removeBlock(pos,false);
            Block.popResource(level,pos,new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getValue(Hexagens.id("bedrock_borer"))));
        }
    }
}
