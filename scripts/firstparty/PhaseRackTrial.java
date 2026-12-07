package net.kyaulabs.hexagens;

import java.util.*;
import reborncore.common.blockentity.SlotConfiguration.*;
import net.fabricmc.fabric.api.transfer.v1.item.*;
import net.fabricmc.fabric.api.transfer.v1.fluid.*;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.material.Fluids;
import team.reborn.energy.api.EnergyStorage;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class PhaseRackTrial {
    private final BlockPos rackPos=new BlockPos(4,130,4);
    private int ticks,stage;
    private boolean reloaded;
    private PhaseHardware.Node rack,encoder;
    private final LiquidTrial liquids=new LiquidTrial();
    private final StackedCrafterTrial stacked=new StackedCrafterTrial();
    private ServerLevel level;
    private static Block block(String id){return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));}
    private static Item item(String id){return BuiltInRegistries.ITEM.getValue(Identifier.parse(id));}
    private static ItemStack stack(String id,int n){return new ItemStack(item(id),n);}
    private BlockPos pos(int x,int y,int z){return rackPos.offset(x,y,z);}
    private void place(int x,int y,int z,Block b){check(level.setBlockAndUpdate(pos(x,y,z),b.defaultBlockState()),"Place "+b);}
    private void supply(BlockPos pos){
        var battery=EnergyStorage.SIDED.find(level,pos,Direction.WEST);
        if(battery!=null)try(var tx=Transaction.openOuter()){battery.insert(65536,tx);tx.commit();}
    }
    private void score(MinecraftServer server,String owner,int rank){
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"scoreboard players set "+owner+" ah_stage "+rank);
    }
    private void teach(ServerPlayer p,int station,int slot,boolean processing,List<ItemStack> inputs,ItemStack output){
        p.getInventory().setItem(8,new ItemStack(PhaseHardware.PATTERN));
        var m=new PhaseMenu(1,p.getInventory(),PhaseHardware.Kind.ENCODER,encoder);
        if(processing)m.clickMenuButton(p,PhaseMenu.MODE);
        for(int i=0;i<inputs.size();i++){m.setCarried(inputs.get(i));m.clicked(PhaseMenu.GRID+i,0,ContainerInput.PICKUP,p);}
        if(processing){m.setCarried(output);m.clicked(PhaseMenu.RESULT,0,ContainerInput.PICKUP,p);}
        m.setCarried(ItemStack.EMPTY);m.clickMenuButton(p,PhaseMenu.ENCODE);
        var card=p.getInventory().removeItemNoUpdate(8);
        check(card.has(PhaseHardware.DESIGN) && ItemStack.matches(card.get(PhaseHardware.DESIGN).output(),output),"Encode "+output);
        var reader=new PhaseMenu(2,p.getInventory(),PhaseHardware.Kind.ENCODER,encoder);
        reader.read(card.get(PhaseHardware.DESIGN));
        check(ItemStack.matches(reader.slots.get(PhaseMenu.RESULT).getItem(),output),"Read pattern batch size");
        reader.setCarried(card);reader.clickMenuButton(p,PhaseMenu.ENCODE);
        check(ItemStack.matches(card,reader.getCarried()),"Rewrite the same card without spending another blank");
        var slab=(PhaseHardware.Node)level.getBlockEntity(pos(station,1,machineZ(station)));
        var slots=new PhaseMenu(1,p.getInventory(),PhaseHardware.Kind.CRAFTER,slab);
        slots.setCarried(card);slots.clicked(slot,0,ContainerInput.PICKUP,p);
        check(slab.cards.getItem(slot).has(PhaseHardware.DESIGN),"Physical card installed");
    }
    private void configureMachine(int x,int output){
        var machine=(reborncore.common.blockentity.MachineBaseBlockEntity)level.getBlockEntity(pos(x,0,1));
        var slots=machine.getSlotConfiguration();
        for(int i=0;i<=output;i++){
            var direction=i==output?Direction.SOUTH:Direction.UP;
            var access=i==output?ExtractConfig.OUTPUT:ExtractConfig.INPUT;
            slots.getSlotDetails(i).updateSlotConfig(new SlotConfig(direction,new SlotIO(access),i));
        }
        machine.setChanged();
    }
    private static int machineZ(int x){return x==4?3:1;}
    private void machine(int x,String id){
        place(x,1,machineZ(x),PhaseHardware.CRAFTER);place(x,0,machineZ(x),block(id));
    }
    private Map<ItemVariant,Long> stock(){return PhaseNetwork.find(level,rackPos).stock();}
    private void request(ServerPlayer p,String id,int n){
        String result=PhaseOrder.request(rack,PhaseNetwork.find(level,rackPos),p,ItemVariant.of(item(id)),n);
        check(result.isEmpty(),"Request "+id+": "+result);
    }
    private long count(String id){return stock().getOrDefault(ItemVariant.of(item(id)),0L);}
    private void put(int x,int z,ItemStack stack){
        var port=ItemStorage.SIDED.find(level,pos(x,1,z),Direction.SOUTH);
        check(port!=null,"Item port "+x+","+z);
        try(var tx=Transaction.openOuter()){check(port.insert(ItemVariant.of(stack),stack.getCount(),tx)==stack.getCount(),"Seed "+stack);tx.commit();}
    }
    private void pull(BlockPos where,String name,Direction source){
        var pipe=(PhasePipe)block("hexagens:"+name);
        var state=pipe.defaultBlockState().setValue(PhasePipe.SOURCE,source.ordinal()+1);
        level.setBlockAndUpdate(where,state);pipe.tick(state,level,where,level.getRandom());
    }
    private void testPipes(){
        place(8,1,5,Blocks.BARREL);place(10,1,5,Blocks.CHEST);
        put(8,5,new ItemStack(Items.APPLE,7));pull(pos(9,1,5),"item_pipe",Direction.WEST);
        check(((Container)level.getBlockEntity(pos(8,1,5))).isEmpty() &&
                ((Container)level.getBlockEntity(pos(10,1,5))).getItem(0).getCount()==7,"Item extraction between inventories");

        place(8,1,7,block("energizedpower:fluid_tank_small"));place(10,1,7,block("energizedpower:fluid_tank_small"));
        var water=FluidVariant.of(Fluids.WATER);
        var tank=FluidStorage.SIDED.find(level,pos(8,1,7),Direction.EAST);
        check(tank!=null,"Fluid tank source");
        try(var tx=Transaction.openOuter()){check(tank.insert(water,81000,tx)==81000,"Seed water");tx.commit();}
        pull(pos(9,1,7),"liquid_pipe",Direction.WEST);
        var result=FluidStorage.SIDED.find(level,pos(10,1,7),Direction.WEST);
        try(var tx=Transaction.openOuter()){
            check(tank.extract(water,81000,tx)==0 && result.extract(water,81000,tx)==81000,"Liquid line conserves a bucket");
        }

        var cell=pos(9,2,11);place(9,2,11,block("energizedpower:creative_battery_box"));
        for(var dir:Direction.values()){
            var port=EnergyStorage.SIDED.find(level,cell,dir);if(port==null)continue;
            try(var tx=Transaction.openOuter()){if(port.extract(128,tx)==0)continue;}
            var end=cell.relative(dir,2);
            level.setBlockAndUpdate(end,PhaseHardware.RACK.defaultBlockState());
            pull(cell.relative(dir),"energy_pipe",dir.getOpposite());
            check(((PhaseHardware.Node)level.getBlockEntity(end)).power.amount>0,"Energy from modded battery reaches rack");
            return;
        }
        throw new IllegalStateException("Creative battery exposes no energy output");
    }
    void tick(MinecraftServer server,ServerPlayer p,ServerPlayer witness){
        ticks++;
        if(ticks%200==0)System.out.println("AFTERHOURS_PHASE_PROGRESS stage "+stage+" "+(rack==null || rack.orders.isEmpty()?"idle":rack.orders.getFirst().status));
        if(stage>=2 && ticks==4990){
            for(int x=1;x<=4;x++){
                var machine=level.getBlockEntity(pos(x,0,machineZ(x)));
                System.out.println("AFTERHOURS_MACHINE "+x+" "+machine.saveCustomOnly(level.registryAccess()));
            }
        }
        if(ticks>(stage>=6?7500:5000))throw new IllegalStateException("Phase Rack trial timed out stage "+stage+" orders "+(rack==null?0:rack.orders.size())+
                (rack==null || rack.orders.isEmpty()?"":" "+rack.orders.getFirst().status+" "+rack.orders.getFirst().target));
        if(stage==0){
            level=p.level();at(p,level,pos(0,0,-2));p.setPermanentlyInvulnerable(true);
            if(witness!=null){at(witness,level,pos(1,0,-2));witness.setPermanentlyInvulnerable(true);}
            for(int x=-3;x<13;x++)for(int z=-3;z<6;z++)level.setBlockAndUpdate(pos(x,-1,z),Blocks.SMOOTH_STONE.defaultBlockState());
            testPipes();
            place(0,0,0,PhaseHardware.RACK);level.setBlockAndUpdate(pos(0,1,0),PhaseHardware.RACK.defaultBlockState().setValue(PhaseHardware.UPPER,true));
            place(-1,0,0,PhaseHardware.ENCODER);encoder=(PhaseHardware.Node)level.getBlockEntity(pos(-1,0,0));
            rack=(PhaseHardware.Node)level.getBlockEntity(rackPos);
            for(int x=1;x<=7;x++)place(x,1,0,block("hexagens:item_pipe"));
            for(int x=0;x<=7;x++)place(x,0,2,block("hexagens:interface_pipe"));
            place(0,0,1,block("hexagens:interface_pipe"));
            machine(1,"techreborn:grinder");machine(2,"techreborn:alloy_smelter");
            machine(3,"minecraft:furnace");machine(4,"redcraft:alloy_furnace");
            place(0,1,-1,block("hexagens:item_pipe")); // A second face of the same barrel.
            place(1,1,-1,Blocks.BARREL);place(2,1,-1,Blocks.CHEST);
            place(3,1,-1,block("storagedrawers:oak_full_drawers_1"));
            put(1,-1,stack("hexagens:infinity_shard",2));put(2,-1,stack("techreborn:tungstensteel_ingot",4));
            put(3,-1,new ItemStack(Items.COBBLESTONE,3));put(1,-1,new ItemStack(Items.OAK_LOG));
            put(1,-1,new ItemStack(Items.OAK_PLANKS));
            for(var material:List.of(Items.IRON_INGOT,Items.IRON_NUGGET,Items.GOLD_INGOT,Items.GOLD_NUGGET,
                    Items.REDSTONE,Items.LAPIS_LAZULI,Items.COAL,Items.CHARCOAL,Items.QUARTZ,Items.AMETHYST_SHARD,
                    Items.RAW_IRON,Items.RAW_GOLD,Items.RAW_COPPER,Items.DIAMOND,Items.EMERALD,Items.FLINT,Items.GLASS))
                put(2,-1,new ItemStack(material,8));
            put(1,-1,new ItemStack(Items.COPPER_INGOT,3));put(2,-1,stack("techreborn:tin_ingot",1));
            ((Container)level.getBlockEntity(pos(3,0,1))).setItem(1,new ItemStack(Items.COAL,4));
            var kiln=pos(4,0,machineZ(4));
            var sided=(net.minecraft.world.WorldlyContainer)level.getBlockEntity(kiln);
            var outputFace=Arrays.stream(Direction.values()).filter(d->Arrays.stream(sided.getSlotsForFace(d)).anyMatch(slot->slot==10)).findFirst().orElseThrow();
            var outputPipe=kiln.relative(outputFace);
            level.setBlockAndUpdate(outputPipe,block("hexagens:interface_pipe").defaultBlockState());
            level.setBlockAndUpdate(outputPipe.north(),block("hexagens:interface_pipe").defaultBlockState());
            var kilnMenu=level.getBlockState(kiln).getMenuProvider(level,kiln).createMenu(1,p.getInventory(),p);
            kilnMenu.slots.stream().filter(slot -> slot.container!=p.getInventory()).toList().get(9).set(new ItemStack(Items.COAL,4));
            for(int x=1;x<=4;x++){
                level.setBlockAndUpdate(pos(x,-1,machineZ(x)),block("hexagens:interface_pipe").defaultBlockState());
                level.setBlockAndUpdate(pos(x,-1,2),block("hexagens:interface_pipe").defaultBlockState());
            }
            score(server,"#workshop",100);score(server,p.getScoreboardName(),100);
            // Both clients share the warehouse, but a late Ala upgrade still requires personal progression.
            var quarryUpgrade=stack("alaindustrial:quarry_fortune_module",1);
            check(!quarryUpgrade.isEmpty() && !net.kyaulabs.afterhours.EpochGates.personalResult(p,quarryUpgrade).isEmpty(),
                    "Progressed player can craft the updated Ala quarry module");
            if(witness!=null)check(net.kyaulabs.afterhours.EpochGates.personalResult(witness,quarryUpgrade).isEmpty(),
                    "Unprogressed player cannot craft the quarry module on the same server");
            check(count("minecraft:cobblestone")==3 && count("hexagens:infinity_shard")==2,"Aggregate drawers and barrels");
            teach(p,1,0,true,List.of(stack("hexagens:infinity_shard",1)),stack("hexagens:infinity_dust",2));
            teach(p,2,0,true,List.of(stack("hexagens:infinity_dust",1),stack("techreborn:tungstensteel_ingot",1)),stack("hexagens:infinitum_ingot",1));
            teach(p,3,0,true,List.of(new ItemStack(Items.COBBLESTONE)),new ItemStack(Items.STONE));
            teach(p,3,1,false,List.of(new ItemStack(Items.OAK_LOG)),new ItemStack(Items.OAK_PLANKS,4));
            teach(p,4,0,true,List.of(new ItemStack(Items.COPPER_INGOT,3),stack("techreborn:tin_ingot",1)),stack("redcraft:brass_ingot",4));
            score(server,p.getScoreboardName(),0);
            var gated=PhaseOrder.request(rack,PhaseNetwork.find(level,rackPos),p,ItemVariant.of(item("hexagens:infinitum_ingot")),1);
            check(gated.startsWith("Epoch locked") && rack.orders.isEmpty(),"A fresh player cannot bypass the workshop epoch");
            score(server,p.getScoreboardName(),100);
            var denied=PhaseOrder.request(rack,PhaseNetwork.find(level,rackPos),p,ItemVariant.of(item("hexagens:infinitum_ingot")),5);
            check(!denied.isEmpty() && count("hexagens:infinity_shard")==2 && rack.orders.isEmpty(),"Missing input leaves stock intact");
            encoder.open(p);
            p.getInventory().setItem(8,new ItemStack(PhaseHardware.PATTERN));
            var smelterSlab=(PhaseHardware.Node)level.getBlockEntity(pos(2,1,machineZ(2)));
            ((PhaseMenu)p.containerMenu).read(smelterSlab.cards.getItem(0).get(PhaseHardware.DESIGN));
            stage=-2;return;
        }
        if(ticks==2){configureMachine(1,1);configureMachine(2,2);}
        supply(rackPos);supply(pos(1,0,1));supply(pos(2,0,1));
        if(stage==-2 && has("encoder-view")){
            ((PhaseHardware.Node)level.getBlockEntity(pos(2,1,machineZ(2)))).open(p);stage=-1;
        }else if(stage==-1 && has("slab-view")){
            rack.open(p);if(witness!=null)rack.open(witness);stage=1;
        }else if(stage==1 && !rack.orders.isEmpty() && has("cancelled-duplicates") && (witness==null || has("view-HexWitness"))){
            check(rack.orders.getFirst().target.getCount()==4,"Quantity from the actual crafting grid");
            check(rack.orders.size()==1 && count("minecraft:cobblestone")==3,"Cancelled queued requests immediately restore their reservations");
            if(witness!=null){
                check(witness.containerMenu instanceof PhaseMenu,"Witness sees the shared rack");
                ((PhaseMenu)witness.containerMenu).cancel(witness,rack.orders.getFirst().id);
                check(rack.orders.size()==1,"Another player cannot cancel the owner's running order");
            }
            server.tickRateManager().setTickRate(60f);
            request(p,"minecraft:oak_planks",4);request(p,"minecraft:stone",3);request(p,"redcraft:brass_ingot",4);stage++;
        }else if(stage==2 && !reloaded && !rack.orders.isEmpty() && rack.orders.getFirst().status.startsWith("Waiting for Infinity Dust")){
            var saved=rack.saveWithoutMetadata(level.registryAccess());
            rack.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(
                    net.minecraft.util.ProblemReporter.DISCARDING,level.registryAccess(),saved));
            check(rack.orders.size()==4,"Pending machine order survives block-entity save and load");
            reloaded=true;
        }else if(stage==2 && rack.orders.isEmpty()){
            check(reloaded,"An in-flight grinder batch was restored");
            check(count("hexagens:infinitum_ingot")==4 && count("hexagens:infinity_shard")==0 && count("techreborn:tungstensteel_ingot")==0,"Infinitum batch conservation");
            check(count("minecraft:stone")==3 && count("minecraft:oak_planks")==5 && count("redcraft:brass_ingot")==4,"Vanilla and Blue Craft orders");
            put(3,-1,new ItemStack(Items.COBBLESTONE,2));
            request(p,"minecraft:stone",2);
            var running=rack.orders.getFirst();
            running.advance(rack,PhaseNetwork.find(level,rackPos));
            ((PhaseMenu)p.containerMenu).cancel(p,running.id);
            var furnace=(Container)level.getBlockEntity(pos(3,0,1));
            check(rack.orders.isEmpty() && count("minecraft:cobblestone")==1 && furnace.getItem(0).is(Items.COBBLESTONE)
                    && furnace.getItem(0).getCount()==1,"Cancelling active work refunds only the undispatched batch");
            var io=ItemStorage.SIDED.find(level,pos(7,0,2),Direction.DOWN);
            check(io!=null,"Interface exposes its warehouse to outside automation");
            try(var tx=Transaction.openOuter()){
                check(io.insert(ItemVariant.of(Items.APPLE),5,tx)==5,"External insertion");
                check(io.extract(ItemVariant.of(Items.STONE),3,tx)==3,"External extraction");
            }
            check(count("minecraft:apple")==0 && count("minecraft:stone")==3,"Simulated external transfer preserves stock");
            level.setBlockAndUpdate(pos(7,-1,2),Blocks.HOPPER.defaultBlockState());
            stage=4;return;
        }else if(stage==4 && has("idle-HexTester") && (witness==null || has("idle-HexWitness")) && !((Container)level.getBlockEntity(pos(7,-1,2))).isEmpty()){
            p.closeContainer();
            var display=pos(-6,0,-4);
            for(int x=-10;x<=-1;x++)for(int z=-10;z<=0;z++)
                level.setBlockAndUpdate(pos(x,-1,z),Hexagens.VOIDSTONE.defaultBlockState());
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"time set 2400");
            server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"weather clear");
            var facing=PhaseHardware.RACK.defaultBlockState().setValue(PhaseHardware.FACING,Direction.EAST);
            level.setBlockAndUpdate(display,facing);
            level.setBlockAndUpdate(display.above(),facing.setValue(PhaseHardware.UPPER,true));
            for(var spot:List.of(display.east().above(),display.north().above(),display.east(2).north()))level.setBlockAndUpdate(spot,Blocks.LIGHT.defaultBlockState());
            at(p,level,pos(-3,0,-5));
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,new net.minecraft.world.phys.Vec3(display.getX()+.5,display.getY()+1.04,display.getZ()+.5));
            if(witness!=null){witness.closeContainer();at(witness,level,pos(4,0,-3));witness.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,net.minecraft.world.phys.Vec3.atCenterOf(rackPos.above()));}
            mark("factory-ready");stage=3;
        }else if(stage==3 && has("factory-HexTester") && (witness==null || has("factory-HexWitness"))){
            at(p,level,pos(-5,0,-7));
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,new net.minecraft.world.phys.Vec3(rackPos.getX()-5.5,rackPos.getY()+1,rackPos.getZ()-3.5));
            mark("side-ready");stage=5;
        }else if(stage==5 && has("side-HexTester") && (witness==null || has("side-HexWitness"))){
            level.setBlockAndUpdate(pos(-3,0,-6),Hexagens.VOIDSTONE.defaultBlockState());
            at(p,level,pos(-3,1,-6));
            p.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,new net.minecraft.world.phys.Vec3(rackPos.getX()-5.5,rackPos.getY()+1.04,rackPos.getZ()-3.5));
            mark("angle-ready");stage=6;
        }else if(stage==6 && has("angle-HexTester") && stacked.tick(level,p,witness)){
            stage=7;
        }else if(stage==7 && liquids.tick(level,p,witness)){
            System.out.println("AFTERHOURS_PHASE_OK Infinitum=4 oak_planks=4 stone=3 brass=4");mark("passed");
        }
    }
}
