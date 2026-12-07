package net.kyaulabs.hexagens;

import java.util.*;
import net.fabricmc.fabric.api.transfer.v1.item.*;
import net.fabricmc.fabric.api.transfer.v1.storage.*;
import net.fabricmc.fabric.api.transfer.v1.storage.base.CombinedStorage;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.minecraft.core.*;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.state.BlockState;

final class PhaseNetwork {
    record Port(BlockPos pos,Direction side){}
    // Every card in a column routes through the bottom slab, including queued and saved jobs.
    record Installed(BlockPos slab,PhasePattern pattern){}
    final ServerLevel level;
    final List<Installed> patterns=new ArrayList<>();
    final Set<Port> returns=new LinkedHashSet<>();
    final List<Storage<ItemVariant>> inventories=new ArrayList<>();
    final Storage<ItemVariant> warehouse=new CombinedStorage<>(inventories);
    private boolean valid=true;
    private int racks;
    private static final int LIMIT=4096;
    private PhaseNetwork(ServerLevel l){level=l;}
    boolean valid(){return valid && racks==1;}

    static PhaseNetwork find(ServerLevel l,BlockPos rack){
        var net=new PhaseNetwork(l);
        Set<BlockPos> seen=new HashSet<>();
        Set<Port> storage=new LinkedHashSet<>();
        Map<BlockPos,PhaseHardware.Node> crafters=new LinkedHashMap<>();
        ArrayDeque<BlockPos> todo=new ArrayDeque<>();
        todo.add(rack);seen.add(rack);
        while(!todo.isEmpty()){
            var p=todo.removeFirst();
            var state=l.getBlockState(p);
            if(l.getBlockEntity(p) instanceof PhaseHardware.Node n){
                if(n.kind()==PhaseHardware.Kind.RACK)net.racks++;
                if(n.kind()==PhaseHardware.Kind.CRAFTER)crafters.put(p,n);
            }
            for(var d:Direction.values()){
                var q=p.relative(d);
                if(!l.hasChunkAt(q))continue;
                var target=l.getBlockState(q).getBlock();
                if(target instanceof PhasePipe pipe && pipe.warehouse() || target instanceof PhaseHardware){
                    if(seen.add(q)){if(seen.size()>LIMIT){net.valid=false;return net;}todo.add(q);}
                } else if(state.getBlock() instanceof PhasePipe pipe){
                    var port=new Port(q,d.getOpposite());
                    if(pipe.kind==PhasePipe.Kind.ITEM)storage.add(port);
                    if(pipe.kind==PhasePipe.Kind.INTERFACE){
                        net.returns.add(port);
                        // The machine and its pattern slab share one Interface connection.
                        var slab=q.above();
                        if(l.hasChunkAt(slab) && l.getBlockState(slab).is(PhaseHardware.CRAFTER)
                                && net.inventory(port)!=null && seen.add(slab)){
                            if(seen.size()>LIMIT){net.valid=false;return net;}
                            todo.add(slab);
                        }
                    }
                }
            }
        }
        for(var base:crafters.keySet()){
            if(crafters.containsKey(base.below()))continue;
            for(var p=base;crafters.containsKey(p);p=p.above()){
                var unit=crafters.get(p);
                for(int i=0;i<unit.cardCount();i++){
                    var card=unit.cards.getItem(i);
                    var pattern=card.get(PhaseHardware.DESIGN);
                    if(card.is(PhaseHardware.PATTERN) && pattern!=null)net.patterns.add(new Installed(base,pattern));
                }
            }
        }
        for(var port:storage){
            var inventory=net.inventory(port);
            if(inventory!=null && !(inventory instanceof PhaseWarehousePort))net.inventories.add(inventory);
        }
        return net;
    }

    Storage<ItemVariant> inventory(Port p){
        return level.hasChunkAt(p.pos) ? ItemStorage.SIDED.find(level,p.pos,p.side) : null;
    }
    List<Storage<ItemVariant>> outlets(BlockPos machine){
        List<Storage<ItemVariant>> ports=new ArrayList<>();
        for(var p:returns)if(p.pos.equals(machine)){
            var store=inventory(p);if(store!=null)ports.add(store);
        }
        return ports;
    }
    Map<ItemVariant,Long> stock(){
        Map<ItemVariant,Long> result=new LinkedHashMap<>();
        // Count what can actually be withdrawn. Every face shares this rolled-back transfer,
        // so overlapping drawer controllers and double chests cannot count a slot twice.
        try(var counting=Transaction.openNested(Transaction.getCurrentUnsafe())){
            for(var store:inventories)for(var view:store.nonEmptyViews()){
                var variant=view.getResource();
                if(variant.isBlank())continue;
                long count=view.extract(variant,Long.MAX_VALUE,counting);
                if(count>0)result.merge(variant,count,(a,b)->a>Long.MAX_VALUE-b?Long.MAX_VALUE:a+b);
            }
        }
        return result;
    }
    static List<Port> pipeOutputs(ServerLevel l,BlockPos source,PhasePipe type,Map<BlockPos,BlockPos> upstream){
        var result=new LinkedHashSet<Port>();
        var sources=new HashSet<BlockPos>();
        var seen=new HashSet<BlockPos>();
        var todo=new ArrayDeque<BlockPos>();todo.add(source);seen.add(source);
        while(!todo.isEmpty()){
            var p=todo.removeFirst();var state=l.getBlockState(p);
            int pull=state.getValue(PhasePipe.SOURCE);
            if(pull!=0)sources.add(p.relative(Direction.values()[pull-1]));
            for(var d:Direction.values()){
                var q=p.relative(d);
                if(!l.hasChunkAt(q))continue;
                var next=l.getBlockState(q);
                if(next.is(type)){
                    if(seen.add(q)){
                        if(seen.size()>LIMIT)return List.of();
                        if(upstream!=null)upstream.put(q,p);
                        todo.add(q);
                    }
                } else if(!(next.getBlock() instanceof PhasePipe) && type.hasPort(l,q,d.getOpposite()))result.add(new Port(q,d.getOpposite()));
            }
        }
        result.removeIf(p->sources.contains(p.pos));
        return List.copyOf(result);
    }
}
