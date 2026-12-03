import net.minecraft.client.Minecraft;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.*;
import java.io.IOException;

final class PowerReadoutProbe {
    static void read(Minecraft game) throws IOException {
        String sheet=Component.translatable("blueprint.alaindustrial.ui.title_block").getString();
        if (!sheet.equals("ENGINEERING")) throw new IllegalStateException("Blueprint title block: "+sheet);
        var xnet=Component.translatable("message.xnet.connector.info").getString();
        var outlet=Component.translatable("trashcans.gui.energy_trash_can.value").getString();
        if (!outlet.equals("Max $number$ E/t")) throw new IllegalStateException("Trash Cans rate: "+outlet);
        var flow=Component.translatable("tooltip.alaindustrial.network_analyzer.flow",12,9).getString();
        if(!xnet.contains("Max E") || !flow.contains("12 E/t") || !flow.contains("9 E/t"))
            throw new IllegalStateException("Unconverted power readout: "+xnet+" / "+flow);
        var key=Identifier.parse("alaindustrial:guide_book/en_us.json");
        try (var book=game.getResourceManager().getResourceOrThrow(key).open()) {
            String text=new String(book.readAllBytes(),java.nio.charset.StandardCharsets.UTF_8);
            if(!text.contains("32 E/t") || text.contains("32 EU/t"))throw new IllegalStateException("Guide units");
        }
        int rate=dev.alaindustrial.client.ServerBalance.fluxweaveSolarEuPerSecond();
        var stack=BuiltInRegistries.ITEM.getValue(Identifier.parse("alaindustrial:fluxweave_solar_helmet")).getDefaultInstance();
        var lines=stack.getTooltipLines(Item.TooltipContext.of(game.level),game.player,TooltipFlag.NORMAL)
                .stream().map(Component::getString).toList();
        String expected=net.kyaulabs.hexagens.energy.EnergyText.perTick(rate)+" E/t";
        if(lines.stream().noneMatch(s->s.contains(expected)))throw new IllegalStateException("Solar tooltip: "+lines+" expected "+expected);
        System.out.println("AFTERHOURS_POWER_UNITS_OK helmet="+expected+" guide, XNet and analyzer");
    }
}
