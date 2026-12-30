package net.kyaulabs.hexagens;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.constants.*;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.RecipeIngredientRole;
import mezz.jei.api.runtime.IJeiRuntime;
import net.kyaulabs.hexagens.client.PhaseScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import static com.mojang.blaze3d.platform.InputConstants.MOD_SHIFT;
import static net.kyaulabs.hexagens.SessionProbe.*;

public final class EncoderJeiTrial implements IModPlugin {
    private static IJeiRuntime runtime;
    private static int stage,ticks;
    private static PhaseScreen encoder;
    @Override public Identifier getPluginUid(){return Hexagens.id("qa_encoder");}
    @Override public void onRuntimeAvailable(IJeiRuntime value){runtime=value;}
    @Override public void onRuntimeUnavailable(){runtime=null;}

    private static ITypedIngredient<ItemStack> typed(Item item){
        return runtime.getIngredientManager().createTypedIngredient(VanillaTypes.ITEM_STACK,new ItemStack(item),false).orElseThrow();
    }
    private static IGhostIngredientHandler<PhaseScreen> handler(){
        return runtime.getScreenHelper().getGhostIngredientHandlers(encoder).stream()
                .filter(h->!h.getTargetsTyped(encoder,typed(Items.DIAMOND),true).isEmpty()).findFirst().orElseThrow();
    }
    private static void drop(Item item,int slot){
        var menu=encoder.getMenu();
        var target=menu.slots.get(slot);
        int x=(encoder.width-176)/2+target.x+8,y=(encoder.height-menu.inventoryY()-82)/2+target.y+8;
        var ghost=typed(item);
        handler().getTargetsTyped(encoder,ghost,true).stream().filter(t->t.getArea().contains(x,y)).findFirst()
                .orElseThrow().accept(ghost.getIngredient());
    }
    private static void selectPage(Minecraft game,Item item,String category,boolean shiftClick){
        var gui=runtime.getGuiRuntime().getRecipesGui();
        if(!gui.isOpen())return;
        var type=gui.getRecipeCategories().stream().map(c->c.getRecipeType())
                .filter(t->t.getUid().getPath().equals(category)).findFirst().orElseThrow();
        gui.setRecipeCategory(type);
        var layout=gui.getVisibleRecipeLayouts().stream()
                .filter(l->l.getRecipeSlotsView().getSlotViews(RecipeIngredientRole.OUTPUT).stream()
                        .anyMatch(s->s.getDisplayedItemStack().filter(i->i.is(item)).isPresent())).findFirst().orElseThrow();
        if(shiftClick){
            var page=game.gui.screen();
            var rect=layout.getRect();
            var window=game.getWindow();
            game.mouseHandler.onMove(window.handle(),(rect.getX()+4.)*window.getWidth()/page.width,
                    (rect.getY()+4.)*window.getHeight()/page.height,0,0);
            var shiftLeft=new net.minecraft.client.input.MouseButtonInfo(MOUSE_BUTTON_LEFT,MOD_SHIFT);
            game.mouseHandler.onButton(window.handle(),shiftLeft,1);
            game.mouseHandler.onButton(window.handle(),shiftLeft,0);
            check(game.gui.screen()==encoder,"Shift-click the selected JEI recipe, parent="+gui.getParentScreen()
                    +" menu="+(game.player.containerMenu==encoder.getMenu())+" rect="+rect+" screen="+game.gui.screen());
        }else{
            var transfers=runtime.getRecipeTransferManager();
            check(transfers.transferRecipe(encoder,layout,game.player,true,true).isEmpty(),"JEI can transfer the selected "+category+" page");
        }
        if(gui.isOpen())game.gui.setScreen(encoder);
    }
    static boolean tick(Minecraft game){
        if(encoder==null){
            if(!(game.gui.screen() instanceof PhaseScreen screen) || screen.getMenu().kind!=PhaseHardware.Kind.ENCODER)return false;
            encoder=screen;
        }
        if(++ticks>500)throw new IllegalStateException("JEI encoder timed out at stage "+stage
                +" screen="+game.gui.screen()+" currentMenu="+game.player.containerMenu
                +" encoder="+encoder.getMenu()+" result="+encoder.getMenu().slots.get(PhaseMenu.RESULT).getItem());
        if(runtime==null)return true;
        var menu=encoder.getMenu();
        var result=menu.slots.get(PhaseMenu.RESULT).getItem();
        var dust=Hexagens.PARTS.get("infinity_dust");
        switch(stage){
            case 0->{
                if(!menu.slots.get(PhaseMenu.RESULT).hasItem())return true;
                check(handler().quickMove(encoder,typed(Items.FURNACE)),"JEI shift-click accepts a product");
                stage++;
            }
            case 1->{
                selectPage(game,Items.FURNACE,"crafting",false);
                if(!result.is(Items.FURNACE))return true;
                for(int i=0;i<9;i++){
                    var sample=menu.slots.get(PhaseMenu.GRID+i).getItem();
                    check(i==4?sample.isEmpty():sample.is(Items.COBBLESTONE),"Stable vanilla furnace ring "+i+" got "+sample);
                }
                check(menu.data[1]==0,"Automatic crafting mode");
                game.gameMode.handleInventoryButtonClick(menu.containerId,PhaseMenu.ENCODE);
                stage++;
            }
            case 2->{
                var written=game.player.getInventory().getItem(8).get(PhaseHardware.DESIGN);
                if(written==null)return true;
                check(!written.processing() && written.output().is(Items.FURNACE),"A real blank records the selected JEI recipe");
                drop(Items.DIAMOND,PhaseMenu.GRID+4);stage++;
            }
            case 3->{
                if(!menu.slots.get(PhaseMenu.GRID+4).getItem().is(Items.DIAMOND) || !result.isEmpty())return true;
                drop(dust,PhaseMenu.RESULT);stage++;
            }
            case 4->{
                selectPage(game,dust,"grinder",false);
                if(!result.is(dust))return true;
                check(result.getCount()==2 && menu.data[1]==1 && menu.slots.stream().limit(PhaseMenu.RESULT)
                        .anyMatch(s->s.getItem().is(Hexagens.PARTS.get("infinity_shard"))),"One grinder cycle imports one crystal and two dust");
                runtime.getGuiRuntime().getRecipesGui().show(runtime.getJeiHelpers().getFocusFactory()
                        .createFocus(RecipeIngredientRole.OUTPUT,typed(Items.STONE)));
                stage++;
            }
            case 5->{
                selectPage(game,Items.STONE,"smelting",true);
                if(!result.is(Items.STONE))return true;
                check(menu.slots.get(PhaseMenu.GRID).getItem().is(Items.COBBLESTONE),"Exact smelting recipe selected");
                runtime.getGuiRuntime().getRecipesGui().show(runtime.getJeiHelpers().getFocusFactory()
                        .createFocus(RecipeIngredientRole.OUTPUT,typed(Items.BRICK)));
                stage++;
            }
            case 6->{
                var gui=runtime.getGuiRuntime().getRecipesGui();
                gui.setRecipeCategory(RecipeTypes.SMELTING);
                var page=game.gui.screen();
                var rect=gui.getVisibleRecipeLayouts().getFirst().getRect();
                var window=game.getWindow();
                var button=new net.minecraft.client.input.MouseButtonInfo(MOUSE_BUTTON_LEFT,0);
                int x=rect.getX()+rect.getWidth()/2,y=rect.getY()+rect.getHeight()/2;
                game.mouseHandler.onMove(window.handle(),(double)x*window.getWidth()/page.width,(double)y*window.getHeight()/page.height,0,0);
                game.mouseHandler.handleAccumulatedMovement();
                game.mouseHandler.onButton(window.handle(),button,1);
                var move=new net.minecraft.client.input.MouseButtonEvent(x+10,y,button);
                net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents.allowMouseDrag(page).invoker().allowMouseDrag(page,move,10,0);
                check(game.gui.screen()==encoder,"Dragging the exact recipe reveals its encoder");
                var target=menu.slots.get(PhaseMenu.RESULT);
                x=(encoder.width-176)/2+target.x+8;y=(encoder.height-menu.inventoryY()-82)/2+target.y+8;
                game.mouseHandler.onMove(window.handle(),(double)x*window.getWidth()/encoder.width,(double)y*window.getHeight()/encoder.height,0,0);
                game.mouseHandler.onButton(window.handle(),button,0);
                stage++;
            }
            case 7->{
                if(!result.is(Items.BRICK))return true;
                check(menu.slots.get(PhaseMenu.GRID).getItem().is(Items.CLAY_BALL),"Dragging a whole recipe preserves its input");
                System.out.println("AFTERHOURS_JEI_ENCODER_OK crafting=furnace processing=grinder output=2 smelting=stone drag=brick ghost=true card=true");
                mark("jei-encoder-ok");encoder=null;
            }
        }
        return true;
    }
}
