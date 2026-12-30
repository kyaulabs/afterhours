package net.kyaulabs.hexagens;

import java.nio.file.*;
import java.util.List;
import java.util.Set;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.event.lifecycle.v1.*;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.kyaulabs.relics.*;
import net.minecraft.commands.arguments.EntityAnchorArgument.Anchor;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.item.crafting.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.*;
import team.reborn.energy.api.EnergyStorage;

import static net.minecraft.world.InteractionHand.MAIN_HAND;

public final class SessionProbe implements ModInitializer {
    static final String[] ATTACHMENT_POSES={"installed","locked","reopened","flight","removed"};
    static final Path signals=Path.of(System.getProperty("afterhours.qa.dir"),System.getProperty("afterhours.qa.phase"));
    static final boolean multiplayer=System.getProperty("afterhours.qa.mode").equals("dedicated");
    static final boolean reload=System.getProperty("afterhours.qa.phase").equals("reload");
    static boolean has(String signal) { return Files.exists(signals.resolve(signal)); }
    static void mark(String signal) {
        try { if (!has(signal)) Files.writeString(signals.resolve(signal),"ok"); }
        catch(java.io.IOException e) { throw new java.io.UncheckedIOException(e); }
    }
    static void fail(String role,Throwable e) {
        e.printStackTrace();
        try { Files.writeString(signals.resolve("error-"+role),e.toString()); }
        catch(java.io.IOException x) { throw new java.io.UncheckedIOException(x); }
    }
    static void check(boolean ok,String error) { if(!ok) throw new IllegalStateException(error); }

