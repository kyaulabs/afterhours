package net.kyaulabs.hexagens;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.input.MouseButtonInfo;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_RIGHT;
import net.kyaulabs.hexagens.client.PhaseScreen;
import net.minecraft.world.inventory.ContainerInput;
import static net.kyaulabs.hexagens.SessionProbe.*;

final class PhaseRackView {
    private static int stage,frames,queueFrames,frontFrames,sideFrames,angleFrames,stackMenuFrames,stackPhotoFrames;
    private static java.util.UUID firstStone,secondStone;
    private static net.minecraft.world.item.ItemStack lastStock;
    private static long lastStockCount;
    static void tick(Minecraft game,String name){
        if(name.equals("HexTester") && !has("jei-encoder-ok") && EncoderJeiTrial.tick(game))return;
        if(has("fluid-test")){LiquidTrialView.tick(game,name);return;}
        if(has("stack-trial")){
            if(game.gui.screen() instanceof PhaseScreen screen && screen.getMenu().kind==PhaseHardware.Kind.CRAFTER){
                var slots=screen.getMenu().slots;
                if(slots.size()!=46 || !slots.get(9).hasItem())return;
                var expected=name.equals("HexTester")?net.minecraft.world.item.Items.BRICK:net.minecraft.world.item.Items.GLASS;
                var design=slots.get(9).getItem().get(PhaseHardware.DESIGN);
                if(design==null || !design.output().is(expected)){stackMenuFrames=0;return;}
                if(++stackMenuFrames==24)
                    Screenshot.grab(game.gameDirectory,"phase-ten-patterns.png",game.gameRenderer.mainRenderTarget(),1,c->mark("ten-cards-"+name));
            }else if(has("stack-camera") && game.gui.screen()==null && ++stackPhotoFrames==32){
                Screenshot.grab(game.gameDirectory,"phase-three-autocrafters.png",game.gameRenderer.mainRenderTarget(),1,c->mark("stack-photo-"+name));
            }
            return;
        }
        game.gui.toastManager().clear();game.gui.hud.clearTitles();game.gui.hud.getChat().clearMessages(false);
        if(has("factory-ready") && game.gui.screen()==null && frontFrames==0){
            game.options.fov().set(50);
            net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(game.options.keyToggleGui.saveString()));
        }
        if(has("angle-ready") && game.gui.screen()==null){
            if(name.equals("HexTester") && ++angleFrames>=28 && !has("angle-HexTester")){
                Screenshot.grab(game.gameDirectory,"phase-three-quarter.png",game.gameRenderer.mainRenderTarget(),1,c->{});
                mark("angle-HexTester");
            }
            return;
        }
        if(has("side-ready") && game.gui.screen()==null){
            if(++sideFrames>=28 && !has("side-"+name)){
                Screenshot.grab(game.gameDirectory,"phase-service-side.png",game.gameRenderer.mainRenderTarget(),1,c->{});
                mark("side-"+name);
            }
            return;
        }
        if(has("factory-ready") && game.gui.screen()==null){
            if(++frontFrames>=28 && !has("factory-"+name)){
                Screenshot.grab(game.gameDirectory,"phase-machines.png",game.gameRenderer.mainRenderTarget(),1,c->{});
                mark("factory-"+name);
            }
            return;
        }
        if(!(game.gui.screen() instanceof net.kyaulabs.hexagens.client.PhaseScreen screen))return;
        var menu=screen.getMenu();boolean owner=name.equals("HexTester");
        if(menu.kind!=PhaseHardware.Kind.RACK){
            boolean encoder=menu.kind==PhaseHardware.Kind.ENCODER;
            String signal=encoder?"encoder-view":"slab-view";
            if(!has(signal) && menu.slots.get(encoder?PhaseMenu.RESULT:0).hasItem() && ++frames>=12){
                Screenshot.grab(game.gameDirectory,encoder?"phase-encoder-screen.png":"phase-slab-screen.png",game.gameRenderer.mainRenderTarget(),1,c->{});
                mark(signal);frames=0;
            }
            return;
        }
        if(menu.data[4]==4 && menu.slots.get(PhaseMenu.ACTIVE+3).hasItem() && !has("queue-"+name) && ++queueFrames>=20){
            check(menu.slots.get(PhaseMenu.ACTIVE).getItem().is(Hexagens.PARTS.get("infinitum_ingot"))
                    && menu.slots.get(PhaseMenu.ACTIVE+1).getItem().is(net.minecraft.world.item.Items.OAK_PLANKS)
                    && menu.mayCancel(0)==owner,"Shared order sequence and owner cancellation");
            Screenshot.grab(game.gameDirectory,"phase-orders.png",game.gameRenderer.mainRenderTarget(),1,c->{});
            mark("queue-"+name);frames=0;
        }
        if(has("queue-"+name) && !has("order-tip-"+name) && menu.data[4]>0){
            var window=game.getWindow();
            int x=(screen.width-176)/2-16,y=(screen.height-menu.inventoryY()-78)/2+16;
            game.mouseHandler.onMove(window.handle(),(double)x*window.getWidth()/screen.width,
                    (double)y*window.getHeight()/screen.height,0,0);
            if(++frames>=8){
                Screenshot.grab(game.gameDirectory,"phase-order-tip.png",game.gameRenderer.mainRenderTarget(),1,c->{});
                mark("order-tip-"+name);
            }
            return;
        }
        if(has("order-tip-"+name) && menu.data[4]==0 && !menu.slots.get(PhaseMenu.ACTIVE).hasItem() && !has("idle-"+name)){
            check(!menu.mayCancel(0),"Idle rack has no cancellable order");
            Screenshot.grab(game.gameDirectory,"phase-orders-finished.png",game.gameRenderer.mainRenderTarget(),1,c->{});
            mark("idle-"+name);
        }
        if(!owner){
            if(menu.data[4]>0 && ++frames>=12){
                if(!has("view-"+name))Screenshot.grab(game.gameDirectory,"phase-shared-order.png",game.gameRenderer.mainRenderTarget(),1,c->{});
                mark("view-"+name);
            }
            return;
        }
        if(stage==0 && menu.slots.get(0).hasItem() && ++frames>=14){
            frames=0;
            check(menu.data[2]==5 && menu.count(0)==0 && menu.count(5)>0,"Installed designs precede counted warehouse stock");
            check(menu.data[3]==2 && menu.slots.get(26).hasItem(),"Third row is filled and additional stock starts on page two");
            lastStock=menu.slots.get(26).getItem().copy();
            lastStockCount=menu.count(26);
            Screenshot.grab(game.gameDirectory,"phase-grid.png",game.gameRenderer.mainRenderTarget(),1,c->{});
            clickStock(screen,26);stage=-6;
        }else if(stage==-6 && menu.getCarried().is(lastStock.getItem())){
            check(menu.getCarried().getCount()==1 && menu.count(26)==lastStockCount-1,"Take one item from the last slot of row three");
            clickStock(screen,26);stage=-5;
        }else if(stage==-5 && menu.getCarried().isEmpty() && menu.count(26)==lastStockCount){
            press(screen,">");stage=-4;
        }else if(stage==-4 && menu.data[0]==1){
            check(menu.slots.get(0).hasItem() && !menu.slots.get(0).getItem().is(lastStock.getItem()) && !menu.slots.get(26).hasItem(),"Overflow starts on a fresh page");
            press(screen,"<");stage=-3;
        }else if(stage==-3 && menu.data[0]==0 && menu.slots.get(26).getItem().is(lastStock.getItem())){
            search(screen).setValue("oak planks");stage=-1;
        }else if(stage==-1 && menu.data[2]==1 && menu.slots.get(1).getItem().is(net.minecraft.world.item.Items.OAK_PLANKS)){
            check(menu.count(0)==0 && menu.count(1)==1 && !menu.slots.get(2).hasItem(),"Craftable and stored planks remain independently accessible");
            search(screen).setValue("");stage=-2;
        }else if(stage==-2 && menu.data[2]==5){
            for(int i=0;i<PhaseMenu.VISIBLE;i++)if(menu.slots.get(i).getItem().is(Hexagens.PARTS.get("infinitum_ingot"))){
                game.gameMode.handleContainerInput(menu.containerId,i,0,ContainerInput.PICKUP,game.player);
                stage=1;break;
            }
        }else if(stage==1 && menu.slots.get(PhaseMenu.CHOICE).hasItem() && ++frames>=4){
            quantity(screen).setValue("4");
            pressQuantity(screen,">");check(quantity(screen).getValue().equals("5"),"Increase requested quantity by one");
            pressQuantity(screen,"<");check(quantity(screen).getValue().equals("4"),"Decrease requested quantity by one");
            frames=0;stage=2;
        }else if(stage==2 && ++frames>=28){
            Screenshot.grab(game.gameDirectory,"phase-craft.png",game.gameRenderer.mainRenderTarget(),1,c->{});
            press(screen,"Craft");stage++;mark("requested");
        }else if(stage==3 && menu.data[4]>0 && ++frames>=12){
            frames=0;
            Screenshot.grab(game.gameDirectory,"phase-order.png",game.gameRenderer.mainRenderTarget(),1,c->{});
            mark("view-"+name);stage++;
        }else if(stage==4){
            for(int i=0;i<menu.data[2];i++)if(menu.slots.get(i).getItem().is(net.minecraft.world.item.Items.STONE)){
                game.gameMode.handleContainerInput(menu.containerId,i,0,ContainerInput.PICKUP,game.player);stage++;break;
            }
        }else if(stage==5 && menu.slots.get(PhaseMenu.CHOICE).getItem().is(net.minecraft.world.item.Items.STONE)){
            quantity(screen).setValue("1");press(screen,"Queue");stage++;
        }else if(stage==6 && menu.data[4]==2){
            firstStone=menu.slots.get(PhaseMenu.ACTIVE+1).getItem().get(PhaseHardware.ORDER_ID);
            press(screen,"Queue");stage++;
        }else if(stage==7 && menu.data[4]==3){
            secondStone=menu.slots.get(PhaseMenu.ACTIVE+2).getItem().get(PhaseHardware.ORDER_ID);
            check(firstStone!=null && secondStone!=null && !firstStone.equals(secondStone),"Duplicate orders have distinct identities");
            clickBadge(screen,2);stage++;
        }else if(stage==8 && menu.data[4]==2){
            check(firstStone.equals(menu.slots.get(PhaseMenu.ACTIVE+1).getItem().get(PhaseHardware.ORDER_ID)),"Right-click removed the second duplicate only");
            net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking.send(new PhaseMenu.Cancel(menu.containerId,secondStone));
            clickBadge(screen,1);stage++;
        }else if(stage==9 && menu.data[4]==1){
            mark("cancelled-duplicates");stage++;
        }
    }
    private static EditBox quantity(PhaseScreen screen){
        return screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).skip(1).findFirst().orElseThrow();
    }
    private static void press(PhaseScreen screen,String label){
        press(screen,label,-1);
    }
    private static void pressQuantity(PhaseScreen screen,String label){
        press(screen,label,quantity(screen).getY());
    }
    private static void press(PhaseScreen screen,String label,int y){
        var button=screen.children().stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b->b.visible && b.active && b.getMessage().getString().equals(label) && (y<0 || b.getY()==y)).findFirst().orElseThrow();
        click(screen,button.getX()+button.getWidth()/2,button.getY()+button.getHeight()/2,MOUSE_BUTTON_LEFT);
    }
    private static void clickStock(PhaseScreen screen,int index){
        var menu=screen.getMenu();
        var slot=menu.slots.get(index);
        click(screen,(screen.width-176)/2+slot.x+8,(screen.height-menu.inventoryY()-82)/2+slot.y+8,MOUSE_BUTTON_RIGHT);
    }
    private static void clickBadge(PhaseScreen screen,int i){
        click(screen,(screen.width-176)/2-15,(screen.height-screen.getMenu().inventoryY()-82)/2+i*33+14,MOUSE_BUTTON_RIGHT);
    }
    private static void click(PhaseScreen screen,int x,int y,int button){
        var event=new MouseButtonEvent(x,y,new MouseButtonInfo(button,0));
        screen.mouseClicked(event,false);screen.mouseReleased(event);
    }
    private static EditBox search(net.kyaulabs.hexagens.client.PhaseScreen screen){
        return screen.children().stream().filter(EditBox.class::isInstance).map(EditBox.class::cast).findFirst().orElseThrow();
    }
}
