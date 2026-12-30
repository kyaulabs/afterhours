package net.kyaulabs.hexagens.client;

import java.util.*;
import java.util.stream.Stream;
import java.util.function.Consumer;
import static com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT;
import mezz.jei.api.IModPlugin;
import mezz.jei.api.gui.handlers.IGhostIngredientHandler;
import mezz.jei.api.gui.handlers.IGuiContainerHandler;
import mezz.jei.api.gui.ingredient.IRecipeSlotsView;
import mezz.jei.api.ingredients.ITypedIngredient;
import mezz.jei.api.recipe.*;
import mezz.jei.api.recipe.category.IRecipeCategory;
import mezz.jei.api.recipe.transfer.*;
import mezz.jei.api.registration.IGuiHandlerRegistration;
import mezz.jei.api.registration.IRecipeTransferRegistration;
import mezz.jei.api.runtime.IJeiRuntime;
import mezz.jei.api.runtime.IRecipesGui;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.kyaulabs.hexagens.Hexagens;
import net.kyaulabs.hexagens.PhaseHardware;
import net.kyaulabs.hexagens.PhaseMenu;
import net.minecraft.client.renderer.Rect2i;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingRecipe;
import net.minecraft.world.item.crafting.RecipeHolder;

public final class PhaseJeiPlugin implements IModPlugin {
    static {
        ScreenEvents.AFTER_INIT.register((game,screen,width,height)->{
            if(!(screen instanceof IRecipesGui recipes))return;
            var clicks=ScreenMouseEvents.allowMouseClick(screen);
            var encoderPhase=Hexagens.id("encoder_recipe_click");
            clicks.addPhaseOrdering(encoderPhase,net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
            class Drag { Draft recipe; double x,y; }
            var drag=new Drag();
            clicks.register(encoderPhase,(s,click)->{
                drag.recipe=null;
                if(click.button()!=MOUSE_BUTTON_LEFT || click.hasControlDown() || click.hasAltDown()
                        || !(recipes.getParentScreen().orElse(null) instanceof PhaseScreen encoder)
                        || encoder.getMenu().kind!=PhaseHardware.Kind.ENCODER || game.player==null
                        || game.player.containerMenu!=encoder.getMenu())return true;
                for(var layout:recipes.getVisibleRecipeLayouts()){
                    if(!layout.getRect().contains((int)click.x(),(int)click.y()))continue;
                    var selected=draft(layout.getRecipe(),layout.getRecipeSlotsView());
                    if(selected.isEmpty())break;
                    if(!click.hasShiftDown()){
                        drag.recipe=selected.get();drag.x=click.x();drag.y=click.y();
                        return true;
                    }
                    selected.get().send(encoder.getMenu());
                    game.gui.setScreen(encoder);
                    return false;
                }
                return true;
            });
            var drags=ScreenMouseEvents.allowMouseDrag(screen);
            drags.addPhaseOrdering(encoderPhase,net.fabricmc.fabric.api.event.Event.DEFAULT_PHASE);
            drags.register(encoderPhase,(s,click,dx,dy)->{
                if(click.button()!=MOUSE_BUTTON_LEFT || drag.recipe==null || Math.hypot(click.x()-drag.x,click.y()-drag.y)<5
                        || !(recipes.getParentScreen().orElse(null) instanceof PhaseScreen encoder)
                        || game.player==null || game.player.containerMenu!=encoder.getMenu())return true;
                var recipe=drag.recipe;drag.recipe=null;
                game.gui.setScreen(encoder);
                encoder.beginRecipeDrop(recipe.samples().get(9),()->recipe.send(encoder.getMenu()));
                return false;
            });
            ScreenMouseEvents.beforeMouseRelease(screen).register((s,click)->drag.recipe=null);
        });
    }
    private IJeiRuntime runtime;
    @Override public Identifier getPluginUid(){return Hexagens.id("phase_orders");}
    @Override public void onRuntimeAvailable(IJeiRuntime value){runtime=value;}
    @Override public void onRuntimeUnavailable(){runtime=null;}

    private record Draft(boolean crafting,List<ItemStack> samples){
        void send(PhaseMenu editor){
            int target=crafting?PhaseMenu.EncoderEdit.CRAFTING:PhaseMenu.EncoderEdit.PROCESSING;
            ClientPlayNetworking.send(new PhaseMenu.EncoderEdit(editor.containerId,target,samples));
        }
    }
    private static Optional<Draft> draft(Object recipe,IRecipeSlotsView layout){
        var inputs=layout.getSlotViews(RecipeIngredientRole.INPUT);
        var outputs=layout.getSlotViews(RecipeIngredientRole.OUTPUT).stream().filter(s->!s.isEmpty()).toList();
        if(outputs.size()!=1 || inputs.size()>9)return Optional.empty();
        var output=outputs.getFirst().getDisplayedItemStack();
        if(output.isEmpty())return Optional.empty();
        boolean crafting=recipe instanceof CraftingRecipe || recipe instanceof RecipeHolder<?> h && h.value() instanceof CraftingRecipe;
        var namespace=BuiltInRegistries.ITEM.getKey(output.get().getItem()).getNamespace();
        var samples=new ArrayList<ItemStack>(Collections.nCopies(9,ItemStack.EMPTY));
        for(int i=0;i<inputs.size();i++){
            var slot=inputs.get(i);
            if(slot.isEmpty())continue;
            // JEI cycles tag entries. A full ring of BetterEnd stone, for example,
            // makes its own furnace even when previewing the vanilla recipe.
            // Use recipe order within the output's namespace, then tag order.
            var item=crafting ? slot.getItemStacks().filter(s->!s.isEmpty()).sequential()
                    .min(Comparator.comparing(s->!BuiltInRegistries.ITEM.getKey(s.getItem()).getNamespace().equals(namespace)))
                    : slot.getDisplayedItemStack();
            if(item.isEmpty())return Optional.empty();
            samples.set(i,crafting?item.get().copyWithCount(1):item.get().copy());
        }
        if(samples.stream().allMatch(ItemStack::isEmpty))return Optional.empty();
        samples.add(output.get().copy());
        return Optional.of(new Draft(crafting,samples));
    }
    @Override public void registerRecipeTransferHandlers(IRecipeTransferRegistration registration){
        var errors=registration.getTransferHelper();
        registration.addUniversalRecipeTransferHandler(new IUniversalRecipeTransferHandler<PhaseMenu>(){
            @Override public Class<? extends PhaseMenu> getContainerClass(){return PhaseMenu.class;}
            @Override public Optional<MenuType<PhaseMenu>> getMenuType(){return Optional.empty();}
            @Override public IRecipeTransferError transferRecipe(PhaseMenu menu,Object recipe,IRecipeSlotsView slots,
                    Player player,boolean maxTransfer,boolean doTransfer){
                if(menu.kind!=PhaseHardware.Kind.ENCODER)return errors.createInternalError();
                var result=draft(recipe,slots);
                if(result.isEmpty())return errors.createUserErrorWithTooltip(Component.literal("A pattern needs up to nine item inputs and one item output."));
                if(doTransfer)result.get().send(menu);
                return null;
            }
        });
    }
    private <R> Stream<Draft> matching(IRecipeCategory<R> category,IFocusGroup focus,ItemStack output){
        var manager=runtime.getRecipeManager();
        return manager.createRecipeLookup(category.getRecipeType()).limitFocus(focus.getAllFocuses()).get()
                .flatMap(r->manager.createRecipeLayoutDrawable(category,r,focus).stream())
                .flatMap(layout->draft(layout.getRecipe(),layout.getRecipeSlotsView()).stream())
                .filter(d->ItemStack.isSameItemSameComponents(d.samples().get(9),output));
    }
    private void loadOutput(PhaseMenu menu,ITypedIngredient<?> ingredient){
        var factory=runtime.getJeiHelpers().getFocusFactory();
        var focus=factory.createFocus(RecipeIngredientRole.OUTPUT,ingredient);
        var group=factory.createFocusGroup(List.of(focus));
        var matches=runtime.getRecipeManager().createRecipeCategoryLookup().limitFocus(List.of(focus)).get()
                .flatMap(category->matching(category,group,ingredient.getItemStack().orElseThrow())).limit(2).toList();
        if(matches.size()==1)matches.getFirst().send(menu);
        else runtime.getGuiRuntime().getRecipesGui().show(focus);
    }
    private static <I> IGhostIngredientHandler.Target<I> target(Rect2i area,Consumer<I> accept){
        return new IGhostIngredientHandler.Target<>(){
            @Override public Rect2i getArea(){return area;}
            @Override public void accept(I value){accept.accept(value);}
        };
    }

    @Override public void registerGuiHandlers(IGuiHandlerRegistration registration){
        registration.addGhostIngredientHandler(PhaseScreen.class,new IGhostIngredientHandler<PhaseScreen>(){
            @Override public <I> List<Target<I>> getTargetsTyped(PhaseScreen screen,ITypedIngredient<I> ingredient,boolean start){
                var menu=screen.getMenu();
                var item=ingredient.getItemStack();
                if(runtime==null || menu.kind!=PhaseHardware.Kind.ENCODER || item.isEmpty())return List.of();
                var targets=new ArrayList<Target<I>>();
                for(int i=0;i<9;i++){
                    int index=i;
                    targets.add(target(screen.encoderSlotArea(PhaseMenu.GRID+i),v->ClientPlayNetworking.send(
                            new PhaseMenu.EncoderEdit(menu.containerId,index,List.of(item.get().copy())))));
                }
                targets.add(target(screen.encoderSlotArea(PhaseMenu.RESULT),v->loadOutput(menu,ingredient)));
                return targets;
            }
            @Override public <I> boolean quickMove(PhaseScreen screen,ITypedIngredient<I> ingredient){
                if(runtime==null || screen.getMenu().kind!=PhaseHardware.Kind.ENCODER || ingredient.getItemStack().isEmpty())return false;
                loadOutput(screen.getMenu(),ingredient);return true;
            }
            @Override public void onComplete(){}
        });
        registration.addGuiContainerHandler(PhaseScreen.class,new IGuiContainerHandler<PhaseScreen>(){
            @Override public List<Rect2i> getGuiExtraAreas(PhaseScreen screen){
                var area=screen.orderArea();
                return area==null?List.of():List.of(area);
            }
        });
    }
}