    private int stage, hexIndex, ticks;
    private boolean failed;
    private final PhaseRackTrial phaseRack=new PhaseRackTrial();
    private final GraveTrial graves=new GraveTrial();
    private final GapRailTrial gap=new GapRailTrial();
    private HexTrial trial;
    private AnglerTrial angler;
    private final HuntTrial hunts=new HuntTrial();
    private final TridentTrial trident = new TridentTrial();
    private final LifeSupportTrial air = new LifeSupportTrial();
    private static final List<Hex> switchable = java.util.Arrays.stream(Hex.values())
            .filter(hex -> hex != Hex.LIFE_SUPPORT).toList();
    private BlockPos bench, anchor, bed, station;
    private ServerLevel home;
    private long cutStarted;
    private int siteIndex;
    private final List<String> sites=new java.util.ArrayList<>(FieldNotes.SITES.keySet().stream().filter(s->!s.equals(FieldNotes.LIFT)).toList());
    private String site;
    private static final String WORKBENCH="afterhours_epochs:bench";
    static void grant(ServerPlayer p,String key) {
        var server=p.level().getServer();
        server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"advancement grant "+p.getScoreboardName()+" only "+key);
    }
    static void at(ServerPlayer p,ServerLevel level,BlockPos pos) {
        p.teleportTo(level,pos.getX()+.5,pos.getY(),pos.getZ()+.5,Set.of(),0,0,true);
        p.resetFallDistance();
    }
    @Override public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(s->mark("listening"));
        ServerTickEvents.END_SERVER_TICK.register(server->{
            if (failed || has("passed")) return;
            try { tick(server); } catch(Throwable e) { failed=true; fail("server",e); }
        });
    }

    private void tick(MinecraftServer server) {
        var a=server.getPlayerList().getPlayerByName("HexTester");
        var b=server.getPlayerList().getPlayerByName("HexWitness");
        if(a==null || !has("joined-HexTester") || multiplayer && (b==null || !has("joined-HexWitness"))) {
            if (multiplayer && (signals.endsWith("air") || signals.endsWith("hunts") || signals.endsWith("rack") || stage==0 && signals.endsWith("modules"))) {
                for (var player:server.getPlayerList().getPlayers()) player.setPermanentlyInvulnerable(true);
            }
            return;
        }
        if (signals.endsWith("graves")) { graves.tick(server,a,b); return; }
        if (signals.endsWith("rack")) { phaseRack.tick(server,a,b); return; }
        if (signals.endsWith("trident")) { trident.tick(server,a,b); return; }
        if (signals.endsWith("gap")) { gap.tick(server,a,b); return; }
        if (signals.endsWith("hunts")) { hunts.tick(server,a,b); return; }
        if (signals.endsWith("air")) { air.tick(server,a,b); return; }
        if (signals.endsWith("angler")) {
            if (angler == null) angler = new AnglerTrial();
            angler.tick(server, a, b);
            return;
        }
        if(++ticks==1800) throw new IllegalStateException("Timed out in stage "+stage+", Hex "+hexIndex);
        if (reload) {
            check(Hexagens.has(a,WORKBENCH) && !Hexagens.has(b,WORKBENCH),"Quest ownership after restart");
            check(FieldNotes.has(a,FieldNotes.LIFT,"seen") && !FieldNotes.has(b,FieldNotes.LIFT,"seen"),"Discovery ownership after restart");
            check(Counterweight.mode(a.getMainHandItem())==Counterweight.Mode.HOE && a.getMainHandItem().is(Hexagens.COUNTERWEIGHT),"Phase Cutter mode after restart");
            check(!b.getMainHandItem().is(Hexagens.COUNTERWEIGHT),"Witness received test owner's equipment");
            if(Boolean.getBoolean("afterhours.qa.atlas"))check(Meridian.has(a,"meridian") && !Meridian.has(b,"meridian"),"Legendary ownership after restart");
            if (has("reloaded-HexTester") && has("reloaded-HexWitness")) { System.out.println("AFTERHOURS_RESTART_OK"); mark("passed"); }
            return;
        }
        switch(stage) {
            case 0 -> {
                home=server.overworld();
                bench=a.blockPosition().atY(182);
                for(int x=-6;x<=8;x++) for(int z=-5;z<=8;z++)
                    home.setBlockAndUpdate(bench.offset(x,-1,z),Blocks.STONE.defaultBlockState());
                at(a,home,bench.north(2));
                if(b!=null) {
                    at(b,home,bench.east(3).north(2));
                    if(signals.endsWith("modules")) {
                        a.setPermanentlyInvulnerable(false);
                        b.setPermanentlyInvulnerable(false);
                    }
                }
                a.setGameMode(GameType.SURVIVAL);
                var base=Hexagens.BENCH.defaultBlockState();
                home.setBlockAndUpdate(bench,base);
                home.setBlockAndUpdate(HexWorkbench.partner(bench,base),base.cycle(HexWorkbench.EXTENSION));
                check(!Hexagens.has(a,WORKBENCH) && (b==null || !Hexagens.has(b,WORKBENCH)),"Fresh player already owns quest");
                var planks=List.of(new ItemStack(Items.OAK_PLANKS),new ItemStack(Items.OAK_PLANKS),
                        new ItemStack(Items.OAK_PLANKS),new ItemStack(Items.OAK_PLANKS));
                var recipe=server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,CraftingInput.of(2,2,planks),home).orElseThrow();
                a.triggerRecipeCrafted(recipe,planks);
                check(Hexagens.has(a,WORKBENCH) && a.getInventory().getNonEquipmentItems().stream().anyMatch(s->s.is(Items.STICK)&&s.getCount()>=2),"Workbench quest/reward");
                if(b!=null)check(!Hexagens.has(b,WORKBENCH) && b.getInventory().getNonEquipmentItems().stream().noneMatch(s->s.is(Items.STICK)),"Shared reward");
                check(stonePick(a).isEmpty(),"Stone pick craft opened early");
                var woodPick=List.of(new ItemStack(Items.OAK_PLANKS),new ItemStack(Items.OAK_PLANKS),new ItemStack(Items.OAK_PLANKS),
                        ItemStack.EMPTY,new ItemStack(Items.STICK),ItemStack.EMPTY,ItemStack.EMPTY,new ItemStack(Items.STICK),ItemStack.EMPTY);
                a.triggerRecipeCrafted(server.getRecipeManager().getRecipeFor(RecipeType.CRAFTING,CraftingInput.of(3,3,woodPick),home).orElseThrow(),woodPick);
                check(stonePick(a).is(Items.STONE_PICKAXE) && (b==null || stonePick(b).isEmpty()),"Player-specific recipe result at a shared table");
                grant(a,"afterhours_epochs:switchboard");
                // The workbench must reject a post-Void design before the first visit.
                home.getBlockState(bench).useWithoutItem(home,a,hit(bench));
                for(var ingredient:HexBenchMenu.materials(Hex.VECTOR).entrySet()) a.addItem(new ItemStack(ingredient.getKey(),ingredient.getValue()));
                a.containerMenu.clicked(Hex.VECTOR.ordinal(),0,ContainerInput.PICKUP,a);
                check(a.getInventory().getNonEquipmentItems().stream().noneMatch(s->s.is(Hexagens.MODULES.get(Hex.VECTOR))),"Early Vector recipe");
                a.closeContainer();
                grant(a,"hexagens:entered_void");
                mark("journal"); next(1);
            }
            case 1 -> {
                if(!has("journal-HexTester") || b!=null && !has("journal-HexWitness"))return;
                System.out.println("AFTERHOURS_SESSION_EPOCHS_OK");
                EquipmentPowerTrial.run(a,bench);
                if(b!=null)check(HexSuit.charge(b)==0,"Bystander received suit energy");
                mark("charge-bars");next(21);
            }
            case 21 -> {
                if(!has("charge-bars-seen"))return;
                EquipmentPowerTrial.empty(a);
                CalibrationTrial.run(a,bench);
                next(2);
            }
            case 2 -> {
                if(ticks<22)return; // Let the real burst/recall cooldown expire between activations.
                at(a,home,bench.north(2));
                trial=new HexTrial(a,bench,switchable.get(hexIndex));
                mark("on-"+trial.hex); next(3);
            }
            case 3 -> {
                if(!HexSuit.enabled(a,trial.hex))return;
                trial.exercise(); mark("effect-"+trial.hex); next(4);
            }
            case 4 -> {
                if(!has("saw-"+trial.hex) || b!=null && trial.hex==Hex.THREAT && !has("private-threat"))return;
                mark("off-"+trial.hex); next(5);
            }
            case 5 -> {
                if(HexSuit.enabled(a,trial.hex))return;
                trial.finish();
                if(b!=null)check(!HexSuit.enabled(b,trial.hex),"Second suit changed with "+trial.hex);
                next(++hexIndex==switchable.size()?16:2);
            }
            case 6 -> {
                at(a,home,bench.north(2));
                // The owner charges on the pad while the witness wears an empty suit beside it.
                station=bench.east(4);
                home.setBlockAndUpdate(station,Hexagens.STATION.defaultBlockState());
                var input=EnergyStorage.SIDED.find(home,station,Direction.DOWN);
                try(var tx=Transaction.openOuter()){check(input.insert(512,tx)==512,"Station input");tx.commit();}
                for(var slot:Hexagens.SUIT.keySet()) {
                    a.setItemSlot(slot,new ItemStack(Hexagens.SUIT.get(slot)));
                    if(b!=null)b.setItemSlot(slot,new ItemStack(Hexagens.SUIT.get(slot)));
                }
                at(a,home,station.above()); if(b!=null)at(b,home,station.north(2));
                next(7);
            }
            case 7 -> {
                if(HexSuit.charge(a)<512)return;
                check(HexSuit.charge(a)==512 && (b==null || HexSuit.charge(b)==0),"Station charged the bystander");
                anchor=bench.south(4); home.setBlockAndUpdate(anchor,Echoes.ARCHIVE.defaultBlockState());
                for(var player:server.getPlayerList().getPlayers()) {
                    grant(player,"afterhours_epochs:transposer");
                    at(player,home,player==a?anchor.north(3):anchor.north(3).east());
                    player.setItemInHand(MAIN_HAND,new ItemStack(Echoes.LENS));
                    player.lookAt(Anchor.EYES,Vec3.atCenterOf(anchor));
                }
                mark("lens-a"); next(8);
            }
            case 8 -> {
                if(!has("camera-HexTester") || b!=null && !has("private-camera"))return;
                if(b!=null)mark("lens-b");
                next(9);
            }
            case 9 -> {
                if(b!=null && !has("dismissed-HexWitness"))return;
                if(!FieldNotes.has(a,FieldNotes.LIFT,"seen"))return;
                if(b!=null)check(!FieldNotes.has(b,FieldNotes.LIFT,"seen"),"Dismissed or unwatched memory credited");
                System.out.println("AFTERHOURS_SESSION_ECHOES_OK");
                a.setShiftKeyDown(true);
                a.getMainHandItem().use(home,a,MAIN_HAND); a.setShiftKeyDown(false);
                mark("folio"); next(10);
            }
            case 10 -> {
                if(!has("folio-HexTester") || b!=null && !has("private-folio"))return;
                if(Boolean.getBoolean("afterhours.qa.atlas") && !has("atlas-done")){
                    rub(a,anchor);
                    sites.add(Meridian.ID);
                    next(19);return;
                }
                bed=bench.offset(8,0,0).atY(home.getMinY()+2);
                for(int x=-3;x<=3;x++)for(int z=-3;z<=3;z++){
                    home.setBlockAndUpdate(bed.offset(x,0,z),Blocks.DEEPSLATE.defaultBlockState());
                    for(int y=4;y>=1;y--)home.setBlockAndUpdate(bed.offset(x,y,z),Blocks.AIR.defaultBlockState());
                }
                home.setBlockAndUpdate(bed,Blocks.BEDROCK.defaultBlockState());
                at(a,home,bed.north(2).above());
                if(b!=null)at(b,home,bed.east(2).above());
                grant(a,"afterhours_epochs:reactor_controls");
                var tool=BuiltInRegistries.ITEM.getValue(Hexagens.id("bedrock_borer"));
                a.setItemInHand(MAIN_HAND,new ItemStack(tool));
                check(a.getMainHandItem().useOn(new UseOnContext(a,MAIN_HAND,hit(bed))).consumesAction() && a.getMainHandItem().isEmpty(),"Borer not consumed");
                cutStarted=home.getGameTime(); mark("drill"); next(11);
            }
            case 11 -> {
                long age=home.getGameTime()-cutStarted;
                if (age<720) {
                    check(home.getBlockState(bed).is(Blocks.BEDROCK) && home.getBlockState(bed.above()).is(
                            age<80 ? Hexagens.FOLDED_BORER : Hexagens.DRILL),"Unexpected Borer phase at "+age);
                    return;
                }
                check(age==720 && home.getBlockState(bed).is(Hexagens.PORTAL),"Incorrect portal timing at "+age);
                for (var viewer:b==null ? List.of(a) : List.of(a,b)) {
                    check(has("unfold-"+viewer.getScoreboardName()),"Client missed the moving Borer: "+viewer.getScoreboardName());
                }
                if(!has("drill-HexTester") || b!=null && !has("drill-HexWitness"))throw new IllegalStateException("Borer missing from client");
                check(has("motor-HexTester") && (b==null || has("motor-HexWitness")),"Missing positional auger motor");
                at(a,home,bed.above()); next(12);
            }
            case 12 -> {
                if(!a.level().dimension().equals(Hexagens.VOID) || !has("void-HexTester"))return;
                check(b==null || b.level()==home,"Portal moved a bystander");
                var landing=BorePortal.paired(home,bed);
                check(a.level().getBlockState(landing.east()).is(Hexagens.VOIDSTONE),"Voidstone landing");
                at(a,a.level(),landing.east(3).above());
                next(13);
            }
            case 13 -> {
                if(a.isOnPortalCooldown())return;
                at(a,a.level(),BorePortal.paired(home,bed).above()); next(14);
            }
            case 14 -> {
                if(a.level()!=home || !has("back-HexTester"))return;
                at(a,home,bed.north(2).above());
                a.setItemInHand(MAIN_HAND,new ItemStack(Hexagens.COUNTERWEIGHT));
                mark("cutter"); next(15);
            }
            case 15 -> {
                if(Counterweight.mode(a.getMainHandItem())!=Counterweight.Mode.HOE || !has("cutter-HexTester"))return;
                System.out.println("AFTERHOURS_SESSION_HEXAGENS_OK "+hexIndex+" hexes, station, borer, void return and tool mode");
                mark("passed");
            }
            case 16 -> {
                // Ordinary client movement packets must drive these effects during a real fall.
                a.getAbilities().invulnerable=true;
                drop(a,Hex.BRAKE);
                mark("fall-brake"); next(17);
            }
            case 17 -> {
                if(!has("fall-braked"))return;
                drop(a,Hex.ANCHOR);
                mark("fall-anchor"); next(18);
            }
            case 18 -> {
                if(!has("fall-anchored"))return;
                check(HexSuit.charge(a)<5000,"Anchor never drew power during the fall");
                a.getAbilities().invulnerable=false;
                System.out.println("AFTERHOURS_CLIENT_FALL_OK");
                if(System.getProperty("afterhours.qa.phase").equals("modules")){
                    at(a,home,bench.north(3));
                    if(b!=null) at(b,home,bench.north(5).east(3));
                    for(var slot:Hexagens.SUIT.keySet()) {
                        var gear=new ItemStack(Hexagens.SUIT.get(slot));
                        int mask=switch(slot){
                            case HEAD -> Hex.SURVEYOR.bit()|Hex.ASSAY.bit();
                            case CHEST -> Hex.VECTOR.bit()|Hex.TETHER.bit()|Hex.BORE.bit();
                            case LEGS -> Hex.BRACE.bit()|Hex.IMPULSE.bit();
                            case FEET -> Hex.BRAKE.bit()|Hex.QUIET_STEP.bit(); default -> 0;
                        };
                        HexSuit.put(gear,"installed",mask); HexSuit.put(gear,"enabled",mask);
                        HexSuit.put(gear,"high_output_regulator",1); HexSuit.put(gear,"charge",6000);
                        a.setItemSlot(slot,gear);
                    }
                    hexIndex=0; mark("pose-installed"); next(22);
                } else next(6);
            }
            case 22 -> {
                String pose=ATTACHMENT_POSES[hexIndex];
                if(!has("view-"+pose+"-HexTester") || b!=null && !has("view-"+pose+"-HexWitness"))return;
                if(pose.equals("locked"))check(a.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE)>=1,"Unpaid Brace lock");
                if(pose.equals("reopened")){
                    check(a.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE)<1,"Brace stayed locked while standing");
                    at(a,home,bench.north(3).above(2));
                    a.getAbilities().flying=true; a.onUpdateAbilities();
                }
                if(pose.equals("flight"))for(var slot:Hexagens.SUIT.keySet())
                    a.setItemSlot(slot,new ItemStack(Hexagens.SUIT.get(slot)));
                if(++hexIndex==ATTACHMENT_POSES.length) {
                    System.out.println("AFTERHOURS_ATTACHMENTS_OK nine fittings, smooth close and reopen, twin 15-degree thrusters; observer="+(b!=null));
                    mark("passed");
                } else { mark("pose-"+ATTACHMENT_POSES[hexIndex]); next(22); }
            }
            case 19 -> {
                site=sites.get(siteIndex);
                boolean legendary=site.equals(Meridian.ID);
                check(Meridian.has(a,"complete_survey")==legendary && !Meridian.has(b,"complete_survey"),"Legendary gate at "+site);
                if(legendary){
                    var bearing=Meridian.bearing(a);home.getChunkAt(bearing);
                    anchor=bearing.atY(home.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,bearing.getX(),bearing.getZ()));
                    home.setBlockAndUpdate(anchor.east(3).below(),Blocks.STONE.defaultBlockState());
                    at(a,home,anchor.east(3));
                } else {
                    anchor=bench.south(4);
                    var stone=BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath("afterhours_relics",site+"_stone")).orElseThrow();
                    home.setBlockAndUpdate(anchor,stone.defaultBlockState());at(a,home,anchor.north(3));
                }
                a.setItemInHand(MAIN_HAND,new ItemStack(Echoes.LENS));
                a.lookAt(Anchor.EYES,Vec3.atCenterOf(anchor));next(20);
            }
            case 20 -> {
                if(ticks==35)mark("site-"+site);
                if(!(site.equals(Meridian.ID)?Meridian.has(a,"meridian"):FieldNotes.has(a,site,"seen")))return;
                check(has("watched-"+site) && has("private-"+site),"Missing private camera for "+site);
                if(site.equals(Meridian.ID)){
                    check(a.getInventory().contains(s->s.is(Echoes.FOLIO)) && !b.getInventory().contains(s->s.is(Echoes.FOLIO)),"Legendary reward ownership");
                    Echoes.FOLIO.use(home,a,MAIN_HAND);
                    check(a.containerMenu instanceof net.minecraft.world.inventory.ChestMenu menu && menu.getContainer()==a.getEnderChestInventory(),"Personal folio storage");
                    a.closeContainer();
                    check(!Meridian.has(b,"meridian"),"Nonparticipant got legendary credit");
                    at(a,home,bench.north(2));mark("atlas-done");next(10);
                } else {
                    rub(a,anchor);
                    check(FieldNotes.has(a,site,"copied") && !FieldNotes.has(b,site,"seen"),"Rubbing ownership "+site);
                    siteIndex++;next(19);
                }
                System.out.println("AFTERHOURS_MULTIPLAYER_MEMORY_OK "+site);
            }
        }
    }
    private void rub(ServerPlayer p,BlockPos pos){
        p.setItemInHand(MAIN_HAND,new ItemStack(Items.PAPER));
        net.fabricmc.fabric.api.event.player.UseBlockCallback.EVENT.invoker().interact(p,home,MAIN_HAND,hit(pos));
        check(p.getMainHandItem().is(Echoes.RUBBING),"Missing rubbing at "+pos);
    }
    private void drop(ServerPlayer p,Hex hex){
        for(var slot:Hexagens.SUIT.keySet()) p.setItemSlot(slot,ItemStack.EMPTY);
        var boots=new ItemStack(Hexagens.SUIT.get(hex.slot));p.setItemSlot(hex.slot,boots);
        HexSuit.put(boots,"charge",5000);HexSuit.put(boots,"installed",hex.bit());HexSuit.put(boots,"enabled",hex.bit());
        p.removeAllEffects();
        at(p,home,bench.east(2).above(80));
    }
    private ItemStack stonePick(ServerPlayer p){
        var menu=new net.minecraft.world.inventory.CraftingMenu(1,p.getInventory(),net.minecraft.world.inventory.ContainerLevelAccess.create(home,bench));
        var grid=menu.getInputGridSlots();
        for(int i:new int[]{0,1,2})grid.get(i).set(new ItemStack(Items.COBBLESTONE));
        grid.get(4).set(new ItemStack(Items.WOODEN_PICKAXE));
        menu.slotsChanged(grid.getFirst().container);
        return menu.getResultSlot().getItem();
    }
    private static BlockHitResult hit(BlockPos p){return new BlockHitResult(Vec3.atCenterOf(p),Direction.UP,p,false);}
    private void next(int s){stage=s;ticks=0;System.out.println("AfterHours QA stage "+s+" hex "+hexIndex);}
}
