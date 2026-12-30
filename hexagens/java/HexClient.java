package net.kyaulabs.hexagens.client;

import java.util.*;
import com.mojang.blaze3d.platform.InputConstants;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;

public final class HexClient implements ClientModInitializer {
    private static KeyMapping wheel;
    private static KeyMapping binding(String key,int code) {
        return KeyMappingHelper.registerKeyMapping(new KeyMapping("key.hexagens."+key,code,KeyMapping.Category.GAMEPLAY));
    }
    @Override public void onInitializeClient() {
        for(var kind:PhaseHardware.Kind.values())
            net.minecraft.client.gui.screens.MenuScreens.register(PhaseMenu.type(kind),PhaseScreen::new);
        AttachmentMotion.register();
        VoidAirHud.register();
        MachinedModel.register();
        PhasePipeModel.register();
        BorerDeploymentRenderer.register();
        GapProjection.register();
        VoidAnglerRenderer.register();
        HuntRenderer.register();
        net.fabricmc.fabric.api.client.rendering.v1.EntityRendererRegistry.register(InfinitumCart.TYPE,
                ctx -> new net.minecraft.client.renderer.entity.MinecartRenderer(ctx,net.minecraft.client.model.geom.ModelLayers.MINECART));
        HexBenchPanel.register();
        wheel=binding("wheel",InputConstants.KEY_V);
        var toolWheel=binding("counterweight",InputConstants.KEY_Y);
        var burst=binding("burst",InputConstants.KEY_B);
        var recall=binding("recall",InputConstants.UNKNOWN.getValue());
        ClientTickEvents.END_CLIENT_TICK.register(game -> {
            while (toolWheel.consumeClick()) if (game.player!=null && game.gui.screen()==null) {
                int slot=game.player.getInventory().getSelectedSlot();
                var held=game.player.getMainHandItem();
                if (held.is(Hexagens.COUNTERWEIGHT)) game.gui.setScreen(new CounterweightWheel(slot,toolWheel));
                else if (held.is(Hexagens.SWORD)) ClientPlayNetworking.send(new CounterweightInput(slot,CounterweightInput.SWORD_TOGGLE));
            }
            while (wheel.consumeClick()) if(game.player!=null && game.gui.screen()==null
                    && Hexagens.SUIT.keySet().stream().anyMatch(s->!HexSuit.piece(game.player,s).isEmpty())) game.gui.setScreen(new Wheel());
            while(burst.consumeClick()) if(game.player!=null && game.gui.screen()==null) send(HexInput.BURST);
            while(recall.consumeClick()) if(game.player!=null && game.gui.screen()==null) send(HexInput.RECALL);
        });
    }
    static void send(int command){ClientPlayNetworking.send(new HexInput(command));}

    private static final class Wheel extends Screen {
        private final Hex[] sockets=new Hex[9];
        private static final List<EquipmentSlot> slots=List.of(EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET);
        private int hover=-1;
        Wheel(){super(Component.literal("Hex Wheel"));}
        @Override public boolean isPauseScreen(){return false;}
        @Override public boolean keyReleased(KeyEvent event){if(wheel.matches(event)){onClose();return true;}return super.keyReleased(event);}
        @Override public boolean mouseReleased(MouseButtonEvent event){if(wheel.matchesMouse(event)){onClose();return true;}return super.mouseReleased(event);}
        @Override public boolean mouseClicked(MouseButtonEvent event,boolean twice){
            readSockets();
            int target=hit(event.x(),event.y());
            if(event.button()==0 && target>=0){
                if(target==9)send(HexInput.RESERVE);
                else if(sockets[target]!=null)send(sockets[target].ordinal());
                return true;
            }
            return super.mouseClicked(event,twice);
        }
        private int hit(double mx,double my) {
            int cx=width/2, cy=height/2-7, radius=Math.min(64,Math.min(width,height)/4);
            for(int i=0;i<9;i++){
                double angle=i*Math.PI/4-Math.PI/2;
                int x=cx+(i==8?0:(int)(radius*Math.cos(angle))), y=cy+(i==8?0:(int)(radius*Math.sin(angle)));
                if(Math.abs(mx-x)<=13 && Math.abs(my-y)<=13)return i;
            }
            int bottom=cy+radius+18;
            return HexSuit.enabled(minecraft.player,Hex.RECALL) && Math.abs(mx-cx)<65 && my>=bottom+16 && my<=bottom+28 ? 9 : -1;
        }
        private void readSockets() {
            var p=minecraft.player;if(p==null)return;
            Arrays.fill(sockets,null);
            for(int i=0;i<slots.size();i++){
                int index=i*2, mask=HexSuit.get(HexSuit.piece(p,slots.get(i)),"installed");
                for(var h:Hex.values()) if(h!=Hex.LIFE_SUPPORT && h.slot==slots.get(i) && (mask & h.bit())!=0){
                    if(h==Hex.VECTOR)sockets[8]=h; else if(index<i*2+2)sockets[index++]=h;
                }
            }
        }
        @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial) {
            var p=minecraft.player;if(p==null)return;
            readSockets();
            int cx=width/2,cy=height/2-7;
            int radius=Math.min(64,Math.min(width,height)/4);
            hover=-1;
            for(int i=0;i<sockets.length;i++) {
                double angle=i*Math.PI/4-Math.PI/2;
                int x=cx+(i==8?0:(int)(radius*Math.cos(angle))), y=cy+(i==8?0:(int)(radius*Math.sin(angle)));
                var hex=sockets[i]; boolean pointed=Math.abs(mx-x)<=13 && Math.abs(my-y)<=13;
                if(pointed)hover=i;
                int color=hex==null?0xff41464c:!HexSuit.enabled(p,hex)?0xff86929c:HexSuit.powered(p,hex)?0xff5de1de:0xffe5a953;
                g.fill(x-13,y-13,x+13,y+13,pointed?0xffffd88a:color);g.fill(x-11,y-11,x+11,y+11,0xed17222c);
                if(hex!=null)g.item(Hexagens.MODULES.get(hex).getDefaultInstance(),x-8,y-8);
            }
            int cap=slots.stream().map(s->HexSuit.piece(p,s)).filter(s->!s.isEmpty()).mapToInt(HexSuit::capacity).sum();
            cap+=InfinityBattery.readyCapacity(p);
            int bottom=cy+radius+18, charge=HexSuit.charge(p);
            g.fill(cx-50,bottom,cx+50,bottom+3,0xff44505b);
            g.fill(cx-50,bottom,cx-50+100*charge/Math.max(1,cap),bottom+3,0xff57c7c6);
            g.centeredText(font,charge+" / "+cap+" E",cx,bottom+6,0xff000000 | Hex.ENERGY_COLOR);
            if(HexSuit.enabled(p,Hex.RECALL)){
                g.centeredText(font,HexSuit.reserve(p)>0?"Recall reserve held":"Recall reserve released",cx,bottom+17,0xffffcc78);
                if(Math.abs(mx-cx)<65 && my>=bottom+16 && my<=bottom+28)hover=9;
            }
            if(hover>=0 && hover<9 && sockets[hover]!=null) {
                var h=sockets[hover];
                g.centeredText(font,Hexagens.MODULES.get(h).getDefaultInstance().getHoverName(),cx,cy-radius-32,0xffffffff);
                g.centeredText(font,!HexSuit.enabled(p,h)?"Off":HexSuit.powered(p,h)?"On":"Power limited",cx,cy-radius-21,0xffffce88);
            }
        }
    }
}
