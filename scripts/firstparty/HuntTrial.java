package net.kyaulabs.hexagens;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.*;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class HuntTrial {
    private static final BlockPos FLOOR=new BlockPos(100,128,100);
    private final VoidHunt[] order={VoidHunt.COIL,VoidHunt.HART,VoidHunt.FLINT,VoidHunt.WYRM};
    private final EnumSet<HuntMove> seen=EnumSet.noneOf(HuntMove.class);
    private int phase,index,ticks;
    private HuntBoss boss;
    private final CrucibleTrial crucible = new CrucibleTrial();
    private HexBenchMenu bench;
    private static int count(ServerPlayer p,Item item){return p.getInventory().getNonEquipmentItems().stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum();}
    private void make(ServerPlayer p,VoidHunt h){
        bench.clicked(VoidHunt.FIRST_SLOT+h.ordinal(),0,ContainerInput.PICKUP,p);
    }
    private void earnAnglerLure(ServerLevel level, ServerPlayer player, ServerPlayer witness) {
        var lure = Hexagens.PARTS.get("angler_lure");
        var angler = Objects.requireNonNull(VoidAngler.TYPE.create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED));
        angler.setPos(player.position().add(2, 0, 0));
        level.addFreshEntity(angler);
        angler.hurtServer(level, player.damageSources().playerAttack(player), 1000);
        var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class,
                angler.getBoundingBox().inflate(3), drop -> drop.getItem().is(lure));
        check(drops.size() == 1 && drops.getFirst().getItem().getCount() == 1, "Expected one loose Angler Lure");
        var drop = drops.getFirst();
        drop.setNoPickUpDelay();
        drop.playerTouch(player);
        check(count(player, lure) == 1 && (witness == null || count(witness, lure) == 0), "Angler Lure pickup");
    }
    void tick(MinecraftServer server,ServerPlayer p,ServerPlayer witness){
        var l=server.getLevel(Hexagens.VOID);
        if(++ticks>2100)throw new IllegalStateException("Hunt timeout "+phase+" "+index+" "+seen+" "+(boss==null?"":boss.motion()+" "+boss.position()));
        p.setHealth(p.getMaxHealth());
        if(witness!=null)witness.setHealth(witness.getMaxHealth());
        var h=order[index];
        switch(phase){
            case 0 -> {
                server.setDifficulty(Difficulty.NORMAL,true);
                p.setGameMode(GameType.SURVIVAL); p.setPermanentlyInvulnerable(false); p.getInventory().clearContent();
                l.getGameRules().set(GameRules.SPAWN_MOBS,false,server);
                for(int x=-17;x<=17;x++)for(int z=-15;z<=15;z++)l.setBlockAndUpdate(FLOOR.offset(x,0,z),Hexagens.VOIDSTONE.defaultBlockState());
                var pos=FLOOR.west(9).above();
                var base=Hexagens.BENCH.defaultBlockState();l.setBlockAndUpdate(pos,base);
                l.setBlockAndUpdate(HexWorkbench.partner(pos,base),base.cycle(HexWorkbench.EXTENSION));
                at(p,l,pos.north());
                l.getBlockState(pos).useWithoutItem(l,p,new BlockHitResult(Vec3.atCenterOf(pos),Direction.UP,pos,false));
                bench=(HexBenchMenu)p.containerMenu;
                if(witness!=null){witness.setGameMode(GameType.SURVIVAL);witness.setPermanentlyInvulnerable(false);grant(witness,"afterhours_epochs:vector_drive");at(witness,l,FLOOR.above().east(11).south(7));}
                for(var entry:h.ingredients().entrySet())p.addItem(new ItemStack(entry.getKey(),entry.getValue()));
                make(p,h);check(count(p,h.summonItem)==0,"Early summon design");
                CrucibleTrial.checkLockedFuel(l,p);
                grant(p,"afterhours_epochs:vector_drive");
                for(var entry:VoidHunt.WYRM.ingredients().entrySet())p.addItem(new ItemStack(entry.getKey(),entry.getValue()));
                make(p,VoidHunt.WYRM);check(count(p,VoidHunt.WYRM.summonItem)==0,"Caller allowed borrowed trophies");
                for (var part : WyrmheartCrucible.materials().entrySet())
                    p.addItem(new ItemStack(part.getKey(),part.getValue()));
                bench.clicked(WyrmheartCrucible.BENCH_SLOT,0,ContainerInput.PICKUP,p);
                check(count(p,Hexagens.CRUCIBLE.asItem())==0 && count(p,VoidHunt.WYRM.prize)==1,
                        "Borrowed Heart bypassed the Wyrm hunt");
                p.getInventory().clearContent();p.closeContainer();
                phase++;
            }
            case 1 -> {
                at(p,l,FLOOR.west(9).above().north());
                var needs=h.ingredients();
                for(var e:needs.entrySet()) {
                    if(h==VoidHunt.WYRM && e.getKey()!=Hexagens.PARTS.get("infinitum_ingot"))
                        check(count(p,e.getKey())>=e.getValue(),"Missing earned trophy");
                    else if (e.getKey() != Hexagens.PARTS.get("angler_lure"))
                        p.addItem(new ItemStack(e.getKey(),e.getValue()));
                }
                var benchPos=FLOOR.west(9).above();
                l.getBlockState(benchPos).useWithoutItem(l,p,new BlockHitResult(Vec3.atCenterOf(benchPos),Direction.UP,benchPos,false));
                if (h == VoidHunt.COIL) {
                    bench = (HexBenchMenu)p.containerMenu;
                    make(p, h);
                    check(count(p, h.summonItem) == 0, "Seam Bait crafted without the lure");
                    for (var e : needs.entrySet())
                        if (e.getKey() != Hexagens.PARTS.get("angler_lure"))
                            check(count(p, e.getKey()) == e.getValue(), "Rejected craft consumed ingredients");
                    earnAnglerLure(l, p, witness);
                }
                mark("bench-"+h.id);
                phase=4;ticks=0;
            }
            case 4 -> {
                if(count(p,h.summonItem)==0)return;
                check(count(p,h.summonItem)==1,"Workbench output "+h);
                if (h == VoidHunt.COIL) check(count(p, Hexagens.PARTS.get("angler_lure")) == 0, "Lure was not consumed");
                p.closeContainer();
                // Equip the crafted stack via its inventory slot.
                var inv=p.getInventory();int slot=inv.findSlotMatchingItem(new ItemStack(h.summonItem));inv.setSelectedSlot(0);
                var crafted=inv.getItem(slot);var prior=inv.getItem(0);inv.setItem(slot,prior);inv.setItem(0,crafted);
                var miss=FLOOR.above(6);
                var wrong=new BlockHitResult(Vec3.atCenterOf(miss),Direction.UP,miss,false);
                crafted.useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,wrong));
                check(crafted.getCount()==1,"Invalid terrain consumed the call");
                at(p,l,FLOOR.above().north(3));var hit=new BlockHitResult(Vec3.atCenterOf(FLOOR),Direction.UP,FLOOR,false);
                crafted.useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,hit));
                check(crafted.isEmpty(),"Successful summon did not consume "+h);
                if(h==VoidHunt.WYRM)check(Hexagens.has(p,"afterhours_epochs:assemble_caller"),"Caller assembly was not credited");
                p.setItemInHand(InteractionHand.MAIN_HAND,new ItemStack(h.summonItem));
                p.getMainHandItem().useOn(new UseOnContext(p,InteractionHand.MAIN_HAND,hit));
                check(!p.getMainHandItem().isEmpty(),"Overlapping summon consumed a call");
                p.setItemInHand(InteractionHand.MAIN_HAND,ItemStack.EMPTY);
                var list=l.getEntitiesOfClass(HuntBoss.class,new AABB(FLOOR).inflate(60));
                check(list.size()==1 && list.getFirst().hunt==h,"Incorrect encounter");
                boss=list.getFirst();seen.clear();ticks=0;phase=2;
                if(h==VoidHunt.WYRM)check(boss.isNoGravity() && boss.motion()==HuntMove.ARRIVE,"Missing climb");
            }
            case 2 -> {
                var m=boss.motion();int t=boss.age();
                if(m==HuntMove.ARRIVE && t==58){
                    Vec3 f=Vec3.directionFromRotation(0,boss.getYRot()),side=new Vec3(-f.z,0,f.x);
                    double distance=switch(h){case HART->5;case FLINT->5.5;case COIL->7;case WYRM->10;};
                    // Photograph from solid ground on the lit side of the head and shoulder.
                    for(double offset:new double[]{.72,-.72,0}){
                        Vec3 point=boss.position().add(f.scale(distance*.85)).add(side.scale(offset*distance));
                        var floor=BlockPos.containing(point).atY(FLOOR.getY());
                        if(l.getBlockState(floor).is(Hexagens.VOIDSTONE)){at(p,l,floor.above());break;}
                    }
                }
                if(h!=VoidHunt.COIL && (m==HuntMove.REST || m==HuntMove.WALK) && t<3){
                    var f=Vec3.directionFromRotation(0,boss.getYRot());
                    double d=h==VoidHunt.WYRM && seen.contains(HuntMove.WING)?-5:h==VoidHunt.WYRM && !seen.contains(HuntMove.BREATH)?12:3.2;
                    var goal=BlockPos.containing(boss.position().add(f.scale(d))).atY(FLOOR.getY()+1);
                    if(!l.getBlockState(goal.below()).isAir())at(p,l,goal);
                }
                if(m!=HuntMove.REST && m!=HuntMove.WALK && t>=m.ticks-4)seen.add(m);
                var required=switch(h) {
                    case FLINT->Set.of(HuntMove.ROLL,HuntMove.SHOVE);
                    case HART->Set.of(HuntMove.CHARGE,HuntMove.HOOK);
                    case COIL->Set.of(HuntMove.UNDERTOW,HuntMove.HAUL);
                    case WYRM->Set.of(HuntMove.BREATH,HuntMove.WING,HuntMove.TAIL);
                };
                if(h==VoidHunt.COIL && witness!=null && m==HuntMove.UNDERTOW && t==60){
                    var arms=l.getEntitiesOfClass(HuntLimb.class,boss.getBoundingBox().inflate(9));
                    check(arms.size()==2,"Evercoil arms missing");
                    float hp=boss.getHealth();
                    arms.getFirst().hurtServer(l,witness.damageSources().playerAttack(witness),4);
                    check(boss.getHealth()<hp,"Arm did not transfer damage to Evercoil");
                }
                if(!seen.containsAll(required))return;
                for(var move:required)for(String who:witness==null?List.of("HexTester"):List.of("HexTester","HexWitness"))
                    if(!has(h.id+"-"+move+"-"+who))return;
                if(h==VoidHunt.WYRM)check(!boss.isNoGravity(),"Wyrm kept flight gravity");
                boss.hurtServer(l,p.damageSources().playerAttack(p),10000);
                check(count(p,h.prize)>0 && Hexagens.has(p,"afterhours_epochs:hunt_"+h.id),"Hunt credit or trophy missing "+h);
                if(witness!=null){
                    boolean assisted=h==VoidHunt.COIL;
                    check((count(witness,h.prize)>0)==assisted && Hexagens.has(witness,"afterhours_epochs:hunt_"+h.id)==assisted,"Co-op participation credit "+h);
                }
                System.out.println("AFTERHOURS_HUNT_OK "+h.id+" "+seen);
                phase++;ticks=0;
            }
            case 5 -> {
                if (crucible.tick(l, p, witness, FLOOR)) mark("passed");
            }
            case 3 -> {
                if(ticks<25)return;
                if(index==3){
                    if(witness!=null)check(has("witness-recipe"),"Second client missed the End Game journal");
                    phase=5;ticks=0;return;
                }
                index++;phase=1;ticks=0;
            }
        }
    }
}
