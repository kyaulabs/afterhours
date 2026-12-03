package net.kyaulabs.hexagens;

import net.fabricmc.fabric.api.attachment.v1.AttachmentTarget;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class LifeSupportTrial {
    static final BlockPos STAND = new BlockPos(110,150,110);
    private int stage, paused, safeTicks, exposedTicks, depletedTicks;
    private ItemStack visor;
    private float fullHealth;

    private static int air(ServerPlayer p) {
        return ((AttachmentTarget)p).getAttachedOrElse(VoidAir.RESERVE, VoidAir.FULL);
    }

    void tick(MinecraftServer server, ServerPlayer a, ServerPlayer b) {
        var level=server.getLevel(Hexagens.VOID);
        if (stage>0 && b!=null) {
            check(air(b)==VoidAir.FULL && b.getHealth()==b.getMaxHealth(),"Sealed witness lost air or health");
        }
        switch(stage) {
            case 0 -> {
                // Spawn protection is only for the two-client login barrier.
                a.setPermanentlyInvulnerable(false);
                if (b!=null) b.setPermanentlyInvulnerable(false);
                var home=server.overworld();
                level.getGameRules().set(GameRules.SPAWN_MOBS,false,server);
                level.getGameRules().set(GameRules.NATURAL_HEALTH_REGENERATION,false,server);
                a.setGameMode(GameType.SURVIVAL); a.setHealth(a.getMaxHealth());
                a.getInventory().clearContent();
                BlockPos bench=a.blockPosition().above(4);
                var base=Hexagens.BENCH.defaultBlockState();
                home.setBlockAndUpdate(bench,base);
                home.setBlockAndUpdate(HexWorkbench.partner(bench,base),base.cycle(HexWorkbench.EXTENSION));
                at(a,home,bench.north());
                visor=new ItemStack(Hexagens.SUIT.get(EquipmentSlot.HEAD));
                a.setItemSlot(EquipmentSlot.HEAD,visor);
                var menu=new HexBenchMenu(1,a.getInventory(),bench);
                for(var e:HexBenchMenu.materials(Hex.LIFE_SUPPORT).entrySet()) a.addItem(new ItemStack(e.getKey(),e.getValue()));
                server.getCommands().performPrefixedCommand(server.createCommandSourceStack(),
                        "advancement revoke HexTester only afterhours_epochs:switchboard");
                menu.clicked(Hex.LIFE_SUPPORT.ordinal(),0,ContainerInput.PICKUP,a);
                var cartridge=Hexagens.MODULES.get(Hex.LIFE_SUPPORT);
                check(a.getInventory().getNonEquipmentItems().stream().noneMatch(s->s.is(cartridge)),"Early seal craft");
                grant(a,"afterhours_epochs:switchboard");
                menu.clicked(Hex.LIFE_SUPPORT.ordinal(),0,ContainerInput.PICKUP,a);
                menu.clicked(Hex.LIFE_SUPPORT.ordinal(),1,ContainerInput.PICKUP,a);
                check(VoidAir.sealed(a),"Bench failed to craft and fit the passive seal");
                for(var hex:new Hex[]{Hex.THREAT,Hex.ASSAY}) {
                    a.addItem(new ItemStack(Hexagens.MODULES.get(hex)));
                    menu.clicked(hex.ordinal(),1,ContainerInput.PICKUP,a);
                }
                check(HexSuit.get(visor,"installed")==(Hex.THREAT.bit()|Hex.ASSAY.bit()|Hex.LIFE_SUPPORT.bit()),"Seal consumed a utility socket");
                a.sendOverlayMessage(net.minecraft.network.chat.Component.empty());
                a.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);
                for(int x=-4;x<=4;x++) for(int z=-3;z<=5;z++)
                    level.setBlockAndUpdate(STAND.offset(x,-1,z),Math.abs(x)==3 ? Blocks.SEA_LANTERN.defaultBlockState() : Hexagens.VOIDSTONE.defaultBlockState());
                at(a,level,STAND);
                if(b!=null) {
                    b.setGameMode(GameType.SURVIVAL); b.setHealth(b.getMaxHealth());
                    b.setItemSlot(EquipmentSlot.HEAD,visor.copy());
                    at(b,level,STAND.south(2));
                    b.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,a.getEyePosition());
                }
                fullHealth=a.getHealth();
                stage++;
            }
            case 1 -> {
                if(!has("air-first") || air(a)>VoidAir.FULL-50)return;
                check(air(a)>VoidAir.FULL-300,"Fresh reserve did not start at five minutes");
                paused=air(a); a.setItemSlot(EquipmentSlot.HEAD,visor); mark("air-sealed"); stage++;
            }
            case 2 -> {
                check(air(a)==paused && HexSuit.charge(a)==0,"Empty visor consumed air or required charge");
                if(++safeTicks<45 || !has("sealed-HexTester") || b!=null && !has("sealed-HexWitness"))return;
                if(b!=null && (!viewFrom(b,a,"oblique",STAND.east(2).south(2))
                        || !viewFrom(b,a,"side",STAND.east(2))
                        || !viewFrom(b,a,"rear",STAND.north(2).west()))) return;
                a.setItemSlot(EquipmentSlot.HEAD,ItemStack.EMPTY);
                server.tickRateManager().requestGameToSprint(paused-680);
                stage++;
            }
            case 3 -> {
                if(air(a)>0) {check(a.getHealth()==fullHealth,"Damage before the fifth minute");exposedTicks++;return;}
                check(Math.abs(exposedTicks-paused)<=2 && a.getHealth()==fullHealth-2,"Wrong exposure duration or first damage");
                check(a.getLastDamageSource()!=null && a.getLastDamageSource().is(VoidAir.ASPHYXIATION),"Unexpected Void damage source");
                stage++;
            }
            case 4 -> {
                if(++depletedTicks<43 || !has("air-zero"))return;
                check(a.getHealth()==fullHealth-4,"Suffocation did not repeat after two seconds");
                a.setItemSlot(EquipmentSlot.HEAD,visor);
                mark("air-safe"); safeTicks=0;stage++;
            }
            case 5 -> {
                if(++safeTicks<45 || !has("safe-HexTester") || b!=null && !has("safe-HexWitness"))return;
                check(a.getHealth()==fullHealth-4 && air(a)<=0,"Seal failed to stop suffocation at zero");
                at(a,server.overworld(),server.overworld().getRespawnData().pos().above(4));
                stage++;
            }
            case 6 -> {
                if(air(a)<100)return;
                check(air(a)<VoidAir.FULL,"Leaving The Void reset the reserve");
                System.out.println("AFTERHOURS_VOID_AIR_OK five minutes, sealed pause, 10 private ticks, repeated damage, recovery; witness="+(b!=null));
                mark("passed");
            }
        }
    }

    private static boolean viewFrom(ServerPlayer witness, ServerPlayer subject, String angle, BlockPos position) {
        if (!has("camera-"+angle)) {
            at(witness,subject.level(),position);
            witness.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES,subject.getEyePosition());
            mark("camera-"+angle);
        }
        return has("photographed-"+angle);
    }
}
