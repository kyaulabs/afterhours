package net.kyaulabs.hexagens;

import java.util.Collections;
import java.util.Iterator;
import java.util.Set;
import java.util.function.Function;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.storage.*;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.fabricmc.fabric.api.transfer.v1.transaction.TransactionContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;

/** External automation sees the same loaded inventories as the grid. Recheck the network
 * on every transfer because a neighbor can cache this port while pipes are disconnected. */
final class PhaseWarehousePort implements Storage<ItemVariant> {
    private static final ThreadLocal<Boolean> ACCESSING = ThreadLocal.withInitial(() -> false);
    private final ServerLevel level;
    private final BlockPos position;

    PhaseWarehousePort(ServerLevel level, BlockPos position) {
        this.level=level;
        this.position=position.immutable();
    }

    private <T> T connected(T fallback, Function<PhaseNetwork,T> transfer) {
        if (ACCESSING.get() || !level.hasChunkAt(position)
                || !(level.getBlockState(position).getBlock() instanceof PhasePipe pipe)
                || pipe.kind!=PhasePipe.Kind.INTERFACE) return fallback;
        ACCESSING.set(true);
        try {
            var network=PhaseNetwork.find(level,position);
            return network.valid()?transfer.apply(network):fallback;
        } finally {
            ACCESSING.remove();
        }
    }

    @Override public long insert(ItemVariant item,long amount,TransactionContext transaction) {
        return connected(0L,n->n.warehouse.insert(item,amount,transaction));
    }

    @Override public long extract(ItemVariant item,long amount,TransactionContext transaction) {
        return connected(0L,n->n.warehouse.extract(item,amount,transaction));
    }

    @Override public Iterator<StorageView<ItemVariant>> iterator() {
        Set<ItemVariant> items=connected(Collections.emptySet(),n->n.stock().keySet());
        return items.stream().<StorageView<ItemVariant>>map(View::new).iterator();
    }

    private final class View implements StorageView<ItemVariant> {
        private final ItemVariant item;
        View(ItemVariant item) { this.item=item; }

        @Override public ItemVariant getResource() { return item; }
        @Override public boolean isResourceBlank() { return false; }
        @Override public long getAmount() {
            return connected(0L,n->StorageUtil.simulateExtract(n.warehouse,item,Long.MAX_VALUE,Transaction.getCurrentUnsafe()));
        }
        @Override public long getCapacity() {
            return connected(0L,n->{
                var tx=Transaction.getCurrentUnsafe();
                long held=StorageUtil.simulateExtract(n.warehouse,item,Long.MAX_VALUE,tx);
                return held+StorageUtil.simulateInsert(n.warehouse,item,Long.MAX_VALUE-held,tx);
            });
        }
        @Override public long extract(ItemVariant requested,long amount,TransactionContext tx) {
            return item.equals(requested)?PhaseWarehousePort.this.extract(item,amount,tx):0;
        }
    }
}
