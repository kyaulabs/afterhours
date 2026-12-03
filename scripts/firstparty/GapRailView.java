package net.kyaulabs.hexagens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.Direction;
import net.minecraft.world.phys.*;
import net.minecraft.world.entity.vehicle.minecart.AbstractMinecart;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class GapRailView {
    private static int frames;
    static void tick(Minecraft game,String name) {
        if(!game.level.dimension().equals(Hexagens.VOID) || game.gui.screen()!=null)return;
        boolean owner=name.equals("HexTester");
        var track=owner ? GapRailTrial.A : GapRailTrial.B;
        var pos=GapRail.part(track,owner ? Direction.NORTH : Direction.SOUTH,0);
        if(!(game.level.getBlockEntity(pos) instanceof GapRail.Dock dock))return;
        if(has("gap-ridden") && owner && game.player.getVehicle() instanceof InfinitumCart && game.player.distanceToSqr(Vec3.atCenterOf(GapRailTrial.B))<25)
            mark("gap-ridden-"+name);
        if(!has("gap-ready") || has("gap-arrived"))return;
        var look=Vec3.atCenterOf(track).add(0,.9,0).subtract(game.player.getEyePosition());
        game.player.setYRot((float)Math.toDegrees(Math.atan2(-look.x,look.z)));
        game.player.setXRot((float)-Math.toDegrees(Math.atan2(look.y,look.horizontalDistance())));
        game.gui.toastManager().clear(); game.gui.hud.clearTitles();
        if (!game.gui.hud.isHidden()) game.gui.hud.toggle();
        if(++frames<20)return;
        if(owner && game.level.getEntitiesOfClass(AbstractMinecart.class,new AABB(track),InfinitumCart::equipped).isEmpty())return;
        if(!has("gap-ready-"+name)) {
            Screenshot.grab(game.gameDirectory,"gap-terminal.png",game.gameRenderer.mainRenderTarget(),1,c->{});
            mark("gap-ready-"+name);
        }
        float progress=dock.progress(0);
        if(progress>=.43 && progress<.8 && !has("gap-scan-"+name)) {
            Screenshot.grab(game.gameDirectory,"gap-transfer.png",game.gameRenderer.mainRenderTarget(),1,c->{});
            mark("gap-scan-"+name);
        }
    }
}
