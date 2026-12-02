package net.kyaulabs.hexagens;

import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.BlockState;

public final class BedrockBorer extends Block {
    BedrockBorer(Properties props){ super(props); }
    public static final class Tool extends Item {
        Tool(Item.Properties props){super(props);}
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var level=ctx.getLevel(); var bed=ctx.getClickedPos(); var drill=bed.above();
            if(ctx.getClickedFace()!=Direction.UP || !level.dimension().equals(Level.OVERWORLD)
                    || !level.getBlockState(bed).is(Blocks.BEDROCK) || bed.getY()>level.getMinY()+5
                    || !level.isEmptyBlock(drill) || !level.isEmptyBlock(drill.above())) return InteractionResult.FAIL;
            if(ctx.getPlayer() instanceof ServerPlayer p && level instanceof ServerLevel s) {
                if(!p.mayBuild() || !s.mayInteract(p,bed) || !s.mayInteract(p,drill)) return InteractionResult.FAIL;
                if(!Hexagens.has(p,"afterhours_epochs:reactor_controls") && !p.isCreative()){
                    Hexagens.say(p,"Fit the reactor controls before operating the Borer."); return InteractionResult.FAIL;
                }
                if(!BorePortal.canPair(s,bed)) { Hexagens.say(p,"The far side of this bore is obstructed."); return InteractionResult.FAIL; }
                if(!s.setBlockAndUpdate(drill,Hexagens.DRILL.defaultBlockState()))return InteractionResult.FAIL;
                ctx.getItemInHand().consume(1,p);
                s.playSound(null,drill,SoundEvents.PISTON_EXTEND,SoundSource.BLOCKS,1,.6f);
                s.scheduleTick(drill,Hexagens.DRILL,50);
            }
            return InteractionResult.SUCCESS;
        }
    }
    @Override protected void tick(BlockState state,ServerLevel level,BlockPos pos,RandomSource random) {
        var bed=pos.below();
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
