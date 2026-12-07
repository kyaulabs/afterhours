package net.kyaulabs.hexagens;

import java.util.*;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.*;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.Container;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.*;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.*;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class StackedCrafterTrial {
    private static final BlockPos MACHINE=new BlockPos(9,147,9);
    private static final List<Item> INPUTS=List.of(Items.COBBLESTONE,Items.SAND,Items.CLAY_BALL);
    private static final List<Item> PRODUCTS=List.of(Items.STONE,Items.GLASS,Items.BRICK);
    private PhaseHardware.Node rack;
    private int stage;
    private boolean reloaded,restored;
    private ItemStack removed;

    private static Item item(String name){return BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(name));}
    private static PhasePattern recipe(Item ingredient,Item result){
        check(ingredient!=Items.AIR && result!=Items.AIR,"Registered furnace ingredients");
        var slots=PhasePattern.emptyGrid();slots.set(0,new ItemStack(ingredient));
        return new PhasePattern(true,slots,new ItemStack(result));
    }
    private static List<PhasePattern> recipes(){
        var designs=new ArrayList<PhasePattern>();
        for(var dye:DyeColor.values()){
            designs.add(recipe(item(dye.getName()+"_terracotta"),item(dye.getName()+"_glazed_terracotta")));
        }
        for(String[] pair:new String[][]{{"beef","cooked_beef"},{"chicken","cooked_chicken"},{"porkchop","cooked_porkchop"},
                {"mutton","cooked_mutton"},{"cod","cooked_cod"},{"salmon","cooked_salmon"},{"potato","baked_potato"},
                {"rabbit","cooked_rabbit"},{"kelp","dried_kelp"},{"cactus","green_dye"},{"netherrack","nether_brick"}}){
            designs.add(recipe(item(pair[0]),item(pair[1])));
        }
        for(int i=0;i<3;i++)designs.add(10*i+9,recipe(INPUTS.get(i),PRODUCTS.get(i)));
        return designs;
    }
    private static PhaseHardware.Node node(ServerLevel level,BlockPos pos){return (PhaseHardware.Node)level.getBlockEntity(pos);}
    private static void use(ServerPlayer p,BlockPos pos,Direction face,double height){
        var hit=new BlockHitResult(new Vec3(pos.getX()+.5,pos.getY()+height,pos.getZ()+(face==Direction.NORTH?0:.5)),face,pos,false);
        var result=p.gameMode.useItemOn(p,p.level(),p.getMainHandItem(),InteractionHand.MAIN_HAND,hit);
        check(result.consumesAction(),"Use slab at "+pos+" face "+face+" height "+height+" result "+result);
    }
    private static PhaseMenu openTray(ServerPlayer p,int tray){
        p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
        use(p,MACHINE.above(1+tray/2),Direction.NORTH,tray%2==0?.25:.75);
        check(p.containerMenu instanceof PhaseMenu m && m.kind==PhaseHardware.Kind.CRAFTER,"Open physical tray "+tray);
        return (PhaseMenu)p.containerMenu;
    }
    private static void roundTrip(PhaseHardware.Node node,ServerLevel level){
        var tag=node.saveWithoutMetadata(level.registryAccess());
        node.loadWithComponents(TagValueInput.create(ProblemReporter.DISCARDING,level.registryAccess(),tag));
    }
    private void setup(ServerLevel level,ServerPlayer p,ServerPlayer witness){
        for(int x=-4;x<=4;x++)for(int z=-5;z<=3;z++)level.setBlockAndUpdate(MACHINE.offset(x,-1,z),Hexagens.VOIDSTONE.defaultBlockState());
        level.setBlockAndUpdate(MACHINE,Blocks.FURNACE.defaultBlockState());
        level.setBlockAndUpdate(MACHINE.below(),BuiltInRegistries.BLOCK.getValue(Hexagens.id("interface_pipe")).defaultBlockState());
        level.setBlockAndUpdate(MACHINE.below().east(),BuiltInRegistries.BLOCK.getValue(Hexagens.id("item_pipe")).defaultBlockState());
        var rackPos=MACHINE.below().east(2);
        level.setBlockAndUpdate(rackPos,PhaseHardware.RACK.defaultBlockState());
        level.setBlockAndUpdate(rackPos.above(),PhaseHardware.RACK.defaultBlockState().setValue(PhaseHardware.UPPER,true));
        rack=node(level,rackPos);rack.power.amount=128000;
        var bin=MACHINE.below().east().south();
        level.setBlockAndUpdate(bin,Blocks.BARREL.defaultBlockState());
        var stock=(Container)level.getBlockEntity(bin);
        for(int i=0;i<3;i++)stock.setItem(i,new ItemStack(INPUTS.get(i)));
        ((Container)level.getBlockEntity(MACHINE)).setItem(1,new ItemStack(Items.COAL));
        at(p,level,MACHINE.north(3));if(witness!=null)at(witness,level,MACHINE.north(3).east());
        var designs=recipes();
        for(int tray=0;tray<3;tray++){
            p.closeContainer();
            p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(PhaseHardware.CRAFTER));
            p.setShiftKeyDown(tray==0);
            use(p,tray==0?MACHINE:MACHINE.above(),Direction.UP,tray==1?.5:1);
            p.setShiftKeyDown(false);
            check(p.getMainHandItem().isEmpty(),"One item used per installed slab");
            var menu=openTray(p,tray);
            for(int slot=0;slot<10;slot++){
                var pattern=designs.get(tray*10+slot);
                menu.setCarried(pattern.card());menu.clicked(slot,0,ContainerInput.PICKUP,p);
                check(menu.getCarried().isEmpty() && pattern.equals(menu.slots.get(slot).getItem().get(PhaseHardware.DESIGN)),"Card bank slot "+slot);
                if(tray==0 && slot==2)roundTrip(node(level,MACHINE.above()),level);
            }
        }
        check(level.getBlockState(MACHINE.above()).getValue(PhaseHardware.UPPER) &&
                level.getBlockState(MACHINE.above(2)).is(PhaseHardware.CRAFTER),"Three half-height devices placed");
        roundTrip(node(level,MACHINE.above()),level);roundTrip(node(level,MACHINE.above(2)),level);
        var net=PhaseNetwork.find(level,rackPos);
        check(net.valid() && net.patterns.size()==30 && net.patterns.stream().allMatch(x->x.slab().equals(MACHINE.above())) &&
                new HashSet<>(net.patterns.stream().map(PhaseNetwork.Installed::pattern).toList()).equals(new HashSet<>(designs)),
                "All thirty different patterns survive reload and route to one furnace");
        openTray(p,2);if(witness!=null)openTray(witness,1);
        mark("stack-trial");
    }
    private static void camera(ServerPlayer p,double dx){
        p.closeContainer();
        p.teleportTo(p.level(),MACHINE.getX()+dx,MACHINE.getY(),MACHINE.getZ()-3.4,Set.of(),0,0,true);
        p.lookAt(Anchor.EYES,new Vec3(MACHINE.getX()+.5,MACHINE.getY()+1.35,MACHINE.getZ()+.5));
    }
    boolean tick(ServerLevel level,ServerPlayer p,ServerPlayer witness){
        if(stage==0){setup(level,p,witness);stage++;return false;}
        if(stage==1){
            if(!has("ten-cards-HexTester") || witness!=null && !has("ten-cards-HexWitness"))return false;
            camera(p,-.8);if(witness!=null)camera(witness,1.8);
            mark("stack-camera");
            var net=PhaseNetwork.find(level,rack.getBlockPos());
            for(var item:PRODUCTS)check(PhaseOrder.request(rack,net,p,ItemVariant.of(item),1).isEmpty(),"Queue "+item);
            removed=node(level,MACHINE.above(2)).cards.removeItemNoUpdate(9);
            stage++;
        }
        int completed=3-rack.orders.size();
        var furnace=(Container)level.getBlockEntity(MACHINE);
        if(completed<3){
            check(rack.orders.getFirst().target.is(PRODUCTS.get(completed)),"Same-machine orders keep request order");
            if(!furnace.getItem(0).isEmpty()){
                check(furnace.getItem(0).is(INPUTS.get(completed)),"Only the active recipe can feed the furnace");
                if(!reloaded){roundTrip(rack,level);reloaded=true;}
            }
            if(completed==2 && !restored && rack.orders.getFirst().status.equals("Waiting for pattern")){
                check(furnace.getItem(0).isEmpty(),"Removed card cannot dispatch a reserved input");
                node(level,MACHINE.above(2)).cards.setItem(9,removed);restored=true;
            }
            return false;
        }
        if(!has("stack-photo-HexTester") || witness!=null && !has("stack-photo-HexWitness"))return false;
        var stock=PhaseNetwork.find(level,rack.getBlockPos()).stock();
        check(reloaded && restored && PRODUCTS.stream().allMatch(i->stock.getOrDefault(ItemVariant.of(i),0L)==1)
                && INPUTS.stream().noneMatch(i->stock.containsKey(ItemVariant.of(i))),"Three queued recipes returned exact outputs");
        level.destroyBlock(MACHINE.above(),true,p);
        level.destroyBlock(MACHINE.above(2),true,p);
        int slabs=0,cards=0;
        for(var entity:level.getEntitiesOfClass(ItemEntity.class,new AABB(MACHINE.above()).inflate(2))){
            var stack=entity.getItem();
            if(stack.is(PhaseHardware.CRAFTER.asItem()))slabs+=stack.getCount();
            if(stack.is(PhaseHardware.PATTERN) && stack.has(PhaseHardware.DESIGN))cards+=stack.getCount();
        }
        check(slabs==3 && cards==30,"Mining returned "+slabs+" autocrafters and "+cards+" cards");
        System.out.println("AFTERHOURS_STACK_OK slabs=3 cards=30 furnace=stone,glass,brick fifo=true restored=true");
        return true;
    }
}
