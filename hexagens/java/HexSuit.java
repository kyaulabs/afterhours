package net.kyaulabs.hexagens;

import java.util.*;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import team.reborn.energy.api.EnergyStorage;

public final class HexSuit {
    public static final List<String> upgrades = List.of("high_capacity_cell", "high_output_regulator", "silk_lining", "vein_follower");
    private static final String FLIGHT = "hexagens.vector_flight";
    static final int RETURN_COST = 600;

    public static String description(Hex h) {
        return switch (h) {
            case THREAT -> "Mark nearby hostile mobs."; case SURVEYOR -> "Read the nearest star island's bearing.";
            case ASSAY -> "Identify the rock in your sights."; case LOWLIGHT -> "See in unlit workings.";
            case AEGIS -> "Absorb some incoming damage."; case REPULSOR -> "Pulse to push nearby enemies away.";
            case BORE -> "Mine matching rock across a wider face."; case TETHER -> "Pulse to pull toward a solid face.";
            case IMPULSE -> "Increase jump height."; case BRACE -> "Brace against knockback while crouching.";
            case HAULER -> "Move faster with a loaded inventory."; case CRUISE -> "Sustain high sprint speed.";
            case ANCHOR -> "Arrest a fall by crouching."; case BRAKE -> "Slow a steep descent.";
            case RECALL -> "Return to the last rack you bound."; case QUIET_STEP -> "Walk without setting off sculk.";
            case VECTOR -> "Double-jump to fly. Hover consumes power.";
        };
    }

    public static CompoundTag data(ItemStack stack) { return stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag(); }
    public static int get(ItemStack stack, String key) { return data(stack).getIntOr(key, 0); }
    static void put(ItemStack stack, String key, int value) {
        CustomData.update(DataComponents.CUSTOM_DATA, stack, t -> t.putInt(key, value));
    }
    public static ItemStack piece(Player player, EquipmentSlot slot) {
        var stack = player.getItemBySlot(slot);
        return stack.is(Hexagens.SUIT.get(slot)) ? stack : ItemStack.EMPTY;
    }
    public static int capacity(ItemStack stack) { return get(stack,"high_capacity_cell") != 0 ? 24000 : 8000; }
    public static int charge(Player p) {
        int total = 0;
        for (var slot : Hexagens.SUIT.keySet()) total += get(piece(p,slot),"charge");
        return total;
    }
    public static boolean enabled(Player p, Hex h) {
        var part = piece(p,h.slot);
        return !part.isEmpty() && (get(part,"installed") & get(part,"enabled") & h.bit()) != 0;
    }
    static int room(ServerPlayer p) {
        int space = 0;
        for (var slot : Hexagens.SUIT.keySet()) {
            var part = piece(p,slot);
            if (!part.isEmpty()) space += Math.max(0,capacity(part)-get(part,"charge"));
        }
        return space;
    }
    static int recharge(ServerPlayer p, int budget) {
        if (budget == 0) return 0;
        var worn = new ArrayList<ItemStack>(4);
        for (var slot : Hexagens.SUIT.keySet()) {
            var part = piece(p,slot);
            if (!part.isEmpty() && get(part,"charge")<capacity(part)) worn.add(part);
        }
        worn.sort(Comparator.comparingInt(s -> capacity(s)-get(s,"charge")));
        int left = budget;
        for (int i=0;i<worn.size();i++) {
            var part = worn.get(i);
            int old = get(part,"charge");
            int transfer = Math.min(capacity(part)-old, Math.ceilDiv(left,worn.size()-i));
            if (transfer>0) put(part,"charge",old+transfer);
            left -= transfer;
        }
        return budget-left;
    }
    public static int reserve(Player p) {
        var boots = piece(p,EquipmentSlot.FEET);
        return enabled(p, Hex.RECALL) && data(boots).contains("home") && get(boots,"release") == 0 ? RETURN_COST : 0;
    }
    static boolean spend(ServerPlayer p, int energy, boolean recall) {
        if (charge(p) - (recall ? 0 : reserve(p)) < energy) return false;
        for (var slot : Hexagens.SUIT.keySet()) {
            var stack = piece(p,slot);
            int available = get(stack,"charge");
            int used = Math.min(available, energy);
            if (used > 0) put(stack,"charge",available - used);
            energy -= used;
            if (energy == 0) break;
        }
        return true;
    }
    public static boolean powered(Player p, Hex hex) {
        if (!enabled(p,hex) || charge(p) <= reserve(p)) return false;
        // High draw circuits get priority in fixed socket order within each armor piece.
        int output = get(piece(p,hex.slot),"high_output_regulator") == 0 ? 4 : 9;
        for (var design : Hex.values()) {
            if (design.slot != hex.slot || !enabled(p,design)) continue;
            int draw = design == Hex.VECTOR ? 4 : design.infinity ? 3 : 1;
            if (design == hex) return draw <= output;
            if (draw <= output) output -= draw;
        }
        return false;
    }
    static void tick(ServerPlayer p) {
        boolean owns = p.entityTags().contains(FLIGHT);
        if (piece(p,EquipmentSlot.LEGS).isEmpty()) HexAbilities.releaseBrace(p);
        if (p.isCreative() || p.isSpectator()) { if (owns) p.removeTag(FLIGHT); return; }
        boolean flight = powered(p, Hex.VECTOR);
        if (flight && !p.getAbilities().mayfly) {
            p.addTag(FLIGHT); p.getAbilities().mayfly = true; p.onUpdateAbilities();
        } else if (!flight && owns) {
            p.removeTag(FLIGHT); p.getAbilities().mayfly = false; p.getAbilities().flying = false; p.onUpdateAbilities();
        }
        if (p.tickCount % 20 == 0 && Hexagens.SUIT.keySet().stream().anyMatch(s -> !piece(p,s).isEmpty())) {
            if (flight && !spend(p, p.getAbilities().flying ? 28 : 2, false)) {
                var part = piece(p,Hex.VECTOR.slot);
                put(part,"enabled",get(part,"enabled") & ~Hex.VECTOR.bit());
            }
            HexAbilities.pulse(p);
        }
    }
    static void service(ServerPlayer p, InteractionHand hand, BlockPos rack) {
        var boots = piece(p, EquipmentSlot.FEET);
        if (p.isShiftKeyDown() && !boots.isEmpty()) {
            CustomData.update(DataComponents.CUSTOM_DATA,boots,t -> {
                t.putLong("home", rack.asLong()); t.putString("dimension",p.level().dimension().identifier().toString());
            });
            Hexagens.say(p,"Recall bound to this charging rack."); return;
        }
        int received = p.level().getBlockEntity(rack) instanceof HexCharger.Buffer buffer ? buffer.deliver(p,room(p)) : 0;
        for (Direction side : Direction.values()) {
            var source = EnergyStorage.SIDED.find(p.level(),rack.relative(side),side.getOpposite());
            if (source == null || !source.supportsExtraction()) continue;
            for (var slot : Hexagens.SUIT.keySet()) {
                var part = piece(p,slot); if (part.isEmpty()) continue;
                int old = get(part,"charge");
                if (old >= capacity(part)) continue;
                try (var tx = Transaction.openOuter()) {
                    int amount = Math.toIntExact(source.extract(capacity(part)-old,tx));
                    if (amount > 0) { tx.commit(); put(part,"charge",old+amount); received += amount; }
                }
            }
        }
        Hexagens.say(p,received == 0 ? "Wear the suit and connect a powered output to the rack." : "Transferred " + received + " E. Suit charge " + charge(p) + " E.");
    }
}
