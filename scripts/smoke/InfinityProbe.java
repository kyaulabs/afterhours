import java.util.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.kyaulabs.afterhours.EpochGates;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.*;
import net.minecraft.client.input.*;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.*;
import net.minecraft.world.scores.ScoreHolder;
import team.reborn.energy.api.EnergyStorage;

/** Use the production pad, tool interactions and Y binding in the disposable survival world. */
final class InfinityProbe {
    private static final InteractionHand HAND=InteractionHand.MAIN_HAND;
    private final BlockPos pad,site;
    private volatile int phase;
    private static final int AWAITING_RESERVE = 7;
    private static final int AXE_SYNCED = 8;
    private int age, frames;
    private final ItemStack sword=new ItemStack(Hexagens.SWORD);
    private final ItemStack weight=new ItemStack(Hexagens.COUNTERWEIGHT);
    private double baseDamage;
    private ItemStack energizedCopy;
    private OmegaProbe omega;
    private long idleCharge;

    InfinityProbe(ServerPlayer player,BlockPos origin) throws ReflectiveOperationException {
        pad=origin;
        site=pad.east(2);
        var world=player.level();
        player.getInventory().clearContent();
        for(int x=-2;x<=5;x++)for(int z=-2;z<=3;z++) {
            var at=pad.offset(x,-1,z);
            world.setBlockAndUpdate(at,Blocks.STONE.defaultBlockState());
            for(int h=1;h<=4;h++)world.removeBlock(at.above(h),false);
        }
        player.teleportTo(world,site.getX()+.5,site.getY(),site.getZ()+2.5,Set.of(),180f,10f,true);
        gates(player);
        world.setBlockAndUpdate(pad,Hexagens.STATION.defaultBlockState());
        var input=EnergyStorage.SIDED.find(world,pad,Direction.NORTH);
        try(var tx=Transaction.openOuter()){input.insert(300,tx);tx.commit();}
        var cell=new ItemStack(Hexagens.BATTERY);
        Hexagens.BATTERY.setStoredEnergy(cell,InfinityBattery.CAPACITY-256);
        player.setItemInHand(HAND,cell);
        check(HexSuit.charge(player)==0,"Partial battery powered the suit");
        use(player,pad);
        check(player.getMainHandItem().isEmpty(),"Battery did not enter the station");
    }
    private static void gates(ServerPlayer p) throws ReflectiveOperationException {
        var w=p.level();
        var pos=p.blockPosition().west();
        var objective=w.getScoreboard().getObjective("ah_stage");
        var shop=ScoreHolder.forNameOnly("#workshop");
        var board=w.getScoreboard();
        var personal=board.getOrCreatePlayerScore(p,objective);
        var common=board.getOrCreatePlayerScore(shop,objective);
        for (String name:List.of("infinity_dust","infinitum_ingot","infinity_battery","infinity_pickaxe","infinity_axe",
                "infinity_shovel","infinity_hoe","infinity_sword","infinity_bow","infinity_trident","counterweight")) {
            var id=Hexagens.id(name);
            check(w.getServer().getRecipeManager().byKey(ResourceKey.create(Registries.RECIPE,id)).isPresent(),"Missing recipe "+name);
            for (int value:new int[]{0,99}) {
                personal.set(value);common.set(value);
                var stack=stack(name);
                check(!EpochGates.personalResult(p,stack).isEmpty()==(value>0),"Personal gate "+name);
                check(EpochGates.workshopAllows(w,stack)==(value>0),"Machine gate "+name);
                if (!name.equals("infinity_dust") && !name.equals("infinitum_ingot")) continue;
                var machine=name.equals("infinity_dust")?"grinder":"alloy_smelter";
                w.setBlockAndUpdate(pos,BuiltInRegistries.BLOCK.getValue(Identifier.parse("techreborn:"+machine)).defaultBlockState());
                var be=w.getBlockEntity(pos);
                var crafter=be.getClass().getMethod("getRecipeCrafter").invoke(be);
                int slot=machine.equals("grinder")?1:2;
                boolean allowed=(boolean)crafter.getClass().getMethod("canFitOutput",ItemStack.class,int.class).invoke(crafter,stack,slot);
                check(allowed==(value>0),"Reborn machine accepted wrong epoch "+machine);
            }
        }
        w.removeBlock(pos,false);
    }
    private static void check(boolean pass,String message){if(!pass)throw new IllegalStateException(message);}
    private static ItemStack stack(String name){return BuiltInRegistries.ITEM.getOptional(Hexagens.id(name)).orElseThrow().getDefaultInstance();}
    private static void use(ServerPlayer p,BlockPos pos) {
        var hit=new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false);
        p.gameMode.useItemOn(p,p.level(),p.getMainHandItem(),HAND,hit);
    }
    private static void clickY(){KeyMapping.click(InputConstants.getKey("key.keyboard.y"));}
    void client(Minecraft game) {
        if (game.player==null) return;
        if (phase==1 && game.player.getMainHandItem().is(Hexagens.SWORD)) {phase=2;clickY();}
        else if(phase==4 && game.player.getMainHandItem().is(Hexagens.COUNTERWEIGHT)) {phase=5;clickY();}
        else if(phase==5 && game.gui.screen()!=null && ++frames>=16) {
            var screen=game.gui.screen();
            check(screen.getTitle().getString().equals("Phase Cutter"),"Y opened "+screen.getTitle());
            Screenshot.grab(game.gameDirectory,"hexagen-counterweight-wheel.png",game.gameRenderer.mainRenderTarget(),1,c->{});
            screen.mouseClicked(new MouseButtonEvent(screen.width/2+35,screen.height/2,new MouseButtonInfo(0,0)),false);
            phase=6;
        } else if (phase==6 && game.player.getMainHandItem().is(Hexagens.COUNTERWEIGHT)
                && Counterweight.mode(game.player.getMainHandItem())==Counterweight.Mode.AXE) {
            phase=AXE_SYNCED;
        }
    }
    boolean tick(ServerPlayer p) {
        if (omega!=null) return omega.tick(p);
        check(++age<400,"Infinity input timed out in phase "+phase);
        var w=p.level();
        if (phase==0 && age==8) {
            var be=w.getBlockEntity(pad);
            var reload=BlockEntity.loadStatic(pad,w.getBlockState(pad),be.saveWithFullMetadata(w.registryAccess()),w.registryAccess());
            check(reload.saveCustomOnly(w.registryAccess()).equals(be.saveCustomOnly(w.registryAccess())),"Docked battery did not persist");
            use(p,pad);
            var cell=p.getMainHandItem();
            check(cell.is(Hexagens.BATTERY) && Hexagens.BATTERY.getStoredEnergy(cell)==InfinityBattery.CAPACITY,"Battery ejection or charging failed");
            check(EnergyStorage.SIDED.find(w,pad,Direction.DOWN).getAmount()==44,"Pad did not debit source");
            p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Hexagens.SUIT.get(EquipmentSlot.CHEST)));
            check(HexSuit.charge(p)==InfinityBattery.CAPACITY,"Full reserve unavailable");
            var part=HexSuit.piece(p,EquipmentSlot.CHEST);
            net.minecraft.world.item.component.CustomData.update(DataComponents.CUSTOM_DATA,part,t->{t.putInt("installed",Hex.VECTOR.bit());t.putInt("enabled",Hex.VECTOR.bit());});
            p.getInventory().setItem(8,cell.copy());p.setItemInHand(HAND,ItemStack.EMPTY);
            // Let the next native suit pulse draw from the carried battery.
            phase=AWAITING_RESERVE;
        } else if (phase==AWAITING_RESERVE && HexSuit.charge(p)<InfinityBattery.CAPACITY) {
            var cell=p.getInventory().getItem(8);
            check(Hexagens.BATTERY.getStoredEnergy(cell)>0 && HexSuit.charge(p)==Hexagens.BATTERY.getStoredEnergy(cell),"Reserve did not continue below full");
            p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);
            p.getInventory().setItem(8,ItemStack.EMPTY);
            p.setItemInHand(HAND,cell);use(p,pad);
            w.destroyBlock(pad,true);
            check(w.getEntitiesOfClass(ItemEntity.class,new AABB(pad).inflate(2)).stream()
                    .filter(e->e.getItem().is(Hexagens.BATTERY)).mapToInt(e->e.getItem().getCount()).sum()==1,"Broken station lost or duplicated the cell");
            harvesting(p);
            Hexagens.SWORD.setStoredEnergy(sword,1000);
            p.setItemInHand(HAND,sword);
            p.setItemSlot(EquipmentSlot.OFFHAND,new ItemStack(Items.SHIELD));
            baseDamage=sword.get(DataComponents.ATTRIBUTE_MODIFIERS).compute(Attributes.ATTACK_DAMAGE,1,EquipmentSlot.MAINHAND);
            phase=1;
        } else if (phase==2 && InfinitySword.energized(sword)) {
            energizedCopy=sword.copy();
            check(Math.abs(sword.get(DataComponents.ATTRIBUTE_MODIFIERS).compute(Attributes.ATTACK_DAMAGE,1,EquipmentSlot.MAINHAND)-baseDamage*1.5)<.001,"Energized damage");
            check(!p.gameMode.useItem(p,w,sword,HAND).consumesAction(),"Sword swallowed shield use");
            check(p.gameMode.useItem(p,w,p.getOffhandItem(),InteractionHand.OFF_HAND).consumesAction() && p.isUsingItem(),"Shield did not raise");
            idleCharge=Hexagens.SWORD.getStoredEnergy(sword);age=0;phase=3;
        } else if(phase==3 && age==10) {
            check(Hexagens.SWORD.getStoredEnergy(sword)==idleCharge-40,"Sword idle draw");
            p.releaseUsingItem();p.getInventory().setItem(7,sword.copy());
            p.setItemInHand(HAND,weight);
            Hexagens.COUNTERWEIGHT.setStoredEnergy(weight,1000);
            phase=4;
        } else if(phase==AXE_SYNCED && Counterweight.mode(weight)==Counterweight.Mode.AXE) {
            check(!InfinitySword.energized(p.getInventory().getItem(7)),"Stowed sword stayed energized");
            w.setBlockAndUpdate(site,Blocks.OAK_LOG.defaultBlockState());
            use(p,site);
            check(w.getBlockState(site).is(Blocks.OAK_LOG),"Axe mode stole the shield's right-click");
            p.setItemSlot(EquipmentSlot.OFFHAND,ItemStack.EMPTY);
            use(p,site);
            check(w.getBlockState(site).is(Blocks.STRIPPED_OAK_LOG),"Axe mode failed to strip oak after slot sync");
            System.out.println("AFTERHOURS_CUTTER_SYNC_OK axe mode, shield priority and oak stripping");
            Hexagens.COUNTERWEIGHT.setStoredEnergy(weight,1000);
            var states=List.of(Blocks.DIAMOND_ORE,Blocks.OAK_LOG,Blocks.DIRT,Blocks.HAY_BLOCK);
            for(var mode:Counterweight.Mode.values()){
                Counterweight.select(weight,mode);
                for(int i=0;i<states.size();i++){
                    var state=states.get(i).defaultBlockState();
                    check(weight.isCorrectToolForDrops(state),"Lost cross-mode drops");
                    check(weight.getDestroySpeed(state)==(mode.ordinal()==i?54:9),"Unexpected mode speed "+mode+" "+state);
                }
            }
            Counterweight.select(weight,Counterweight.Mode.PICKAXE);
            w.setBlockAndUpdate(site,Blocks.DIAMOND_ORE.defaultBlockState());
            check(p.gameMode.destroyBlock(site) && Hexagens.COUNTERWEIGHT.getStoredEnergy(weight)==976,"Counterweight mining cost");
            Hexagens.COUNTERWEIGHT.setStoredEnergy(weight,0);
            check(weight.getDestroySpeed(Blocks.STONE.defaultBlockState())==0 && !weight.isCorrectToolForDrops(Blocks.STONE.defaultBlockState()),"Flat cutter still harvests");
            System.out.println("AFTERHOURS_INFINITY_OK sword="+baseDamage+"->"+baseDamage*1.5+" shield raised, 4 E/t idle, four heads 9/54, reserve and gates verified");
            omega=new OmegaProbe(p,energizedCopy);
        }
        return false;
    }
    private void harvesting(ServerPlayer p) {
        var w=p.level();
        for (String kind:List.of("pickaxe","axe","shovel","hoe","bow")) {
            var item=stack("infinity_"+kind);
            var power=(InfinityPower)item.getItem();
            power.setStoredEnergy(item,500);
            p.setItemInHand(HAND,item);
            if (kind.equals("bow")) {
                p.getInventory().setItem(6,new ItemStack(Items.ARROW,3));
                check(item.use(w,p,HAND).consumesAction(),"Bow did not draw");
                item.getItem().releaseUsing(item,w,p,item.getUseDuration(p)-20);
                p.stopUsingItem();
                check(power.getStoredEnergy(item)==420 && p.getInventory().getItem(6).getCount()==2,"Bow shot charge/ammunition");
                continue;
            }
            if (kind.equals("hoe")) {
                for(int i=0;i<3;i++) {var at=site.relative(p.getDirection(),i);w.setBlockAndUpdate(at,Blocks.DIRT.defaultBlockState());w.removeBlock(at.above(),false);}
                use(p,site);
                check(w.getBlockState(site.relative(p.getDirection(),2)).is(Blocks.FARMLAND),"Hoe missed end of furrow");
            } else {
                var block=kind.equals("axe")?Blocks.OAK_LOG:kind.equals("pickaxe")?Blocks.DIAMOND_ORE:Blocks.CLAY;
                for(int i=-1;i<=1;i++)w.setBlockAndUpdate(site.offset(i,0,0),block.defaultBlockState());
                check(p.gameMode.destroyBlock(site) && w.isEmptyBlock(site.east()) && w.isEmptyBlock(site.west()),"Extra harvest "+kind);
            }
            check(power.getStoredEnergy(item)==435,"Primary and extra block cost "+kind+" "+power.getStoredEnergy(item));
        }
    }
}
