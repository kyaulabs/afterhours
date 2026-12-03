package net.kyaulabs.hexagens;

import java.util.*;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.effect.*;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.*;

final class HexAbilities {
    private static final Set<UUID> mining = new HashSet<>();
    private static final AttributeModifier BRACE = new AttributeModifier(Hexagens.id("brace"),1,AttributeModifier.Operation.ADD_VALUE);
    private static final Map<ServerPlayer,Long> cooldown = new WeakHashMap<>();
    static void register() {
        PlayerBlockBreakEvents.AFTER.register((world, player, origin, state, entity) -> {
            if (!(player instanceof ServerPlayer p) || p.isCreative() || entity != null || p.isShiftKeyDown()
                    || !state.is(BlockTags.MINEABLE_WITH_PICKAXE) || !HexSuit.powered(p,Hex.BORE)
                    || (p.getMainHandItem().getItem() instanceof InfinityTool tool && tool.expands(state))
                    || !mining.add(p.getUUID())) return;
            try {
                var chest = HexSuit.piece(p,Hex.BORE.slot);
                boolean vein = HexSuit.get(chest,"vein_follower") != 0;
                var normal = Direction.getApproximateNearest(p.getLookAngle()).getAxis();
                var queue = new ArrayDeque<BlockPos>();
                if (vein) for (var side : Direction.values()) queue.add(origin.relative(side));
                else for (int a=-1;a<=1;a++) for (int b=-1;b<=1;b++) {
                    queue.add(switch(normal) {case X -> origin.offset(0,a,b); case Y -> origin.offset(a,0,b); case Z -> origin.offset(a,b,0);});
                }
                var visited = new HashSet<BlockPos>(); visited.add(origin);
                int remaining = vein ? 12 : 8;
                while (remaining > 0 && !queue.isEmpty()) {
                    var pos = queue.remove();
                    if (!visited.add(pos) || !world.isLoaded(pos) || !world.mayInteract(p,pos)
                            || !p.isWithinBlockInteractionRange(pos,1) || !world.getBlockState(pos).is(state.getBlock())
                            || world.getBlockEntity(pos) != null || state.getDestroySpeed(world,pos) < 0
                            || !p.hasCorrectToolForDrops(state) || p.getMainHandItem().isEmpty()) continue;
                    if (!HexSuit.spend(p,Hex.BORE.energy,false)) break;
                    var tool = p.getMainHandItem();
                    var saved = tool.get(DataComponents.ENCHANTMENTS);
                    boolean silk = HexSuit.get(chest,"silk_lining") != 0;
                    try {
                        if (silk) tool.enchant(world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.SILK_TOUCH),1);
                        if (p.gameMode.destroyBlock(pos)) {
                            if (remaining==(vein ? 12 : 8)) HexVisuals.cue(p,Hex.BORE,10);
                            remaining--;
                            if (vein) for (var side : Direction.values()) queue.add(pos.relative(side));
                        }
                    } finally { if (silk) tool.set(DataComponents.ENCHANTMENTS,saved); }
                }
            } finally { mining.remove(p.getUUID()); }
        });
    }

    static boolean active(ServerPlayer p, Hex h) { return HexSuit.powered(p,h) && HexSuit.spend(p,h.energy,false); }
    static void releaseBrace(ServerPlayer p) {
        var resist=p.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        if(resist!=null) resist.removeModifier(BRACE);
    }
    static void updateBrace(ServerPlayer p) {
        var resist=p.getAttribute(Attributes.KNOCKBACK_RESISTANCE);
        var legs=HexSuit.piece(p,Hex.BRACE.slot);
        if (legs.isEmpty() || !p.isShiftKeyDown() || !HexSuit.enabled(p,Hex.BRACE)) {
            resist.removeModifier(BRACE);
            return;
        }
        long now=p.level().getGameTime();
        boolean paid=HexVisuals.active(HexSuit.data(legs).getCompoundOrEmpty(HexVisuals.KEY),Hex.BRACE,p.getId(),now);
        if (!paid && active(p,Hex.BRACE)) {
            HexVisuals.cue(p,Hex.BRACE,20);
            paid=true;
        }
        if (paid) resist.addOrUpdateTransientModifier(BRACE);
        else resist.removeModifier(BRACE);
    }
    private static void effect(ServerPlayer p, net.minecraft.core.Holder<MobEffect> effect, int level, int duration) {
        p.addEffect(new MobEffectInstance(effect,duration,level,false,false,false));
    }
    static void pulse(ServerPlayer p) {
        if (active(p,Hex.LOWLIGHT)) effect(p,MobEffects.NIGHT_VISION,0,240);
        if (active(p,Hex.AEGIS)) effect(p,MobEffects.RESISTANCE,0,25);
        if (active(p,Hex.IMPULSE)) {
            effect(p,MobEffects.JUMP_BOOST,1,25);
            HexVisuals.cue(p,Hex.IMPULSE,25);
        }
        if (p.isSprinting() && active(p,Hex.CRUISE)) effect(p,MobEffects.SPEED,2,25);
        if (HexSuit.powered(p,Hex.HAULER) && p.getInventory().getNonEquipmentItems().stream().filter(s->!s.isEmpty()).count() >= 12
                && HexSuit.spend(p,Hex.HAULER.energy,false)) effect(p,MobEffects.SPEED,0,25);
        double falling = p.getKnownMovement().y;
        if (!p.onGround() && falling < -.22 && active(p,Hex.BRAKE)) {
            effect(p,MobEffects.SLOW_FALLING,0,28);
            HexVisuals.cue(p,Hex.BRAKE,28);
        }
        if (!p.onGround() && p.isShiftKeyDown() && falling < 0 && active(p,Hex.ANCHOR)) {
            motion(p,new Vec3(0,0,0)); p.resetFallDistance();
        }
        payInterval(p,Hex.QUIET_STEP);
        updateBrace(p);
        payInterval(p,Hex.THREAT);
        if (p.isShiftKeyDown() && p.tickCount % 60 == 0) {
            if (p.level().dimension().equals(Hexagens.VOID) && active(p,Hex.SURVEYOR)) {
                var island=FieldTool.bearing(p);
                HexVisuals.cue(p,Hex.SURVEYOR,60,new Vec3(island.x(),island.y(),island.z()));
            } else if (active(p,Hex.ASSAY) && p.pick(12,1,false) instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK) {
                HexVisuals.cue(p,Hex.ASSAY,60);
                p.sendOverlayMessage(p.level().getBlockState(hit.getBlockPos()).getBlock().getName());
            }
        }
    }

    private static void payInterval(ServerPlayer player, Hex hex) {
        if (active(player,hex)) CustomData.update(DataComponents.CUSTOM_DATA,HexSuit.piece(player,hex.slot),
                tag -> tag.putLong(hex.key()+"_until",player.level().getGameTime()+20));
    }

    static void motion(ServerPlayer p, Vec3 delta) { p.setDeltaMovement(delta); p.connection.send(new ClientboundSetEntityMotionPacket(p)); }
    static void trigger(ServerPlayer p, boolean recall) {
        if (cooldown.getOrDefault(p,0L) > p.level().getGameTime()) return;
        cooldown.put(p,p.level().getGameTime()+20);
        if (recall) {
            var boots = HexSuit.piece(p,Hex.RECALL.slot);
            var data = HexSuit.data(boots);
            if (!HexSuit.enabled(p,Hex.RECALL) || !data.contains("home")) return;
            var key = Identifier.tryParse(data.getStringOr("dimension",""));
            if (key == null) return;
            var dest = p.level().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,key));
            var pos = BlockPos.of(data.getLongOr("home",0L));
            if (dest == null || !dest.getWorldBorder().isWithinBounds(pos) || !dest.getBlockState(pos).is(Hexagens.RACK)
                    || !dest.isEmptyBlock(pos.above()) || !dest.isEmptyBlock(pos.above(2))) {Hexagens.say(p,"The bound rack is missing or obstructed.");return;}
            if (HexSuit.spend(p,HexSuit.RETURN_COST,true)) {
                p.teleportTo(dest,pos.getX()+.5,pos.getY()+1,pos.getZ()+.5,Set.of(),p.getYRot(),p.getXRot(),true); p.resetFallDistance();
            }
        } else {
            if (active(p,Hex.REPULSOR)) for (var mob : p.level().getEntitiesOfClass(Mob.class,p.getBoundingBox().inflate(6),m->m instanceof Enemy))
                mob.push(mob.position().subtract(p.position()).normalize().scale(1.4).add(0,.3,0));
            if (HexSuit.powered(p,Hex.TETHER) && p.pick(24,1,false) instanceof BlockHitResult hit && hit.getType()==HitResult.Type.BLOCK
                    && HexSuit.spend(p,Hex.TETHER.energy,false)) {
                HexVisuals.cue(p,Hex.TETHER,12,hit.getLocation());
                motion(p,hit.getLocation().subtract(p.position()).normalize().scale(1.3));
            }
        }
    }
}
