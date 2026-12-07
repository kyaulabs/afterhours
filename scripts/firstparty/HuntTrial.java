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
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.*;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class HuntTrial {
    private static final BlockPos FLOOR=new BlockPos(100,128,100);
    private final VoidHunt[] order={VoidHunt.COIL,VoidHunt.HART,VoidHunt.FLINT,VoidHunt.WYRM};
    private final EnumSet<HuntMove> seen=EnumSet.noneOf(HuntMove.class);
    private int phase,index,ticks;
    private HuntBoss boss;
    private Vec3 coilArrival;
    private Vec3 wyrmArrival;
    private Vec3 coilGlideStart;
    private double coilRisePeak, coilSwimY;
    private boolean coilGlided;
    private Vec3 clapStart, clapDirection, sheltered;
    private BlockPos shelterPillar;
    private int checkedClaps;
    private BlockPos beamBlock;
    private BlockState beamBlockBefore;
    private double openBeamLength;
    private boolean checkedBreath;
    private final CrucibleTrial crucible = new CrucibleTrial();
    private HexBenchMenu bench;
    private static int count(ServerPlayer p,Item item){return p.getInventory().getNonEquipmentItems().stream().filter(s->s.is(item)).mapToInt(ItemStack::getCount).sum();}
    private void make(ServerPlayer p,VoidHunt h){
        bench.clicked(VoidHunt.FIRST_SLOT+h.ordinal(),0,ContainerInput.PICKUP,p);
    }
    private void checkWingClaps(ServerLevel level, ServerPlayer player, ServerPlayer witness, int tick) {
        int impact = checkedClaps == 0 ? WyrmWing.FIRST_CLAP : WyrmWing.SECOND_CLAP;
        if (tick == impact - 4) {
            Vec3 forward = Vec3.directionFromRotation(0,boss.getYRot());
            Vec3 across = new Vec3(-forward.z,0,forward.x);
            clapStart = boss.position().add(forward.scale(8)).subtract(across.scale(.7));
            clapDirection = clapStart.subtract(boss.position()).normalize();
            // Keep the displacement measurement on level, unobstructed ground.
            for (int step = 0; step <= 13; step++) {
                for (int side = -1; side <= 1; side++) {
                    BlockPos floor = BlockPos.containing(clapStart.add(clapDirection.scale(step)).add(across.scale(side)).add(0,-.1,0));
                    level.setBlockAndUpdate(floor,Hexagens.VOIDSTONE.defaultBlockState());
                }
            }
            player.teleportTo(level,clapStart.x,clapStart.y,clapStart.z,Set.of(),player.getYRot(),player.getXRot(),true);
            HexAbilities.motion(player,Vec3.ZERO);
            if (witness != null && checkedClaps == 0) {
                sheltered = boss.position().add(forward.scale(8)).add(across.scale(4.8));
                BlockPos floor = BlockPos.containing(sheltered.add(0,-.1,0));
                level.setBlockAndUpdate(floor,Hexagens.VOIDSTONE.defaultBlockState());
                shelterPillar = BlockPos.containing(boss.position().lerp(sheltered,.56));
                for (int height = 0; height < 3; height++)
                    level.setBlockAndUpdate(shelterPillar.above(height),Hexagens.VOIDSTONE.defaultBlockState());
                witness.setPermanentlyInvulnerable(false);
                witness.teleportTo(level,sheltered.x,sheltered.y,sheltered.z,Set.of(),witness.getYRot(),0,true);
                HexAbilities.motion(witness,Vec3.ZERO);
            }
        }
        if (tick == impact) {
            check(player.getHealth() < player.getMaxHealth(), "Uncovered player took no damage on clap " + (checkedClaps+1));
            if (witness != null) check(witness.getHealth() == witness.getMaxHealth()
                    && witness.getDeltaMovement().horizontalDistance() < .08, "Pillar didn't block clap " + (checkedClaps+1));
        }
        if (tick == impact + 12) {
            double distance = player.position().subtract(clapStart).dot(clapDirection);
            check(distance >= 4, "Clap " + (checkedClaps+1) + " only displaced the player " + distance + " blocks");
            if (witness != null) check(witness.position().distanceTo(sheltered) < .25, "Covered player was moved by a clap");
            System.out.printf(Locale.ROOT,"Wyrm clap %d displaced the uncovered player %.2f blocks%s%n",++checkedClaps,distance,
                    witness == null ? "" : "; witness behind pillar unaffected");
            if (witness != null && checkedClaps == 2) {
                for (int height = 0; height < 3; height++) level.removeBlock(shelterPillar.above(height),false);
                at(witness,level,FLOOR.above().east(11).south(7));
            }
        }
    }
    private void checkBreath(ServerLevel level, ServerPlayer player, ServerPlayer witness, int tick) {
        if (tick == WyrmBreath.FIRE-1 || tick == WyrmBreath.END)
            check(boss.breathRay().lengthSqr()==0,"Beam active outside its firing window");
        if (tick != WyrmBreath.FIRE && tick != WyrmBreath.FIRE+8 && tick != WyrmBreath.END) return;
        if (tick == WyrmBreath.END) {
            level.setBlockAndUpdate(beamBlock,beamBlockBefore);
            checkedBreath = true;
            return;
        }
        Vec3 muzzle = boss.position().add(WyrmBreath.mouthOffset(tick,WyrmBreath.pitch(tick,boss.aimPitch()),
                boss.getYRot(),boss.hunt.scale));
        Vec3 ray = boss.breathRay();
        if (tick == WyrmBreath.FIRE) {
            ServerPlayer target = player.getHealth()<player.getMaxHealth() ? player : witness;
            check(target != null && target.getHealth()<target.getMaxHealth(),"The first breath missed the aimed player");
            check(target.getBoundingBox().inflate(WyrmBreath.RADIUS).clip(muzzle,muzzle.add(ray)).isPresent(),
                    "The synchronized beam did not point down the damage ray");
            openBeamLength = ray.length();
            beamBlock = BlockPos.containing(muzzle.add(ray.normalize().scale(muzzle.distanceTo(target.getEyePosition())*.48)));
            beamBlockBefore = level.getBlockState(beamBlock);
            level.setBlockAndUpdate(beamBlock,Hexagens.VOIDSTONE.defaultBlockState());
        } else {
            check(ray.length() < openBeamLength-1,"Beam extended past the block placed in its path");
            Vec3 stop = level.clip(new ClipContext(muzzle,muzzle.add(ray.normalize().scale(31)),
                    ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,boss)).getLocation();
            check(stop.distanceTo(muzzle.add(ray))<.06,"Rendered beam end did not match the obstruction");
        }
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
        if (phase == 2 && boss.hunt == VoidHunt.WYRM && boss.motion() == HuntMove.WING && checkedClaps < 2)
            checkWingClaps(l, p, witness, boss.age());
        if (phase == 2 && boss.hunt == VoidHunt.WYRM && boss.motion() == HuntMove.BREATH && !checkedBreath)
            checkBreath(l, p, witness, boss.age());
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
                if(h==VoidHunt.COIL || h==VoidHunt.WYRM) {
                    check(boss.getBbWidth()>=9 && boss.getBbHeight()>=7,"Large hunt has an undersized body "+h);
                }
                if (h == VoidHunt.COIL) {
                    coilArrival = boss.position();
                    coilRisePeak = boss.getY();
                }
                if(h==VoidHunt.WYRM) {
                    check(boss.isNoGravity() && boss.motion()==HuntMove.ARRIVE,"Missing climb");
                    wyrmArrival = boss.position();
                }
            }
            case 2 -> {
                var m=boss.motion();int t=boss.age();
                if (h == VoidHunt.WYRM) {
                    if (m == HuntMove.ARRIVE && t == 8)
                        check(boss.position().distanceTo(wyrmArrival) < .06, "Wyrm rose before the second claw reached the lip");
                    if (m == HuntMove.ARRIVE && t == 40) {
                        Vec3 travel = boss.position().subtract(wyrmArrival);
                        check(travel.y > 1 && travel.horizontalDistance() > 1, "Wyrm did not pull up and inward together");
                    }
                    if (m != HuntMove.ARRIVE && t > 3)
                        check(!boss.isNoGravity() && boss.onGround(), "Grounded Wyrm animation lost its footing");
                }
                if (h == VoidHunt.COIL) {
                    check(boss.isNoGravity() && !boss.onGround(), "Evercoil landed during the hunt");
                    var stroke = boss.coilStroke(m, t);
                    if (m == HuntMove.ARRIVE) {
                        if (stroke == HuntBoss.CoilStroke.LIFT) {
                            coilRisePeak = Math.max(coilRisePeak, boss.getY());
                            coilSwimY = boss.getY();
                            check(boss.position().subtract(coilArrival).horizontalDistance() < .05,
                                    "Evercoil swam sideways during its takeoff");
                        } else {
                            check(stroke == HuntBoss.CoilStroke.FORWARD && Math.abs(boss.getY() - coilSwimY) < .15,
                                    "Evercoil used vertical thrust during its approach");
                            if (t == 72) check(coilRisePeak - coilSwimY > .45 && coilSwimY - coilArrival.y > 4
                                            && boss.position().subtract(coilArrival).horizontalDistance() > 3,
                                    "Evercoil did not rise, settle, and then swim in from the island edge");
                        }
                    }
                    if (m == HuntMove.WALK && stroke != HuntBoss.CoilStroke.LIFT) {
                        if (coilGlideStart == null) coilGlideStart = boss.position();
                        if (boss.position().subtract(coilGlideStart).horizontalDistance() > 1)
                            coilGlided = true;
                    } else coilGlideStart = null;
                }
                if(m==HuntMove.ARRIVE && t==58){
                    Vec3 f=Vec3.directionFromRotation(0,boss.getYRot()),side=new Vec3(-f.z,0,f.x);
                    double distance=switch(h){case HART->5;case FLINT->5.5;case COIL->16;case WYRM->19;};
                    // Photograph from solid ground on the lit side of the head and shoulder.
                    for(double offset:new double[]{.72,-.72,0}){
                        Vec3 point=boss.position().add(f.scale(distance*.85)).add(side.scale(offset*distance));
                        var floor=BlockPos.containing(point).atY(FLOOR.getY());
                        if(l.getBlockState(floor).is(Hexagens.VOIDSTONE)){at(p,l,floor.above());break;}
                    }
                }
                if(h!=VoidHunt.COIL && (m==HuntMove.REST || m==HuntMove.WALK) && t<3){
                    var f=Vec3.directionFromRotation(0,boss.getYRot());
                    double d=3.2;
                    if(h==VoidHunt.WYRM) {
                        d=7;
                        if(!seen.contains(HuntMove.BREATH))d=12;
                        if(seen.contains(HuntMove.WING))d=-7.5;
                    }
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
                    var arms=l.getEntitiesOfClass(HuntLimb.class,boss.getBoundingBox().inflate(9*h.scale));
                    check(arms.size()==2,"Evercoil arms missing");
                    float hp=boss.getHealth();
                    arms.getFirst().hurtServer(l,witness.damageSources().playerAttack(witness),4);
                    check(boss.getHealth()<hp,"Arm did not transfer damage to Evercoil");
                }
                if(!seen.containsAll(required))return;
                for(var move:required)for(String who:witness==null?List.of("HexTester"):List.of("HexTester","HexWitness"))
                    if(!has(h.id+"-"+move+"-"+who))return;
                if (h == VoidHunt.COIL) {
                    check(coilGlided, "Evercoil did not use a horizontal stroke while gliding");
                    for (String who : witness == null ? List.of("HexTester") : List.of("HexTester", "HexWitness"))
                        if (!has("evercoil-glide-" + who)) return;
                }
                if (h == VoidHunt.WYRM) {
                    check(!boss.isNoGravity(), "Wyrm kept flight gravity");
                    check(checkedClaps == 2, "Both Wyrm claps must damage and displace uncovered players");
                    check(checkedBreath,"Missing test of the aimed and obstructed breath");
                    for (String who : witness == null ? List.of("HexTester") : List.of("HexTester","HexWitness"))
                        if (!has("breath-ray-"+who)) return;
                }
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
