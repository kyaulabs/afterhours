package net.kyaulabs.hexagens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.world.phys.Vec3;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class AnglerView {
    private static int readyTicks, last=-1;
    private static long start=-1;
    private static boolean aligned, open, closed;
    static void tick(Minecraft game,String name) {
        if (!has("fish-ready") || !game.level.dimension().equals(Hexagens.VOID)) return;
        var player=game.player;
        var nearby=game.level.getEntitiesOfClass(VoidAngler.class,player.getBoundingBox().inflate(16));
        if (nearby.isEmpty()) return;
        var fish=nearby.getFirst();
        boolean owner=name.equals("HexTester");
        if (!owner && readyTicks==0) game.options.fov().set(48);
        // Look from the actual player and from an oblique second-player viewpoint throughout the same attack.
        Vec3 aim=owner ? new Vec3(100.5,121.0,95.85) : new Vec3(100.5,121.3,95.3);
        Vec3 d=aim.subtract(player.getEyePosition());
        player.setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));
        player.setXRot((float)-Math.toDegrees(Math.atan2(d.y,Math.hypot(d.x,d.z))));
        game.gui.toastManager().clear();
        game.gui.hud.getChat().clearMessages(false);
        if (game.gui.screen()!=null) return;
        if (++readyTicks==25) {
            Screenshot.grab(game.gameDirectory,"angler-ready.png",game.gameRenderer.mainRenderTarget(),1,c->{});
            mark("view-"+name);
        }
        if (fish.attackStart()<0 || has("attack-"+name)) return;
        if (start<0) start=fish.attackStart();
        check(start==fish.attackStart(),"Client changed synchronized attack timestamp");
        int age=(int)(game.level.getGameTime()-start);
        if (age<0 || age==last) return;
        last=age;
        int frame=Math.round(fish.attackFrame(0));
        aligned |= frame>=28 && frame<=38;
        open |= frame>=46 && frame<=51;
        closed |= frame>=53 && frame<=59;
        if (age<=79) {
            Screenshot.grab(game.gameDirectory,String.format(java.util.Locale.ROOT,"angler-%03d.png",age),
                    game.gameRenderer.mainRenderTarget(),1,c->{});
        }
        if(age>=78) {
            check(aligned && open && closed,"Missing warning, open jaw or contact on "+name);
            System.out.println("AFTERHOURS_ANGLER_VIEW "+name+" start="+start+" aligned/open/contact=true");
            mark("saw-"+name+"-"+start);
            mark("attack-"+name);
        }
    }
}
