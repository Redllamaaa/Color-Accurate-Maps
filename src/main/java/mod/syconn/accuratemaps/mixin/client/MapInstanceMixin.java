package mod.syconn.accuratemaps.mixin.client;

import mod.syconn.accuratemaps.client.ClientAccurateMaps;
import mod.syconn.accuratemaps.platform.fabric.FabricClientAccurateMaps;
import net.minecraft.client.resources.MapTextureManager;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(targets = "net.minecraft.client.resources.MapTextureManager$MapInstance")
public class MapInstanceMixin {

    @Shadow
    private boolean requiresUpload;

    @Shadow
    private MapItemSavedData data;

    @Shadow @Final
    private DynamicTexture texture;

    @Unique
    private int id;

    @Inject(at = @At("TAIL"), method = "<init>")
    private void accuratemaps$afterInit(MapTextureManager manager, int id, MapItemSavedData data, CallbackInfo ci) {
        this.id = id;
        FabricClientAccurateMaps.onMapDisplayed(id);
    }

    @Inject(at = @At("HEAD"), method = "updateTextureIfNeeded", cancellable = true)
    private void accuratemaps$updateAccurateTexture(CallbackInfo ci) {
        if (!this.requiresUpload) return;

        var additionalData = ClientAccurateMaps.getMapData(this.id);
        if (additionalData != null) {
            ClientAccurateMaps.updateTexture(this.texture, this.data, additionalData);
            this.requiresUpload = false;
            ci.cancel();
        }
    }
}
