package net.kyaulabs.hexagens;

import java.lang.reflect.Field;
import java.util.HashSet;
import java.util.Set;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kyaulabs.afterhours.client.EpochJournalScreen;
import net.kyaulabs.relics.Echoes;
import net.kyaulabs.relics.client.MemoryPlayback;
import net.minecraft.client.*;
import net.minecraft.client.gui.Hud;
import net.minecraft.client.gui.screens.*;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import static net.kyaulabs.hexagens.SessionProbe.*;

public final class SessionClient implements ClientModInitializer {
    private final Set<String> sent=new HashSet<>();
    private int focused;
    private int chargeViewTicks;
    private boolean falling;
    private boolean listening;
    private int motorStrokes;
    private boolean started, failed;
    @Override public void onInitializeClient() {
        ClientTickEvents.END_CLIENT_TICK.register(game->{
            if(failed)return;
            try { tick(game); } catch(Throwable e){failed=true;fail("client-"+game.getUser().getName(),e);}
        });
    }

    private void tick(Minecraft game) throws ReflectiveOperationException {
        if(has("passed")) {game.stop();return;}
        if(!started && game.gui.screen() instanceof TitleScreen title){
            started=true;
            if(multiplayer){
                String endpoint="127.0.0.1:"+System.getProperty("afterhours.qa.port");
                ConnectScreen.startConnecting(title,game,ServerAddress.parseString(endpoint),
                        new ServerData("AfterHours QA",endpoint,ServerData.Type.OTHER),false,null);
            } else game.createWorldOpenFlows().createFreshLevel("AfterHoursQA",MinecraftServer.DEMO_SETTINGS,WorldOptions.DEMO_OPTIONS,
                    WorldPresets::createNormalWorldDimensions,title);
            return;
        }
        if(started && game.gui.screen() instanceof DisconnectedScreen disconnected)
            throw new IllegalStateException("Minecraft disconnected: "+disconnected.getNarrationMessage().getString());
        var p=game.player;
        if(p==null || game.level==null || game.getConnection()==null)return;
        String name=game.getUser().getName();
        boolean owner=name.equals("HexTester");
        // Let the first world render before the air trial transfers both players to another dimension.
        if(game.gui.screen()==null && (!(signals.endsWith("air") || signals.endsWith("hunts")) || p.tickCount>=80))mark("joined-"+name);
        if(!has("joined-"+name))return;
        if (signals.endsWith("graves")) return;
        if (signals.endsWith("rack")) { PhaseRackView.tick(game,name); return; }
        if (signals.endsWith("trident")) { TridentView.tick(game,name); return; }
        if (signals.endsWith("gap")) { GapRailView.tick(game,name); return; }
        if (signals.endsWith("hunts")) { HuntView.tick(game,name);return; }
        if (signals.endsWith("air")) { LifeSupportView.tick(game,name); return; }
        if(has("pose-installed")) { AttachmentView.tick(game,name); return; }
        if (signals.endsWith("angler")) {
            AnglerView.tick(game, name);
            return;
        }
        if(!listening){
            listening=true;
            game.getSoundManager().addListener((instance,event,distance)->{
                if(has("drill") && instance.getIdentifier().equals(Hexagens.id("block.bedrock_borer.motor"))
                        && instance.getSound().getLocation().equals(Hexagens.id("block/auger_motor")) && ++motorStrokes==2)
                    mark("motor-"+name);
            });
        }
        if(multiplayer)check(game.getSingleplayerServer()==null,"Connected to an integrated server");
        if(reload){
            if(!completed(game,"journal") || completed(game,"bench")!=owner)return;
            if(owner && (!p.getMainHandItem().is(Hexagens.COUNTERWEIGHT) || Counterweight.mode(p.getMainHandItem())!=Counterweight.Mode.HOE))return;
            mark("reloaded-"+name);return;
        }
        if(owner && has("charge-bars") && !has("charge-bars-seen")){
            for(int i=0;i<EquipmentPowerTrial.TOOLS.size();i++){
                for(int slot:new int[]{i,9+i}){
                    var stack=p.getInventory().getItem(slot);
                    if(!(stack.getItem() instanceof EnergyGear gear) || gear.getStoredEnergy(stack)!=EquipmentPowerTrial.HAND_CHARGE[i])return;
                    check(stack.isBarVisible(),"Missing inventory bar in slot "+slot);
                }
            }
            for(int i=0;i<EquipmentPowerTrial.SLOTS.size();i++){
                var stack=p.getItemBySlot(EquipmentPowerTrial.SLOTS.get(i));
                if(!(stack.getItem() instanceof HexArmor armor) || armor.getStoredEnergy(stack)!=EquipmentPowerTrial.ARMOR_CHARGE[i])return;
                check(stack.isBarVisible(),"Missing equipment bar on "+stack);
            }
            chargeViewTicks++;
            game.gui.toastManager().clear();
            game.gui.hud.clearTitles();
            game.gui.hud.getChat().clearMessages(false);
            check(!overlay(game).endsWith(" E"),"Charging rack printed energy above the hotbar: "+overlay(game));
            if(chargeViewTicks==1)game.gui.setScreen(new InventoryScreen(p));
            if(game.gui.screen() instanceof InventoryScreen screen){
                int left=(screen.width-176)/2, top=(screen.height-166)/2;
                if(chargeViewTicks==2)point(game,screen,left+36,top+36);
                if(chargeViewTicks>=16 && chargeViewTicks<=150){
                    int sample=(chargeViewTicks-16)/15;
                    int row=sample/3, step=sample%3;
                    var slot=screen.getMenu().getSlot(EquipmentPowerTrial.PREVIEW_SLOTS[row]+step);
                    if(chargeViewTicks%15==1)point(game,screen,left+slot.x+8,top+slot.y+8);
                    if(chargeViewTicks%15==0){
                        var stack=slot.getItem();
                        int capacity=java.util.List.of(64000,8000,256000).get(row);
                        String expected=String.format(java.util.Locale.ROOT,"%,d / %,d E  (%d%%)",capacity*step/2,capacity,step*50);
                        var tooltip=stack.getTooltipLines(net.minecraft.world.item.Item.TooltipContext.of(game.level),p,net.minecraft.world.item.TooltipFlag.NORMAL);
                        check(tooltip.stream().anyMatch(line->line.getString().contains(expected)),"Unexpected charge tooltip: "+tooltip);
                        check(stack.getBarWidth()==java.util.List.of(0,7,13).get(step),"Incorrect bar on "+stack);
                        chargeShot(game,java.util.List.of("","armor-","battery-").get(row)+java.util.List.of("empty","half","full").get(step));
                    }
                }
            }
            if(chargeViewTicks==15)chargeShot(game,"inventory");
            if(chargeViewTicks==151){game.gui.setScreen(null);p.getInventory().setSelectedSlot(1);}
            if(chargeViewTicks==155)p.getInventory().setSelectedSlot(0);
            if(chargeViewTicks==165){
                check(highlightTime(game)>0 && p.getMainHandItem().getHoverName().getString().equals("Infinity Pickaxe"),"Missing native pickaxe name");
                chargeShot(game,"hotbar");
            }
            if(chargeViewTicks>165 && highlightTime(game)==0)mark("charge-bars-seen");
            return;
        }
        if(owner && has("fall-brake") && !has("fall-braked") && !p.onGround()
                && p.hasEffect(net.minecraft.world.effect.MobEffects.SLOW_FALLING))mark("fall-braked");
        if(owner && has("fall-anchor") && !has("fall-anchored") && HexSuit.enabled(p,Hex.ANCHOR)){
            game.options.keyShift.setDown(true);
            double speed=p.getDeltaMovement().y;
            if(speed<-.30)falling=true;
            if(falling && !p.onGround() && speed>-.25 && HexSuit.charge(p)<5000){
                game.options.keyShift.setDown(false);mark("fall-anchored");
            }
        }
        if(has("journal") && !has("journal-"+name) && completed(game,"journal") && completed(game,"bench")==owner){
            if(game.gui.screen()==null && sent.add("journal"))KeyMapping.click(InputConstants.getKey("key.keyboard.j"));
            if(game.gui.screen() instanceof EpochJournalScreen journal){
                journal.onClose();mark("journal-"+name);
            }
        }
        for(var hex:Hex.values()){
            if(!has("on-"+hex) || has("off-"+hex) && sent.contains("off-"+hex))continue;
            if(owner){
                if((HexSuit.get(HexSuit.piece(p,hex.slot),"installed")&hex.bit())==0)continue;
                if(sent.add("on-"+hex))ClientPlayNetworking.send(new HexInput(hex.ordinal()));
                if(has("effect-"+hex) && HexSuit.enabled(p,hex) && !has("saw-"+hex)){
                    boolean saw=switch(hex){
                        case ASSAY -> overlay(game).contains("Lapis Lazuli Block") || overlay(game).contains("Block of Lapis Lazuli");
                        case SURVEYOR -> game.level.dimension().equals(Hexagens.VOID) && overlay(game).contains("Star fix");
                        case THREAT -> targetGlow(game,true);
                        case VECTOR -> p.getAbilities().mayfly;
                        default -> true;
                    };
                    if(saw)mark("saw-"+hex);
                }
                if(has("off-"+hex) && sent.add("off-"+hex))ClientPlayNetworking.send(new HexInput(hex.ordinal()));
            } else if(hex==Hex.THREAT && has("effect-"+hex) && targetGlow(game,false))mark("private-threat");
        }
        if(!owner && has("camera-HexTester") && !has("lens-b")){
            check(!MemoryPlayback.isPlaying(),"A nearby lens pulled the spectator's camera");mark("private-camera");
        }
        String lensSignal=owner?"lens-a":"lens-b";
        if(has(lensSignal) && !has("folio") && p.getMainHandItem().is(Echoes.LENS)){
            if(!sent.contains("focus") && game.gui.screen()==null){
                game.options.keyUse.setDown(true);
                game.gameMode.useItem(p,InteractionHand.MAIN_HAND);
                sent.add("focus");
            }
            if(sent.contains("focus") && !sent.contains("played")){
                game.options.keyUse.setDown(true);
                if(MemoryPlayback.isPlaying()){
                    game.options.keyUse.setDown(false);
                    mark("camera-"+name); sent.add("played");
                }
            }
            if(!owner && sent.contains("played") && ++focused==15){
                MemoryPlayback.dismiss();
                check(!MemoryPlayback.isPlaying(),"Escape path did not release witness camera");mark("dismissed-"+name);
            }
        }
        if(has("folio") && !has("folio-"+name)){
            if(owner && game.gui.screen() instanceof BookViewScreen book){book.onClose();mark("folio-"+name);}
            if(!owner){check(!(game.gui.screen() instanceof BookViewScreen),"Witness saw the owner's field notes");mark("private-folio");}
        }
        if(Boolean.getBoolean("afterhours.qa.atlas") && has("folio-HexTester") && !has("atlas-done")){
            for(String site:atlasSites){
                if(!has("site-"+site))continue;
                if(owner && !has("watched-"+site) && p.getMainHandItem().is(Echoes.LENS)){
                    if(MemoryPlayback.isPlaying() && MemoryPlayback.shot(0)!=null){
                        game.options.keyUse.setDown(false);mark("watched-"+site);
                    } else {
                        game.options.keyUse.setDown(true);
                        if(!p.isUsingItem())game.gameMode.useItem(p,InteractionHand.MAIN_HAND);
                    }
                } else if(!owner && has("watched-"+site) && !has("private-"+site)){
                    check(!MemoryPlayback.isPlaying(),"Bystander camera changed at "+site);mark("private-"+site);
                }
            }
        }
        if(has("drill") && !has("drill-"+name)){
            for(var at:BlockPos.betweenClosed(p.blockPosition().offset(-4,-2,-4),p.blockPosition().offset(4,2,4))) {
                if(game.level.getBlockEntity(at) instanceof DeployingBorer.Hinges hinges && hinges.animationTick(0)>12)
                    mark("unfold-"+name);
                if(game.level.getBlockState(at).is(Hexagens.DRILL)){mark("drill-"+name);break;}
            }
        }
        if(has("drill") && owner && game.level.dimension().equals(Hexagens.VOID))mark("void-"+name);
        if(owner && has("void-"+name) && game.level.dimension().equals(Level.OVERWORLD))mark("back-"+name);
        if(owner && has("cutter") && p.getMainHandItem().is(Hexagens.COUNTERWEIGHT)){
            if(sent.add("cutter"))ClientPlayNetworking.send(new CounterweightInput(p.getInventory().getSelectedSlot(),Counterweight.Mode.HOE.ordinal()));
            if(Counterweight.mode(p.getMainHandItem())==Counterweight.Mode.HOE)mark("cutter-"+name);
        }
    }
    private static boolean completed(Minecraft game,String quest){
        return game.getConnection().getAdvancements().progress().entrySet().stream().anyMatch(e->
                e.getKey().id().equals(Identifier.parse("afterhours_epochs:"+quest)) && e.getValue().isDone());
    }
    private static void chargeShot(Minecraft game,String view){
        Screenshot.grab(game.gameDirectory,"energy-bars-"+view+".png",game.gameRenderer.mainRenderTarget(),1,c->{});
    }
    static void point(Minecraft game,Screen screen,int x,int y){
        var window=game.getWindow();
        game.mouseHandler.onMove(window.handle(),x*window.getScreenWidth()/(double)screen.width,
                y*window.getScreenHeight()/(double)screen.height,0,0);
    }
    private static int highlightTime(Minecraft game) throws ReflectiveOperationException {
        var timer=Hud.class.getDeclaredField("toolHighlightTimer");timer.setAccessible(true);
        return timer.getInt(game.gui.hud);
    }
    private static final java.util.List<String> atlasSites=java.util.stream.Stream.concat(
            net.kyaulabs.relics.FieldNotes.SITES.keySet().stream().filter(s->!s.equals(net.kyaulabs.relics.FieldNotes.LIFT)),
            java.util.stream.Stream.of(net.kyaulabs.relics.Meridian.ID)).toList();
    private static String overlay(Minecraft game) throws ReflectiveOperationException {
        Field field=Hud.class.getDeclaredField("overlayMessageString");field.setAccessible(true);
        var text=(Component)field.get(game.gui.hud);return text==null?"":text.getString();
    }
    private static boolean targetGlow(Minecraft game,boolean expect){
        for(var e:game.level.entitiesForRendering()) if(e.hasCustomName() && e.getCustomName().getString().equals("HexTestTarget"))
            return game.shouldEntityAppearGlowing(e)==expect;
        return false;
    }
}
