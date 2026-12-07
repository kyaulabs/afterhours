package net.kyaulabs.hexagens;

import java.util.*;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.kyaulabs.afterhours.EpochGates;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.*;
import net.minecraft.world.Containers;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.level.storage.*;

/** Initial ingredients are withdrawn together. Work in progress resides in exactly one place:
 * rack escrow, the real machine, or external storage. Saves record which batch is in flight. */
public final class PhaseOrder {
    static final int MAX_ORDERS=16;
    public static final int MAX_QUANTITY=64;
    UUID id=UUID.randomUUID();
    record Step(BlockPos slab,PhasePattern pattern){}
    private final ArrayDeque<Step> steps=new ArrayDeque<>();
    private final Map<ItemVariant,Long> escrow=new LinkedHashMap<>();
    private int remainingOutput;
    private String owner="";
    String status="";
    ItemStack target=ItemStack.EMPTY;

    static String request(PhaseHardware.Node rack,PhaseNetwork net,ServerPlayer who,ItemVariant product,int count){
        if(!net.valid())return "Connect one Phase Rack to this network.";
        if(count<1 || count>MAX_QUANTITY || rack.orders.size()>=MAX_ORDERS)return "Order queue is full or quantity is out of range.";
        var plan=new Planner(net,who);
        try{plan.make(product,count,0);}catch(PlanFailure fail){return fail.getMessage();}
        return reserve(rack,net,who,product,count,plan);
    }
    static String manual(PhaseHardware.Node rack,PhaseNetwork net,ServerPlayer who,PhasePattern pattern){
        if(!net.valid() || rack.orders.size()>=MAX_ORDERS)return "Check network or queue.";
        var plan=new Planner(net,who);
        try{
            plan.check(pattern);
            for(var entry:pattern.cost().entrySet())plan.use(entry.getKey(),entry.getValue(),0);
            plan.steps.add(new Step(rack.getBlockPos(),pattern));
        }catch(PlanFailure fail){return fail.getMessage();}
        return reserve(rack,net,who,ItemVariant.of(pattern.output()),pattern.output().getCount(),plan);
    }
    private static String reserve(PhaseHardware.Node rack,PhaseNetwork net,ServerPlayer who,ItemVariant key,int count,Planner plan){
        var job=new PhaseOrder();
        try(var tx=Transaction.openOuter()){
            for(var e:plan.reserved.entrySet())
                if(net.warehouse.extract(e.getKey(),e.getValue(),tx)!=e.getValue())return "Warehouse stock changed.";
            tx.commit();
        }
        job.escrow.putAll(plan.reserved);job.steps.addAll(plan.steps);
        job.target=key.toStack(count);job.owner=who.getStringUUID();job.status="Queued";
        rack.orders.add(job);rack.setChanged();return "";
    }
    private static final class PlanFailure extends RuntimeException { PlanFailure(String msg){super(msg);} }
    private static final class Planner {
        final PhaseNetwork net;final ServerPlayer player;
        final Map<ItemVariant,Long> available, surplus=new HashMap<>(), reserved=new HashMap<>();
        final List<Step> steps=new ArrayList<>();
        final Set<ItemVariant> path=new HashSet<>();
        Planner(PhaseNetwork n,ServerPlayer p){net=n;player=p;available=n.stock();}
        static long take(Map<ItemVariant,Long> map,ItemVariant key,long amount){
            long used=Math.min(amount,map.getOrDefault(key,0L));if(used>0)map.put(key,map.get(key)-used);return used;
        }
        void check(PhasePattern p){
            if(!EpochGates.workshopAllows(net.level,p.output()) || EpochGates.personalResult(player,p.output()).isEmpty())
                throw new PlanFailure("Epoch locked: "+p.output().getHoverName().getString());
            if(!p.processing() && p.recipe(net.level)==null)throw new PlanFailure("Crafting recipe changed. Encode the pattern again.");
        }
        void use(ItemVariant v,long count,int depth){
            count-=take(surplus,v,count);
            long stock=take(available,v,count);
            if(stock>0)reserved.merge(v,stock,Long::sum);
            count-=stock;
            if(count>0){make(v,count,depth);take(surplus,v,count);}
        }
        void make(ItemVariant v,long amount,int depth){
            if(depth>24 || !path.add(v))throw new PlanFailure("Circular or overly deep pattern.");
            try{
                var found=net.patterns.stream().filter(x->v.matches(x.pattern().output())).findFirst()
                        .orElseThrow(()->new PlanFailure("Missing "+amount+" × "+v.toStack().getHoverName().getString()));
                var p=found.pattern();check(p);
                if(p.processing() && net.outlets(found.slab().below()).isEmpty())
                    throw new PlanFailure("Connect an Interface Pipe to the machine output.");
                long batches=Math.ceilDiv(amount,p.output().getCount());
                if(batches>1024 || steps.size()+batches>1024)throw new PlanFailure("Order exceeds 1024 operations.");
                for(var e:p.cost().entrySet())use(e.getKey(),e.getValue()*batches,depth+1);
                if(steps.size()+batches>1024)throw new PlanFailure("Order exceeds 1024 operations.");
                for(int i=0;i<batches;i++)steps.add(new Step(found.slab(),p));
                surplus.merge(v,batches*p.output().getCount(),Long::sum);
            }finally{path.remove(v);}
        }
    }
    boolean advance(PhaseHardware.Node rack,PhaseNetwork net){
        if(steps.isEmpty()){
            returnToStorage(net);
            status="Waiting for storage space";rack.setChanged();return escrow.isEmpty();
        }
        var step=steps.getFirst();var pattern=step.pattern();
        if(!EpochGates.workshopAllows(net.level,pattern.output())){status="Epoch locked";return false;}
        var targetKey=ItemVariant.of(pattern.output());
        if(remainingOutput>0){
            var outs=new CombinedStorage<>(net.outlets(step.slab().below()));
            try(var tx=Transaction.openOuter()){
                long got=outs.extract(targetKey,remainingOutput,tx);
                if(got>0){tx.commit();escrow.merge(targetKey,got,Long::sum);remainingOutput-=Math.toIntExact(got);
                    if(remainingOutput==0)steps.removeFirst();rack.setChanged();}
            }
            status="Waiting for "+pattern.output().getHoverName().getString();return false;
        }
        if(!step.slab().equals(rack.getBlockPos()) && net.patterns.stream().noneMatch(x->x.slab().equals(step.slab())
                && x.pattern().equals(pattern))){status="Waiting for pattern";return false;}
        if(rack.power.amount<32){status="Waiting for 32 E";return false;}
        var cost=pattern.cost();
        for(var e:cost.entrySet())if(escrow.getOrDefault(e.getKey(),0L)<e.getValue()){
            status="Missing reserved input";return false;
        }
        if(pattern.processing()){
            var machine=step.slab().below();
            var faces=net.outlets(machine);
            if(faces.isEmpty()){status="Waiting for machine connection";return false;}
            var top=net.inventory(new PhaseNetwork.Port(machine,Direction.UP));
            if(top!=null)faces.addFirst(top);
            var feed=new CombinedStorage<>(faces);
            try(var tx=Transaction.openOuter()){
                for(var e:cost.entrySet())if(feed.insert(e.getKey(),e.getValue(),tx)!=e.getValue()){
                    status="Machine input blocked";return false;}
                tx.commit();
            }
            remainingOutput=pattern.output().getCount();
        }else{
            var recipe=pattern.recipe(net.level);
            if(recipe==null){status="Crafting recipe changed";return false;}
            var input=CraftingInput.of(3,3,pattern.inputs());
            var made=recipe.assemble(input);
            escrow.merge(ItemVariant.of(made),(long)made.getCount(),Long::sum);
            for(var extra:recipe.getRemainingItems(input))if(!extra.isEmpty())escrow.merge(ItemVariant.of(extra),(long)extra.getCount(),Long::sum);
            steps.removeFirst();
        }
        cost.forEach((v,n)->escrow.compute(v,(key,old)->old.longValue()==n.longValue()?null:old-n));
        rack.power.amount-=32;rack.setChanged();status="Working";return false;
    }
    boolean mayCancel(net.minecraft.world.entity.player.Player p){return owner.equals(p.getStringUUID()) || p.isCreative();}
    private void returnToStorage(PhaseNetwork net){
        try(var tx=Transaction.openOuter()){
            Map<ItemVariant,Long> delivered=new HashMap<>();
            escrow.forEach((v,n)->delivered.put(v,net.warehouse.insert(v,n,tx)));tx.commit();
            delivered.forEach((v,n)->escrow.compute(v,(key,old)->old.longValue()==n.longValue()?null:old-n));
        }
    }
    void refund(PhaseNetwork net,BlockPos rack){
        // Dispatched inputs are already in the machine. Only refund what the rack still holds.
        if(net.valid())returnToStorage(net);
        drop(net.level,rack);
    }
    void save(ValueOutput out){
        out.store("id",net.minecraft.core.UUIDUtil.CODEC,id);
        out.putString("owner",owner);out.store("product",ItemStack.CODEC,target);out.putInt("waiting",remainingOutput);
        var tasks=out.childrenList("steps");
        for(var step:steps){var e=tasks.addChild();e.putLong("slab",step.slab().asLong());e.store("pattern",PhasePattern.CODEC,step.pattern());}
        var stock=out.childrenList("reserved");
        escrow.forEach((v,count)->{var e=stock.addChild();e.store("type",ItemVariant.CODEC,v);e.putLong("count",count);});
    }
    static PhaseOrder load(ValueInput in){
        var job=new PhaseOrder();job.target=in.read("product",ItemStack.CODEC).orElse(ItemStack.EMPTY);
        in.read("id",net.minecraft.core.UUIDUtil.CODEC).ifPresent(saved->job.id=saved);
        job.owner=in.getStringOr("owner","");job.remainingOutput=in.getIntOr("waiting",0);
        for(var e:in.childrenListOrEmpty("steps"))e.read("pattern",PhasePattern.CODEC)
                .ifPresent(p->job.steps.add(new Step(BlockPos.of(e.getLongOr("slab",0)),p)));
        for(var e:in.childrenListOrEmpty("reserved"))e.read("type",ItemVariant.CODEC)
                .ifPresent(v->job.escrow.put(v,e.getLongOr("count",0)));
        return job;
    }
    void drop(ServerLevel world,BlockPos pos){
        escrow.forEach((v,n)->{
            int max=v.toStack().getMaxStackSize();
            for(long left=n;left>0;left-=max)Containers.dropItemStack(world,pos.getX()+.5,pos.getY()+.5,pos.getZ()+.5,v.toStack((int)Math.min(left,max)));
        });escrow.clear();
    }
}
