package net.kyaulabs.hexagens;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.*;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.*;

/** A transient server-owned contact surface for exposed arms, tail and wing joints. */
public final class HuntLimb extends Entity {
    private static final ResourceKey<EntityType<?>> KEY=ResourceKey.create(Registries.ENTITY_TYPE,Hexagens.id("hunt_limb"));
    public static final EntityType<HuntLimb> TYPE=Registry.register(BuiltInRegistries.ENTITY_TYPE,KEY,
            EntityType.Builder.<HuntLimb>of(HuntLimb::new,MobCategory.MISC).sized(1.5f,1.4f)
                    .noSave().noSummon().updateInterval(1).clientTrackingRange(14).build(KEY));
    HuntBoss owner;
    HuntLimb(EntityType<? extends HuntLimb> type,Level level){super(type,level);noPhysics=true;}
    @Override public boolean isPickable(){return true;}
    @Override public boolean canBeHitByProjectile(){return true;}
    @Override public boolean hurtServer(ServerLevel level,DamageSource source,float amount){
        return owner!=null && owner.isAlive() && owner.hurtServer(level,source,amount);
    }
    @Override public void tick(){super.tick();if(!level().isClientSide() && (owner==null||!owner.isAlive()||owner.isRemoved()))discard();}
    @Override protected void defineSynchedData(SynchedEntityData.Builder b){}
    @Override protected void addAdditionalSaveData(ValueOutput out){}
    @Override protected void readAdditionalSaveData(ValueInput in){}
    static void register(){}
}
