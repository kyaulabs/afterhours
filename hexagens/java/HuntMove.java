package net.kyaulabs.hexagens;

/** Server ticks, also used to sample the matching Blender animation strip. */
public enum HuntMove {
    REST(48), WALK(32), ARRIVE(80), ROLL(84), SHOVE(50), CHARGE(68), HOOK(44),
    UNDERTOW(86), HAUL(78), BREATH(98), WING(72), TAIL(65);
    public final int ticks;
    HuntMove(int ticks){this.ticks=ticks;}
}
