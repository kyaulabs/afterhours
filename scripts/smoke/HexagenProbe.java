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
                if(stage==2 && game.level!=null && game.level.dimension().equals(Hexagens.VOID)) {
                    if(!game.gui.hud.isHidden())game.gui.hud.toggle();
                    if(++clientTicks==140) {
                        check(game.gameRenderer.getAppliedPostEffects().contains(Hexagens.id("void_night")), "Void night pass missing");
                        capture(game,"void"); stage=3;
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
                    game.options.fov().set(48);
                    game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);stage=8;
                } else if(stage==8 && ++clientTicks==30) {
                    capture(game,"suit-detail");stage=11;
                } else if(stage==12 && game.player.getY()>=bench.getY()+7) {
                    // Photograph the worn armor at eye level without the third-person collision zoom.
                    photoCamera(game,1.9,1.42,4.1,.98,32);
                    clientTicks=0;stage=13;
                } else if(stage==13 && ++clientTicks==45) {
                    capture(game,"suit");
                    photoCamera(game,0,1.67,2.4,1.67,21);
                    clientTicks=0;stage=14;
                } else if(stage==14 && ++clientTicks==25) {
                    capture(game,"visor");game.setCameraEntity(game.player);stage=9;
                }
            } catch(Throwable error){error.printStackTrace();stage=-1;game.stop();}
        });
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            if(stage<0 || server.getPlayerList().getPlayers().isEmpty())return;
            var p=server.getPlayerList().getPlayers().getFirst();
            try {
                if(stage==0 && ++ticks==50) {
                    check(server.getLevel(Hexagens.VOID)!=null,"Void missing");
                    p.setGameMode(GameType.SURVIVAL);
                    var w=server.overworld(); bench=p.blockPosition().above(9);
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
                    bed=new BlockPos(bench.getX(),w.getMinY()+2,bench.getZ());
                    w.setBlockAndUpdate(bed,Blocks.BEDROCK.defaultBlockState());
                    w.removeBlock(bed.above(),false);w.removeBlock(bed.above(2),false);
                    p.setItemInHand(HAND,stack("hexagens:bedrock_borer"));
                    check(!use(p,bed).consumesAction(),"Early Borer accepted");
                    grant(server,p,"afterhours_epochs:reactor_controls");
                    check(use(p,bed).consumesAction() && p.getMainHandItem().isEmpty(),"Borer placement or consumption");
                    stage=1;ticks=0;
                } else if(stage==1 && ++ticks>=60) {
                    var w=p.level();check(w.getBlockState(bed).is(Hexagens.PORTAL),"Bore did not open");
                    Hexagens.PORTAL.stepOn(w,bed,w.getBlockState(bed),p);
                    check(p.level().dimension().equals(Hexagens.VOID),"Outbound portal");
                    var landing=p.blockPosition().below();
                    check(p.level().getBlockState(landing.offset(-2,0,0)).is(Hexagens.ORE),"Starter ore missing");
                    p.teleportTo(landing.getX()+2,landing.getY()+1,landing.getZ()+1);
                    var r=p.level().getChunkSource().randomState();
                    var island=VoidIslands.nearest(r,p.getBlockX(),p.getBlockZ());
                    p.level().getChunk(island.x() >> 4,island.z() >> 4);
                    var top=p.level().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE,island.x(),island.z());
                    check(top>30,"Island terrain missing");
                    p.setXRot(-35);stage=2;
                } else if(stage==3) {
                    var w=p.level();
                    var landing=new BlockPos(bed.getX(),98,bed.getZ());
                    p.setPortalCooldown(0);
                    Hexagens.PORTAL.stepOn(w,landing,w.getBlockState(landing),p);
                    check(p.level()==server.overworld() && p.blockPosition().below().equals(bed),"Bore return");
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
                    var foot=bench.offset(1,0,-3);
                    for(int x=-3;x<=3;x++) for(int z=-4;z<=2;z++)
                        p.level().setBlockAndUpdate(bench.offset(x,-1,z),Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                    p.level().removeBlock(bench.east(2),false);
                    p.level().removeBlock(bench.east(3),false);
                    p.teleportTo(p.level(),foot.getX()+.8,foot.getY(),foot.getZ()+.8,java.util.Set.of(),38,14,true);
                    stage=10;
                    var game=Minecraft.getInstance();game.execute(()->{
                        if(!game.gui.hud.isHidden())game.gui.hud.toggle();
                        clientTicks=0;stage=7;
                    });
                } else if(stage==11){
                    var dais=bench.above(8);
                    for(int x=-2;x<=2;x++)for(int z=-2;z<=2;z++)
                        p.level().setBlockAndUpdate(dais.offset(x,-1,z),Blocks.POLISHED_DEEPSLATE.defaultBlockState());
                    p.teleportTo(p.level(),dais.getX()+.5,dais.getY(),dais.getZ()+.5,java.util.Set.of(),0,0,true);
                    stage=12;
                } else if(stage==9){
                    System.out.println("AFTERHOURS_HEXAGENS_OK");stage=-1;var game=Minecraft.getInstance();game.execute(game::stop);
                }
            } catch(Throwable error){error.printStackTrace();stage=-1;var game=Minecraft.getInstance();game.execute(game::stop);}
        });
    }
    private static void capture(Minecraft game,String scene){Screenshot.grab(game.gameDirectory,"hexagen-"+scene+".png",game.gameRenderer.mainRenderTarget(),1,c->System.out.println(c.getString()));}
    private static void photoCamera(Minecraft game,double x,double eyeHeight,double z,double targetHeight,int fov){
        var feet=game.player.position();
        var camera=new net.minecraft.world.entity.decoration.ArmorStand(game.level,feet.x+x,feet.y,feet.z+z);
        // FirstPerson extracts the camera entity even when it is outside the level's entity list.
        camera.setId(Integer.MAX_VALUE);
        camera.setInvisible(true);
        camera.snapTo(feet.x+x,feet.y+eyeHeight-camera.getEyeHeight(),feet.z+z);
        camera.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,feet.add(0,targetHeight,0));
        camera.setOldPosAndRot();
        game.options.setCameraType(CameraType.FIRST_PERSON);
        game.options.fov().set(fov);
        game.setCameraEntity(camera);
    }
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
