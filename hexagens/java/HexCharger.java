package net.kyaulabs.hexagens;

import java.util.ArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.Containers;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityTicker;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import team.reborn.energy.api.base.SimpleEnergyStorage;

final class HexCharger extends Block implements EntityBlock {
    static final int CAPACITY = 32000;
    static final int RATE = 128;
    static final BooleanProperty DOCKED=BooleanProperty.create("docked");
    private static final VoxelShape PAD = Block.box(0,0,0,16,3,16);
    private final boolean floor;
    HexCharger(Properties properties, boolean floor) {
        super(properties);
        this.floor = floor;
        registerDefaultState(defaultBlockState().setValue(DOCKED,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> builder) {
        builder.add(DOCKED);
    }

    @Override protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
        return floor ? PAD : Shapes.block();
    }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return new Buffer(pos,state); }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state, BlockEntityType<T> type) {
        if (!floor || world.isClientSide() || type != Hexagens.CHARGER) return null;
        return (level,pos,block,entity) -> ((Buffer) entity).chargeStanding(level,pos);
    }

    static final class Buffer extends BlockEntity {
        private ItemStack battery=ItemStack.EMPTY;
        final SimpleEnergyStorage input = new SimpleEnergyStorage(CAPACITY, CAPACITY, 0) {
            @Override protected void onFinalCommit() { setChanged(); }
        };
        Buffer(BlockPos pos, BlockState state) { super(Hexagens.CHARGER,pos,state); }
        @Override protected void loadAdditional(ValueInput data) {
            super.loadAdditional(data);
            input.amount = Math.clamp(data.getLongOr("energy",0),0L,input.capacity);
            battery=data.read("battery",ItemStack.CODEC).orElse(ItemStack.EMPTY);
        }
        @Override protected void saveAdditional(ValueOutput data) {
            super.saveAdditional(data);
            data.putLong("energy",input.amount);
            if (!battery.isEmpty()) data.store("battery",ItemStack.CODEC,battery);
        }
        void useSlot(ServerPlayer player,InteractionHand hand) {
            var held=player.getItemInHand(hand);
            if (battery.isEmpty() && held.is(Hexagens.BATTERY)) battery=held.split(1);
            else if (held.isEmpty() && !battery.isEmpty()) {
                player.setItemInHand(hand,battery);
                battery=ItemStack.EMPTY;
            } else return;
            level.setBlock(worldPosition,getBlockState().setValue(DOCKED,!battery.isEmpty()),Block.UPDATE_ALL);
            setChanged();
        }
        @Override public void preRemoveSideEffects(BlockPos pos,BlockState state) {
            super.preRemoveSideEffects(pos,state);
            if (level!=null && !level.isClientSide() && !battery.isEmpty()) {
                Containers.dropItemStack(level,pos.getX()+.5,pos.getY()+.3,pos.getZ()+.5,battery);
                battery=ItemStack.EMPTY;
            }
        }

        void chargeTool(ServerPlayer player, net.minecraft.world.item.ItemStack stack) {
            var tool=(InfinityPower)stack.getItem();
            long stored=tool.getStoredEnergy(stack);
            long transfer=Math.min(input.amount,tool.getEnergyCapacity(stack)-stored);
            if (transfer>0) {
                tool.setStoredEnergy(stack,stored+transfer);
                input.amount-=transfer;
                setChanged();
            }
            Hexagens.say(player,stack.getHoverName().getString()+"  "+tool.getStoredEnergy(stack)+" / "+tool.getEnergyCapacity(stack)+" E");
        }
        int deliver(ServerPlayer wearer, int limit) {
            int used = HexSuit.recharge(wearer,(int)Math.min(input.amount,limit));
            if (used > 0) { input.amount -= used; setChanged(); }
            return used;
        }
        private void chargeStanding(Level level, BlockPos pos) {
            if (input.amount == 0) return;
            var contact = new AABB(pos).setMaxY(pos.getY()+.21);
            var wearers = new ArrayList<>(level.getEntitiesOfClass(ServerPlayer.class,contact,
                    p -> !p.isSpectator() && p.onGround() && p.isAlive()
                            && BlockPos.containing(p.getX(),p.getY()-.01,p.getZ()).equals(pos)
                            && Math.abs(p.getY()-pos.getY()-3.0/16)<.01 && HexSuit.room(p)>0));
            int available = (int)Math.min(RATE,input.amount);
            // Fill almost-full suits first, then share the rest across the wearers.
            wearers.sort(java.util.Comparator.comparingInt(HexSuit::room));
            for (int i=0;i<wearers.size();i++)
                available -= deliver(wearers.get(i), Math.ceilDiv(available,wearers.size()-i));
            if (available>0 && !battery.isEmpty()) {
                long stored=Hexagens.BATTERY.getStoredEnergy(battery);
                long added=Math.min(available,InfinityBattery.CAPACITY-stored);
                if (added>0) {
                    Hexagens.BATTERY.setStoredEnergy(battery,stored+added);
                    input.amount-=added;
                    setChanged();
                }
            }
        }
    }
}
