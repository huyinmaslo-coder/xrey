package com.example.xray.mixin;

import com.example.xray.XrayClient;
import net.minecraft.client.render.chunk.ChunkOcclusionData;
import net.minecraft.util.math.Direction;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(ChunkOcclusionData.class)
public class ChunkOcclusionDataMixin {
    @Inject(method = "isVisibleThrough", at = @At("HEAD"), cancellable = true, require = 0)
    private void xray$visibleThrough(Direction from, Direction to, CallbackInfoReturnable<Boolean> cir) {
        if (XrayClient.active) {
            cir.setReturnValue(true);
        }
    }
}
