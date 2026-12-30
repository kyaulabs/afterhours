package net.kyaulabs.hexagens;

import java.util.*;
import java.util.function.Consumer;
import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.minecraft.core.*;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.*;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.item.*;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

final class InfinityTool extends Item implements EnergyGear {
    private static final TagKey<Block> ORES=TagKey.create(Registries.BLOCK,Identifier.parse("c:ores"));
    private static final Set<UUID> EXTRA=new HashSet<>();
    private static final int COST=32;
    private final Counterweight.Mode kind;
    InfinityTool(Properties properties,Counterweight.Mode kind) {
        super(EnergyGear.cell(switch(kind) {
            case PICKAXE -> properties.pickaxe(ToolMaterial.NETHERITE,25,-2.8f);
            case AXE -> properties.axe(ToolMaterial.NETHERITE,29,-3);
            case SHOVEL -> properties.shovel(ToolMaterial.NETHERITE,23,-3);
            case HOE -> properties.hoe(ToolMaterial.NETHERITE,23,0);
        }));
        this.kind=kind;
    }

    static void register() {
        for (var k:Counterweight.Mode.values()) Hexagens.item("infinity_"+k.key,p->new InfinityTool(p,k));
        Hexagens.item("infinity_bow",InfinityBow::new);
        PlayerBlockBreakEvents.AFTER.register((world,player,origin,state,be)->{
            if (!(player instanceof ServerPlayer p) || p.isCreative() || p.isShiftKeyDown() || be!=null) return;
            var stack=p.getMainHandItem();
            if (!(stack.getItem() instanceof InfinityTool tool) || !tool.expands(state) || !EXTRA.add(p.getUUID())) return;
            try { tool.harvest(p,origin,state,stack); }
            finally { EXTRA.remove(p.getUUID()); }
        });
    }
    boolean expands(BlockState state) {
        return switch(kind) {
            case PICKAXE -> state.is(ORES) || state.is(Hexagens.ORE);
            case AXE -> state.is(BlockTags.LOGS);
            case SHOVEL -> state.is(kind.blocks);
            case HOE -> false;
        };
    }
    private void harvest(ServerPlayer player,BlockPos origin,BlockState state,ItemStack stack) {
        var queue=new ArrayDeque<BlockPos>();
        var visited=new HashSet<BlockPos>();
        visited.add(origin);
        if (kind==Counterweight.Mode.SHOVEL) {
            var side=player.getDirection().getClockWise();
            queue.add(origin.relative(side)); queue.add(origin.relative(side.getOpposite()));
        } else for (var side:Direction.values()) queue.add(origin.relative(side));
        int limit=kind==Counterweight.Mode.AXE?11:7;
        while (!queue.isEmpty() && limit>0 && hasEnergy(stack,player,COST) && player.getMainHandItem()==stack) {
            var pos=queue.removeFirst();
            var world=player.level();
            if (!visited.add(pos) || !player.isWithinBlockInteractionRange(pos,1) || !world.mayInteract(player,pos)
                    || !world.getBlockState(pos).is(state.getBlock()) || world.getBlockEntity(pos)!=null
                    || state.getDestroySpeed(world,pos)<0 || !player.hasCorrectToolForDrops(state)) continue;
            if (!player.gameMode.destroyBlock(pos)) continue;
            spendEnergy(stack,player,COST-1); // The normal cut has already paid one E.
            limit--;
            if (kind!=Counterweight.Mode.SHOVEL) for (var side:Direction.values()) queue.add(pos.relative(side));
        }
    }
    @Override public InteractionResult useOn(UseOnContext context) {
        if (!hasEnergy(context.getItemInHand(),context.getPlayer(),1)) return InteractionResult.PASS;
        var result=super.useOn(context);
        if (kind!=Counterweight.Mode.HOE || !result.consumesAction() || !(context.getPlayer() instanceof ServerPlayer p)
                || p.isShiftKeyDown()) return result;
        var stack=context.getItemInHand();
        for (int i=1;i<=2 && hasEnergy(stack,p,COST);i++) {
            var pos=context.getClickedPos().relative(p.getDirection(),i);
            var face=context.getClickedFace();
            if (!p.level().mayInteract(p,pos) || !p.isWithinBlockInteractionRange(pos,0) || !p.mayUseItemAt(pos,face,stack)) break;
            var hit=new BlockHitResult(Vec3.atCenterOf(pos),face,pos,false);
            if (!super.useOn(new UseOnContext(p,context.getHand(),hit)).consumesAction()) break;
            spendEnergy(stack,p,COST-1); // The normal tilling operation pays the first E.
        }
        return result;
    }
    @Override public boolean isBarVisible(ItemStack stack){return true;}
    @Override public int getBarWidth(ItemStack stack){return bar(stack);}
    @Override public int getBarColor(ItemStack stack){return Hex.ENERGY_COLOR;}
    @Override public void appendHoverText(ItemStack stack,TooltipContext context,TooltipDisplay display,Consumer<Component> lines,TooltipFlag flags) {
        showCharge(stack,lines);
        lines.accept(Component.translatable("tooltip.hexagens.infinity_"+kind.key,Hex.amount(COST+" E")));
    }
}
