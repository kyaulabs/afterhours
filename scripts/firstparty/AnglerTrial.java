package net.kyaulabs.hexagens;

import java.util.Set;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.*;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class AnglerTrial {
    private static final Vec3 TARGET = new Vec3(100.5,120,100.5);
    private static final Vec3 FISH = TARGET.add(0,0,-4.65);
    private static final Vec3 WITNESS = TARGET.add(7.5,1,3.5);
    private VoidAngler fish;
    private int stage, ticks, hits;
    private long firstStart;
    private float health, witnessHealth;
    private Vec3 before;

    private void platform(ServerLevel level, Vec3 position) {
        var p = BlockPos.containing(position).below();
        for (int x=-1;x<=1;x++) for (int z=-1;z<=1;z++)
            level.setBlockAndUpdate(p.offset(x,0,z),Hexagens.VOIDSTONE.defaultBlockState());
    }
    private void place(ServerPlayer p, ServerLevel level, Vec3 pos) {
        platform(level,pos);
        p.teleportTo(level,pos.x,pos.y,pos.z,Set.of(),180,0,true);
        p.resetFallDistance();
    }
    private static boolean reject(ServerLevel level, EntityType<? extends Mob> type) {
        var mob=type.create(level,EntitySpawnReason.NATURAL);
        mob.snapTo(TARGET);
        return !level.addFreshEntity(mob) && !level.addWithUUID(mob) && level.getEntity(mob.getUUID())==null;
    }

    void tick(MinecraftServer server, ServerPlayer a, ServerPlayer b) {
        if (++ticks>1800) throw new IllegalStateException("Angler trial timed out at stage "+stage);
        var level=server.getLevel(Hexagens.VOID);
        switch (stage) {
            case 0 -> {
                server.setDifficulty(Difficulty.NORMAL,true);
                a.setGameMode(GameType.SURVIVAL);
                place(a,level,TARGET);
                if (b!=null) { b.setGameMode(GameType.SURVIVAL); place(b,level,WITNESS); }
                check(reject(level,EntityTypes.ZOMBIE) && reject(level,EntityTypes.COW) && reject(level,EntityTypes.BAT),"Ordinary mob entered Void");
                check(reject(server.overworld(),VoidAngler.TYPE) && reject(server.getLevel(net.minecraft.world.level.Level.NETHER),VoidAngler.TYPE)
                        && reject(server.getLevel(net.minecraft.world.level.Level.END),VoidAngler.TYPE),"Angler spawned outside Void");
                var cow=EntityTypes.COW.create(server.overworld(),EntitySpawnReason.NATURAL);
                cow.snapTo(TARGET);
                check(server.overworld().addFreshEntity(cow),"Ordinary Overworld spawn was blocked");
                cow.discard();
                check(level.getChunkSource().getGeneratorState().possibleStructureSets().isEmpty(),"Void has structure placements");
                for (int x=4;x<=8;x++) for(int z=4;z<=8;z++)
                    check(level.getChunk(x,z,ChunkStatus.STRUCTURE_STARTS).getAllStarts().isEmpty(),"Generated Void structure");
                stage++;
            }
            case 1 -> {
                if (ticks<90) return;
                VoidAngler.trySpawn(level);
                var fishInRange=level.getEntitiesOfClass(VoidAngler.class,new AABB(TARGET,TARGET).inflate(80));
                if (fishInRange.isEmpty()) return;
                check(fishInRange.size()==1,"Natural population cap");
                fish=fishInRange.getFirst();
                fish.setNoAi(true);
                fish.snapTo(FISH,0,0);
                fish.setDeltaMovement(Vec3.ZERO);
                level.getGameRules().set(GameRules.SPAWN_MOBS,false,server);
                firstStart=-1;
                mark("fish-ready");
                stage++;
            }
            case 2 -> {
                if (!has("view-HexTester") || b!=null && !has("view-HexWitness")) return;
                health=a.getHealth();
                witnessHealth=b==null ? 0 : b.getHealth();
                fish.setNoAi(false);
                before=fish.position();
                stage++;
            }
            case 3 -> {
                if (fish.attackStart()<0 && firstStart<0) return;
                if (firstStart<0) firstStart=fish.attackStart();
                long age=level.getGameTime()-firstStart;
                if (age==VoidAngler.CONTACT) System.out.println("ANGLER_CONTACT fish="+fish.position()+" start="+before+
                        " target="+a.position()+" health="+a.getHealth()+" witness="+(b==null?"none":b.position()));
                if (age<VoidAngler.LUNGE) check(fish.position().distanceTo(before)<.1,"Moved during telegraph");
                if (age<VoidAngler.CONTACT) check(a.getHealth()==health,"Early bite at "+age);
                if (a.getHealth()<health) {
                    hits++;
                    check(age==VoidAngler.CONTACT && hits==1,"Bite timing or repeated damage at "+age);
                    health=a.getHealth();
                }
                if (b!=null) check(b.getHealth()==witnessHealth,"Bystander took bite damage");
                if (age>=VoidAngler.DURATION) {
                    check(hits==1 && fish.position().distanceTo(before)>2,"Lunge failed to connect: hits="+hits+
                            ", motion="+fish.position().distanceTo(before)+", health="+a.getHealth());
                    if (!has("saw-HexTester-"+firstStart) || b!=null && !has("saw-HexWitness-"+firstStart)) {
                        check(age<VoidAngler.DURATION+30,"Clients missed the synchronized attack timestamp");
                        return;
                    }
                    place(a,level,TARGET);
                    fish.snapTo(FISH,0,0);
                    stage++;
                }
            }
            case 4 -> {
                if (fish.attackStart()<0 || fish.attackStart()==firstStart) return;
                long age=level.getGameTime()-fish.attackStart();
                if(age==VoidAngler.LUNGE-1) place(a,level,TARGET.add(6,0,0));
                if(age>VoidAngler.CONTACT+2) {
                    check(a.getHealth()>=health,"Side-stepping the locked heading still hit");
                    System.out.println("AFTERHOURS_ANGLER_OK spawn restrictions, empty structure sets and starts, natural air spawn, " +
                            "warning before lunge, one contact hit, clean sidestep; start="+firstStart+" witness="+(b!=null));
                    mark("passed");
                }
            }
        }
    }
}
