package mod.syconn.accuratemaps.mixin;

import mod.syconn.accuratemaps.platform.fabric.FabricAccurateMaps;
import net.minecraft.network.protocol.Packet;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.maps.MapId;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(MapItemSavedData.class)
public class MapItemSavedDataMixin {

    // Vanilla calls this for everyone carrying a map, and for everyone in the dimension when it is in an item frame, locked or not.
    @Inject(method = "getUpdatePacket", at = @At("HEAD"))
    private void accuratemaps$sendRecordedData(MapId id, Player player, CallbackInfoReturnable<Packet<?>> cir) {
        if (player instanceof ServerPlayer viewer) FabricAccurateMaps.sendNews(viewer, id);
    }
}
