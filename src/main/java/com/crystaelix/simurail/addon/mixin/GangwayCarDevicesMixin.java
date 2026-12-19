package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.client.GangwayAssembly;
import java.io.IOException;
import java.util.List;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.*;

@Pseudo
@Mixin(targets = "jp.omiyalab.trainlighting.assembly.CarDevices", remap = false)
public abstract class GangwayCarDevicesMixin {
    @Inject(method = "coupler", at = @At("TAIL"))
    private void osp$install(@Coerce Object device, List<?> bogeys, CallbackInfo ci) throws IOException {
        var part = (GangwayAssembly.Part) device;
        var settings = part.osp$getGangway();
        if (settings != null) settings.install(part, (GangwayAssembly.Blueprint) GangwayAssembly.field(this, "car"));
    }
}
