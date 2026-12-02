package net.kyaulabs.hexagens.mixin;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.Set;
import com.google.gson.*;
import net.kyaulabs.hexagens.energy.EnergyText;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.PackResources;
import net.minecraft.server.packs.resources.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(FallbackResourceManager.class)
abstract class EnergyManualMixin {
    @Inject(method="createResource",at=@At("RETURN"),cancellable=true)
    private static void energyBook(PackResources pack,Identifier id,IoSupplier<InputStream> data,
                IoSupplier<ResourceMetadata> meta,CallbackInfoReturnable<Resource> result) {
        String path=id.getPath();
        if (!path.endsWith(".json") || !(id.getNamespace().equals("alaindustrial") && path.startsWith("guide_book/")
                || id.getNamespace().equals("rftoolsbase") && path.startsWith("patchouli_books/manual/"))) return;
        var original=result.getReturnValue();
        result.setReturnValue(new Resource(pack,()->{
            try (var reader=original.openAsReader()) {
                var book=JsonParser.parseReader(reader);
                normalizePages(book);
                return new ByteArrayInputStream(book.toString().getBytes(StandardCharsets.UTF_8));
            }
        },original::metadata));
    }
    @Unique private static void normalizePages(JsonElement element) {
        if (element.isJsonArray()) {element.getAsJsonArray().forEach(EnergyManualMixin::normalizePages);return;}
        if (!element.isJsonObject()) return;
        for (var entry:element.getAsJsonObject().entrySet()) {
            var value=entry.getValue();
            if (value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
                    && Set.of("text","title","name","description").contains(entry.getKey()))
                entry.setValue(new JsonPrimitive(EnergyText.normalize(value.getAsString())));
            else if (entry.getKey().equals("lines") && value.isJsonArray()) {
                var lines=value.getAsJsonArray();
                for(int i=0;i<lines.size();i++)
                    if(lines.get(i).isJsonPrimitive() && lines.get(i).getAsJsonPrimitive().isString())
                        lines.set(i,new JsonPrimitive(EnergyText.normalize(lines.get(i).getAsString())));
            } else normalizePages(value);
        }
    }
}
