package net.kyaulabs.hexagens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.registries.BuiltInRegistries;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class LiquidTrialView {
    private static int index,frames;
    static void tick(Minecraft game,String name){
        if(index>=LiquidTrial.SAMPLES.length || game.gui.screen()!=null)return;
        String id=LiquidTrial.SAMPLES[index];
        if(!has("fluid-ready-"+id) || !(game.level.getBlockEntity(LiquidTrial.MID) instanceof LiquidPipe.Glass))return;
        var flow=LiquidTrial.sample(game.level,LiquidTrial.MID);
        if(id.equals("empty")?flow!=null:flow==null || !BuiltInRegistries.FLUID.getKey(flow.fluid().getFluid()).equals(LiquidTrial.fluidId(id)))return;
        if(LiquidTrial.sample(game.level,LiquidTrial.MID.south())!=null)return;
        game.options.fov().set(37);
        if(++frames<26)return;
        frames=0;index++;
        Screenshot.grab(game.gameDirectory,"phase-flow-"+id+".png",game.gameRenderer.mainRenderTarget(),1,c->mark("fluid-"+id+"-"+name));
    }
}
