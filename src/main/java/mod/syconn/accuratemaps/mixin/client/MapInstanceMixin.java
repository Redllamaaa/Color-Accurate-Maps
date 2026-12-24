package mod.syconn.accuratemaps.mixin.client;

import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.platform.NativeImage;
import mod.syconn.accuratemaps.client.ClientAccurateMaps;
import mod.syconn.accuratemaps.platform.fabric.FabricClientAccurateMaps;
import net.minecraft.client.resources.MapTextureManager;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.resources.MapTextureManager$MapInstance")
public class MapInstanceMixin {

    @Shadow
    private MapItemSavedData data;

    @Unique
    private int id;

    @Inject(at = @At("TAIL"), method = "<init>")
    private void accuratemaps$afterInit(MapTextureManager manager, int id, MapItemSavedData data, CallbackInfo ci) {
        this.id = id;
        FabricClientAccurateMaps.onMapDisplayed(id);
    }

    // Vanilla still draws and uploads the map itself, so other mods' hooks on that keep running; this only recolors the finished image.
    @Inject(method = "updateTextureIfNeeded", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/platform/NativeImage;writeToGpuTexture(Lcom/mojang/renderpearl/api/commands/CommandEncoder;Lcom/mojang/renderpearl/api/textures/GpuTexture;)V"))
    private void accuratemaps$recolor(CallbackInfo ci, @Local NativeImage pixels) {
        var additionalData = ClientAccurateMaps.getMapData(this.id);
        if (additionalData != null) ClientAccurateMaps.recolor(pixels, this.data, additionalData);
    }
}
