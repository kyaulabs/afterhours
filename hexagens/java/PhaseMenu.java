package net.kyaulabs.hexagens;

import java.util.*;
import net.fabricmc.fabric.api.networking.v1.*;
import net.fabricmc.fabric.api.transfer.v1.item.ItemVariant;
import net.fabricmc.fabric.api.transfer.v1.transaction.Transaction;
import net.kyaulabs.afterhours.EpochGates;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.*;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.*;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.*;
import net.minecraft.world.inventory.*;
import net.minecraft.world.item.*;

public final class PhaseMenu extends AbstractContainerMenu {
    private static final Map<PhaseHardware.Kind,MenuType<PhaseMenu>> TYPES=new EnumMap<>(PhaseHardware.Kind.class);
    public static MenuType<PhaseMenu> type(PhaseHardware.Kind kind){return Objects.requireNonNull(TYPES.get(kind));}
    public static final int VISIBLE=27, GRID=VISIBLE, RESULT=GRID+9, CHOICE=RESULT+1, ACTIVE=CHOICE+1;
    private static final int MAY_CANCEL=5+VISIBLE*2;
    public static final int PREV=1,NEXT=2,MODE=3,ENCODE=5,CLEAR=6,GRID_VIEW=7,REQUEST_BASE=32;
    public final PhaseHardware.Kind kind;
    final PhaseHardware.Node node;
    private final Inventory inventory;
    private final SimpleContainer display;
    private final List<ItemStack> grid=PhasePattern.emptyGrid();
    private ItemStack expected=ItemStack.EMPTY, selected=ItemStack.EMPTY;
    private String query="";
    public final int[] data=new int[MAY_CANCEL+1];
    private final int playerStart;
    private final boolean upperBank;
    private long lastRefresh=-1;

