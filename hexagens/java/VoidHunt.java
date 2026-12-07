package net.kyaulabs.hexagens;

import java.util.*;
import net.fabricmc.fabric.api.object.builder.v1.entity.FabricDefaultAttributeRegistry;
import net.minecraft.core.*;
import net.minecraft.core.registries.*;
import net.minecraft.resources.*;
import net.minecraft.server.level.*;
import net.minecraft.world.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.*;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/** One bench design and one deliberately invoked encounter per quarry. */
public enum VoidHunt {
    FLINT("old_flint","fault_hammer","hollow_scute",3.4f,2.05f,1,230,13),
    HART("rift_hart","tine_whistle","forked_tine",1.45f,2.95f,1,185,12),
    COIL("evercoil","seam_bait","infinity_pearl",3.8f,2.9f,2.45f,255,11),
    WYRM("void_wyrm","wyrm_caller","wyrm_heart",4.6f,4.3f,2.2f,700,19);

    public final String id, lure, trophy;
    public final float scale;
    final float width,height;
    final int health,damage;
    public EntityType<HuntBoss> type;
    public Item summonItem, prize;
    public static final int FIRST_SLOT = 23;
    VoidHunt(String id,String lure,String trophy,float width,float height,float scale,int health,int damage) {
        this.id=id; this.lure=lure; this.trophy=trophy; this.width=width*scale; this.height=height*scale;
        this.scale=scale;
        this.health=health; this.damage=damage;
    }

    static void register() {
        HuntLimb.register();
        for(var hunt:values()) {
            var key=ResourceKey.create(Registries.ENTITY_TYPE,Hexagens.id(hunt.id));
            hunt.type=Registry.register(BuiltInRegistries.ENTITY_TYPE,key,EntityType.Builder.<HuntBoss>of(
                    (type,level)->new HuntBoss(type,level,hunt),MobCategory.MONSTER)
                    .sized(hunt.width,hunt.height).clientTrackingRange(14).updateInterval(1).build(key));
            FabricDefaultAttributeRegistry.register(hunt.type,Monster.createMonsterAttributes()
                    .add(Attributes.MAX_HEALTH,hunt.health).add(Attributes.ATTACK_DAMAGE,hunt.damage)
                    .add(Attributes.MOVEMENT_SPEED,.26).add(Attributes.STEP_HEIGHT,1.1)
                    .add(Attributes.KNOCKBACK_RESISTANCE,.94).add(Attributes.FOLLOW_RANGE,48));
            hunt.prize=Hexagens.item(hunt.trophy,Item::new);
            hunt.summonItem=Hexagens.item(hunt.lure,p->new Summoner(p.stacksTo(16),hunt));
        }
    }
    public static VoidHunt atSlot(int slot) {
        int i=slot-FIRST_SLOT;
        return i>=0 && i<values().length ? values()[i] : null;
    }
    public Map<Item,Integer> ingredients() {
        Map<Item,Integer> parts=new LinkedHashMap<>();
        parts.put(Hexagens.PARTS.get("infinitum_ingot"),this==WYRM?2:1);
        switch(this) {
            case FLINT -> { parts.put(Items.FLINT,3); parts.put(Hexagens.REFINED_VOIDSTONE.asItem(),2); }
            case HART -> { parts.put(Items.GOAT_HORN,1); parts.put(Hexagens.PARTS.get("infinity_shard"),2); }
            case COIL -> {
                parts.put(Items.NAUTILUS_SHELL,1);
                parts.put(Hexagens.PARTS.get("infinity_dust"),2);
                parts.put(Hexagens.PARTS.get("angler_lure"),1);
            }
            case WYRM -> { for(var hunt:List.of(FLINT,HART,COIL)) parts.put(hunt.prize,1); }
        }
        return parts;
    }
    static void record(ServerPlayer p,String quest) {
        var proof=p.level().getServer().getAdvancements().get(Identifier.parse("afterhours_epochs:evidence/"+quest));
        if(proof!=null)p.getAdvancements().award(proof,"task");
    }
    boolean unlocked(ServerPlayer p) {
        if(p.isCreative()) return true;
        if(!Hexagens.has(p,"afterhours_epochs:vector_drive")) {
            Hexagens.say(p,"Complete the Age of the Void to open End Game."); return false;
        }
        if(this==WYRM) for(var hunt:List.of(FLINT,HART,COIL))
            if(!Hexagens.has(p,"afterhours_epochs:hunt_"+hunt.id)) {
                Hexagens.say(p,"Defeat all three End Game quarries first."); return false;
            }
        return true;
    }
    static final class Summoner extends Item {
        private final VoidHunt hunt;
        Summoner(Properties properties,VoidHunt hunt){super(properties);this.hunt=hunt;}
        @Override public InteractionResult useOn(UseOnContext ctx) {
            if(!(ctx.getPlayer() instanceof ServerPlayer p))return InteractionResult.SUCCESS;
            var level=p.level(); var floor=ctx.getClickedPos();
            if(!level.dimension().equals(Hexagens.VOID) || ctx.getClickedFace()!=Direction.UP ||
                    !(level.getBlockState(floor).is(Hexagens.VOIDSTONE) || level.getBlockState(floor).is(Hexagens.REFINED_VOIDSTONE))) {
                Hexagens.say(p,"Use the call on top of voidstone in The Void."); return InteractionResult.FAIL;
            }
            if(p.isSpectator() || !level.mayInteract(p,floor) || !hunt.unlocked(p))return InteractionResult.FAIL;
            if(level.getDifficulty()==Difficulty.PEACEFUL) {
                Hexagens.say(p,"Set a difficulty above Peaceful to begin a hunt."); return InteractionResult.FAIL;
            }
            if(!level.getEntitiesOfClass(HuntBoss.class,new net.minecraft.world.phys.AABB(floor).inflate(64),HuntBoss::isAlive).isEmpty()) {
                Hexagens.say(p,"There is already a hunt on this part of the island.");return InteractionResult.FAIL;
            }
            var boss=hunt.type.create(level,EntitySpawnReason.TRIGGERED);
            if(boss==null || !boss.arrive(level,floor,p.getDirection()) || !level.addFreshEntity(boss)) {
                Hexagens.say(p,hunt==COIL || hunt==WYRM ? "Call from open voidstone near a clear island edge."
                        : "The quarry needs more open space on this voidstone.");
                return InteractionResult.FAIL;
            }
            ctx.getItemInHand().consume(1,p);
            level.playSound(null,floor,net.minecraft.sounds.SoundEvents.BELL_BLOCK,net.minecraft.sounds.SoundSource.HOSTILE,1.6f,.55f);
            return InteractionResult.SUCCESS;
        }
    }
}
