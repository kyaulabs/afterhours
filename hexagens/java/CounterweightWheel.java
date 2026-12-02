package net.kyaulabs.hexagens.client;

import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.*;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.ItemStack;

final class CounterweightWheel extends Screen {
    private final int slot;
    private final KeyMapping key;
    private final Counterweight.Mode[] modes=Counterweight.Mode.values();
    private final ItemStack[] icons=new ItemStack[modes.length];
    private final Identifier[] sectors=new Identifier[modes.length];
    CounterweightWheel(int slot, KeyMapping key) {
        super(Component.translatable("item.hexagens.counterweight"));
        this.slot=slot;
        this.key=key;
        for (var mode:modes) {
            var stack=Hexagens.COUNTERWEIGHT.getDefaultInstance();
            Counterweight.select(stack,mode);
            icons[mode.ordinal()]=stack;
            sectors[mode.ordinal()]=Hexagens.id("textures/gui/counterweight_"+mode.key+".png");
        }
    }
    @Override public boolean isPauseScreen(){return false;}
    private boolean holdingTool() {
        return minecraft.player!=null && minecraft.player.getInventory().getSelectedSlot()==slot
                && minecraft.player.getMainHandItem().is(Hexagens.COUNTERWEIGHT);
    }
    @Override public void tick(){if(!holdingTool())onClose();}
    private int sector(double x,double y) {
        double dx=x-width/2,dy=y-height/2;
        if (dx*dx+dy*dy<17*17) return -1;
        return Math.abs(dx)>Math.abs(dy) ? (dx>0?1:3) : (dy>0?2:0);
    }
    private void choose(double x,double y) {
        int target=sector(x,y);
        if (target>=0 && holdingTool()) ClientPlayNetworking.send(new CounterweightInput(slot,target));
        onClose();
    }
    private void release() {
        var window=minecraft.getWindow();
        choose(minecraft.mouseHandler.getScaledXPos(window),minecraft.mouseHandler.getScaledYPos(window));
    }
    @Override public boolean keyReleased(KeyEvent event) {
        if(key.matches(event)){release();return true;}
        return super.keyReleased(event);
    }
    @Override public boolean mouseReleased(MouseButtonEvent event) {
        if(key.matchesMouse(event)){release();return true;}
        return super.mouseReleased(event);
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean twice) {
        if(event.button()==0){choose(event.x(),event.y());return true;}
        return super.mouseClicked(event,twice);
    }
    @Override public void extractRenderState(GuiGraphicsExtractor g,int mx,int my,float partial) {
        if(!holdingTool())return;
        int cx=width/2,cy=height/2;
        int hover=sector(mx,my), active=Counterweight.mode(minecraft.player.getMainHandItem()).ordinal();
        for(int i=0;i<modes.length;i++){
            int tint=i==hover?0xffffcf8b:i==active?0xff65e0dc:0xff8994a2;
            g.blit(RenderPipelines.GUI_TEXTURED,sectors[i],cx-54,cy-54,0,0,108,108,108,108,108,108,tint);
            int dx=i==1?35:i==3?-35:0,dy=i==0?-35:i==2?35:0;
            g.item(icons[i],cx+dx-8,cy+dy-8);
        }
        g.centeredText(font,modes[hover<0?active:hover].label(),cx,cy+59,0xffffffff);
    }
}
