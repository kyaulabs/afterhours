package net.kyaulabs.hexagens;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.syncher.*;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.Vec3;

public final class VoidAngler extends Monster {
    private static final ResourceKey<EntityType<?>> KEY = ResourceKey.create(Registries.ENTITY_TYPE, Hexagens.id("void_angler"));
    public static final EntityType<VoidAngler> TYPE = Registry.register(BuiltInRegistries.ENTITY_TYPE, KEY,
            EntityType.Builder.of(VoidAngler::new, MobCategory.MONSTER).sized(2.5f, 2.7f).eyeHeight(2.0f)
                    .clientTrackingRange(10).updateInterval(1).build(KEY));
    // World tick is shared by tracking clients, including a witness who arrives during an attack.
    private static final EntityDataAccessor<Long> START = SynchedEntityData.defineId(VoidAngler.class, EntityDataSerializers.LONG);
    static final int LUNGE = 32, CONTACT = 44, DURATION = 80;
    private Vec3 heading = Vec3.ZERO;
    private int cooldown;
    private Vec3 drift = Vec3.ZERO;

    public VoidAngler(EntityType<? extends VoidAngler> type, Level level) { super(type, level); }

    static void register() {
        FabricDefaultAttributeRegistry.register(TYPE, Monster.createMonsterAttributes()
                .add(Attributes.MAX_HEALTH, 40).add(Attributes.ATTACK_DAMAGE, 8).add(Attributes.FOLLOW_RANGE, 48));
        ServerTickEvents.END_LEVEL_TICK.register(level -> {
            if (level.dimension().equals(Hexagens.VOID) && level.getGameTime() % 240 == 0) trySpawn(level);
        });
    }

    static void trySpawn(ServerLevel level) {
        if (!level.dimension().equals(Hexagens.VOID) || !level.isSpawningMonsters() || level.getDifficulty() == Difficulty.PEACEFUL
                || !level.getGameRules().get(GameRules.SPAWN_MOBS) || !level.getGameRules().get(GameRules.SPAWN_MONSTERS)) return;
        var random = level.getRandom();
        for (ServerPlayer player : level.players()) {
            if (!player.canBeSeenAsEnemy() || random.nextInt(3) != 0
                    || !level.getEntitiesOfClass(VoidAngler.class, player.getBoundingBox().inflate(80)).isEmpty()) continue;
            double angle = random.nextDouble() * Math.PI * 2;
            int radius = 32 + random.nextInt(17);
            Vec3 pos = player.position().add(Math.cos(angle)*radius, random.nextInt(9)-4, Math.sin(angle)*radius);
            BlockPos block = BlockPos.containing(pos);
            if (pos.y < level.getMinY()+5 || pos.y > level.getMaxY()-6 || !level.hasChunkAt(block)
                    || !level.getWorldBorder().isWithinBounds(block)
                    || level.players().stream().anyMatch(p -> !p.isSpectator() && p.distanceToSqr(pos) < 24*24)) continue;
            VoidAngler fish = TYPE.create(level, EntitySpawnReason.NATURAL);
            if (fish == null) continue;
            fish.snapTo(pos, random.nextFloat()*360, 0);
            if (level.noCollision(fish, fish.getBoundingBox().inflate(1)) && level.getFluidState(block).isEmpty())
                level.addFreshEntity(fish);
        }
    }

    @Override protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(START, -1L);
    }

    public long attackStart() { return entityData.get(START); }

    public float attackFrame(float partialTick) {
        if (attackStart() < 0) return 1;
        return Mth.clamp(1 + (level().getGameTime()-attackStart()+partialTick)*1.2f, 1, 96);
    }

    @Override protected double getDefaultGravity() { return 0; }
    @Override public boolean canUsePortal(boolean allowPassengers) { return false; }
    @Override public boolean causeFallDamage(double distance, float multiplier, net.minecraft.world.damagesource.DamageSource source) { return false; }

    @Override protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (attackStart() >= 0) {
            long age = level.getGameTime() - attackStart();
            if (age >= LUNGE && age < CONTACT) {
                // Ease into the stroke, then brake at the closed-jaw pose.
                double t = (age-LUNGE+.5)/(CONTACT-LUNGE);
                move(MoverType.SELF, heading.scale(Math.sin(Math.PI*t)*.33));
            }
            if (age == CONTACT) bite(level);
            if (age >= DURATION) {
                entityData.set(START, -1L);
                cooldown = 35;
            }
            return;
        }
        if (cooldown > 0) cooldown--;
        ServerPlayer prey = level.players().stream().filter(p -> distanceToSqr(p) <= 48*48 && canAttack(p) && hasLineOfSight(p))
                .min(java.util.Comparator.comparingDouble(p -> distanceToSqr(p))).orElse(null);
        if (prey == null) {
            if (tickCount%80 == 0 || drift == Vec3.ZERO)
                drift = new Vec3(random.nextDouble()-.5, (random.nextDouble()-.5)*.35, random.nextDouble()-.5).normalize();
            steer(drift);
            move(MoverType.SELF, drift.scale(.035));
            return;
        }
        Vec3 toward = prey.getBoundingBox().getCenter().subtract(position().add(0, 1.25, 0));
        Vec3 direction = toward.normalize();
        steer(direction);
        if (toward.lengthSqr() <= 4.8*4.8 && Math.abs(toward.y) <= 1 && cooldown == 0) {
            // Keep a level strike level with the island surface. A small difference
            // between eye and jaw height must not drive the wide hitbox into its rim.
            heading = new Vec3(toward.x, 0, toward.z).normalize();
            setYRot(yaw(direction));
            setYBodyRot(getYRot());
            setYHeadRot(getYRot());
            setDeltaMovement(Vec3.ZERO);
            entityData.set(START, level.getGameTime());
        } else if (toward.lengthSqr() > 3.8*3.8 || Math.abs(toward.y) > 1) {
            move(MoverType.SELF, direction.scale(.16));
        }
    }

    private static float yaw(Vec3 direction) {
        return (float)Math.toDegrees(Math.atan2(-direction.x, direction.z));
    }

    private void steer(Vec3 direction) {
        float rotation = Mth.approachDegrees(getYRot(), yaw(direction), 8);
        setYRot(rotation);
        setYBodyRot(rotation);
        setYHeadRot(rotation);
    }

    private void bite(ServerLevel level) {
        Vec3 mouth = position().add(0, 1.25, 0);
        // Only the space swept by the jaw can hit. A sidestep or a wall can foil the strike.
        Vec3 tip = mouth.add(heading.scale(2.35));
        for (ServerPlayer p : level.players()) {
            if (!canAttack(p) || !hasLineOfSight(p)) continue;
            var target = p.getBoundingBox().inflate(.45);
            if (target.contains(mouth) || target.clip(mouth, tip).isPresent()) doHurtTarget(level, p);
        }
    }
}