    public static Component title(PhaseHardware.Kind kind){return Component.translatable("menu.hexagens.phase_"+kind.name().toLowerCase(Locale.ROOT));}
    public int inventoryY(){return switch(kind){case RACK->154;case ENCODER->120;case CRAFTER->91;};}
    public boolean mayCancel(int index){return (data[MAY_CANCEL] & (1<<index))!=0;}
    public boolean isPattern(int slot){return slot>=0 && slot<data[2];}
    public PhaseMenu(int id,Inventory inv,PhaseHardware.Kind kind,PhaseHardware.Node node){
        this(id,inv,kind,node,false);
    }
    PhaseMenu(int id,Inventory inv,PhaseHardware.Kind kind,PhaseHardware.Node node,boolean upperBank){
        super(type(kind),id);this.kind=kind;this.node=node;inventory=inv;this.upperBank=upperBank;
        display=new SimpleContainer(kind==PhaseHardware.Kind.RACK?ACTIVE+PhaseOrder.MAX_ORDERS:RESULT+1);
        if(kind==PhaseHardware.Kind.CRAFTER){
            int size=PhaseHardware.CARDS_PER_SLAB;
            var cards=node==null?new SimpleContainer(size):node.cards;
            for(int i=0;i<size;i++)addSlot(new Slot(cards,(upperBank?size:0)+i,44+i%5*18,36+i/5*18){
                @Override public boolean mayPlace(ItemStack s){return s.is(PhaseHardware.PATTERN) && s.has(PhaseHardware.DESIGN);}
                @Override public int getMaxStackSize(){return 1;}
            });
        }else{
            for(int i=0;i<display.getContainerSize();i++){
                int x,y;
                int gridY=kind==PhaseHardware.Kind.RACK?89:49;
                if(i<VISIBLE){x=8+18*(i%9);y=20+18*(i/9);}
                else if(i<RESULT){x=8+18*((i-GRID)%3);y=gridY+18*((i-GRID)/3);}
                else if(i==RESULT){x=82;y=gridY+18;}
                else{x=8;y=gridY+3;}
                final int index=i;
                addSlot(new Slot(display,i,x,y){
                    @Override public boolean mayPickup(Player p){return false;}
                    @Override public boolean mayPlace(ItemStack s){return false;}
                    @Override public boolean isActive(){
                        if(index<VISIBLE)return kind==PhaseHardware.Kind.RACK;
                        if(index<=RESULT)return kind==PhaseHardware.Kind.ENCODER || data[1]==0;
                        return index==CHOICE && data[1]!=0;
                    }
                });
            }
        }
        playerStart=slots.size();addStandardInventorySlots(inv,8,inventoryY());
        for(int i=0;i<data.length;i++)addDataSlot(DataSlot.shared(data,i));
        if(node!=null)refresh();
    }
    @Override public boolean stillValid(Player p){
        return node==null || !node.isRemoved() && (!upperBank || node.getBlockState().getValue(PhaseHardware.UPPER)) && p.level()==node.getLevel()
                && p.distanceToSqr(net.minecraft.world.phys.Vec3.atCenterOf(node.getBlockPos()))<=64;
    }
    @Override public boolean canDragTo(Slot slot){return kind==PhaseHardware.Kind.CRAFTER || slot.container!=display;}
    @Override public boolean canTakeItemForPickAll(ItemStack stack,Slot slot){return slot.container!=display && super.canTakeItemForPickAll(stack,slot);}
    public long count(int slot){return Integer.toUnsignedLong(data[5+slot*2]&65535 | (data[6+slot*2]&65535)<<16);}
    @Override public void broadcastChanges(){
        if(node!=null && node.getLevel().getGameTime()-lastRefresh>=10)refresh();
        super.broadcastChanges();
    }
    private PhaseNetwork network(){return PhaseNetwork.find((ServerLevel)node.getLevel(),node.getBlockPos());}
    void read(PhasePattern pattern){
        for(int i=0;i<9;i++)grid.set(i,pattern.inputs().get(i).copy());
        expected=pattern.output().copy();data[1]=pattern.processing()?1:0;refresh();
    }
    void refresh(){
        lastRefresh=node.getLevel().getGameTime();
        if(kind==PhaseHardware.Kind.CRAFTER)return;
        var world=(ServerLevel)node.getLevel();
        for(int i=0;i<9;i++)display.setItem(GRID+i,grid.get(i));
        var recipe=PhasePattern.encode(world,kind==PhaseHardware.Kind.ENCODER && data[1]!=0,grid,expected);
        display.setItem(RESULT,kind==PhaseHardware.Kind.ENCODER && data[1]!=0 ? expected :
                recipe.map(PhasePattern::output).orElse(ItemStack.EMPTY));
        if(kind!=PhaseHardware.Kind.RACK)return;
        var net=network();var stock=net.valid()?net.stock():new LinkedHashMap<ItemVariant,Long>();
        var patterns=new LinkedHashSet<ItemVariant>();
        if(net.valid())for(var pair:net.patterns)patterns.add(ItemVariant.of(pair.pattern().output()));
        if(!selected.isEmpty() && !patterns.contains(ItemVariant.of(selected)))selected=ItemStack.EMPTY;
        data[1]=selected.isEmpty()?0:1;
        var keys=new ArrayList<>(catalogue(patterns));
        int recipeCount=keys.size();
        keys.addAll(catalogue(stock.keySet()));
        data[3]=Math.max(1,Math.ceilDiv(keys.size(),VISIBLE));data[0]=Math.clamp(data[0],0,data[3]-1);
        data[2]=Math.clamp(recipeCount-data[0]*VISIBLE,0,VISIBLE);
        for(int i=0;i<VISIBLE;i++){
            int idx=data[0]*VISIBLE+i;
            var v=idx<keys.size()?keys.get(idx):null;
            long amount=v==null || isPattern(i)?0:Math.min(0xffffffffL,stock.getOrDefault(v,0L));
            display.setItem(i,v==null?ItemStack.EMPTY:v.toStack());
            data[5+i*2]=(int)amount&65535;data[6+i*2]=(int)(amount>>>16);
        }
        data[4]=node.orders.size();display.setItem(CHOICE,selected);
        data[MAY_CANCEL]=0;
        for(int i=0;i<PhaseOrder.MAX_ORDERS;i++){
            ItemStack icon=ItemStack.EMPTY;
            if(i<node.orders.size()){
                var job=node.orders.get(i);
                icon=job.target.copy();
                icon.set(PhaseHardware.ORDER_ID,job.id);
                if(job.mayCancel(inventory.player))data[MAY_CANCEL]|=1<<i;
                icon.set(DataComponents.LORE,new net.minecraft.world.item.component.ItemLore(List.of(Component.literal(job.status))));
            }
            display.setItem(ACTIVE+i,icon);
        }
    }
    private List<ItemVariant> catalogue(Collection<ItemVariant> entries){
        return entries.stream().filter(v->query.isEmpty() || v.toStack().getHoverName().getString().toLowerCase(Locale.ROOT).contains(query)
                || BuiltInRegistries.ITEM.getKey(v.getItem()).toString().contains(query))
                .sorted(Comparator.comparing(v->BuiltInRegistries.ITEM.getKey(v.getItem()).toString())).toList();
    }
    @Override public void clicked(int slot,int button,ContainerInput type,Player player){
        if(player.isSpectator())return;
        if(kind==PhaseHardware.Kind.CRAFTER || slot<0 || slot>=playerStart){super.clicked(slot,button,type,player);return;}
        if(!(player instanceof ServerPlayer p) || !stillValid(p) || type!=ContainerInput.PICKUP && type!=ContainerInput.QUICK_MOVE)return;
        if(!slots.get(slot).isActive())return;
        var held=getCarried();
        if(slot<VISIBLE && kind==PhaseHardware.Kind.RACK){
            var entry=display.getItem(slot);
            if(isPattern(slot) && held.isEmpty()){selected=entry.copy();}
            else{
                var net=network();if(!net.valid())return;
                try(var tx=Transaction.openOuter()){
                    if(!held.isEmpty()){
                        int amount=(int)net.warehouse.insert(ItemVariant.of(held),button==1?1:held.getCount(),tx);
                        tx.commit();held.shrink(amount);
                    }else if(!entry.isEmpty()){
                        var key=ItemVariant.of(entry);
                        int amount=(int)net.warehouse.extract(key,button==1?1:entry.getMaxStackSize(),tx);
                        if(amount>0){tx.commit();setCarried(key.toStack(amount));}
                    }
                }
            }
        }else if(slot>=GRID && slot<RESULT){
            var old=grid.get(slot-GRID);
            grid.set(slot-GRID,sample(held,old,button,kind==PhaseHardware.Kind.ENCODER && data[1]!=0));
        }else if(slot==RESULT){
            if(kind==PhaseHardware.Kind.ENCODER && data[1]!=0) expected=sample(held,expected,button,true);
            else if(kind==PhaseHardware.Kind.RACK) PhasePattern.encode(p.level(),false,grid,ItemStack.EMPTY).ifPresent(pattern->
                    report(p,PhaseOrder.manual(node,network(),p,pattern)));
        }
        refresh();
    }
    private static ItemStack sample(ItemStack held,ItemStack old,int button,boolean sized){
        if(held.isEmpty())return ItemStack.EMPTY;
        int count=!sized?1:button==1?Math.min(held.getMaxStackSize(),ItemStack.isSameItemSameComponents(held,old)?old.getCount()+1:1):held.getCount();
        return held.copyWithCount(count);
    }
    @Override public ItemStack quickMoveStack(Player player,int index){
        if(node==null || player.isSpectator() || !stillValid(player) || index<0 || index>=slots.size())return ItemStack.EMPTY;
        var slot=slots.get(index);var stack=slot.getItem();if(stack.isEmpty())return ItemStack.EMPTY;
        if(kind==PhaseHardware.Kind.CRAFTER){
            if(index>=playerStart && !stack.has(PhaseHardware.DESIGN))return ItemStack.EMPTY;
            if(!moveItemStackTo(stack,index<playerStart?playerStart:0,index<playerStart?slots.size():playerStart,false))return ItemStack.EMPTY;
        }else if(kind==PhaseHardware.Kind.RACK && index>=playerStart){
            var net=network();if(!net.valid())return ItemStack.EMPTY;
            try(var tx=Transaction.openOuter()){long n=net.warehouse.insert(ItemVariant.of(stack),stack.getCount(),tx);tx.commit();stack.shrink((int)n);}
        }else return ItemStack.EMPTY;
        slot.setChanged();return ItemStack.EMPTY;
    }
    private static void report(ServerPlayer player,String message){if(!message.isEmpty())Hexagens.say(player,message);}
    @Override public boolean clickMenuButton(Player player,int action){
        if(!(player instanceof ServerPlayer p) || node==null || !stillValid(p) || player.isSpectator())return false;
        if(kind==PhaseHardware.Kind.CRAFTER)return false;
        int amount=action-REQUEST_BASE;
        if(kind==PhaseHardware.Kind.RACK && amount>=1 && amount<=PhaseOrder.MAX_QUANTITY && !selected.isEmpty()){
            report(p,PhaseOrder.request(node,network(),p,ItemVariant.of(selected),amount));refresh();return true;
        }
        switch(action){
            case PREV->data[0]=Math.max(0,data[0]-1);
            case NEXT->data[0]++;
            case MODE->{if(kind!=PhaseHardware.Kind.ENCODER)return false;data[1]=1-data[1];}
            case GRID_VIEW->{selected=ItemStack.EMPTY;}
            case CLEAR->{Collections.fill(grid,ItemStack.EMPTY);expected=ItemStack.EMPTY;}
            case ENCODE->{
                if(kind!=PhaseHardware.Kind.ENCODER)return false;
                var design=PhasePattern.encode(p.level(),data[1]!=0,grid,expected);
                if(design.isEmpty()){report(p,"Set the pattern ingredients and result.");break;}
                if(EpochGates.personalResult(p,design.get().output()).isEmpty() || !EpochGates.workshopAllows(p.level(),design.get().output())){
                    report(p,"This recipe is epoch locked.");break;}
                if(getCarried().is(PhaseHardware.PATTERN)){
                    setCarried(design.get().card());refresh();return true;
                }
                for(int i=0;i<36;i++){
                    var card=inventory.getItem(i);
                    if(card.is(PhaseHardware.PATTERN) && !card.has(PhaseHardware.DESIGN)){
                        inventory.setItem(i,design.get().card());refresh();return true;
                    }
                }
                report(p,"Carry a blank Phase Pattern.");
            }
            default->{return false;}
        }
        refresh();return true;
    }
    public record Search(int menu,String text) implements CustomPacketPayload{
        public static final Type<Search> TYPE=new Type<>(Hexagens.id("rack_search"));
        @Override public Type<Search> type(){return TYPE;}
    }
    public record EncoderEdit(int menu,int target,List<ItemStack> samples) implements CustomPacketPayload{
        public static final int CRAFTING=9, PROCESSING=10;
        public static final Type<EncoderEdit> TYPE=new Type<>(Hexagens.id("encoder_samples"));
        @Override public Type<EncoderEdit> type(){return TYPE;}
    }
    private void editEncoder(ServerPlayer player,EncoderEdit edit){
        if(kind!=PhaseHardware.Kind.ENCODER || !stillValid(player) || player.isSpectator())return;
        var samples=edit.samples();
        if(samples.stream().anyMatch(s->!s.isEmpty() && s.getCount()>s.getMaxStackSize()))return;
        if(edit.target()>=0 && edit.target()<9 && samples.size()==1){
            grid.set(edit.target(),sample(samples.getFirst(),ItemStack.EMPTY,0,data[1]!=0));
            refresh();
        }else if((edit.target()==EncoderEdit.CRAFTING || edit.target()==EncoderEdit.PROCESSING) && samples.size()==10){
            var output=samples.get(9);
            var design=PhasePattern.encode(player.level(),edit.target()==EncoderEdit.PROCESSING,samples.subList(0,9),output);
            if(design.isPresent() && ItemStack.matches(design.get().output(),output))read(design.get());
            else report(player,"These samples do not match the recipe on this server.");
        }
    }
    public record Cancel(int menu,UUID order) implements CustomPacketPayload{
        public static final Type<Cancel> TYPE=new Type<>(Hexagens.id("cancel_phase_order"));
        @Override public Type<Cancel> type(){return TYPE;}
    }
    void cancel(ServerPlayer p,UUID id){
        if(kind!=PhaseHardware.Kind.RACK || p.isSpectator() || !stillValid(p))return;
        for(var it=node.orders.iterator();it.hasNext();){
            var job=it.next();
            if(job.id.equals(id) && job.mayCancel(p)){
                job.refund(network(),node.getBlockPos());it.remove();node.setChanged();refresh();return;
            }
        }
    }
    static void register(){
        for(var kind:PhaseHardware.Kind.values()){
            var type=new MenuType<PhaseMenu>((id,inv)->new PhaseMenu(id,inv,kind,null),FeatureFlags.DEFAULT_FLAGS);
            TYPES.put(kind,Registry.register(BuiltInRegistries.MENU,Hexagens.id("phase_"+kind.name().toLowerCase(Locale.ROOT)),type));
        }
        PayloadTypeRegistry.serverboundPlay().register(EncoderEdit.TYPE,StreamCodec.composite(ByteBufCodecs.VAR_INT,EncoderEdit::menu,
                ByteBufCodecs.VAR_INT,EncoderEdit::target,ItemStack.OPTIONAL_UNTRUSTED_STREAM_CODEC.apply(ByteBufCodecs.list(10)),EncoderEdit::samples,EncoderEdit::new));
        ServerPlayNetworking.registerGlobalReceiver(EncoderEdit.TYPE,(edit,ctx)->{
            if(ctx.player().containerMenu instanceof PhaseMenu m && m.containerId==edit.menu())m.editEncoder(ctx.player(),edit);
        });
        PayloadTypeRegistry.serverboundPlay().register(Cancel.TYPE,StreamCodec.composite(ByteBufCodecs.VAR_INT,Cancel::menu,
                net.minecraft.core.UUIDUtil.STREAM_CODEC,Cancel::order,Cancel::new));
        ServerPlayNetworking.registerGlobalReceiver(Cancel.TYPE,(q,ctx)->{
            if(ctx.player().containerMenu instanceof PhaseMenu m && m.containerId==q.menu)m.cancel(ctx.player(),q.order);
        });
        PayloadTypeRegistry.serverboundPlay().register(Search.TYPE,StreamCodec.composite(ByteBufCodecs.VAR_INT,Search::menu,
                ByteBufCodecs.stringUtf8(64),Search::text,Search::new));
        ServerPlayNetworking.registerGlobalReceiver(Search.TYPE,(q,ctx)->{
            if(ctx.player().containerMenu instanceof PhaseMenu m && m.kind==PhaseHardware.Kind.RACK && m.containerId==q.menu && m.stillValid(ctx.player())){
                m.query=q.text.toLowerCase(Locale.ROOT);m.data[0]=0;m.lastRefresh=-10;
            }
        });
    }
}
