import java.util.*;
import dev.alaindustrial.item.energy.ItemEnergy;
import dev.alaindustrial.item.tool.ElectricSaberItem;
import net.kyaulabs.hexagens.*;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.*;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.*;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import team.reborn.energy.api.base.SimpleEnergyItem;
import techreborn.component.TRDataComponentTypes;

/** Strike fresh, unarmored targets with fully recovered swings and actual released arrows. */
final class OmegaProbe {
    private static final List<String> SAMPLES=List.of("nano","ala","sword","energized","mace drop","omega drop",
            "infinity_pickaxe","infinity_axe","infinity_shovel","infinity_hoe","counterweight",
            "seven-star crossbow","Power V bow","1 E Infinity bow","charged Infinity bow","spectral Infinity bow");
    private final Map<String,Float> hits=new LinkedHashMap<>();
    private final ItemStack active;
    private int next,ticks;
    private Mob target;
    private ItemStack weapon;
    private double strongest;

    OmegaProbe(ServerPlayer player,ItemStack energized) {
        active=energized.copy();
        var registry=BuiltInRegistries.ITEM;
        String leader="";
        for(var entry:registry.entrySet()) {
            if (entry.getKey().identifier().getNamespace().equals("hexagens")) continue;
            var value=damage(entry.getValue().getDefaultInstance());
            if(value>strongest){strongest=value;leader=entry.getKey().identifier().toString();}
        }
        System.out.println("OMEGA_REGISTRY "+registry.size()+" default stacks, strongest "+leader+" "+strongest);
        // Keep projectiles clear of the workshop and give the crossbow a backstop.
        var floor=player.blockPosition().above(12);
        for(int x=-2;x<=2;x++)for(int z=-11;z<=2;z++)
            player.level().setBlockAndUpdate(floor.offset(x,0,z),Blocks.STONE.defaultBlockState());
        for(int y=1;y<=3;y++)player.level().setBlockAndUpdate(floor.offset(0,y,-9),Blocks.STONE.defaultBlockState());
        player.teleportTo(floor.getX()+.5,floor.getY()+1,floor.getZ()+.5);
        player.setYRot(180);player.setXRot(0);player.setShiftKeyDown(false);
    }
    private static void check(boolean value,String message){if(!value)throw new IllegalStateException(message);}
    private static double damage(ItemStack s){
        return s.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS,ItemAttributeModifiers.EMPTY)
                .compute(Attributes.ATTACK_DAMAGE,1,EquipmentSlot.MAINHAND);
    }
    private static ItemStack stack(String id){return BuiltInRegistries.ITEM.getOptional(Identifier.parse(id)).orElseThrow().getDefaultInstance();}
    private void prepare(ServerPlayer p,String sample){
        var w=p.level();
        weapon=switch(sample){
            case "nano"->stack("techreborn:nanosaber");
            case "ala"->stack("alaindustrial:electric_saber");
            case "mace drop"->new ItemStack(Items.MACE);
            case "energized","omega drop"->active.copy();
            case "sword"->new ItemStack(Hexagens.SWORD);
            case "seven-star crossbow"->new ItemStack(Items.CROSSBOW);
            case "Power V bow"->new ItemStack(Items.BOW);
            default->stack(sample.endsWith("bow")?"hexagens:infinity_bow":"hexagens:"+sample);
        };
        if(sample.equals("nano")){
            SimpleEnergyItem.setStoredEnergyUnchecked(weapon,64000);
            weapon.set(TRDataComponentTypes.IS_ACTIVE,true);
        }else if(sample.equals("ala")){
            ItemEnergy.set(weapon,ItemEnergy.capacity(weapon));
            ElectricSaberItem.setEnabled(weapon,true);
        }else if(sample.equals("energized")){
            // Recreate an existing energized sword with the previous release's saved base modifiers.
            var modern=weapon.get(DataComponents.ATTRIBUTE_MODIFIERS);
            var old=Items.NETHERITE_SWORD.components().get(DataComponents.ATTRIBUTE_MODIFIERS);
            for(var entry:old.modifiers()) modern=modern.withModifierAdded(entry.attribute(),entry.modifier(),entry.slot());
            weapon.set(DataComponents.ATTRIBUTE_MODIFIERS,modern);
        }else if(sample.equals("seven-star crossbow")){
            var rocket=new ItemStack(Items.FIREWORK_ROCKET);
            rocket.set(DataComponents.FIREWORKS,new Fireworks(1,Collections.nCopies(7,FireworkExplosion.DEFAULT)));
            weapon.set(DataComponents.CHARGED_PROJECTILES,ChargedProjectiles.of(ItemStackTemplate.fromNonEmptyStack(rocket)));
        }else if(sample.equals("mace drop")){
            weapon.enchant(w.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.DENSITY),5);
        }else if(sample.equals("Power V bow")){
            weapon.enchant(w.registryAccess().lookupOrThrow(Registries.ENCHANTMENT).getOrThrow(Enchantments.POWER),5);
        }else if(sample.equals("charged Infinity bow") || sample.equals("spectral Infinity bow")){
            ((InfinityPower)weapon.getItem()).setStoredEnergy(weapon,80);
        }else if(weapon.getItem() instanceof EnergyGear gear && !InfinitySword.energized(weapon)){
            gear.setStoredEnergy(weapon,sample.equals("1 E Infinity bow")?1:1000);
        }
        p.setItemInHand(InteractionHand.MAIN_HAND,weapon);
        // Remove leftover arrows so that BowItem chooses the intended ammunition.
        p.getInventory().setItem(6,new ItemStack(sample.startsWith("spectral")?Items.SPECTRAL_ARROW:Items.ARROW,3));
        target=(Mob)BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse("minecraft:cow")).create(w,EntitySpawnReason.COMMAND);
        target.setNoAi(true);target.setNoGravity(true);target.setSilent(true);
        target.getAttribute(Attributes.MAX_HEALTH).setBaseValue(512);target.setHealth(512);
        var at=p.position().add(0,0,sample.equals("seven-star crossbow")?-8:-2.6);
        target.setPos(at.x,at.y,at.z);w.addFreshEntity(target);
    }
    boolean tick(ServerPlayer p) {
        if(next==SAMPLES.size())return true;
        String sample=SAMPLES.get(next);
        if(++ticks==1)prepare(p,sample);
        if(ticks==24 && sample.endsWith(" bow")){
            check(weapon.use(p.level(),p,InteractionHand.MAIN_HAND).consumesAction(),"Bow did not draw: "+sample);
        }
        if(ticks==46){
            if(sample.equals("seven-star crossbow")){
                weapon.use(p.level(),p,InteractionHand.MAIN_HAND);
                var rockets=p.level().getEntitiesOfClass(FireworkRocketEntity.class,p.getBoundingBox().inflate(2),a->a.getOwner()==p);
                check(rockets.size()==1,"Seven-star crossbow failed to fire");
                var rocket=rockets.getFirst();
                rocket.setDeltaMovement(target.position().add(0,.8,0).subtract(rocket.position()).normalize().scale(3));
            }else if(sample.endsWith(" bow")){
                weapon.getItem().releaseUsing(weapon,p.level(),p,weapon.getUseDuration(p)-20);
                p.stopUsingItem();
                var arrows=p.level().getEntitiesOfClass(AbstractArrow.class,p.getBoundingBox().inflate(1.8),a->a.getOwner()==p);
                check(arrows.size()==1,"Expected one fresh arrow for "+sample+": "+arrows.size());
                var arrow=arrows.getFirst();
                // Compare at the same speed, distance and noncritical roll through the native collision code.
                var aim=target.position().add(0,.8,0).subtract(arrow.position()).normalize();
                arrow.setDeltaMovement(aim.scale(3));arrow.setCritArrow(false);
            }else{
                check(p.getAttackStrengthScale(0)>=.99,"Attack cooldown "+sample);
                if(sample.endsWith("drop")){p.setOnGround(false);p.fallDistance=48;}
                p.attack(target);
                p.resetFallDistance();
            }
        }
        if(ticks<(sample.equals("seven-star crossbow")?80:50))return false;
        float lost=512-target.getHealth();
        System.out.println("OMEGA_HIT "+sample+" "+lost);
        check(lost>0,"Missed "+sample);
        hits.put(sample,lost);target.discard();next++;ticks=0;
        if(next==SAMPLES.size()){
            check(hits.get("nano")>=20 && hits.get("ala")>=11,"Sabers were not active");
            var rival=Math.max(strongest,Math.max(hits.get("nano"),hits.get("ala")));
            check(hits.get("sword")==40 && hits.get("energized")==60 && hits.get("sword")>rival,"Sword rank: "+hits);
            for(var id:List.of("infinity_pickaxe","infinity_axe","infinity_shovel","infinity_hoe","counterweight"))
                check(hits.get(id)>rival,"Infinity tool below pack tier: "+id);
            check(hits.get("mace drop")>100 && hits.get("omega drop")>hits.get("mace drop"),"Drop comparison: "+hits);
            check(hits.get("1 E Infinity bow")>Math.max(hits.get("Power V bow"),hits.get("seven-star crossbow")) && hits.get("charged Infinity bow")>hits.get("1 E Infinity bow")
                    && hits.get("charged Infinity bow").equals(hits.get("spectral Infinity bow")),"Bow comparison: "+hits);
            System.out.println("AFTERHOURS_OMEGA_OK "+hits);
            return true;
        }
        return false;
    }
}
