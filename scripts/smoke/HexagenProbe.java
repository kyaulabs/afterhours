import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.*;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.*;

/** Disposable survival test. Place a full bench with its item and exercise both ends of every facing. */
public final class HexagenProbe implements ClientModInitializer {
    private volatile int stage;
    private int ticks, clientTicks;
    private boolean started;
    private BlockPos bench, bed;
    private BoreProbe bore;
    private ChargeProbe charging;
    private InfinityProbe infinity;
    private final HexGalleryProbe gallery=new HexGalleryProbe();
    private int previousFov;
    private boolean firedWheel;
    private static final InteractionHand HAND=InteractionHand.MAIN_HAND;

    public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(game -> {
            if(!started && game.gui.screen() instanceof TitleScreen title) {
                started=true;
                game.createWorldOpenFlows().createFreshLevel("AfterHoursQA",MinecraftServer.DEMO_SETTINGS,WorldOptions.DEMO_OPTIONS,
                        WorldPresets::createNormalWorldDimensions,title);
            }
            try {
                if(stage==28 && gallery.tick(game)) { game.player.closeContainer();stage=35; }
                if(stage==36){PowerReadoutProbe.read(game);stage=29;}
                if(stage==43) infinity.client(game);
                if(stage==26){
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    game.options.fov().set(38);
                    if(++clientTicks==60) capture(game,"charging-station");
                }
                if(stage==15 && game.player!=null && game.player.getBlockY()==bed.getY()+1) {
                    if(clientTicks==0) {
                        previousFov=game.options.fov().get();
                        game.options.fov().set(42);
                        if(game.gui.hud.isHidden()==BoreProbe.filming())game.gui.hud.toggle();
                    }
                    if(++clientTicks>60) {clientTicks=0;stage=16;}
                } else if(stage==1 && ++clientTicks==100) {
                    check(game.level.getBlockState(bed.above()).is(Hexagens.DRILL),"Client never saw the auger");
                    capture(game,"borer");
                    bore.detailCaptured=true;
                } else if(stage==1 && clientTicks==3 && BoreProbe.filming() && !game.gui.hud.isHidden()) {
                    game.gui.hud.toggle();
                } else if(stage==1 && clientTicks==195 && !BoreProbe.filming()) {
                    game.options.setCameraType(CameraType.THIRD_PERSON_BACK);
                    game.options.fov().set(54);
                } else if(stage==1 && clientTicks==230) {
                    capture(game,"borer-scale");
                    bore.scaleCaptured=true;
                } else if(stage==1 && clientTicks==265 && !BoreProbe.filming()) {
                    game.options.setCameraType(CameraType.FIRST_PERSON);
                    game.options.fov().set(42);
                } else if(stage==17 && ++clientTicks==60) {
                    check(game.level.getBlockState(bed).is(Hexagens.PORTAL),"Client never saw the opening");
                    capture(game,"bore-portal");game.options.fov().set(previousFov);clientTicks=0;stage=18;
                } else if(stage==20 && ++clientTicks==65) {
                    capture(game,"void-landing");clientTicks=0;stage=21;
                } else if(stage==22 && ++clientTicks==80) {
                    capture(game,"infinity-seam");clientTicks=0;stage=23;
                } else if(stage==24 && ++clientTicks==70) {
                    capture(game,"voidstone-samples");clientTicks=0;stage=44;
                } else if(stage==45 && ++clientTicks==1) {
                    game.options.fov().set(36);
                } else if(stage==45 && clientTicks==40) {
                    BoreProbe.checkOreMesh(game);
                    capture(game,"infinity-ore-profile");clientTicks=0;stage=40;
                } else if(stage==41 && ++clientTicks==1) {
                    game.options.fov().set(26);
                } else if(stage==41 && clientTicks==48) {
                    capture(game,"infinity-crystal");game.options.fov().set(previousFov);clientTicks=0;stage=25;
                }
                if((stage==15 || stage==16 || stage==1 || stage==17) && game.player!=null &&
                        game.player.getBlockY()==bed.getY()+1 && (stage!=15 || clientTicks>35))bore.record(game);
                if(stage==2 && game.level!=null && game.level.dimension().equals(Hexagens.VOID)) {
                    if(!game.gui.hud.isHidden())game.gui.hud.toggle();
                    if(++clientTicks==90) {
                        game.player.setYRot(152);
                        game.player.setXRot(0);
                    } else if(clientTicks==140) {
                        check(game.gameRenderer.getAppliedPostEffects().contains(Hexagens.id("void_night")), "Void night pass missing");
                        capture(game,"void");
                        game.player.setYRot(32);
                    } else if(clientTicks==170) {
                        capture(game,"void-turned");stage=3;
                    }
                }
                if(stage==4 && !firedWheel && game.player!=null && HexSuit.charge(game.player)>28
                        && (HexSuit.get(HexSuit.piece(game.player,EquipmentSlot.CHEST),"installed") & Hex.VECTOR.bit())!=0
                        && game.gui.screen()==null) {
                    firedWheel=true;KeyMapping.click(InputConstants.getKey("key.keyboard.v"));clientTicks=0;
                } else if(stage==4 && firedWheel && ++clientTicks==8){
                    check(game.gui.screen()!=null && game.gui.screen().getTitle().getString().equals("Hex Wheel"),"Hex Wheel did not open");
                    capture(game,"wheel");
                    var screen=game.gui.screen();
                    var event=new net.minecraft.client.input.MouseButtonEvent(screen.width/2,screen.height/2-7,
                            new net.minecraft.client.input.MouseButtonInfo(0,0));
                    // The screen must handle clicks by their coordinates, even between render frames.
                    screen.mouseClicked(event,false);
                    screen.keyReleased(new net.minecraft.client.input.KeyEvent(InputConstants.KEY_V,0,0));
                    check(game.gui.screen()==null,"Releasing V did not close the wheel");stage=5;
                }
                if(stage==7 && ++clientTicks==35) {
                    check(!game.gameRenderer.getAppliedPostEffects().contains(Hexagens.id("void_night")),
                            "Void sky carried into the Overworld");
                    capture(game,"workbench");clientTicks=0;
                    stage=30;
                } else if(stage==31 && ++clientTicks==40){
                    capture(game,"workbench-back");clientTicks=0;stage=32;
                } else if(stage==33 && ++clientTicks==20){
                    game.options.fov().set(48);
                    game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);stage=8;
                } else if(stage==8 && ++clientTicks==30) {
                    capture(game,"suit-detail");stage=11;
                } else if(stage==12 && game.player.getY()>=bench.getY()+7) {
                    game.options.fov().set(75);
                    clientTicks=0;stage=13;
                } else if(stage==13 && ++clientTicks==45) {
                    capture(game,"suit");
                    game.options.fov().set(30);
                    clientTicks=0;stage=14;
                } else if(stage==14 && ++clientTicks==25) {
                    capture(game,"visor");stage=9;
                }
            } catch(Throwable error){error.printStackTrace();stage=-1;game.stop();}
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if(stage<0 || server.getPlayerList().getPlayers().isEmpty())return;
            var p=server.getPlayerList().getPlayers().getFirst();
            try {
                if(stage==0 && ++ticks==50) {
                    check(p.isAlive() && !p.isInWall(),"Unsafe natural Overworld spawn at "+p.position());
                    check(server.getLevel(Hexagens.VOID)!=null,"Void missing");
                    p.setGameMode(GameType.SURVIVAL);
                    // Keep both bench views and the third-person camera clear of
                    // the taller Terralith canopy in the disposable test world.
                    var w=server.overworld(); bench=p.blockPosition().above(30);
                    p.teleportTo(bench.getX()+.5,bench.getY(),bench.getZ()+3.5);
                    w.setBlockAndUpdate(bench.offset(0,-1,3),Blocks.STONE.defaultBlockState());
                    for(var facing:Direction.Plane.HORIZONTAL) testPlacement(p,w,facing);
                    placeBench(p,w,Direction.NORTH);
                    operate(p,w,bench);
                    open(p,w,bench); make(p,Hex.TETHER);
                    check(owned(p,"hexagens:tether_hex")==0,"Premature Hex");
                    grant(server,p,"afterhours_epochs:switchboard");make(p,Hex.TETHER);
                    check(owned(p,"hexagens:tether_hex")==1,"Starter Hex unavailable before Void");
                    p.setItemSlot(EquipmentSlot.CHEST,new ItemStack(Hexagens.SUIT.get(EquipmentSlot.CHEST)));
                    click(p,Hex.TETHER,1);
                    check((HexSuit.get(HexSuit.piece(p,EquipmentSlot.CHEST),"installed")&Hex.TETHER.bit())!=0,"Fit failed");
                    click(p,Hex.TETHER,1);
                    check(owned(p,"hexagens:tether_hex")==1,"Removal lost Hex");
                    make(p,Hex.VECTOR);check(owned(p,"hexagens:vector_hex")==0,"Premature Vector");
                    p.closeContainer();
                    if(HexGalleryProbe.ENABLED){
                        HexGalleryProbe.stock(p);open(p,w,bench);stage=28;
                        System.out.println("AFTERHOURS_HEX_GALLERY_OPEN");
                    } else stage=35;
                } else if(stage==35){
                    var w=p.level();
                    // Regression site from the survival camera's first suffocation report.
                    bed=new BlockPos(-38,w.getMinY()+2,57);
                    bore=new BoreProbe(p,bed);
                    p.setItemInHand(HAND,stack("hexagens:bedrock_borer"));
                    check(!use(p,bed).consumesAction(),"Early Borer accepted");
                    grant(server,p,"afterhours_epochs:reactor_controls");
                    var far=server.getLevel(Hexagens.VOID);
                    var rim=new BlockPos(bed.getX()+2,96+bed.getY()-w.getMinY(),bed.getZ());
                    far.setBlockAndUpdate(rim,Hexagens.ORE.defaultBlockState());
                    check(!use(p,bed).consumesAction() && !p.getMainHandItem().isEmpty(),"Borer accepted an occupied landing");
                    far.removeBlock(rim,false);
                    var obstruction=bed.offset(1,2,1);
                    w.setBlockAndUpdate(obstruction,Blocks.STONE.defaultBlockState());
                    check(!use(p,bed).consumesAction() && !p.getMainHandItem().isEmpty(),"Borer accepted obstructed headroom at its edge");
                    w.removeBlock(obstruction,false);
                    clientTicks=0;stage=15;
                } else if(stage==16) {
                    bore.clearCamera(p);
                    check(p.gameMode.useItemOn(p,p.level(),p.getMainHandItem(),HAND,hit(bed)).consumesAction()
                            && p.getMainHandItem().isEmpty(),"Borer placement or consumption");
                    bore.placed(p);
                    p.swing(HAND,net.minecraft.world.item.component.SwingAnimation.DEFAULT,true);
                    stage=1;ticks=0;
                } else if(stage==1 && bore.open(p)) {
                    if(!BoreProbe.filming()) BoreProbe.frame(p,bed.getX()+1.75,bed.getY()+1,bed.getZ()-3.6,Vec3.atCenterOf(bed).add(0,.57,0));
                    clientTicks=0;stage=17;
                } else if(stage==18) {
                    var w=p.level();check(w.getBlockState(bed).is(Hexagens.PORTAL),"Bore did not open");
                    check(w.getBlockState(bed.east()).is(Blocks.DEEPSLATE),"The opening replaced adjacent floor blocks");
                    p.teleportTo(bed.getX()+1.92,bed.getY()+1,bed.getZ()+.5);
                    ticks=0;stage=37;
                } else if(stage==37 && ++ticks>=12) {
                    check(p.level()==server.overworld(),"The gold rim teleported the player");
                    p.teleportTo(bed.getX()+1.59,bed.getY()+1,bed.getZ()+.5);
                    ticks=0;stage=38;
                } else if(stage==38 && p.level()==server.overworld()) {
                    check(++ticks<50,"Walking into the opening from the east did not teleport");
                } else if(stage==38) {
                    check(p.level().dimension().equals(Hexagens.VOID),"Outbound portal edge");
                    var landing=p.blockPosition().below();
                    bore.checkLanding(p);
                    p.teleportTo(landing.getX()+2,landing.getY()+1,landing.getZ()+1);
                    var r=p.level().getChunkSource().randomState();
                    var island=VoidIslands.nearest(r,p.getBlockX(),p.getBlockZ());
                    p.level().getChunk(island.x() >> 4,island.z() >> 4);
                    var top=p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,island.x(),island.z());
                    check(top>30,"Island terrain missing");
                    p.setXRot(-35);stage=2;
                } else if(stage==3) {
                    bore.showLanding(p);clientTicks=0;stage=20;
                } else if(stage==21) {
                    bore.showIsland(p);clientTicks=0;stage=22;
                } else if(stage==23) {
                    bore.returnToPortal(p);
                    ticks=0;stage=39;
                } else if(stage==39 && p.level()!=server.overworld()) {
                    check(++ticks<50,"Walking into the opening from the north did not teleport");
                } else if(stage==39) {
                    check(p.level()==server.overworld() && p.blockPosition().below().equals(bed),"Bore return");
                    System.out.println("AFTERHOURS_PORTAL_EDGE_OK gold rim safe, adjacent floor intact, travel both ways");
                    ticks=0;stage=42;
                } else if(stage==42) {
                    // A dimension change can expose blocks before the destination starts tracking item entities.
                    if (!p.level().areEntitiesActuallyLoadedAndTicking(net.minecraft.world.level.ChunkPos.containing(bed))) {
                        check(++ticks<200,"Return chamber did not start ticking entities");
                        return;
                    }
                    bore.showSamples(p);clientTicks=0;stage=24;
                } else if(stage==44) {
                    bore.showOreProfile(p);clientTicks=0;stage=45;
                } else if(stage==40) {
                    bore.showCrystal(p);clientTicks=0;stage=41;
                } else if(stage==25) {
                    p.teleportTo(bench.getX()+.5,bench.getY(),bench.getZ()+3.5);
                    open(p,p.level(),bench);make(p,Hex.VECTOR);
                    check(owned(p,"hexagens:vector_hex")==1,"Advanced design did not unlock");
                    click(p,Hex.VECTOR,1);p.closeContainer();
                    var rack=bench.east(2);p.level().setBlockAndUpdate(rack,Hexagens.RACK.defaultBlockState());
                    var battery=rack.east();
                    var storage=BuiltInRegistries.BLOCK.getValue(Identifier.parse("energizedpower:creative_battery_box"));
                    p.level().setBlockAndUpdate(battery,storage.defaultBlockState());
                    var source=team.reborn.energy.api.EnergyStorage.SIDED.find(p.level(),battery,Direction.WEST);
                    check(source!=null,"No energy interface on test battery");
                    try(var tx=net.fabricmc.fabric.api.transfer.v1.transaction.Transaction.openOuter()){source.insert(4000,tx);tx.commit();}
                    p.gameMode.useItemOn(p,p.level(),p.getMainHandItem(),HAND,hit(rack));
                    check(HexSuit.charge(p)>28,"Rack failed to draw from battery");
                    stage=4;ticks=0;
                } else if(stage==5 && ++ticks>0){
                    if(!p.getAbilities().mayfly || !HexSuit.enabled(p,Hex.VECTOR)) {
                        check(ticks<120,"Vector did not grant creative flight");return;
                    }
                    p.setItemSlot(EquipmentSlot.CHEST,ItemStack.EMPTY);stage=6;ticks=0;
                } else if(stage==6 && ++ticks>=4){
                    check(!p.getAbilities().mayfly,"Vector flight leaked after unequipping");
                    for(var entry:Hexagens.SUIT.entrySet())p.setItemSlot(entry.getKey(),new ItemStack(entry.getValue()));
                    for(int x=-3;x<=3;x++) for(int z=-4;z<=2;z++)
                        p.level().setBlockAndUpdate(bench.offset(x,-1,z),Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                    p.level().removeBlock(bench.east(2),false);
                    p.level().removeBlock(bench.east(3),false);
                    benchView(p,false);
                    stage=10;
                    var game=Minecraft.getInstance();game.execute(()->{
                        if(!game.gui.hud.isHidden())game.gui.hud.toggle();
                        game.options.setCameraType(CameraType.FIRST_PERSON);game.options.fov().set(43);
                        clientTicks=0;stage=7;
                    });
                } else if(stage==30){
                    benchView(p,true);clientTicks=0;stage=31;
                } else if(stage==32){
                    benchView(p,false);clientTicks=0;stage=33;
                } else if(stage==11){
                    var dais=bench.above(8);
                    for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)
                        p.level().setBlockAndUpdate(dais.offset(x,-1,z),Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                    p.teleportTo(p.level(),dais.getX()+.5,dais.getY(),dais.getZ()+.5,java.util.Set.of(),0,0,true);
                    stage=12;
                } else if(stage==9){
                    gameView(p);
                    charging=new ChargeProbe(p,bench.east(9));clientTicks=0;stage=26;
                } else if(stage==26 && charging.tick(p)){
                    stage=36;
                } else if(stage==29){
                    infinity=new InfinityProbe(p,bench.east(12));stage=43;
                } else if(stage==43 && infinity.tick(p)){
                    System.out.println("AFTERHOURS_HEXAGENS_OK");stage=-1;var game=Minecraft.getInstance();game.execute(game::stop);
                }
            } catch(Throwable error){error.printStackTrace();stage=-1;var game=Minecraft.getInstance();game.execute(game::stop);}
        });
    }
    private void gameView(ServerPlayer p){p.teleportTo(bench.getX()+.5,bench.getY(),bench.getZ()+3.5);}
    private void benchView(ServerPlayer p,boolean rear){
        double z=bench.getZ()+(rear?3.7:-2.65);
        var floor=BlockPos.containing(bench.getX()+.98,bench.getY()-1,z);
        p.level().setBlockAndUpdate(floor,Blocks.POLISHED_DEEPSLATE.defaultBlockState());
        BoreProbe.frame(p,bench.getX()+.98,bench.getY(),z,new Vec3(bench.getX(),bench.getY()+.73,bench.getZ()+.5));
    }
    private static void capture(Minecraft game,String scene){Screenshot.grab(game.gameDirectory,"hexagen-"+scene+".png",game.gameRenderer.mainRenderTarget(),1,c->System.out.println(c.getString()));}
    private static void check(boolean ok,String message){if(!ok)throw new IllegalStateException(message);}
    private static ItemStack stack(String key){return BuiltInRegistries.ITEM.getOptional(Identifier.parse(key)).orElseThrow().getDefaultInstance();}
    private static void grant(MinecraftServer server,ServerPlayer p,String key){server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),"advancement grant "+p.getScoreboardName()+" only "+key);}
    private static BlockHitResult hit(BlockPos pos){return new BlockHitResult(Vec3.atCenterOf(pos).add(0,.5,0),Direction.UP,pos,false);}
    private static InteractionResult use(ServerPlayer p,BlockPos pos){return p.getMainHandItem().useOn(new UseOnContext(p,HAND,hit(pos)));}
    private static void open(ServerPlayer p,ServerLevel w,BlockPos pos){w.getBlockState(pos).useWithoutItem(w,p,hit(pos));check(p.containerMenu instanceof ChestMenu,"No bench at "+pos);}
    private void operate(ServerPlayer p,ServerLevel w,BlockPos pos){open(p,w,pos);p.closeContainer();}
    private void placeBench(ServerPlayer p,ServerLevel w,Direction facing){
        p.setYRot(facing.getOpposite().toYRot());
        w.setBlockAndUpdate(bench.below(),Blocks.STONE.defaultBlockState());
        p.setItemInHand(HAND,stack("hexagens:hex_workbench"));
        check(use(p,bench.below()).consumesAction(),"Cannot place facing "+facing);
    }
    private void testPlacement(ServerPlayer p,ServerLevel w,Direction facing){
        var second=bench.relative(facing.getCounterClockWise());
        w.setBlockAndUpdate(second,Blocks.OBSIDIAN.defaultBlockState());
        w.setBlockAndUpdate(bench.below(),Blocks.STONE.defaultBlockState());
        p.setYRot(facing.getOpposite().toYRot());p.setItemInHand(HAND,stack("hexagens:hex_workbench"));
        check(!use(p,bench.below()).consumesAction() && !p.getMainHandItem().isEmpty() && w.isEmptyBlock(bench)
                && w.getBlockState(second).is(Blocks.OBSIDIAN),"Obstructed footprint "+facing);
        w.removeBlock(second,false);
        for(var broken:new BlockPos[]{bench,second}) {
            placeBench(p,w,facing);
            var left=w.getBlockState(bench);var right=w.getBlockState(second);
            check(left.is(Hexagens.BENCH) && right.is(Hexagens.BENCH) && left.getValue(HorizontalDirectionalBlock.FACING)==facing
                    && right==left.cycle(HexWorkbench.EXTENSION),"Mismatched halves "+facing);
            operate(p,w,bench);operate(p,w,second);
            p.setItemInHand(HAND,new ItemStack(Items.DIAMOND_PICKAXE));
            check(p.gameMode.destroyBlock(broken) && w.isEmptyBlock(bench) && w.isEmptyBlock(second),"Orphaned half "+facing);
            var drops=w.getEntitiesOfClass(ItemEntity.class,new AABB(bench).inflate(3),e->e.getItem().is(Hexagens.BENCH.asItem()));
            check(drops.stream().mapToInt(e->e.getItem().getCount()).sum()==1,"Wrong bench drop count "+facing);
            drops.forEach(ItemEntity::discard);
        }
        System.out.println("AFTERHOURS_HEX_BENCH_OK "+facing);
    }
    private static int owned(ServerPlayer p,String id){var item=stack(id).getItem();return p.getInventory().getNonEquipmentItems().stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum();}
    private static void click(ServerPlayer p,Hex h,int button){p.containerMenu.clicked(h.ordinal(),button,ContainerInput.PICKUP,p);}
    private static void make(ServerPlayer p,Hex h){
        for(String id:new String[]{"hexagens:hex_cell","techreborn:electronic_circuit",h==Hex.VECTOR?"minecraft:elytra":"minecraft:lead"})p.addItem(stack(id));
        if(h.infinity){var sample=stack("hexagens:infinity_shard");sample.setCount(2);p.addItem(sample);}
        click(p,h,0);
    }
}
