package net.kyaulabs.hexagens;

import java.util.*;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.kyaulabs.afterhours.EpochGates;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.*;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyStorage;

public final class PhaseHardware extends Block implements EntityBlock {
    public enum Kind { RACK, ENCODER, CRAFTER }
    static final int CARDS_PER_SLAB=10;
    static final BooleanProperty UPPER = BooleanProperty.create("upper");
    static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final Block RACK = device("phase_rack", Kind.RACK);
    public static final Block ENCODER = device("pattern_encoder", Kind.ENCODER);
    public static final Block CRAFTER = device("phase_autocrafter", Kind.CRAFTER);
    public static final DataComponentType<PhasePattern> DESIGN = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
            Hexagens.id("phase_design"),DataComponentType.<PhasePattern>builder().persistent(PhasePattern.CODEC).build());
    public static final Item PATTERN = Hexagens.item("phase_pattern", p -> new Item(p.stacksTo(1)));
    public static final DataComponentType<UUID> ORDER_ID = Registry.register(BuiltInRegistries.DATA_COMPONENT_TYPE,
            Hexagens.id("phase_order_id"),DataComponentType.<UUID>builder().persistent(UUIDUtil.CODEC).networkSynchronized(UUIDUtil.STREAM_CODEC).build());
    public static final BlockEntityType<Node> TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE,Hexagens.id("phase_device"),
            new BlockEntityType<>(Node::new,Set.of(RACK,ENCODER,CRAFTER)));
    final Kind kind;
    private static Block device(String name, Kind kind) {
        return Hexagens.block(name,p -> new PhaseHardware(p.strength(4,12).noOcclusion().sound(SoundType.COPPER)
                .pushReaction(net.minecraft.world.level.material.PushReaction.IMMOVEABLE),kind));
    }
    private PhaseHardware(Properties p,Kind kind) {
        super(p); this.kind=kind;
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(UPPER,false));
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b){b.add(FACING,UPPER);}
    @Override public BlockState getStateForPlacement(BlockPlaceContext ctx){
        if(kind==Kind.CRAFTER){
            var existing=ctx.getLevel().getBlockState(ctx.getClickedPos());
            if(existing.is(this))return existing.setValue(UPPER,true);
            var below=ctx.getLevel().getBlockState(ctx.getClickedPos().below());
            if(below.is(this))return defaultBlockState().setValue(FACING,below.getValue(FACING));
        }
        return defaultBlockState().setValue(FACING,ctx.getHorizontalDirection().getOpposite());
    }
    @Override protected boolean canBeReplaced(BlockState s,BlockPlaceContext ctx){
        if(kind!=Kind.CRAFTER)return super.canBeReplaced(s,ctx);
        return !s.getValue(UPPER) && ctx.getItemInHand().is(asItem()) && ctx.getClickedFace()==Direction.UP;
    }
    @Override protected VoxelShape getShape(BlockState s,BlockGetter l,BlockPos p,CollisionContext c){
        if(kind==Kind.CRAFTER)return Block.box(0,0,0,16,s.getValue(UPPER)?16:8,16);
        return kind==Kind.RACK?Shapes.block():Block.box(0,0,0,16,9,16);
    }
    @Override public BlockEntity newBlockEntity(BlockPos p,BlockState s){return kind==Kind.RACK && s.getValue(UPPER)?null:new Node(p,s);}
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level l,BlockState s,BlockEntityType<T> type){
        if (!(l instanceof ServerLevel level) || type!=TYPE || kind!=Kind.RACK || s.getValue(UPPER)) return null;
        return (world,pos,state,entity)->((Node)entity).tickOrders(level);
    }
    static BlockPos base(BlockPos p,BlockState state){return state.is(RACK) && state.getValue(UPPER)?p.below():p;}
    @Override protected void affectNeighborsAfterRemoval(BlockState s,ServerLevel l,BlockPos p,boolean moved){
        super.affectNeighborsAfterRemoval(s,l,p,moved);
        if(kind!=Kind.RACK || l.getBlockState(p).is(RACK)) return;
        var other=s.getValue(UPPER)?p.below():p.above();
        var st=l.getBlockState(other);
        if(st.is(RACK) && st.getValue(UPPER)!=s.getValue(UPPER)) l.removeBlock(other,false);
    }
    @Override protected InteractionResult useWithoutItem(BlockState s,Level l,BlockPos p,Player player,BlockHitResult hit){
        if(player instanceof ServerPlayer sp && l.getBlockEntity(base(p,s)) instanceof Node node)
            node.open(sp,kind==Kind.CRAFTER && s.getValue(UPPER) && hit.getLocation().y-p.getY()>=0.5);
        return InteractionResult.SUCCESS;
    }
    @Override protected InteractionResult useItemOn(ItemStack stack,BlockState s,Level l,BlockPos p,Player player,InteractionHand hand,BlockHitResult hit){
        if(player.isShiftKeyDown()) return InteractionResult.PASS;
        if(kind==Kind.CRAFTER && stack.is(asItem()) && hit.getDirection()==Direction.UP)return InteractionResult.PASS;
        if(kind==Kind.ENCODER && stack.is(PATTERN) && stack.has(DESIGN)){
            if(player instanceof ServerPlayer sp && l.getBlockEntity(p) instanceof Node node){
                node.open(sp);
                if(sp.containerMenu instanceof PhaseMenu menu)menu.read(stack.get(DESIGN));
            }
            return InteractionResult.SUCCESS;
        }
        return useWithoutItem(s,l,p,player,hit);
    }
    static void register(){
        Hexagens.item("phase_rack",p->new PairedBlockItem(RACK,p.useBlockDescriptionPrefix()){
            @Override protected boolean placeBlock(BlockPlaceContext ctx,BlockState state){
                return placePair(ctx,state,ctx.getClickedPos().above(),state.setValue(UPPER,true));
            }
        });
        for(var block:List.of(ENCODER,CRAFTER)) Hexagens.item(BuiltInRegistries.BLOCK.getKey(block).getPath(),p->new BlockItem(block,p.useBlockDescriptionPrefix()));
        EnergyStorage.SIDED.registerForBlocks((l,p,s,be,side)->l.getBlockEntity(base(p,s)) instanceof Node n?n.power:null,RACK);
        PhasePipe.register();
        PhaseMenu.register();
    }

    public static final class Node extends BlockEntity {
        final SimpleContainer cards;
        final SimpleEnergyStorage power = new SimpleEnergyStorage(128000,8192,0){
            @Override protected void onFinalCommit(){setChanged();}
        };
        final List<PhaseOrder> orders=new ArrayList<>();
        public Node(BlockPos pos,BlockState state){
            super(TYPE,pos,state);
            cards=new SimpleContainer(state.is(CRAFTER)?2*CARDS_PER_SLAB:0){
                @Override public void setChanged(){super.setChanged();Node.this.setChanged();}
            };
        }
        int cardCount(){return getBlockState().getValue(UPPER)?2*CARDS_PER_SLAB:CARDS_PER_SLAB;}
        Kind kind(){return ((PhaseHardware)getBlockState().getBlock()).kind;}
        void open(ServerPlayer p){open(p,false);}
        void open(ServerPlayer p,boolean upperBank){
            p.openMenu(new SimpleMenuProvider((id,inv,user)->new PhaseMenu(id,inv,kind(),this,upperBank),PhaseMenu.title(kind())));
        }
        void tickOrders(ServerLevel l){
            if (orders.isEmpty() || l.getGameTime()%5!=0) return;
            var network=PhaseNetwork.find(l,worldPosition);
            if(!network.valid()) return;
            if(orders.getFirst().advance(this,network)) orders.removeFirst();
        }
        @Override protected void loadAdditional(ValueInput in){
            super.loadAdditional(in);
            power.amount=Math.clamp(in.getLongOr("energy",0),0,power.capacity);
            for(int i=0;i<cards.getContainerSize();i++)cards.setItem(i,in.read("card"+i,ItemStack.CODEC).orElse(ItemStack.EMPTY));
            orders.clear();
            for(var entry:in.childrenListOrEmpty("orders")) orders.add(PhaseOrder.load(entry));
        }
        @Override protected void saveAdditional(ValueOutput out){
            super.saveAdditional(out);out.putLong("energy",power.amount);
            for(int i=0;i<cards.getContainerSize();i++)if(!cards.getItem(i).isEmpty())out.store("card"+i,ItemStack.CODEC,cards.getItem(i));
            var list=out.childrenList("orders");
            for(var job:orders) job.save(list.addChild());
        }
        @Override public void preRemoveSideEffects(BlockPos p,BlockState s){
            super.preRemoveSideEffects(p,s);
            if(level instanceof ServerLevel world){
                Containers.dropContents(world,p,cards);
                for(var job:orders)job.drop(world,p);
                orders.clear();
            }
        }
    }
}
