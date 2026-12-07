package net.kyaulabs.hexagens;

import java.util.*;
import net.minecraft.core.*;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.*;
import net.minecraft.server.level.*;
import net.minecraft.sounds.*;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.*;
import net.minecraft.world.level.storage.*;
import net.minecraft.world.phys.*;
import org.joml.Vector3f;
import org.joml.Vector3fc;

public final class HuntBoss extends Monster {
    private static final EntityDataAccessor<Integer> MOVE=SynchedEntityData.defineId(HuntBoss.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> START=SynchedEntityData.defineId(HuntBoss.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> SIDE=SynchedEntityData.defineId(HuntBoss.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> MARK=SynchedEntityData.defineId(HuntBoss.class,EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Float> PITCH=SynchedEntityData.defineId(HuntBoss.class,EntityDataSerializers.FLOAT);
    private static final EntityDataAccessor<Integer> COIL_STROKE=SynchedEntityData.defineId(HuntBoss.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Vector3fc> BREATH_RAY=SynchedEntityData.defineId(HuntBoss.class,EntityDataSerializers.VECTOR3);
    private static final double COIL_ARENA_RADIUS = 26;
    private static final double COIL_FLIGHT_CLEARANCE = 5.1;
    private static final int COIL_RISE_END = 35;
    public final VoidHunt hunt;
    private final ServerBossEvent bar;
    private final Set<UUID> contributors=new HashSet<>(), struck=new HashSet<>();
    private final List<HuntLimb> limbs=new ArrayList<>();
    private int cooldown=18,sequence;
    private Vec3 origin=Vec3.ZERO, destination=Vec3.ZERO;
    private BlockPos coilHome;
    private WyrmClimb wyrmClimb;
    private double coilDriftLift;
    private float coilAttackYaw;
    private float lockedYaw;
    private Vec3 breathDirection = Vec3.ZERO;
    private UUID quarry;
    private boolean rewardGiven;
    public enum CoilStroke {
        LIFT, FORWARD, REVERSE, LEFT, RIGHT;
        private static final CoilStroke[] ALL = values();

        private static CoilStroke along(Vec3 travel, float heading) {
            Vec3 front = Vec3.directionFromRotation(0, heading);
            double advance = travel.dot(front);
            double strafe = front.x * travel.z - front.z * travel.x;
            if (Math.abs(advance) >= Math.abs(strafe)) return advance >= 0 ? FORWARD : REVERSE;
            return strafe > 0 ? RIGHT : LEFT;
        }
    }
    HuntBoss(EntityType<? extends HuntBoss> type,Level level,VoidHunt hunt) {
        super(type,level);this.hunt=hunt;
        bar=new ServerBossEvent(UUID.randomUUID(),type.getDescription(),hunt==VoidHunt.FLINT?BossEvent.BossBarColor.YELLOW:BossEvent.BossBarColor.PURPLE,BossEvent.BossBarOverlay.PROGRESS);
        if (hunt == VoidHunt.COIL) setNoGravity(true);
        setPersistenceRequired();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b); b.define(MOVE,0);b.define(START,0L);b.define(SIDE,1);
        b.define(MARK,BlockPos.ZERO);b.define(PITCH,0f);
        b.define(COIL_STROKE, CoilStroke.LIFT.ordinal());
        b.define(BREATH_RAY, new Vector3f());
    }
    public HuntMove motion(){return HuntMove.values()[entityData.get(MOVE)];}
    public long start(){return entityData.get(START);}
    public int side(){return entityData.get(SIDE);}
    public BlockPos mark(){return entityData.get(MARK);}
    public float aimPitch(){return entityData.get(PITCH);}
    public Vec3 breathRay() {
        var ray = entityData.get(BREATH_RAY);
        return new Vec3(ray.x(),ray.y(),ray.z());
    }
    public int age(){return (int)(level().getGameTime()-start());}
    public static float coilFlightPhase(HuntMove move, float elapsed) {
        if (move == HuntMove.HAUL) return Mth.clamp(elapsed / move.ticks, 0, 1);
        float phase = elapsed <= COIL_RISE_END ? elapsed / COIL_RISE_END
                : (elapsed - COIL_RISE_END) / (move.ticks - COIL_RISE_END);
        return Mth.clamp(phase, 0, 1);
    }
    public CoilStroke coilStroke(HuntMove move, float elapsed) {
        if (move == HuntMove.ARRIVE) return elapsed <= COIL_RISE_END ? CoilStroke.LIFT : CoilStroke.FORWARD;
        return CoilStroke.ALL[entityData.get(COIL_STROKE)];
    }
    @Override public void startSeenByPlayer(ServerPlayer p){super.startSeenByPlayer(p);bar.addPlayer(p);}
    @Override public void stopSeenByPlayer(ServerPlayer p){super.stopSeenByPlayer(p);bar.removePlayer(p);}
    @Override public boolean canUsePortal(boolean passengers){return false;}
    @Override public boolean removeWhenFarAway(double d){return false;}
    @Override public boolean causeFallDamage(double distance,float multiplier,DamageSource src){return false;}
    private void sound(SoundEvent sound,float pitch){level().playSound(null,blockPosition(),sound,SoundSource.HOSTILE,1.25f,pitch);}
    private void face(float yaw){setYRot(yaw);setYHeadRot(yaw);setYBodyRot(yaw);}
    private static float yaw(Vec3 v){return (float)Math.toDegrees(Math.atan2(-v.x,v.z));}
    private Vec3 forward(){return Vec3.directionFromRotation(0,lockedYaw);}
    private Vec3 right(){Vec3 f=forward();return new Vec3(-f.z,0,f.x);}
    private Vec3 above(double height){return position().add(0,height*hunt.scale,0);}
    private void begin(HuntMove move) {
        origin=position();lockedYaw=getYRot();struck.clear();getNavigation().stop();
        coilDriftLift = 0;
        if (move == HuntMove.BREATH) {
            breathDirection = Vec3.ZERO;
            entityData.set(BREATH_RAY,new Vector3f());
            entityData.set(PITCH,0f);
        }
        entityData.set(MOVE,move.ordinal());entityData.set(START,level().getGameTime());
    }
    static Vec3 floorAt(ServerLevel level,BlockPos near,int depth) {
        var p=near;
        for(int i=0;i<depth;i++,p=p.below()) {
            if(!level.hasChunkAt(p) || !level.getWorldBorder().isWithinBounds(p))return null;
            if(level.getBlockState(p).isFaceSturdy(level,p,Direction.UP))
                return Vec3.atBottomCenterOf(p.above());
        }
        return null;
    }
    boolean fits(ServerLevel level,Vec3 pos) {
        return level.noCollision(this,getBoundingBox().move(pos.subtract(position()))) &&
                level.getWorldBorder().isWithinBounds(BlockPos.containing(pos));
    }
    boolean arrive(ServerLevel level,BlockPos floor,Direction preferred) {
        setNoGravity(hunt==VoidHunt.COIL);
        if (hunt == VoidHunt.WYRM) {
            wyrmClimb = WyrmClimb.find(level, this, floor, preferred);
            if (wyrmClimb == null) return groundWyrm(level, floor, preferred);
            float inward = wyrmClimb.inward().toYRot();
            snapTo(wyrmClimb.position(0), inward, 0);
            face(inward);
            destination = wyrmClimb.position(1);
            entityData.set(MARK, BlockPos.containing(destination));
            setNoGravity(true);
            begin(HuntMove.ARRIVE);
            return true;
        }
        if(hunt==VoidHunt.COIL) {
            int clearance=Mth.ceil(hunt.width/2)+2;
            for(var d:List.of(preferred,preferred.getClockWise(),preferred.getCounterClockWise(),preferred.getOpposite())) {
                for(int n=1;n<=38;n++) {
                    BlockPos test=floor.relative(d,n);
                    Vec3 edge=floorAt(level,test.above(5),15);
                    if(edge!=null)continue;
                    for(int deeper=0;deeper<=8;deeper+=2) {
                        var inside=floorAt(level,test.relative(d.getOpposite(),3+deeper).above(6),17);
                        if(inside==null)continue;
                        Vec3 rim=Vec3.atBottomCenterOf(test.relative(d,clearance));
                        var outside=new Vec3(rim.x,inside.y-1.5*hunt.scale,rim.z);
                        if(!fits(level,outside))continue;
                        Vec3 hover = new Vec3(rim.x, inside.y + COIL_FLIGHT_CLEARANCE, rim.z)
                                .lerp(inside.add(0, COIL_FLIGHT_CLEARANCE, 0), .58);
                        if (!clearClimb(level, outside, hover)) continue;
                        coilHome = BlockPos.containing(inside);
                        inside = hover;
                        float inward=yaw(inside.subtract(outside));
                        snapTo(outside,inward,0);
                        face(inward);
                        destination=inside;entityData.set(MARK,BlockPos.containing(inside));
                        setNoGravity(true);begin(HuntMove.ARRIVE);return true;
                    }
                    break;
                }
            }
            return false;
        }
        Vec3 at=Vec3.atBottomCenterOf(floor.above());
        if(!fits(level,at))return false;
        snapTo(at,preferred.toYRot()+180,0);face(getYRot());begin(HuntMove.ARRIVE);return true;
    }

    private boolean groundWyrm(ServerLevel level, BlockPos floor, Direction preferred) {
        // A narrow or crumbling edge can't carry both foreclaws. Start on a nearby shelf.
        for (var side : List.of(preferred, preferred.getClockWise(), preferred.getCounterClockWise(), preferred.getOpposite())) {
            for (int distance : new int[]{9, 12, 6, 15, 3, 0}) {
                for (int lateral : new int[]{0, 3, -3, 6, -6}) {
                    var stand = floorAt(level, floor.relative(side,distance).relative(side.getClockWise(),lateral).above(6), 16);
                    if (stand == null) continue;
                    for (int rise = 0; rise <= 3; rise++) {
                        Vec3 point = stand.add(0,rise,0);
                        AABB body = getBoundingBox().move(point.subtract(position()));
                        if (!fits(level,point) || level.noCollision(this,body.move(0,-.06,0))) continue;
                        float facing = yaw(Vec3.atBottomCenterOf(floor).subtract(point));
                        snapTo(point,facing,0);
                        face(facing);
                        begin(HuntMove.REST);
                        cooldown = 32;
                        return true;
                    }
                }
            }
        }
        return false;
    }

    private boolean clearClimb(ServerLevel level,Vec3 outside,Vec3 inside) {
        var high=new Vec3(outside.x,inside.y+.15,outside.z);
        int steps=Mth.ceil(high.distanceTo(inside));
        for(int step=0;step<=steps;step++) {
            if(!fits(level,high.lerp(inside,step/(double)steps)))return false;
        }
        return true;
    }
    @Override protected void customServerAiStep(ServerLevel level) {
        placeLimbs(level);
        bar.setProgress(getHealth()/getMaxHealth());
        bar.setVisible(hunt!=VoidHunt.WYRM || motion()!=HuntMove.ARRIVE || age()>=63);
        if(motion()!=HuntMove.REST && motion()!=HuntMove.WALK) {
            act(level,motion(),age());
            if(motion()!=HuntMove.REST && age()>=motion().ticks) {
                if(motion()==HuntMove.ARRIVE)setNoGravity(hunt==VoidHunt.COIL);
                wyrmClimb = null;
                boolean continueSwimming = hunt == VoidHunt.COIL && motion() != HuntMove.UNDERTOW;
                begin(continueSwimming ? HuntMove.WALK : HuntMove.REST);
                cooldown=hunt==VoidHunt.COIL?42:20;
            }
            return;
        }
        var prey=level.players().stream().filter(p->canAttack(p)&&distanceToSqr(p)<56*56)
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if(prey==null){
            if (hunt == VoidHunt.COIL) driftCoil(level, null);
            else if (motion()!=HuntMove.REST) begin(HuntMove.REST);
            return;
        }
        Vec3 delta=prey.position().subtract(position());
        float targetYaw=yaw(delta),turn=Mth.wrapDegrees(targetYaw-getYRot());
        double distance=delta.horizontalDistance();
        if(cooldown>0)cooldown--;
        boolean canStrike = hunt != VoidHunt.COIL
                || Math.abs(delta.y) < 8 && getY() >= coilCenter().y + COIL_FLIGHT_CLEARANCE - .35
                && (motion() != HuntMove.WALK || age() % HuntMove.WALK.ticks == 0);
        if(cooldown==0 && distance<attackRange() && canStrike && (hunt!=VoidHunt.WYRM || onGround())) {
            var move=switch(hunt) {
                case FLINT -> sequence%2==0?HuntMove.ROLL:HuntMove.SHOVE;
                case HART -> sequence%2==0 || distance>5?HuntMove.CHARGE:HuntMove.HOOK;
                case COIL -> sequence%2==0?HuntMove.UNDERTOW:HuntMove.HAUL;
                case WYRM -> Math.abs(turn)>115 && distance<9*hunt.scale ? HuntMove.TAIL :
                        distance>9*hunt.scale || delta.y>4*hunt.scale || sequence%3==0 ? HuntMove.BREATH :
                        sequence%3==1?HuntMove.WING:HuntMove.TAIL;
            };
            if(move==HuntMove.ROLL)face(targetYaw-90*(turn>=0?1:-1));
            else if(move==HuntMove.TAIL)face(targetYaw+180);
            else if(hunt==VoidHunt.COIL)coilAttackYaw=targetYaw;
            else face(targetYaw);
            entityData.set(SIDE,turn>=0?1:-1);
            if(move==HuntMove.CHARGE) {
                var near=prey.blockPosition().relative(prey.getDirection(),5);
                var land=floorAt(level,near.above(4),11);
                if(land==null || !fits(level,land))land=position();
                destination=land;entityData.set(MARK,BlockPos.containing(land));
                face(yaw(prey.position().subtract(land)));
            }
            if (move == HuntMove.HAUL) chooseHaul(level, turn >= 0 ? 1 : -1, targetYaw);
            if(move==HuntMove.UNDERTOW)entityData.set(MARK,prey.blockPosition());
            quarry=prey.getUUID();begin(move);sequence++;return;
        }
        if (hunt == VoidHunt.COIL) driftCoil(level, prey);
        else if(distance>Math.min(4*hunt.scale,attackRange()*.5)) {
            face(Mth.approachDegrees(getYRot(),targetYaw,5));
            if(motion()!=HuntMove.WALK)begin(HuntMove.WALK);
            getNavigation().moveTo(prey,1.0);
        } else if(motion()!=HuntMove.REST)begin(HuntMove.REST);
    }
    private int attackRange(){return switch(hunt){case FLINT->5;case HART->17;case COIL->16;case WYRM->30;};}

    private Vec3 coilCenter() {
        if (coilHome == null) coilHome = blockPosition();
        return Vec3.atBottomCenterOf(coilHome);
    }

    private Vec3 insideCoilArena(Vec3 point) {
        Vec3 home = coilCenter();
        Vec3 offset = new Vec3(point.x - home.x, 0, point.z - home.z);
        if (offset.horizontalDistanceSqr() <= COIL_ARENA_RADIUS * COIL_ARENA_RADIUS) return point;
        Vec3 edge = home.add(offset.normalize().scale(COIL_ARENA_RADIUS));
        return new Vec3(edge.x, point.y, edge.z);
    }

    private void driftCoil(ServerLevel level, ServerPlayer prey) {
        Vec3 home = coilCenter();
        Vec3 target = prey == null ? home : prey.position();
        Vec3 flat = new Vec3(target.x - getX(), 0, target.z - getZ());
        double distance = flat.horizontalDistance();
        Vec3 forward = distance < .01 ? Vec3.directionFromRotation(0, getYRot()) : flat.scale(1 / distance);
        double advance = Mth.clamp((distance - (prey == null ? 0 : 9.5)) * .045, -.15, .20);
        double orbit = prey == null ? 0 : .115 * ((sequence / 2) % 2 == 0 ? 1 : -1);
        Vec3 travel = forward.scale(advance).add(-forward.z * orbit, 0, forward.x * orbit);
        Vec3 ahead = position().add(travel);
        if (!level.hasChunkAt(BlockPos.containing(ahead))) return;
        Vec3 floor = floorAt(level, BlockPos.containing(ahead.x, Math.max(getY() + 2, home.y + 4), ahead.z), 10);
        double minimumY = floor == null ? home.y + COIL_FLIGHT_CLEARANCE
                : Math.max(home.y + COIL_FLIGHT_CLEARANCE, Math.min(home.y + 8, floor.y + COIL_FLIGHT_CLEARANCE));
        // Commit to a stroke through its recovery. An upward stroke lifts in place.
        double baseY = getY() - coilDriftLift;
        if (motion() != HuntMove.WALK) begin(HuntMove.WALK);
        if (age() <= 1 || age() % HuntMove.WALK.ticks == 0) {
            boolean canSwim = travel.horizontalDistanceSqr() > .0025 && baseY >= minimumY - .18;
            var stroke = canSwim ? CoilStroke.along(travel, getYRot()) : CoilStroke.LIFT;
            entityData.set(COIL_STROKE, stroke.ordinal());
        }
        boolean lifting = coilStroke(HuntMove.WALK, age()) == CoilStroke.LIFT;
        double stroke = Math.floorMod(age(), HuntMove.WALK.ticks) / (double) HuntMove.WALK.ticks;
        double thrust = lifting ? 0 : .66 + .69 * (smooth(Mth.clamp((stroke - .36) / .20, 0, 1))
                - smooth(Mth.clamp((stroke - .63) / .26, 0, 1)));
        Vec3 next = insideCoilArena(position().add(travel.scale(thrust)));
        Vec3 step = next.subtract(position());
        if (step.horizontalDistanceSqr() > .29 * .29) next = position().add(step.normalize().scale(.29));
        if (!level.hasChunkAt(BlockPos.containing(next))) return;

        double height = minimumY + .25 + .23 * Math.sin(tickCount * .065)
                + Mth.clamp((target.y - home.y) * .38, 0, 2.5);
        double strokeLift = lifting ? coilStrokeLift(stroke) : 0;
        double nextBaseY = baseY + Mth.clamp((height - baseY) * .10, -.15, .15);
        if (distance > .01) face(Mth.approachDegrees(getYRot(), yaw(flat), 3));
        flyCoil(new Vec3(next.x, nextBaseY + strokeLift, next.z));
        coilDriftLift = Mth.clamp(getY() - nextBaseY, 0, strokeLift);
    }

    private void chooseHaul(ServerLevel level, int direction, float targetYaw) {
        Vec3 front = Vec3.directionFromRotation(0, targetYaw);
        Vec3 across = new Vec3(-front.z, 0, front.x).scale(direction * 7);
        for (int side : new int[]{1, -1}) {
            Vec3 point = insideCoilArena(position().add(across.scale(side)).add(front.scale(2.8)));
            if (fits(level, point)) {
                destination = point;
                entityData.set(COIL_STROKE, CoilStroke.along(point.subtract(position()), targetYaw).ordinal());
                return;
            }
        }
        destination = position();
        entityData.set(COIL_STROKE, CoilStroke.LIFT.ordinal());
    }
    private static double ramp(int t,int a,int b){return Mth.clamp((t-a)/(double)(b-a),0,1);}
    private static double smooth(double t) { return t * t * (3 - 2 * t); }
    // Accelerate as the tentacles unfurl, then coast through the rest of the stroke.
    private static double swimProgress(double phase) {
        return .22 * smooth(phase) + .78 * smooth(Mth.clamp((phase - .34) / .47, 0, 1));
    }
    private static double coilStrokeLift(double phase) {
        // Rise through the downstroke, crest after full extension, and drift down during release.
        double rise = smooth(Mth.clamp((phase - .37) / .28, 0, 1));
        double fall = smooth(Mth.clamp((phase - .68) / .32, 0, 1));
        return 1.55 * (rise - fall);
    }
    private void travelTo(Vec3 target){move(MoverType.SELF,target.subtract(position()));}
    private void flyCoil(Vec3 target) {
        setDeltaMovement(Vec3.ZERO);
        travelTo(target);
    }
    private void stepGround(ServerLevel l,Vec3 delta) {
        Vec3 next=position().add(delta);
        if(floorAt(l,BlockPos.containing(next).above(),4)!=null)move(MoverType.SELF,delta);
    }
    private void act(ServerLevel l,HuntMove m,int t) {
        if (hunt == VoidHunt.COIL && (m == HuntMove.UNDERTOW || m == HuntMove.HAUL) && t <= 32)
            lockedYaw = Mth.approachDegrees(lockedYaw, coilAttackYaw, 6);
        face(lockedYaw);
        Vec3 f=forward(),side=right().scale(side());
        switch(m) {
            case ARRIVE -> {
                if(hunt==VoidHunt.WYRM) {
                    pullOntoLedge(l, t);
                } else if (hunt == VoidHunt.COIL) {
                    Vec3 high = new Vec3(origin.x, destination.y, origin.z);
                    double phase = coilFlightPhase(m, t);
                    Vec3 path = t <= COIL_RISE_END ? origin.lerp(high, swimProgress(phase))
                            : high.lerp(destination, swimProgress(phase));
                    flyCoil(t <= COIL_RISE_END ? path.add(0, coilStrokeLift(phase), 0) : path);
                    if(t==32)sound(SoundEvents.SQUID_SQUIRT,.55f);
                }
            }
            case ROLL -> {
                if(t>=23 && t<=34)stepGround(l,side.scale(.20));
                if(t==26||t==32||t==38) {
                    sound(SoundEvents.STONE_BREAK,.52f);hit(l,position().add(0,.75,0),side,3.3,1.4);
                }
            }
            case SHOVE,CHARGE -> {
                int a=m==HuntMove.CHARGE?31:19;
                if(m==HuntMove.CHARGE) {
                    if(t<28 && t%4==0)for(int s:new int[]{-1,1})
                        particles(l,ParticleTypes.REVERSE_PORTAL,destination.add(right().scale(s*.30)).add(0,.10,0),5,.08);
                    if(t==28){snapTo(destination,lockedYaw,0);sound(SoundEvents.ENDERMAN_TELEPORT,.8f);}
                }
                if(t>=a && t<a+12){stepGround(l,f.scale(m==HuntMove.CHARGE?.53:.24));hit(l,position().add(0,1,0),f,2.8,.85);}
                if(t==a)sound(SoundEvents.RAVAGER_STEP,.9f);
            }
            case HOOK -> {if(t>=17 && t<=25)hit(l,position().add(0,1.4,0),f.add(side.scale((t-21)*.34)).normalize(),3.5,.85);}
            case UNDERTOW -> {
                if(t==12 || t==23)sound(SoundEvents.SQUID_SQUIRT,.7f);
                if(t>=38 && t<=54)for(int s:new int[]{-1,1}) {
                    Vec3 tip = armTip(s,t);
                    hit(l, tip, new Vec3(0,-1,0), 4.2*hunt.scale, .88*hunt.scale);
                }
                if (t > 54) {
                    double dip = Math.min(5.6, Math.max(0, origin.y - mark().getY() - .25));
                    flyCoil(origin.add(0, -dip * smooth(ramp(t, 54, 76)), 0));
                }
            }
            case HAUL -> {
                if(t%16==4)sound(SoundEvents.SQUID_SQUIRT,.65f);
                double phase = coilFlightPhase(m, t);
                double lift = coilStroke(m, t) == CoilStroke.LIFT ? coilStrokeLift(phase) : 0;
                flyCoil(origin.lerp(destination, swimProgress(phase)).add(0, lift, 0));
            }
            case BREATH -> breathe(l,t);
            case WING -> {
                if (t == WyrmWing.FIRST_CLAP || t == WyrmWing.SECOND_CLAP) wingClap(l);
            }
            case TAIL -> {
                if (t == 35) sound(SoundEvents.RAVAGER_STEP,.5f);
                if (t >= 35 && t < 45) hit(l,above(.95),f.scale(-1),8.4*hunt.scale,1.15*hunt.scale);
            }
            default -> {}
        }
    }
    private void breathe(ServerLevel level, int tick) {
        if (tick == 25) sound(SoundEvents.AMETHYST_BLOCK_RESONATE,.6f);
        if (tick > WyrmBreath.END) return;
        if (tick == WyrmBreath.END) {
            entityData.set(BREATH_RAY,new Vector3f());
            return;
        }
        Vec3 target = tick <= WyrmBreath.FIRE && quarry != null
                && level.getEntity(quarry) instanceof ServerPlayer prey && canAttack(prey) ? prey.getEyePosition() : null;
        float pitch = aimPitch();
        if (target != null) {
            lockedYaw = Mth.approachDegrees(lockedYaw,yaw(target.subtract(position())),4);
            face(lockedYaw);
            // The muzzle moves with the pitched neck. Re-evaluate its height while aiming.
            for (int step = 0; step < 2; step++) {
                Vec3 aim = target.subtract(position().add(WyrmBreath.mouthOffset(tick,WyrmBreath.pitch(tick,pitch),lockedYaw,hunt.scale)));
                pitch = Mth.clamp((float)-Math.toDegrees(Math.atan2(aim.y,Math.max(.1,aim.horizontalDistance()))),-55,55);
            }
            entityData.set(PITCH,pitch);
        }
        if (tick < WyrmBreath.FIRE) return;
        Vec3 mouth = position().add(WyrmBreath.mouthOffset(tick,WyrmBreath.pitch(tick,pitch),lockedYaw,hunt.scale));
        if (tick == WyrmBreath.FIRE) {
            Vec3 aim = target == null ? Vec3.ZERO : target.subtract(mouth);
            breathDirection = aim.dot(forward()) > .1 ? aim.normalize() : Vec3.directionFromRotation(pitch,lockedYaw);
        }
        Vec3 end = level.clip(new ClipContext(mouth,mouth.add(breathDirection.scale(31)),
                ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getLocation();
        Vec3 ray = end.subtract(mouth);
        entityData.set(BREATH_RAY,new Vector3f((float)ray.x,(float)ray.y,(float)ray.z));
        if (ray.lengthSqr() > 0) hit(level,mouth,breathDirection,ray.length(),WyrmBreath.RADIUS);
    }

    private void pullOntoLedge(ServerLevel level, int tick) {
        Vec3 position = wyrmClimb.position(ramp(tick, 0, HuntMove.ARRIVE.ticks));
        if ((tick < 45 && !wyrmClimb.hasGrip(level)) || !wyrmClimb.bodyClear(level, this, position)
                || tick >= 62 && (!wyrmClimb.landingSupported(level) || !fits(level, destination))) {
            wyrmClimb = null;
            setNoGravity(false);
            begin(HuntMove.REST);
            return;
        }
        setDeltaMovement(Vec3.ZERO);
        setPos(position);
        if (tick == 11 || tick == 61 || tick == 68) sound(SoundEvents.RAVAGER_STEP, .53f);
    }
    private void placeLimbs(ServerLevel l) {
        List<Vec3> tips=new ArrayList<>();
        if(hunt==VoidHunt.COIL && motion()==HuntMove.UNDERTOW && age()>=38) {
            tips.add(armTip(-1,age()).add(0,-.55*hunt.scale,0));tips.add(armTip(1,age()).add(0,-.55*hunt.scale,0));
        } else if(hunt==VoidHunt.WYRM && motion()==HuntMove.TAIL && age()>=44) {
            for(int i=3;i<=7;i+=2)tips.add(position().add(forward().scale(-i*hunt.scale)));
        } else if(hunt==VoidHunt.WYRM && motion()==HuntMove.WING && age()>=WyrmWing.SECOND_CLAP) {
            for (int wing = 0; wing < 2; wing++) {
                Vec3 joint = WyrmWing.knuckle(age(), wing).scale(hunt.scale);
                tips.add(position().add(forward().scale(joint.z)).subtract(right().scale(joint.x)).add(0,joint.y-1.55,0));
            }
        }
        while(limbs.size()>tips.size())limbs.removeLast().discard();
        for(int i=0;i<tips.size();i++){
            if(i>=limbs.size() || limbs.get(i).isRemoved()){
                var limb=HuntLimb.TYPE.create(l,EntitySpawnReason.TRIGGERED);
                if(limb==null)return;
                limb.owner=this;limb.setPos(tips.get(i));
                if(!l.addFreshEntity(limb))return;
                if(i==limbs.size())limbs.add(limb);else limbs.set(i,limb);
            } else limbs.get(i).setPos(tips.get(i));
        }
    }
    Vec3 armTip(int sign,int t) {
        double spread=3.3-2.45*ramp(t,38,54);
        return above(1.85).add(forward().scale(4.3*hunt.scale)).add(right().scale(sign*spread*hunt.scale));
    }
    private void particles(ServerLevel l,net.minecraft.core.particles.ParticleOptions type,Vec3 at,int n,double r) {
        l.sendParticles(type,at.x,at.y,at.z,n,r,r,r,.01);
    }
    private void wingClap(ServerLevel level) {
        Vec3 forward = forward();
        Vec3 source = above(.72);
        double range = WyrmWing.RANGE * hunt.scale;
        double launchSpeed = 2.35;
        sound(SoundEvents.RAVAGER_STEP,.53f);
        for (var player : level.players()) {
            if (!canAttack(player)) continue;
            Vec3 target = player.getBoundingBox().getCenter();
            Vec3 offset = target.subtract(source);
            double distance = offset.horizontalDistance();
            if (distance > range || Math.abs(offset.y) > 2.2*hunt.scale || offset.dot(forward) < WyrmWing.ARC_COS*distance) continue;
            // Block collision shapes provide cover for the whole shockwave, including the push.
            if (level.clip(new ClipContext(source,target,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this))
                    .getType() != HitResult.Type.MISS) continue;
            doHurtTarget(level, player);
            if (player.isAlive()) {
                Vec3 away = distance > .01 ? new Vec3(offset.x,0,offset.z).scale(launchSpeed/distance) : forward.scale(launchSpeed);
                player.setDeltaMovement(away.add(0,.24,0));
                // Let the vanilla hurt update send the final velocity once to the player and observers.
                player.syncVelocity = true;
            }
        }
    }
    private void hit(ServerLevel l,Vec3 from,Vec3 dir,double range,double radius) {
        Vec3 to=from.add(dir.scale(range));
        for(var p:l.players()) {
            if(!canAttack(p)||struck.contains(p.getUUID()))continue;
            var box=p.getBoundingBox().inflate(radius);
            if(!(box.contains(from)||box.clip(from,to).isPresent()))continue;
            Vec3 target=p.getBoundingBox().getCenter();
            if(l.clip(new ClipContext(from,target,ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getType()!=HitResult.Type.MISS)continue;
            if(doHurtTarget(l,p))struck.add(p.getUUID());
        }
    }
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount) {
        UUID hunter=source.getEntity() instanceof ServerPlayer p && amount>0 ? p.getUUID() : null;
        boolean first= hunter!=null && contributors.add(hunter);
        boolean exposed=switch(motion()) {
            case ROLL -> age()>38;case CHARGE -> age()>44; case UNDERTOW -> age()>54;
            case BREATH -> age()>=WyrmBreath.END;case WING -> age()>=WyrmWing.RECOVERY;case TAIL -> age()>46;default -> false;};
        boolean hurt=super.hurtServer(level,source,exposed?amount*1.35f:amount);
        if(first && !hurt)contributors.remove(hunter);
        return hurt;
    }
    @Override public void die(DamageSource source) {
        if(!rewardGiven && level() instanceof ServerLevel level) {
            rewardGiven=true;
            boolean paid=false;
            for(var p:level.players())if(contributors.contains(p.getUUID()) && distanceToSqr(p)<96*96) {
                HexBenchMenu.give(p,hunt.prize);
                VoidHunt.record(p,"hunt_"+hunt.id);
                paid=true;
            }
            if(!paid && !contributors.isEmpty())spawnAtLocation(level,hunt.prize);
        }
        super.die(source);
    }
    @Override protected void addAdditionalSaveData(ValueOutput out) {
        super.addAdditionalSaveData(out);
        out.putString("Hunters",String.join(",",contributors.stream().map(UUID::toString).toList()));
        out.putBoolean("TrophyPaid",rewardGiven);out.putLong("Grip",mark().asLong());
        out.putInt("Sequence",sequence);
        if (coilHome != null) out.putLong("CoilHome", coilHome.asLong());
        if(motion()==HuntMove.ARRIVE && hunt==VoidHunt.WYRM)out.putBoolean("Climbing",true);
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);contributors.clear();
        for(String id:in.getStringOr("Hunters","").split(","))if(!id.isEmpty())contributors.add(UUID.fromString(id));
        rewardGiven=in.getBooleanOr("TrophyPaid",false);sequence=in.getIntOr("Sequence",0);
        entityData.set(MARK,BlockPos.of(in.getLongOr("Grip",0)));
        if (hunt == VoidHunt.COIL) {
            long home = in.getLongOr("CoilHome", mark().asLong());
            coilHome = home == 0 ? blockPosition() : BlockPos.of(home);
        }
        if(in.getBooleanOr("Climbing",false))setPos(Vec3.atBottomCenterOf(mark()));
        setNoGravity(hunt==VoidHunt.COIL);begin(HuntMove.REST);
    }
}
