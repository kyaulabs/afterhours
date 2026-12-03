package net.kyaulabs.hexagens;

import java.util.HashSet;
import java.util.Set;
import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.kyaulabs.hexagens.client.VoidAirHud;
import net.minecraft.client.*;
import net.minecraft.client.CameraType;
import net.minecraft.world.entity.EquipmentSlot;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class LifeSupportView {
    private static final Set<Integer> shots=new HashSet<>();
    private static int ticks, sealFrames;
    private static int lastSeconds=-1, stableTicks;
    private static boolean listening, entered;

    static void tick(Minecraft game,String name) {
        boolean owner=name.equals("HexTester");
        if(!listening) {
            listening=true;
            game.getSoundManager().addListener((sound,event,distance)->{
                if(sound.getIdentifier().equals(Hexagens.id("void_countdown"))) ticks++;
            });
        }
        var p=game.player;
        if(!p.level().dimension().equals(Hexagens.VOID))return;
        game.gui.toastManager().clear();
        game.gui.hud.getChat().clearMessages(false);
        int seconds=((AttachmentTarget)p).getAttachedOrElse(VoidAir.HUD_SECONDS,-1);
        stableTicks=seconds==lastSeconds ? stableTicks+1 : 0;
        lastSeconds=seconds;
        if(!owner)check(seconds==-1 && ticks==0,"Witness received the exposed player's HUD or ticks");
        if(owner && seconds>=0) {
            if(!entered) {
                check(seconds>=297 && seconds<=300,"Client initialized an incorrect air timer: "+seconds);
                entered=true;mark("air-first");
            }
            if(seconds>10)check(ticks==0,"Countdown sound before 0:10");
            // The render target can still contain the previous number on the network update tick.
            if(stableTicks>=4 && (seconds==31 || seconds==30 || seconds==10 || seconds==0 || seconds==300) && shots.add(seconds)){
                check(VoidAirHud.color(seconds)==(seconds>30?0xffffffff:0xffff5555),"Wrong timer color at "+seconds);
                shot(game,"timer-"+seconds);
            }
            if(seconds==0 && ticks==10)mark("air-zero");
        }
        if(has("air-sealed") && !has("sealed-"+name)) {
            var subject=owner?p:game.level.players().stream().filter(player->player.getScoreboardName().equals("HexTester")).findFirst().orElse(null);
            if(subject==null || (HexSuit.get(subject.getItemBySlot(EquipmentSlot.HEAD),"installed")&Hex.LIFE_SUPPORT.bit())==0 || seconds!=-1)return;
            if(owner)game.options.setCameraType(CameraType.THIRD_PERSON_FRONT);
            game.options.fov().set(40);
            if(++sealFrames<14)return;
            shot(game,"sealed");mark("sealed-"+name);
        }
        if(has("sealed-"+name) && owner && seconds>=0)game.options.setCameraType(CameraType.FIRST_PERSON);
        if(has("air-safe") && seconds==-1) {
            check(ticks==(owner?10:0),"Incorrect number of audible ticks: "+ticks);
            if(owner)check(shots.containsAll(Set.of(31,30,10,0)),"Missing warning thresholds");
            mark("safe-"+name);
        }
    }
    private static void shot(Minecraft game,String title) {
        Screenshot.grab(game.gameDirectory,"void-air-"+title+".png",game.gameRenderer.mainRenderTarget(),1,c->{});
    }
}
