package net.kyaulabs.hexagens;

import net.fabricmc.fabric.api.event.player.UseBlockCallback;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.*;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.*;
import net.minecraft.world.level.block.state.*;
import net.minecraft.world.level.block.state.properties.*;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.*;
import net.minecraft.world.phys.shapes.*;
import team.reborn.energy.api.EnergyStorage;
import team.reborn.energy.api.base.SimpleEnergyStorage;

public final class GapRail extends HorizontalDirectionalBlock implements EntityBlock {
    static final IntegerProperty PART = IntegerProperty.create("part",0,6);
    static final int[] COLUMN = {-1,1,-1,1,-1,0,1}, ROW = {0,0,1,1,2,2,2};
    public static final int SCAN = 40;
    private static final DustParticleOptions LIGHT = new DustParticleOptions(0x64f4f2,.62f);
    public static final DustParticleOptions EDGE = new DustParticleOptions(0x9c78da,.52f);
    GapRail(Properties properties) {
        super(properties);
        registerDefaultState(defaultBlockState().setValue(FACING,Direction.NORTH).setValue(PART,0));
    }
    static BlockPos part(BlockPos track, Direction facing, int i) {
        return track.relative(facing.getClockWise(),COLUMN[i]).above(ROW[i]);
    }
    static BlockPos rail(BlockPos pos, BlockState state) {
        int i = state.getValue(PART);
        return pos.relative(state.getValue(FACING).getClockWise(),-COLUMN[i]).below(ROW[i]);
    }
    public static Dock dock(Level level, BlockPos pos, BlockState state) {
        var root = part(rail(pos,state),state.getValue(FACING),0);
        return level.getBlockEntity(root) instanceof Dock dock ? dock : null;
    }
    static boolean unlocked(ServerPlayer p) {
        if (p.isCreative() || Hexagens.has(p,"afterhours_epochs:infinitum")) return true;
        Hexagens.say(p,"Pour Infinitum in your epoch journal first.");
        return false;
    }
    static boolean aligned(BlockState state, Direction facing) {
        if (!(state.getBlock() instanceof BaseRailBlock block)) return false;
        var shape = state.getValue(block.getShapeProperty());
        return facing.getAxis()==Direction.Axis.X ? shape==RailShape.EAST_WEST : shape==RailShape.NORTH_SOUTH;
    }
    @Override protected void createBlockStateDefinition(StateDefinition.Builder<Block,BlockState> b) { b.add(FACING,PART); }
    @Override public BlockEntity newBlockEntity(BlockPos pos, BlockState state) { return state.getValue(PART)==0 ? new Dock(pos,state) : null; }
    @Override public <T extends BlockEntity> BlockEntityTicker<T> getTicker(Level world, BlockState state, BlockEntityType<T> type) {
        return world instanceof ServerLevel server && type==Hexagens.GAP_DOCK && state.getValue(PART)==0
                ? (l,p,s,e)->((Dock)e).tick(server) : null;
    }
    @Override protected VoxelShape getShape(BlockState s, BlockGetter level, BlockPos pos, CollisionContext context) {
        boolean acrossX = s.getValue(FACING).getAxis()==Direction.Axis.Z;
        int y = s.getValue(PART)==5 ? 6 : 0;
        return acrossX ? Block.box(0,y,2,16,16,14) : Block.box(2,y,0,14,16,16);
    }
    @Override protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean moved) {
        super.affectNeighborsAfterRemoval(state,level,pos,moved);
        if (level.getBlockState(pos).is(this)) return;
        var track=rail(pos,state);
        var facing=state.getValue(FACING);
        for (int i=0;i<COLUMN.length;i++) {
            var p=part(track,facing,i);
            if (level.getBlockState(p)==state.setValue(PART,i)) level.removeBlock(p,false);
        }
    }
    static final class Kit extends BlockItem {
        Kit(Block block,Item.Properties properties) { super(block,properties); }
        @Override public InteractionResult place(net.minecraft.world.item.context.BlockPlaceContext ctx) {
            return InteractionResult.FAIL; // A terminal can only assemble around a rail through useOn.
        }
        @Override public InteractionResult useOn(UseOnContext ctx) {
            var level=ctx.getLevel();
            var track=ctx.getClickedPos();
            var state=level.getBlockState(track);
            if (!(state.getBlock() instanceof BaseRailBlock)) return InteractionResult.FAIL;
            if (!(ctx.getPlayer() instanceof ServerPlayer p)) return InteractionResult.SUCCESS;
            if (!unlocked(p) || !p.mayBuild()) return InteractionResult.FAIL;
            var view=p.getLookAngle();
            Direction facing=aligned(state,Direction.NORTH) ? (view.z>=0 ? Direction.SOUTH : Direction.NORTH)
                    : (view.x>=0 ? Direction.EAST : Direction.WEST);
            if (!aligned(state,facing) || !level.getBlockState(track.above()).isAir()) {
                Hexagens.say(p,"Use a level, straight rail with headroom."); return InteractionResult.FAIL;
            }
            for (int i=0;i<COLUMN.length;i++) {
                var at=part(track,facing,i);
                if (!level.isInWorldBounds(at) || !level.getWorldBorder().isWithinBounds(at) || !level.mayInteract(p,at)
                        || !level.getBlockState(at).isAir()
                        || !level.isUnobstructed(getBlock().defaultBlockState().setValue(FACING,facing).setValue(PART,i),at,CollisionContext.empty())) {
                    Hexagens.say(p,"Clear a three-block-wide, three-block-high opening."); return InteractionResult.FAIL;
                }
            }
            for (int i=0;i<COLUMN.length;i++) {
                var placed=getBlock().defaultBlockState().setValue(FACING,facing).setValue(PART,i);
                if (!level.setBlockAndUpdate(part(track,facing,i),placed)) {
                    if (i>0) level.removeBlock(part(track,facing,0),false);
                    return InteractionResult.FAIL;
                }
            }
            Dock dock=(Dock)level.getBlockEntity(part(track,facing,0));
            dock.owner=p.getStringUUID();
            dock.setChanged();
            ctx.getItemInHand().consume(1,p);
            Hexagens.say(p,"Use a Survey Sight on both terminals to pair them.");
            return InteractionResult.SUCCESS;
        }
    }
    static void register() {
        InfinitumCart.register();
        EnergyStorage.SIDED.registerForBlocks((world,pos,state,be,side)->{
            var dock=dock(world,pos,state); return dock==null ? null : dock.input;
        },Hexagens.GAP_RAIL);
        UseBlockCallback.EVENT.register((player,world,hand,hit)->{
            var at=hit.getBlockPos(); var state=world.getBlockState(at);
            if (!state.is(Hexagens.GAP_RAIL) || player.isSpectator()) return InteractionResult.PASS;
            var stack=player.getItemInHand(hand);
            if (!stack.isEmpty() && !stack.is(Hexagens.PARTS.get("survey_sight"))) return InteractionResult.PASS;
            if (player instanceof ServerPlayer p && world.mayInteract(p,at)) {
                var dock=dock(world,at,state);
                if (dock!=null) {
                    if (stack.isEmpty()) Hexagens.say(p,dock.status());
                    else dock.link(p,stack);
                }
            }
            return InteractionResult.SUCCESS;
        });
    }

    public static final class Dock extends BlockEntity {
        final SimpleEnergyStorage input = new SimpleEnergyStorage(4_000_000_000L,1_000_000,0) {
            @Override protected void onFinalCommit() { Dock.this.setChanged(); }
        };
        String owner="";
        BlockPos peer,peerTrack;
        boolean armed, powered;
        String waiting="";
        int scan, exitTicks;
        java.util.UUID scanning;
        private long projectionEnd;
        public int displayBlock, displayOffset, projectedCart;
        public boolean receiving;
        public float progress(float partial) {
            return level==null ? 2f : (float)(level.getGameTime()-projectionEnd+SCAN+partial)/SCAN;
        }
        private void project(ServerLevel world,AbstractMinecart cart,boolean receive) {
            receiving=receive; projectedCart=cart.getId(); displayOffset=cart.getDisplayOffset();
            displayBlock=Block.getId(cart.getDisplayBlockState());
            projectionEnd=world.getGameTime()+SCAN;
            sync(world);
        }
        private void sync(ServerLevel world) { world.sendBlockUpdated(worldPosition,getBlockState(),getBlockState(),Block.UPDATE_CLIENTS); }
        @Override public net.minecraft.nbt.CompoundTag getUpdateTag(HolderLookup.Provider registry) {
            var tag=new net.minecraft.nbt.CompoundTag();
            tag.putLong("scan_end",projectionEnd); tag.putInt("display",displayBlock);
            tag.putInt("offset",displayOffset); tag.putInt("cart",projectedCart); tag.putBoolean("receiving",receiving);
            return tag;
        }
        @Override public net.minecraft.network.protocol.Packet<net.minecraft.network.protocol.game.ClientGamePacketListener> getUpdatePacket() {
            return net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket.create(this);
        }
        private void cancel(ServerLevel world) {
            if (scan>0) {
                projectionEnd=0; sync(world);
                if (peer!=null && world.hasChunkAt(peer) && world.getBlockEntity(peer) instanceof Dock d && d.receiving
                        && d.projectedCart==projectedCart) { d.projectionEnd=0; d.sync(world); }
            }
            scan=0; scanning=null;
        }
        Dock(BlockPos pos,BlockState state) { super(Hexagens.GAP_DOCK,pos,state); }
        public Direction facing() { return getBlockState().getValue(FACING); }
        public BlockPos track() { return rail(worldPosition,getBlockState()); }
        long fare() { return 8000L+32L*(long)Math.ceil(Math.sqrt(track().distSqr(peerTrack))); }
        @Override protected void saveAdditional(ValueOutput out) {
            super.saveAdditional(out);
            out.putLong("energy",input.amount); out.putString("owner",owner);
            if (peer!=null) { out.putLong("peer",peer.asLong()); out.putLong("peer_track",peerTrack.asLong()); }
            out.putBoolean("armed",armed); out.putBoolean("powered",powered);
        }
        @Override protected void loadAdditional(ValueInput in) {
            super.loadAdditional(in);
            projectionEnd=in.getLongOr("scan_end",0); displayBlock=in.getIntOr("display",0);
            displayOffset=in.getIntOr("offset",6); projectedCart=in.getIntOr("cart",-1); receiving=in.getBooleanOr("receiving",false);
            input.amount=Math.clamp(in.getLongOr("energy",0),0L,input.capacity);
            owner=in.getStringOr("owner","");
            peer=in.getLong("peer").map(BlockPos::of).orElse(null);
            peerTrack=in.getLong("peer_track").map(BlockPos::of).orElse(peer);
            armed=in.getBooleanOr("armed",false); powered=in.getBooleanOr("powered",false);
        }
        String status() {
            String link=peer==null ? "Unpaired" : "Paired · "+fare()+" E per crossing";
            return link+" · "+input.amount+" E stored"+(armed ? " · "+(waiting.isEmpty() ? "Dispatch queued" : waiting) : "");
        }
        boolean editable(ServerPlayer p) { return owner.isEmpty() || owner.equals(p.getStringUUID()) || p.isCreative(); }
        void link(ServerPlayer p,ItemStack sight) {
            if (!editable(p)) { Hexagens.say(p,"Only the terminal's builder can change its route."); return; }
            var world=p.level(); var data=sight.getOrDefault(DataComponents.CUSTOM_DATA,CustomData.EMPTY).copyTag();
            var pending=data.getLong("gap_origin");
            if (p.isShiftKeyDown()) {
                if (peer!=null && world.hasChunkAt(peer) && world.getBlockEntity(peer) instanceof Dock other
                        && worldPosition.equals(other.peer)) other.resetLink();
                resetLink(); clearSight(sight); Hexagens.say(p,"Route cleared."); return;
            }
            String dim=world.dimension().identifier().toString();
            if (pending.isEmpty() || !dim.equals(data.getStringOr("gap_world","")) || pending.get()==worldPosition.asLong()) {
                CustomData.update(DataComponents.CUSTOM_DATA,sight,t->{t.putLong("gap_origin",worldPosition.asLong());t.putString("gap_world",dim);});
                Hexagens.say(p,"First terminal marked. Use the sight on its partner."); return;
            }
            BlockPos origin=BlockPos.of(pending.get());
            world.getChunkAt(origin);
            if (!(world.getBlockEntity(origin) instanceof Dock first) || !first.editable(p) || !world.mayInteract(p,origin)) {
                clearSight(sight); Hexagens.say(p,"Mark the first terminal again."); return;
            }
            if (peer!=null && !peer.equals(origin) || first.peer!=null && !first.peer.equals(worldPosition)) {
                Hexagens.say(p,"Crouch-use the sight to clear the old route first."); return;
            }
            first.peer=worldPosition; first.peerTrack=track(); peer=origin; peerTrack=first.track(); first.setChanged(); setChanged();
            clearSight(sight); Hexagens.say(p,status());
        }
        private void clearSight(ItemStack sight) {
            CustomData.update(DataComponents.CUSTOM_DATA,sight,t->{t.remove("gap_origin");t.remove("gap_world");});
        }
        private void resetLink() { if(level instanceof ServerLevel world) cancel(world); peer=null; peerTrack=null; armed=false; scan=0; scanning=null; setChanged(); }
        private boolean complete(ServerLevel world) {
            if (!aligned(world.getBlockState(track()),facing())) return false;
            for (int i=0;i<COLUMN.length;i++) if (world.getBlockState(part(track(),facing(),i))!=getBlockState().setValue(PART,i)) return false;
            return true;
        }
        private Vec3 center() { return Vec3.atBottomCenterOf(track()).add(0,.0625,0); }
        void tick(ServerLevel world) {
            boolean signal=world.hasNeighborSignal(worldPosition) || world.hasNeighborSignal(part(track(),facing(),1));
            if (signal!=powered) {
                if (signal && peer!=null) armed=true;
                powered=signal; setChanged();
            }
            if (exitTicks>0) { exitTicks--; return; }
            waiting="Check the sending rail";
            if (peer==null || !complete(world)) { cancel(world); return; }
            var area=AABB.ofSize(center().add(0,.35,0),.85,.7,.85);
            var carts=world.getEntitiesOfClass(AbstractMinecart.class,area);
            waiting="Bring one Infinitum cart into the collar";
            if (carts.size()!=1 || !InfinitumCart.equipped(carts.getFirst())) { cancel(world); return; }
            var cart=carts.getFirst();
            if (cart.position().distanceToSqr(center())>.24) { cancel(world); return; }
            cart.setDeltaMovement(Vec3.ZERO);
            cart.setPos(center());
            waiting="Waiting for power";
            if (!armed || input.amount<fare()) return;
            if (scanning!=null && !scanning.equals(cart.getUUID())) cancel(world);
            if (scan==0 && world.getGameTime()%5!=0) return;
            if (scan==0 || scan%20==0) world.getChunkSource().addTicketWithRadius(TicketType.PORTAL,ChunkPos.containing(peerTrack),3);
            waiting="Waiting for the receiving track";
            if (!world.areEntitiesActuallyLoadedAndTicking(ChunkPos.containing(peerTrack)) || !world.hasChunkAt(peer)) {
                cancel(world); return;
            }
            if (!(world.getBlockEntity(peer) instanceof Dock dest) || !worldPosition.equals(dest.peer)) {
                resetLink(); return;
            }
            if (!dest.complete(world)) { cancel(world); return; }
            waiting="Clear the receiving collar";
            if (!dest.clear(world,cart)) { cancel(world); return; }
            waiting="Extend the exit rail";
            Direction exit=dest.facing();
            if (!aligned(world.getBlockState(dest.track().relative(exit)),exit)) exit=exit.getOpposite();
            if (!aligned(world.getBlockState(dest.track().relative(exit)),exit)) { cancel(world); return; }
            if (scan==0) { project(world,cart,false); dest.project(world,cart,true); }
            waiting="Transferring"; scanning=cart.getUUID();
            if (scan%2==0) { sweep(world,scan,false); dest.sweep(world,scan,true); }
            if (++scan<SCAN) return;
            scan=0; scanning=null;
            Vec3 velocity=new Vec3(exit.getStepX()*.32,0,exit.getStepZ()*.32);
            var arrival=dest.center();
            if (cart.teleport(new TeleportTransition(world,arrival,velocity,exit.toYRot(),0,TeleportTransition.DO_NOTHING))!=null) {
                dest.exitTicks=20; armed=false; input.amount-=fare(); setChanged();
                world.sendParticles(LIGHT,arrival.x,arrival.y+.35,arrival.z,18,.4,.25,.4,.015);
            }
        }
        private boolean clear(ServerLevel world,AbstractMinecart cart) {
            var delta=center().subtract(cart.position());
            // Check each actual passenger's clearance, including nested mounts and tall mobs.
            for (Entity body:cart.getSelfAndPassengers().toList()) {
                var box=body.getBoundingBox().move(delta).deflate(.015);
                // A seated rider’s feet can be below rail height in vanilla. Test the occupied space above the track bed.
                if (body!=cart && box.minY<track().getY() && box.maxY>track().getY())
                    box=new AABB(box.minX,track().getY(),box.minZ,box.maxX,box.maxY,box.maxZ);
                if (!world.getWorldBorder().isWithinBounds(box) || !world.noCollision(body,box)
                        || !world.getEntities(body,box,e->e.isAlive() && !e.isSpectator()
                            && e.getRootVehicle()!=cart && (e instanceof AbstractMinecart || e.isPickable())).isEmpty()) return false;
            }
            return true;
        }
        private void sweep(ServerLevel world,int tick,boolean receiving) {
            var c=center();
            double y=c.y+.08+1.15*(1-(double)tick/SCAN);
            for (int i=-1;i<=1;i+=2) {
                double u=i*.46, z=.41;
                for (int side:new int[]{-1,1}) {
                    double x=facing().getAxis()==Direction.Axis.Z ? u : z*side;
                    double dz=facing().getAxis()==Direction.Axis.Z ? z*side : u;
                    world.sendParticles(receiving && i==1 ? EDGE : LIGHT,c.x+x,y,c.z+dz,1,0,0,0,0);
                }
            }
        }
    }
}
