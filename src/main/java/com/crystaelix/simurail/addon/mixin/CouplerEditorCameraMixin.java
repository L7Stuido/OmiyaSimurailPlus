package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.client.AutomaticCouplerOffsetScreen;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class CouplerEditorCameraMixin {
    @Shadow protected abstract void setPosition(Vec3 position);
    @Shadow protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "setup", at = @At("TAIL"), require = 1)
    private void simurail$moveEditorCamera(BlockGetter level, Entity entity, boolean detached, boolean mirrored,
            float partialTick, CallbackInfo ci) {
        if (Minecraft.getInstance().screen instanceof AutomaticCouplerOffsetScreen screen && screen.hasImportedModel()) {
            Camera camera = (Camera)(Object)this;
            setPosition(screen.previewPosition(camera));
            setRotation(screen.previewYaw(camera), screen.previewPitch(camera));
        }
    }
}
