package net.kyaulabs.hexagens;

import net.minecraft.client.*;
import net.minecraft.world.phys.Vec3;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class HuntView {
    private static int benchTicks, viewTicks;
    static void tick(Minecraft game,String name) {
        if (name.equals("HexWitness") && has("bench-evercoil") && !has("witness-recipe") && game.gui.screen() == null) {
            var journal = new net.kyaulabs.afterhours.client.EpochJournalScreen(null, "end_game");
            game.gui.setScreen(journal);
            var node = journal.children().stream().filter(net.minecraft.client.gui.components.Button.class::isInstance)
                    .map(net.minecraft.client.gui.components.Button.class::cast)
                    .filter(button -> button.getMessage().getString().equals("Draw up Evercoil")).findFirst().orElseThrow();
            node.onPress(new net.minecraft.client.input.KeyEvent(com.mojang.blaze3d.platform.InputConstants.KEY_RETURN, 0, 0));
            String entry = journal.getNarrationMessage().getString();
            check(entry.contains("Seam Bait") && entry.contains("1 × Angler Lure") && entry.contains("Void Angler"),
                    "Bystander cannot read the Angler ingredient source");
            journal.onClose();
            mark("witness-recipe");
        }
        if(name.equals("HexTester") && game.gui.screen() instanceof net.minecraft.client.gui.screens.inventory.ContainerScreen screen) {
            for(var hunt:VoidHunt.values()){
                if(!has("bench-"+hunt.id) || has("crafted-"+hunt.id))continue;
                var menu=screen.getMenu();
                for(var design:VoidHunt.values()){
                    if(!menu.getSlot(VoidHunt.FIRST_SLOT+design.ordinal()).getItem().is(design.summonItem))return;
                }
                int index=VoidHunt.FIRST_SLOT+hunt.ordinal();
                var slot=menu.getSlot(index);
                if(++benchTicks==1)SessionClient.point(game,screen,(screen.width-176)/2+slot.x+8,(screen.height-204)/2+slot.y+8);
                if(benchTicks<14)return;
                Screenshot.grab(game.gameDirectory,"hunt-bench-"+hunt.lure+".png",game.gameRenderer.mainRenderTarget(),1,c->{});
                game.gameMode.handleContainerInput(menu.containerId,index,0,net.minecraft.world.inventory.ContainerInput.PICKUP,game.player);
                mark("crafted-"+hunt.id);benchTicks=0;return;
            }
        }
        boolean angled = has("crucible-angle");
        String shot = angled ? "crucible-angle" : "crucible-view";
        if (has(shot) && !has(shot+"-"+name) && game.gui.screen() == null) {
            var pos = CrucibleTrial.POS;
            var state = game.level.getBlockState(pos);
            if (!state.is(Hexagens.CRUCIBLE) || (!angled && !state.getValue(WyrmheartCrucible.ACTIVE))
                    || !WyrmheartCrucible.isHalf(game.level.getBlockState(pos.above()),true)
                    || game.level.getBlockState(pos.above()).getValue(WyrmheartCrucible.ACTIVE)!=state.getValue(WyrmheartCrucible.ACTIVE)) return;
            var look = new Vec3(pos.getX()+.5,pos.getY()+1.02,pos.getZ()+.5).subtract(game.player.getEyePosition());
            game.player.setYRot((float)Math.toDegrees(Math.atan2(-look.x,look.z)));
            game.player.setXRot((float)-Math.toDegrees(Math.atan2(look.y,look.horizontalDistance())));
            game.gui.toastManager().clear();
            game.gui.hud.clearTitles();
            if (!game.gui.hud.isHidden()) game.gui.hud.toggle();
            if (++viewTicks > 18) {
                String file = angled ? "hunt-wyrmheart-crucible-angle.png" : "hunt-wyrmheart-crucible.png";
                Screenshot.grab(game.gameDirectory,file,game.gameRenderer.mainRenderTarget(),1,c->{});
                mark(shot+"-"+name);
                viewTicks = 0;
            }
            return;
        }
        if(!game.level.dimension().equals(Hexagens.VOID) || game.gui.screen()!=null)return;
        var p=game.player;
        var nearby=game.level.getEntitiesOfClass(HuntBoss.class,p.getBoundingBox().inflate(70));
        if(nearby.isEmpty())return;
        var boss=nearby.getFirst();Vec3 d=boss.getBoundingBox().getCenter().subtract(p.getEyePosition());
        // Frame the antlers, which extend well above the Hart's damage box.
        if(boss.hunt==VoidHunt.HART)d=d.add(0,.87,0);
        if(!game.gui.hud.isHidden())game.gui.hud.toggle();
        p.setYRot((float)Math.toDegrees(Math.atan2(-d.x,d.z)));
        p.setXRot((float)-Math.toDegrees(Math.atan2(d.y,d.horizontalDistance())));
        game.gui.toastManager().clear();game.gui.hud.getChat().clearMessages(false);
        game.gui.hud.clearTitles();
        if(name.equals("HexTester") && boss.motion()==HuntMove.ARRIVE && boss.age()>=65 && !has("portrait-"+boss.hunt.id)){
            Screenshot.grab(game.gameDirectory,"hunt-"+boss.hunt.id+"-portrait.png",game.gameRenderer.mainRenderTarget(),1,c->{});
            mark("portrait-"+boss.hunt.id);
        }
        HuntMove move=boss.motion();int age=boss.age();String key=boss.hunt.id+"-"+move+"-"+name;
        if (boss.hunt == VoidHunt.WYRM && move == HuntMove.BREATH && age >= WyrmBreath.FIRE
                && age < WyrmBreath.END && boss.breathRay().lengthSqr() > 0 && !has("breath-ray-"+name)) {
            Screenshot.grab(game.gameDirectory,"hunt-void_wyrm-beam.png",game.gameRenderer.mainRenderTarget(),1,c->{});
            mark("breath-ray-"+name);
        }
        if (boss.hunt == VoidHunt.COIL && move == HuntMove.WALK && age >= 10
                && boss.coilStroke(move, age) != HuntBoss.CoilStroke.LIFT
                && !has("evercoil-glide-" + name)) {
            Screenshot.grab(game.gameDirectory, "hunt-evercoil-glide.png", game.gameRenderer.mainRenderTarget(), 1, c -> {});
            mark("evercoil-glide-" + name);
        }
        if(move==HuntMove.REST || move==HuntMove.WALK || age<move.ticks*.4 || age>move.ticks*.86 || has(key))return;
        Screenshot.grab(game.gameDirectory,"hunt-"+boss.hunt.id+"-"+move.name().toLowerCase(java.util.Locale.ROOT)+".png",
                game.gameRenderer.mainRenderTarget(),1,c->{});
        mark(key);
    }
}
