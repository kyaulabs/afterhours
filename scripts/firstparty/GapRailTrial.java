package net.kyaulabs.hexagens;

import me.jddev0.ep.entity.*;
import net.fabricmc.fabric.api.event.player.*;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.vehicle.minecart.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.state.properties.RailShape;
import net.minecraft.world.phys.*;
import team.reborn.energy.api.EnergyStorage;
import static net.kyaulabs.hexagens.SessionProbe.*;
import static net.minecraft.world.InteractionHand.MAIN_HAND;

final class GapRailTrial {
    static final BlockPos A=new BlockPos(100,175,112), B=A.north(19);
    private int stage, ticks;
    private static final BlockPos REMOTE=A.east(640);
    private GapRail.Dock src,dst;
    private AbstractMinecart cart;
    private Entity rider;
    private long budget;
    private static BlockHitResult hit(BlockPos at) { return new BlockHitResult(Vec3.atCenterOf(at),Direction.UP,at,false); }
    private static void approach(ServerLevel level,BlockPos at,Direction axis) {
        boolean east=axis.getAxis()==Direction.Axis.X;
        for(int z=-5;z<=5;z++) for(int x=-5;x<=5;x++) {
            var tile=at.offset(x,-1,z);
            level.setBlockAndUpdate(tile,Hexagens.VOIDSTONE.defaultBlockState());
            if (multiFoot(x,z)) level.setBlockAndUpdate(tile.below(),Hexagens.VOIDSTONE.defaultBlockState());
        }
        for(int i=-4;i<=4;i++) level.setBlockAndUpdate(at.relative(axis,i),Blocks.RAIL.defaultBlockState()
                .setValue(RailBlock.SHAPE,east ? RailShape.EAST_WEST : RailShape.NORTH_SOUTH));
    }
    private static boolean multiFoot(int x,int z) { return x*x+z*z<26; }
    private static boolean build(ServerPlayer p,BlockPos pos,Direction facing) {
        p.setYRot(facing.toYRot()); p.setXRot(0);
        var kit=new ItemStack(Hexagens.GAP_RAIL);
        p.setItemInHand(MAIN_HAND,kit);
        kit.useOn(new UseOnContext(p,MAIN_HAND,hit(pos)));
        return kit.isEmpty();
    }
    private static void sight(ServerPlayer p,GapRail.Dock dock) {
        UseBlockCallback.EVENT.invoker().interact(p,p.level(),MAIN_HAND,hit(dock.getBlockPos()));
    }
    private static <T extends AbstractMinecart> T cart(ServerLevel world,BlockPos at, EntityType<T> type) {
        var c=AbstractMinecart.createMinecart(world,at.getX()+.5,at.getY()+.0625,at.getZ()+.5,type,EntitySpawnReason.TRIGGERED,ItemStack.EMPTY,null);
        check(c!=null && world.addFreshEntity(c),"Spawn cart "+type); return c;
    }
    private static void fit(ServerPlayer p,AbstractMinecart cart) {
        var kit=new ItemStack(InfinitumCart.ITEM); p.setItemInHand(MAIN_HAND,kit);
        UseEntityCallback.EVENT.invoker().interact(p,p.level(),MAIN_HAND,cart,new EntityHitResult(cart));
        check(kit.isEmpty() && InfinitumCart.equipped(cart),"Existing wagon accepts exactly one chassis");
    }
    private void power(ServerLevel l,GapRail.Dock dock,long amount) {
        var upper=GapRail.part(dock.track(),dock.facing(),5);
        var port=EnergyStorage.SIDED.find(l,upper,Direction.UP);
        check(port!=null,"Connect power at crown");
        try(var tx=Transaction.openOuter()) { check(port.insert(amount,tx)==amount,"Supply station E");tx.commit(); }
    }
    private static void pulse(ServerLevel l,GapRail.Dock d,boolean on) {
        l.setBlockAndUpdate(d.getBlockPos().relative(d.facing().getCounterClockWise()),(on ? Blocks.REDSTONE_BLOCK : Blocks.AIR).defaultBlockState());
    }
    private void recipes(ServerPlayer p,boolean unlocked) {
        var grids=new String[][] {
            {"hexagens:infinitum_ingot","hexagens:regulator","hexagens:infinitum_ingot","deepresonance:resonating_plate",
             "techreborn:electronic_circuit","deepresonance:resonating_plate","copperrails:copper_rail","","copperrails:copper_rail"},
            {"hexagens:infinitum_ingot","","hexagens:infinitum_ingot","energizedpower:copper_plate","minecraft:minecart",
             "energizedpower:copper_plate","","hexagens:hex_cell",""}
        };
        var outputs=new Item[]{Hexagens.GAP_RAIL.asItem(),InfinitumCart.ITEM};
        for(int i=0;i<grids.length;i++) {
            var stacks=java.util.Arrays.stream(grids[i]).map(id->id.isEmpty() ? ItemStack.EMPTY :
                    new ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.getOptional(net.minecraft.resources.Identifier.parse(id)).orElseThrow())).toList();
            var input=net.minecraft.world.item.crafting.CraftingInput.of(3,3,stacks);
            var match=p.level().getServer().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,input,p.level());
            check(match.isPresent()==unlocked,"Workshop recipe "+outputs[i]+" unlocked="+unlocked);
            if(unlocked) check(match.orElseThrow().value().assemble(input).is(outputs[i]),"Correct crafted item");
        }
    }
    private void next() { stage++; ticks=0; }
    void tick(MinecraftServer server,ServerPlayer a,ServerPlayer b) {
        var l=server.getLevel(Hexagens.VOID);
        if (++ticks>650) throw new IllegalStateException("Gap Rail timeout in stage "+stage+" cart="+(cart==null ? "-" : cart.position())
                +" reason="+(src==null ? "-" : src.waiting)+" armed="+(src==null ? "-" : src.armed)+" energy="+(src==null ? 0 : src.input.amount));
        switch(stage) {
            case 0 -> {
                approach(l,A,Direction.NORTH); approach(l,B,Direction.SOUTH);
                for (var tile:new BlockPos[]{A,B}) for(int x:new int[]{-2,2}) for(int z:new int[]{-2,2})
                    l.setBlockAndUpdate(tile.offset(x,2,z),Blocks.LIGHT.defaultBlockState());
                at(a,l,A.east(3).south(4)); a.setPermanentlyInvulnerable(true);
                a.setGameMode(GameType.SURVIVAL);
                if(b!=null) { at(b,l,B.west(4).north(4)); b.setPermanentlyInvulnerable(true); }
                check(!build(a,A,Direction.NORTH),"Survival cannot place a borrowed terminal early");
                recipes(a,false);
                grant(a,"afterhours_epochs:infinity_seam"); grant(a,"afterhours_epochs:infinitum");
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
                        "execute as "+a.getScoreboardName()+" run function afterhours_epochs:check");
                recipes(a,true);
                check(build(a,A,Direction.NORTH) && build(a,B,Direction.SOUTH),"Install two intact rail collars");
                src=(GapRail.Dock)l.getBlockEntity(GapRail.part(A,Direction.NORTH,0));
                dst=(GapRail.Dock)l.getBlockEntity(GapRail.part(B,Direction.SOUTH,0));
                a.setItemInHand(MAIN_HAND,new ItemStack(Hexagens.PARTS.get("survey_sight")));
                sight(a,src); sight(a,dst);
                check(src.peer.equals(dst.getBlockPos()) && dst.peer.equals(src.getBlockPos()),"Survey Sight pairing");
                if(b!=null) {
                    b.setGameMode(GameType.SURVIVAL); b.setShiftKeyDown(true);
                    b.setItemInHand(MAIN_HAND,new ItemStack(Hexagens.PARTS.get("survey_sight"))); sight(b,src); b.setShiftKeyDown(false);
                    check(src.peer.equals(dst.getBlockPos()),"Witness cannot erase the route");
                }
                cart=cart(l,A,EPEntityTypes.BATTERY_BOX_MINECART);
                ((AbstractMinecartBatteryBox)cart).setEnergy(37619);
                power(l,src,src.fare()); pulse(l,src,true); next();
            }
            case 1 -> {
                if(ticks<45)return;
                check(!InfinitumCart.equipped(cart) && cart.distanceToSqr(Vec3.atCenterOf(A))<2,"Ordinary battery cart remains at sender");
                check(src.input.amount==src.fare(),"Bare wagon cannot dispatch with a full fare available");
                src.input.amount=0; fit(a,cart); mark("gap-ready"); next();
            }
            case 2 -> {
                if(ticks<45 || !has("gap-ready-HexTester") || b!=null && !has("gap-ready-HexWitness")) return;
                check(src.armed && src.input.amount==0 && cart.distanceToSqr(Vec3.atCenterOf(A))<2,"Unpowered dispatch waits");
                cart(l,B,EntityTypes.MINECART);
                budget=src.fare()*3; power(l,src,budget); next();
            }
            case 3 -> {
                if(ticks<52)return;
                check(src.armed && src.input.amount==budget && cart.position().distanceToSqr(Vec3.atCenterOf(A))<2,"Blocked receiver waits without charging");
                l.getEntitiesOfClass(Minecart.class,new AABB(B)).forEach(Entity::discard); next();
            }
            case 4 -> {
                if(src.armed)return;
                check(l.getEntity(cart.getUUID())==cart && cart.distanceToSqr(Vec3.atCenterOf(B))<3
                        && ((AbstractMinecartBatteryBox)cart).getEnergy()==37619 && src.input.amount==budget-src.fare(),"Battery, entity identity and exact fare");
                mark("gap-arrived"); pulse(l,src,false); cart.discard();
                at(a,l,A.east(2)); a.setItemInHand(MAIN_HAND,new ItemStack(InfinitumCart.ITEM));
                a.getMainHandItem().useOn(new UseOnContext(a,MAIN_HAND,hit(A)));
                var ride=l.getEntitiesOfClass(InfinitumCart.class,new AABB(A));
                check(ride.size()==1 && a.getMainHandItem().isEmpty(),"Place the rideable chassis from its item");
                cart=ride.getFirst(); cart.interact(a,MAIN_HAND,cart.position());
                check(a.getVehicle()==cart,"Mount the Infinitum cart"); next();
            }
            case 5 -> {
                if(ticks<10)return; pulse(l,src,true); next();
            }
            case 6 -> {
                if(ticks==65 && src.armed) {
                    var delta=Vec3.atBottomCenterOf(B).add(0,.0625,0).subtract(cart.position());
                    var box=a.getBoundingBox().move(delta).deflate(.015);
                    System.out.println("QA mounted clearance "+box+" cart "+cart.position()+" player "+a.position()+" reason "+src.waiting);
                    for(var shape:l.getBlockCollisions(a,box))System.out.println("QA obstacle "+shape.bounds());
                }
                if(ticks<5 || src.armed)return;
                check(a.getVehicle()==cart && a.distanceToSqr(Vec3.atCenterOf(B))<8,"Player remains seated through dispatch");
                mark("gap-ridden"); next();
            }
            case 7 -> {
                if (!has("gap-ridden-HexTester")) return;
                a.stopRiding(); at(a,l,A.east(4).south(4)); cart.discard(); pulse(l,src,false);
                cart=cart(l,A,EntityTypes.MINECART);
                rider=EntityTypes.CHICKEN.create(l,EntitySpawnReason.TRIGGERED); rider.snapTo(cart.position()); l.addFreshEntity(rider);
                check(rider.startRiding(cart,true,true),"Board chicken"); fit(a,cart); next();
            }
            case 8 -> {
                if(ticks<8)return; pulse(l,src,true); next();
            }
            case 9 -> {
                if(ticks<5 || src.armed)return;
                check(rider.getVehicle()==cart && rider.distanceToSqr(Vec3.atCenterOf(B))<8 && src.input.amount==0,"Mob stays aboard a converted cart");
                rider.discard(); cart.discard();
                var chest=cart(l,B,EntityTypes.CHEST_MINECART);
                chest.setItem(3,new ItemStack(Items.DIAMOND,17)); fit(a,chest);
                cart=chest; power(l,dst,dst.fare()); pulse(l,dst,true);next();
            }
            case 10 -> {
                if(ticks<8 || dst.armed || cart.distanceToSqr(Vec3.atCenterOf(A))>3)return;
                check(((MinecartChest)cart).getItem(3).getCount()==17 && dst.input.amount==0,"Reverse freight and contents");
                cart.destroy(l,Items.CHEST_MINECART);
                var drops=l.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,new AABB(A).inflate(1));
                check(drops.stream().map(net.minecraft.world.entity.item.ItemEntity::getItem).filter(i->i.is(InfinitumCart.ITEM))
                        .mapToInt(ItemStack::getCount).sum()==1,"Recover exactly one chassis when breaking a fitted wagon");
                var spare=A.east(20); approach(l,spare,Direction.EAST);
                check(build(a,spare,Direction.EAST),"East-west rail alignment");
                l.destroyBlock(GapRail.part(spare,Direction.EAST,5),true,a);
                for(int i=0;i<7;i++)check(l.getBlockState(GapRail.part(spare,Direction.EAST,i)).isAir(),"Removing crown leaves no orphaned castings");
                check(l.getBlockState(spare).is(Blocks.RAIL),"Preserve underlying track");
                approach(l,REMOTE,Direction.EAST); check(build(a,REMOTE,Direction.EAST),"Remote east-west collar");
                var distant=(GapRail.Dock)l.getBlockEntity(GapRail.part(REMOTE,Direction.EAST,0));
                a.setItemInHand(MAIN_HAND,new ItemStack(Hexagens.PARTS.get("survey_sight")));
                a.setShiftKeyDown(true); sight(a,src); a.setShiftKeyDown(false);
                sight(a,src); sight(a,distant);
                check(src.fare()==8000+32*640,"Measure fare between track centers");
                cart=cart(l,A,InfinitumCart.TYPE); power(l,src,src.fare());
                pulse(l,src,false);next();
            }
            case 11 -> {
                if(ticks<10 || l.areEntitiesActuallyLoadedAndTicking(net.minecraft.world.level.ChunkPos.containing(REMOTE)))return;
                pulse(l,src,true);next();
            }
            case 12 -> {
                if(ticks<5 || src.armed)return;
                check(cart.distanceToSqr(Vec3.atCenterOf(REMOTE))<4 && src.input.amount==0,"Wake remote destination and transfer across 640 blocks");
                check(cart.getDeltaMovement().x>0,"Release along the receiver's east-west track");
                cart.discard();
                l.destroyBlock(GapRail.part(REMOTE,Direction.EAST,6),false);
                cart=cart(l,A,InfinitumCart.TYPE); budget=src.fare(); power(l,src,budget); pulse(l,src,false);
                next();
            }
            case 13 -> {
                if(ticks<3)return; pulse(l,src,true); next();
            }
            case 14 -> {
                if(src.peer!=null)return;
                check(!src.armed && src.input.amount==budget && cart.distanceToSqr(Vec3.atCenterOf(A))<2,
                        "Removed receiver clears its route without taking a fare");
                System.out.println("AFTERHOURS_GAP_OK remote=640 battery=37619 chest=17 mountedPlayer=true mountedMob=true bothDirections=true");
                mark("passed");
            }
        }
    }
}
