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

public final class HuntBoss extends Monster {
    private static final EntityDataAccessor<Integer> MOVE=SynchedEntityData.defineId(HuntBoss.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<Long> START=SynchedEntityData.defineId(HuntBoss.class,EntityDataSerializers.LONG);
    private static final EntityDataAccessor<Integer> SIDE=SynchedEntityData.defineId(HuntBoss.class,EntityDataSerializers.INT);
    private static final EntityDataAccessor<BlockPos> MARK=SynchedEntityData.defineId(HuntBoss.class,EntityDataSerializers.BLOCK_POS);
    private static final EntityDataAccessor<Float> PITCH=SynchedEntityData.defineId(HuntBoss.class,EntityDataSerializers.FLOAT);
    public final VoidHunt hunt;
    private final ServerBossEvent bar;
    private final Set<UUID> contributors=new HashSet<>(), struck=new HashSet<>();
    private final List<HuntLimb> limbs=new ArrayList<>();
    private int cooldown=18,sequence;
    private Vec3 origin=Vec3.ZERO, destination=Vec3.ZERO;
    private float lockedYaw;
    private UUID quarry;
    private boolean rewardGiven;
    HuntBoss(EntityType<? extends HuntBoss> type,Level level,VoidHunt hunt) {
        super(type,level);this.hunt=hunt;
        bar=new ServerBossEvent(UUID.randomUUID(),type.getDescription(),hunt==VoidHunt.FLINT?BossEvent.BossBarColor.YELLOW:BossEvent.BossBarColor.PURPLE,BossEvent.BossBarOverlay.PROGRESS);
        setPersistenceRequired();
    }
    @Override protected void defineSynchedData(SynchedEntityData.Builder b) {
        super.defineSynchedData(b); b.define(MOVE,0);b.define(START,0L);b.define(SIDE,1);
        b.define(MARK,BlockPos.ZERO);b.define(PITCH,0f);
    }
    public HuntMove motion(){return HuntMove.values()[entityData.get(MOVE)];}
    public long start(){return entityData.get(START);}
    public int side(){return entityData.get(SIDE);}
    public BlockPos mark(){return entityData.get(MARK);}
    public float aimPitch(){return entityData.get(PITCH);}
    public int age(){return (int)(level().getGameTime()-start());}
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
    private void begin(HuntMove move) {
        origin=position();lockedYaw=getYRot();struck.clear();getNavigation().stop();
        entityData.set(MOVE,move.ordinal());entityData.set(START,level().getGameTime());
    }
    private Vec3 floorAt(ServerLevel level,BlockPos near,int depth) {
        var p=near;
        for(int i=0;i<depth;i++,p=p.below()) {
            if(!level.hasChunkAt(p) || !level.getWorldBorder().isWithinBounds(p))return null;
            if(level.getBlockState(p).isFaceSturdy(level,p,Direction.UP))
                return Vec3.atBottomCenterOf(p.above());
        }
        return null;
    }
    private boolean fits(ServerLevel level,Vec3 pos) {
        return level.noCollision(this,getBoundingBox().move(pos.subtract(position()))) &&
                level.getWorldBorder().isWithinBounds(BlockPos.containing(pos));
    }
    boolean arrive(ServerLevel level,BlockPos floor,Direction preferred) {
        setNoGravity(hunt==VoidHunt.COIL);
        if(hunt==VoidHunt.COIL || hunt==VoidHunt.WYRM) {
            for(var d:List.of(preferred,preferred.getClockWise(),preferred.getCounterClockWise(),preferred.getOpposite())) {
                for(int n=1;n<=28;n++) {
                    BlockPos test=floor.relative(d,n);
                    Vec3 edge=floorAt(level,test.above(3),9);
                    if(edge!=null)continue;
                    var inside=floorAt(level,test.relative(d.getOpposite(),4).above(3),10);
                    if(inside==null)break;
                    Vec3 outside=Vec3.atBottomCenterOf(test.relative(d,3));
                    outside=new Vec3(outside.x,inside.y-(hunt==VoidHunt.COIL?1.5:3),outside.z);
                    Vec3 high=new Vec3(outside.x,inside.y+.15,outside.z);
                    if(!fits(level,outside)||!fits(level,high)||!fits(level,inside))break;
                    snapTo(outside,yaw(inside.subtract(outside)),0);
                    face(yaw(inside.subtract(outside)));
                    destination=inside;entityData.set(MARK,BlockPos.containing(inside));
                    setNoGravity(true);begin(HuntMove.ARRIVE);return true;
                }
            }
            return false;
        }
        Vec3 at=Vec3.atBottomCenterOf(floor.above());
        if(!fits(level,at))return false;
        snapTo(at,preferred.toYRot()+180,0);face(getYRot());begin(HuntMove.ARRIVE);return true;
    }
    @Override protected void customServerAiStep(ServerLevel level) {
        placeLimbs(level);
        bar.setProgress(getHealth()/getMaxHealth());
        bar.setVisible(hunt!=VoidHunt.WYRM || motion()!=HuntMove.ARRIVE || age()>=63);
        if(motion()!=HuntMove.REST && motion()!=HuntMove.WALK) {
            act(level,motion(),age());
            if(age()>=motion().ticks) {
                if(motion()==HuntMove.ARRIVE)setNoGravity(hunt==VoidHunt.COIL);
                begin(HuntMove.REST);cooldown=20;
            }
            return;
        }
        var prey=level.players().stream().filter(p->canAttack(p)&&distanceToSqr(p)<56*56)
                .min(Comparator.comparingDouble(this::distanceToSqr)).orElse(null);
        if(prey==null){if(motion()!=HuntMove.REST)begin(HuntMove.REST);return;}
        Vec3 delta=prey.position().subtract(position());
        float targetYaw=yaw(delta),turn=Mth.wrapDegrees(targetYaw-getYRot());
        double distance=delta.horizontalDistance();
        if(cooldown>0)cooldown--;
        if(cooldown==0 && (distance<attackRange() || hunt==VoidHunt.COIL)) {
            var move=switch(hunt) {
                case FLINT -> sequence%2==0?HuntMove.ROLL:HuntMove.SHOVE;
                case HART -> sequence%2==0 || distance>5?HuntMove.CHARGE:HuntMove.HOOK;
                case COIL -> sequence%2==0?HuntMove.UNDERTOW:HuntMove.HAUL;
                case WYRM -> Math.abs(turn)>115 && distance<9 ? HuntMove.TAIL :
                        distance>9 || delta.y>4 || sequence%3==0 ? HuntMove.BREATH :
                        sequence%3==1?HuntMove.WING:HuntMove.TAIL;
            };
            if(move==HuntMove.ROLL)face(targetYaw-90*(turn>=0?1:-1));
            else if(move==HuntMove.TAIL)face(targetYaw+180);
            else if(move==HuntMove.WING)face(targetYaw-65*(turn>=0?1:-1));
            else if(move!=HuntMove.UNDERTOW)face(targetYaw);
            if(move==HuntMove.UNDERTOW)face(yaw(Vec3.atCenterOf(mark()).subtract(position())));
            entityData.set(SIDE,turn>=0?1:-1);
            if(move==HuntMove.CHARGE) {
                var near=prey.blockPosition().relative(prey.getDirection(),5);
                var land=floorAt(level,near.above(4),11);
                if(land==null || !fits(level,land))land=position();
                destination=land;entityData.set(MARK,BlockPos.containing(land));
                face(yaw(prey.position().subtract(land)));
            }
            if(move==HuntMove.BREATH)entityData.set(PITCH,(float)-Math.toDegrees(Math.atan2(prey.getEyeY()-(getY()+2.6),Math.max(.1,distance))));
            if(move==HuntMove.HAUL)chooseGrip(level,prey);
            quarry=prey.getUUID();begin(move);sequence++;return;
        }
        if(hunt!=VoidHunt.COIL && distance>Math.min(4,attackRange()*.5)) {
            face(Mth.approachDegrees(getYRot(),targetYaw,5));
            if(motion()!=HuntMove.WALK)begin(HuntMove.WALK);
            getNavigation().moveTo(prey,1.0);
        } else if(motion()!=HuntMove.REST)begin(HuntMove.REST);
    }
    private int attackRange(){return switch(hunt){case FLINT->5;case HART->17;case COIL->9;case WYRM->30;};}
    private void chooseGrip(ServerLevel level,ServerPlayer prey) {
        var start=mark(); Vec3 best=position();
        for(var d:Direction.Plane.HORIZONTAL) {
            var near=start.relative(d,4);
            var ledge=floorAt(level,near.above(2),6);
            if(ledge==null)continue;
            Vec3 out=position().add(d.getStepX()*4,0,d.getStepZ()*4);
            if(floorAt(level,BlockPos.containing(out).above(2),6)!=null || !fits(level,out))continue;
            best=out;entityData.set(MARK,BlockPos.containing(ledge));break;
        }
        destination=best;face(yaw(Vec3.atCenterOf(mark()).subtract(position())));
    }
    private static double ramp(int t,int a,int b){return Mth.clamp((t-a)/(double)(b-a),0,1);}
    private void travelTo(Vec3 target){move(MoverType.SELF,target.subtract(position()));}
    private void stepGround(ServerLevel l,Vec3 delta) {
        Vec3 next=position().add(delta);
        if(floorAt(l,BlockPos.containing(next).above(),4)!=null)move(MoverType.SELF,delta);
    }
    private void act(ServerLevel l,HuntMove m,int t) {
        face(lockedYaw);
        Vec3 f=forward(),side=right().scale(side());
        switch(m) {
            case ARRIVE -> {
                if(hunt==VoidHunt.WYRM) {
                    Vec3 high=new Vec3(origin.x,destination.y+.15,origin.z);
                    travelTo(t<=36?origin.lerp(high,ramp(t,8,36)):high.lerp(destination,ramp(t,36,68)));
                    if(t==36 || t==68)sound(SoundEvents.RAVAGER_STEP,.53f);
                } else if(hunt==VoidHunt.COIL && t==32)sound(SoundEvents.SQUID_SQUIRT,.55f);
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
                    Vec3 tip=armTip(s,t);hit(l,tip.add(0,-.6,0),new Vec3(0,1,0),1.4,.88);
                }
            }
            case HAUL -> {if(t%16==4)sound(SoundEvents.SQUID_SQUIRT,.65f);travelTo(origin.lerp(destination,ramp(t,20,66)));}
            case BREATH -> {
                if(t<38 && quarry!=null && l.getEntity(quarry) instanceof ServerPlayer prey && canAttack(prey)){
                    Vec3 aim=prey.getEyePosition().subtract(position().add(0,2.6,0));
                    lockedYaw=Mth.approachDegrees(lockedYaw,yaw(aim),4);
                    face(lockedYaw);
                    entityData.set(PITCH,(float)-Math.toDegrees(Math.atan2(aim.y,Math.max(.1,aim.horizontalDistance()))));
                }
                if(t==25)sound(SoundEvents.AMETHYST_BLOCK_RESONATE,.6f);
                if(t>4 && t<37){
                    Vec3 base=position().add(0,2.25,0);
                    Vec3 end=base.add(f.scale(1.12)).add(Vec3.directionFromRotation(aimPitch()-20,lockedYaw).scale(3.2));
                    particles(l,ParticleTypes.WITCH,base.lerp(end,ramp(t,5,35)),3,.13);
                }
                if(t>=38 && t<=68){
                    Vec3 dir=Vec3.directionFromRotation(aimPitch(),lockedYaw+(t-53)*1.7f);
                    Vec3 mouth=position().add(0,2.32,0).add(f.scale(1.12)).add(Vec3.directionFromRotation(aimPitch()-20,lockedYaw).scale(3.2));
                    Vec3 end=l.clip(new ClipContext(mouth,mouth.add(dir.scale(31)),ClipContext.Block.COLLIDER,ClipContext.Fluid.NONE,this)).getLocation();
                    for(double n=0;n<mouth.distanceTo(end);n+=.75)particles(l,ParticleTypes.END_ROD,mouth.add(dir.scale(n)),1,.13);
                    hit(l,mouth,dir,mouth.distanceTo(end),.65);
                }
            }
            case WING,TAIL -> {
                int impact=m==HuntMove.WING?32:35;
                if(t==impact)sound(SoundEvents.RAVAGER_STEP,.5f);
                if(t>=impact && t<impact+10) {
                    Vec3 dir=m==HuntMove.TAIL?f.scale(-1):side.add(f.scale(1-(t-impact)*.22)).normalize();
                    hit(l,position().add(0,.95,0),dir,m==HuntMove.TAIL?8.4:7,1.15);
                }
            }
            default -> {}
        }
    }
    private void placeLimbs(ServerLevel l) {
        List<Vec3> tips=new ArrayList<>();
        if(hunt==VoidHunt.COIL && motion()==HuntMove.UNDERTOW && age()>=38) {
            tips.add(armTip(-1,age()).add(0,-.55,0));tips.add(armTip(1,age()).add(0,-.55,0));
        } else if(hunt==VoidHunt.WYRM && motion()==HuntMove.TAIL && age()>=44) {
            for(int i=3;i<=7;i+=2)tips.add(position().add(forward().scale(-i)));
        } else if(hunt==VoidHunt.WYRM && motion()==HuntMove.WING && age()>=40) {
            tips.add(position().add(right().scale(4*side())).add(0,1.2,0));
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
        return position().add(0,1.85,0).add(forward().scale(4.3)).add(right().scale(sign*spread));
    }
    private void particles(ServerLevel l,net.minecraft.core.particles.ParticleOptions type,Vec3 at,int n,double r) {
        l.sendParticles(type,at.x,at.y,at.z,n,r,r,r,.01);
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
            case BREATH -> age()>68;case WING -> age()>43;case TAIL -> age()>46;default -> false;};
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
        if(motion()==HuntMove.ARRIVE && hunt==VoidHunt.WYRM)out.putBoolean("Climbing",true);
    }
    @Override protected void readAdditionalSaveData(ValueInput in) {
        super.readAdditionalSaveData(in);contributors.clear();
        for(String id:in.getStringOr("Hunters","").split(","))if(!id.isEmpty())contributors.add(UUID.fromString(id));
        rewardGiven=in.getBooleanOr("TrophyPaid",false);sequence=in.getIntOr("Sequence",0);
        entityData.set(MARK,BlockPos.of(in.getLongOr("Grip",0)));
        if(in.getBooleanOr("Climbing",false))setPos(Vec3.atBottomCenterOf(mark()));
        setNoGravity(hunt==VoidHunt.COIL);begin(HuntMove.REST);
    }
}
