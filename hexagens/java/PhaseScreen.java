package net.kyaulabs.hexagens.client;

import java.util.List;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kyaulabs.hexagens.*;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.*;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.ItemStack;

public final class PhaseScreen extends AbstractContainerScreen<PhaseMenu> {
    private static final Identifier EFFECT_BACKGROUND=Identifier.withDefaultNamespace("container/inventory/effect_background");
    private static final Identifier CHEST=Identifier.withDefaultNamespace("textures/gui/container/generic_54.png");
    private static final Identifier SLOT=Identifier.withDefaultNamespace("container/slot");
    private static final int INK=0xff404040;
    private static final int BADGE_HEIGHT=32;
    private EditBox search,quantity;
    private Button mode,decrease,increase,request,clear,previous,next;
    private ItemStack draggedRecipe=ItemStack.EMPTY;
    private Runnable dropRecipe;

    public PhaseScreen(PhaseMenu menu,Inventory inventory,Component title){
        super(menu,inventory,title,176,menu.inventoryY()+82);
    }

    private Button control(String text,int x,int y,int w,int action){
        return addRenderableWidget(Button.builder(Component.literal(text),button->
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId,action)).bounds(leftPos+x,topPos+y,w,14).build());
    }
    @Override protected void init(){
        super.init();
        if(menu.kind==PhaseHardware.Kind.CRAFTER)return;
        if(menu.kind==PhaseHardware.Kind.RACK){
            String filter=search==null?"":search.getValue();
            String amount=quantity==null?"1":quantity.getValue();
            int searchX=Math.clamp(16+font.width(title),64,96);
            search=addRenderableWidget(new EditBox(font,leftPos+searchX,topPos+4,168-searchX,14,Component.literal("Search")));
            search.setHint(Component.literal("Search"));search.setMaxLength(64);search.setValue(filter);
            search.setResponder(t->ClientPlayNetworking.send(new PhaseMenu.Search(menu.containerId,t)));
            mode=control("Crafting grid",8,74,76,PhaseMenu.GRID_VIEW);
            previous=control("<",94,74,16,PhaseMenu.PREV);
            next=control(">",152,74,16,PhaseMenu.NEXT);
            decrease=orderButton("<",8,18,()->setQuantity(amount()-1));
            quantity=addRenderableWidget(new EditBox(font,leftPos+28,topPos+119,39,16,Component.literal("Quantity")){
                @Override public void insertText(String text){
                    if(text.chars().allMatch(c->c>='0' && c<='9'))super.insertText(text);
                }
            });
            quantity.setMaxLength(2);quantity.setCentered(true);quantity.setValue(amount);
            increase=orderButton(">",69,18,()->setQuantity(amount()+1));
            request=orderButton("Craft",96,72,()->{
                int n=amount();
                if(n>=1 && n<=PhaseOrder.MAX_QUANTITY)minecraft.gameMode.handleInventoryButtonClick(menu.containerId,PhaseMenu.REQUEST_BASE+n);
            });
            clear=control("Clear",115,90,53,PhaseMenu.CLEAR);
            quantity.setResponder(value->updateControls());
        }else{
            mode=control("Crafting",8,20,76,PhaseMenu.MODE);
            control("Write pattern",91,20,77,PhaseMenu.ENCODE);
            clear=control("Clear",115,69,53,PhaseMenu.CLEAR);
        }
        updateControls();
    }
    private Button orderButton(String label,int x,int width,Runnable action){
        return addRenderableWidget(Button.builder(Component.literal(label),b->action.run())
                .bounds(leftPos+x,topPos+119,width,16).build());
    }
    private int amount(){return quantity.getValue().isEmpty()?0:Integer.parseInt(quantity.getValue());}
    private void setQuantity(int n){quantity.setValue(Integer.toString(Math.clamp(n,1,PhaseOrder.MAX_QUANTITY)));}
    @Override protected void containerTick(){super.containerTick();updateControls();}
    private void updateControls(){
        if(mode==null)return;
        boolean alternate=menu.data[1]!=0;
        if(menu.kind==PhaseHardware.Kind.ENCODER){
            mode.setMessage(Component.literal(alternate?"Processing":"Crafting"));
            return;
        }
        mode.visible=alternate;
        previous.active=menu.data[0]>0;next.active=menu.data[0]+1<menu.data[3];
        clear.visible=!alternate;
        decrease.visible=increase.visible=request.visible=quantity.visible=alternate;
        if(!alternate && quantity.isFocused())setFocused(null);
        int n=amount();
        decrease.active=n>1;increase.active=n<PhaseOrder.MAX_QUANTITY;
        request.active=n>=1 && n<=PhaseOrder.MAX_QUANTITY && menu.slots.get(PhaseMenu.CHOICE).hasItem();
        request.setMessage(Component.literal(menu.data[4]==0?"Craft":"Queue"));
    }
    @Override public boolean keyPressed(KeyEvent key){
        if(getFocused() instanceof EditBox field && key.key()!=256){if(field.keyPressed(key))return true;
            if(minecraft.options.keyInventory.matches(key))return true;}
        return super.keyPressed(key);
    }
    @Override public void extractBackground(GuiGraphicsExtractor g,int mx,int my,float partial){
        int x=leftPos,y=topPos;
        // The vanilla chest footer already contains the player inventory and hotbar.
        int footer=menu.inventoryY()-14;
        g.blit(RenderPipelines.GUI_TEXTURED,CHEST,x,y,0,0,imageWidth,8,256,256);
        g.blit(RenderPipelines.GUI_TEXTURED,CHEST,x,y+8,0,8,imageWidth,footer-8,imageWidth,1,256,256);
        g.blit(RenderPipelines.GUI_TEXTURED,CHEST,x,y+footer,0,126,imageWidth,96,256,256);
        for(var s:menu.slots)if(s.isActive() && s.y<menu.inventoryY())
            g.blitSprite(RenderPipelines.GUI_TEXTURED,SLOT,x+s.x-1,y+s.y-1,18,18);
        drawOrders(g);
    }
    @Override protected void extractLabels(GuiGraphicsExtractor g,int mx,int my){
        g.text(font,title,8,menu.kind==PhaseHardware.Kind.RACK?7:5,INK,false);
        g.text(font,"Inventory",8,menu.inventoryY()-11,INK,false);
        if(menu.kind==PhaseHardware.Kind.CRAFTER){
            g.text(font,"Installed patterns",8,22,INK,false);
            return;
        }
        boolean rack=menu.kind==PhaseHardware.Kind.RACK;
        boolean ordering=rack && menu.data[1]!=0;
        if(!ordering){
            g.text(font,!rack && menu.data[1]!=0?"Machine inputs":"Crafting",8,rack?77:38,INK,false);
            g.text(font,"→",66,rack?110:70,INK,false);
        }
        if(!rack)return;
        String page=(menu.data[0]+1)+"/"+Math.max(1,menu.data[3]);
        g.text(font,page,131-font.width(page)/2,77,INK,false);
        if(ordering){
            var selected=menu.slots.get(PhaseMenu.CHOICE).getItem();
            String name=selected.isEmpty()?"Select a pattern":selected.getHoverName().getString();
            g.text(font,fit(name,137),29,96,INK,false);
        }
        for(int i=0;i<PhaseMenu.VISIBLE;i++){
            long amount=menu.count(i);
            if(amount<=0)continue;
            Slot s=menu.slots.get(i);
            String num=amount>=1000000?amount/1000000+"M":amount>=1000?amount/1000+"k":Long.toString(amount);
            g.pose().pushMatrix();g.pose().scale(.7f,.7f);
            g.text(font,num,(int)((s.x+17)/.7f)-font.width(num),(int)((s.y+10)/.7f),0xffffffff,true);
            g.pose().popMatrix();
        }
    }
    private String fit(String text,int pixels){
        return font.width(text)<=pixels?text:font.plainSubstrByWidth(text,pixels-font.width("…"))+"…";
    }
    private int orderCount(){return menu.kind==PhaseHardware.Kind.RACK?menu.data[4]:0;}
    Rect2i encoderSlotArea(int index){
        var slot=menu.slots.get(index);
        return new Rect2i(leftPos+slot.x-1,topPos+slot.y-1,18,18);
    }
    void beginRecipeDrop(ItemStack output,Runnable accept){draggedRecipe=output;dropRecipe=accept;}
    @Override public boolean mouseReleased(MouseButtonEvent event){
        if(dropRecipe!=null && event.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT){
            var accept=dropRecipe;dropRecipe=null;draggedRecipe=ItemStack.EMPTY;
            if(event.x()>=leftPos && event.x()<leftPos+imageWidth && event.y()>=topPos && event.y()<topPos+menu.inventoryY()-14)accept.run();
            return true;
        }
        return super.mouseReleased(event);
    }
    private int badgeStep(){
        return Math.min(BADGE_HEIGHT+1,(imageHeight-BADGE_HEIGHT)/Math.max(1,orderCount()-1));
    }
    Rect2i orderArea(){
        int count=orderCount();
        if(count==0)return null;
        int width=leftPos>=124?120:32;
        return new Rect2i(leftPos-3-width,topPos,width,BADGE_HEIGHT+badgeStep()*(count-1));
    }
    private void drawOrders(GuiGraphicsExtractor g){
        var area=orderArea();
        if(area==null)return;
        for(int i=0;i<orderCount();i++){
            var icon=menu.slots.get(PhaseMenu.ACTIVE+i).getItem();
            if(icon.isEmpty())continue;
            int x=area.getX(),y=area.getY()+badgeStep()*i,w=area.getWidth();
            g.blitSprite(RenderPipelines.GUI_TEXTURED,EFFECT_BACKGROUND,x,y,w,BADGE_HEIGHT);
            g.item(icon,x+8,y+8);
            g.itemDecorations(font,icon,x+8,y+8);
            if(w>32){
                g.text(font,fit(icon.getHoverName().getString(),w-32),x+29,y+7,0xffffffff);
                g.text(font,fit(orderStatus(i),w-32),x+29,y+18,0xffd5d5d5);
            }
        }
    }
    private String orderStatus(int i){
        if(i>0)return "Queued";
        var lore=menu.slots.get(PhaseMenu.ACTIVE).getItem().getOrDefault(DataComponents.LORE,ItemLore.EMPTY).lines();
        return lore.isEmpty() || lore.getFirst().getString().isEmpty()?"Queued":lore.getFirst().getString();
    }
    private int orderAt(int mx,int my){
        var area=orderArea();
        if(area==null || !area.contains(mx,my))return -1;
        int i=Math.min((my-area.getY())/badgeStep(),orderCount()-1);
        return my<area.getY()+i*badgeStep()+BADGE_HEIGHT?i:-1;
    }
    @Override public boolean mouseClicked(MouseButtonEvent event,boolean doubleClick){
        int index=orderAt((int)event.x(),(int)event.y());
        if(index>=0){
            if(event.button()==com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT && menu.mayCancel(index)){
                var id=menu.slots.get(PhaseMenu.ACTIVE+index).getItem().get(PhaseHardware.ORDER_ID);
                if(id!=null)ClientPlayNetworking.send(new PhaseMenu.Cancel(menu.containerId,id));
            }
            return true;
        }
        return super.mouseClicked(event,doubleClick);
    }
    @Override protected void extractTooltip(GuiGraphicsExtractor g,int mx,int my){
        if(dropRecipe!=null){
            g.item(draggedRecipe,mx-8,my-8);
            return;
        }
        super.extractTooltip(g,mx,my);
        int i=orderAt(mx,my);
        if(i<0)return;
        var icon=menu.slots.get(PhaseMenu.ACTIVE+i).getItem();
        if(icon.isEmpty())return;
        g.setComponentTooltipForNextFrame(font,List.of(
                Component.literal(icon.getCount()+" × ").append(icon.getHoverName()),
                Component.literal(orderStatus(i)),
                Component.literal("Order "+(i+1)+" of "+orderCount())),mx,my);
    }
    @Override protected boolean hasClickedOutside(double mx,double my,int x,int y){
        var area=orderArea();
        return (area==null || !area.contains((int)mx,(int)my)) && super.hasClickedOutside(mx,my,x,y);
    }
}
