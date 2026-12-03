package net.kyaulabs.hexagens;

import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.BlockHitResult;
import team.reborn.energy.api.base.SimpleEnergyStorage;

public final class WyrmheartCrucible extends Block implements EntityBlock {
    public static final int BENCH_SLOT = 22;
    static final int RATE = 120_000;
    static final long ORE_COST = 8_640_000_000L;
    static final BooleanProperty ACTIVE = BooleanProperty.create("active");
    static final BooleanProperty UPPER = BooleanProperty.create("upper");
    private static final Direction[] SIDES = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
    private static final DustParticleOptions CYAN = new DustParticleOptions(0x60f0f0, .45f);
    private static final DustParticleOptions VIOLET = new DustParticleOptions(0xa563e7, .55f);

    WyrmheartCrucible(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(ACTIVE, false).setValue(UPPER, false));
    }

    public static Map<Item,Integer> materials() {
        var parts = new LinkedHashMap<Item,Integer>();
        parts.put(VoidHunt.WYRM.prize, 1);
        parts.put(Hexagens.PARTS.get("infinity_shard"), 1);
        parts.put(Hexagens.PARTS.get("infinitum_ingot"), 4);
        parts.put(Hexagens.PARTS.get("regulator"), 1);
        return parts;
    }

    static boolean unlocked(ServerPlayer player) {
        if (player.isCreative() || Hexagens.has(player, "afterhours_epochs:hunt_void_wyrm")) return true;
        Hexagens.say(player, "Defeat the Void Wyrm to work its Heart.");
        return false;
    }

    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) { builder.add(ACTIVE, UPPER); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return state.getValue(UPPER) ? null : new Chamber(pos, state); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level level, BlockState state, BlockEntityType<T> type) {
        return level instanceof ServerLevel server && type == Hexagens.CHAMBER && !state.getValue(UPPER)
                ? (world, pos, block, entity) -> ((Chamber)entity).tick(server) : null;
    }

    static boolean isHalf(BlockState state, boolean upper) {
        return state.is(Hexagens.CRUCIBLE) && state.getValue(UPPER) == upper;
    }

    @Override protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        super.affectNeighborsAfterRemoval(state,level,pos,moved);
        boolean upper = state.getValue(UPPER);
        BlockPos other = upper ? pos.below() : pos.above();
        if (!isHalf(level.getBlockState(pos),upper) && isHalf(level.getBlockState(other),!upper))
            level.removeBlock(other,false);
    }

    static final class Kit extends PairedBlockItem {
        Kit(Block block, Item.Properties properties) { super(block,properties); }

        @Override public InteractionResult place(BlockPlaceContext context) {
            if (context.getPlayer() instanceof ServerPlayer player && !unlocked(player)) return InteractionResult.FAIL;
            return super.place(context);
        }

        @Override protected boolean placeBlock(BlockPlaceContext context, BlockState state) {
            return placePair(context,state,context.getClickedPos().above(),state.setValue(UPPER,true));
        }
    }

    @Override protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
        var base = state.getValue(UPPER) ? pos.below() : pos;
        if (player instanceof ServerPlayer p && level.getBlockEntity(base) instanceof Chamber chamber) {
            if (!isHalf(level.getBlockState(base.above()),true)) {
                Hexagens.say(p,"Clear the block above the Crucible.");
                return InteractionResult.SUCCESS;
            }
            var text = Component.literal(level.dimension().equals(Hexagens.VOID)
                    ? "Ore " + chamber.invested * 100 / ORE_COST + "%  ·  " : "Ore grows in The Void  ·  ");
            text.append(Hex.amount(String.format(java.util.Locale.ROOT,"%,d E",chamber.invested)))
                    .append(" / ").append(Hex.amount("8,640,000,000 E"));
            p.sendOverlayMessage(text);
        }
        return InteractionResult.SUCCESS;
    }

    static final class Chamber extends BlockEntity {
        final SimpleEnergyStorage input = new SimpleEnergyStorage(10L * RATE, 10L * RATE, 0) {
            @Override protected void onFinalCommit() { Chamber.this.setChanged(); }
        };
        private long invested;
        private int side;

        Chamber(BlockPos pos, BlockState state) { super(Hexagens.CHAMBER, pos, state); }
        @Override protected void loadAdditional(ValueInput data) {
            super.loadAdditional(data);
            input.amount = Math.clamp(data.getLongOr("input", 0), 0L, input.capacity);
            invested = Math.clamp(data.getLongOr("invested", 0), 0L, ORE_COST - 1);
            side = Math.floorMod(data.getIntOr("side", 0), SIDES.length);
        }
        @Override protected void saveAdditional(ValueOutput data) {
            super.saveAdditional(data);
            data.putLong("input", input.amount);
            data.putLong("invested", invested);
            data.putInt("side", side);
        }

        void tick(ServerLevel level) {
            var top = worldPosition.above();
            var crown = level.getBlockState(top);
            // One-block Crucibles from existing saves retain their energy and ore progress.
            // Assemble into empty headroom only; a blocked machine can resume when cleared.
            if (crown.isAir() && level.isInWorldBounds(top)) {
                var proposed = getBlockState().setValue(UPPER,true);
                if (level.isUnobstructed(proposed,top,net.minecraft.world.phys.shapes.CollisionContext.empty())
                        && level.setBlockAndUpdate(top,proposed)) crown = proposed;
            }
            boolean assembled = isHalf(crown,true);
            boolean active = assembled && grow(level);
            if (assembled && crown.getValue(ACTIVE) != active)
                level.setBlock(top,crown.setValue(ACTIVE,active),Block.UPDATE_CLIENTS);
            if (active) setChanged();
            if (getBlockState().getValue(ACTIVE) != active)
                level.setBlock(worldPosition, getBlockState().setValue(ACTIVE, active), Block.UPDATE_CLIENTS);
        }

        private boolean grow(ServerLevel level) {
            if (!level.dimension().equals(Hexagens.VOID) || input.amount == 0) return false;
            for (int i = 0; i < SIDES.length; i++) {
                Direction direction = SIDES[side];
                BlockPos target = worldPosition.relative(direction);
                // An unloaded border cannot invalidate paid work on a stone across it.
                if (!level.hasChunkAt(target) && invested > 0) return false;
                if (level.hasChunkAt(target) && level.getBlockState(target).is(Hexagens.VOIDSTONE)) {
                    long paid = Math.min(Math.min(input.amount, RATE), ORE_COST - invested);
                    invested += paid;
                    input.amount -= paid;
                    if (invested == ORE_COST) {
                        level.setBlockAndUpdate(target, Hexagens.ORE.defaultBlockState());
                        level.sendParticles(CYAN, target.getX()+.5, target.getY()+1.02, target.getZ()+.5, 12, .25,.05,.25,0);
                        invested = 0;
                        side = (side + 1) % SIDES.length;
                    } else if (level.getGameTime() % 10 == 0) {
                        double distance = (double)invested / ORE_COST;
                        double cross = Math.sin(distance * 13) * .15;
                        double x = target.getX()+.5 + direction.getStepX()*(distance-.5) + direction.getStepZ()*cross;
                        double z = target.getZ()+.5 + direction.getStepZ()*(distance-.5) - direction.getStepX()*cross;
                        level.sendParticles(level.getGameTime() % 20 == 0 ? CYAN : VIOLET, x, target.getY()+1.015, z, 2, .035,0,.035,0);
                    }
                    return true;
                }
                if (invested != 0) { invested = 0; setChanged(); }
                side = (side + 1) % SIDES.length;
            }
            return false;
        }
    }
}
