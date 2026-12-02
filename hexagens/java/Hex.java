package net.kyaulabs.hexagens;

import net.minecraft.world.entity.EquipmentSlot;
import static net.minecraft.world.entity.EquipmentSlot.*;

public enum Hex {
    THREAT(HEAD, false), SURVEYOR(HEAD, true), ASSAY(HEAD, false), LOWLIGHT(HEAD, false),
    AEGIS(CHEST, false), REPULSOR(CHEST, true), BORE(CHEST, false), TETHER(CHEST, false),
    IMPULSE(LEGS, false), BRACE(LEGS, false), HAULER(LEGS, false), CRUISE(LEGS, true),
    ANCHOR(FEET, true), BRAKE(FEET, false), RECALL(FEET, true), QUIET_STEP(FEET, false),
    VECTOR(CHEST, true);

    public final EquipmentSlot slot;
    public final boolean infinity;
    Hex(EquipmentSlot slot, boolean infinity) { this.slot = slot; this.infinity = infinity; }
    public String key() { return name().toLowerCase(java.util.Locale.ROOT); }
    public int bit() { return 1 << ordinal(); }
}
