package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.PantographAppearance;
import com.crystaelix.simurail.addon.PantographModelTransform;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import net.minecraft.nbt.CompoundTag;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "com.george_vi.electroenergetics.content.railway_electrification.pantograph.PantographBlockEntity", remap = false)
public abstract class CeePantographAppearanceMixin extends SmartBlockEntity implements PantographAppearance {
    protected CeePantographAppearanceMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Unique private PantographModelTransform simurail$transform = PantographModelTransform.IDENTITY;

    @Unique private String simurail$modelId = "";

    public String simurail$modelId() { return simurail$modelId; }
    public void simurail$setModelId(String id) {
        if (!id.equals(simurail$modelId)) invalidateRenderBoundingBox();
        simurail$modelId = id;
    }

    public PantographModelTransform simurail$modelTransform() { return simurail$transform; }

    public void simurail$setModelTransform(PantographModelTransform transform) {
        if (!transform.equals(simurail$transform)) invalidateRenderBoundingBox();
        simurail$transform = transform;
    }

    @Inject(method = "createRenderBoundingBox", at = @At("RETURN"), cancellable = true, require = 1)
    private void simurail$extendRenderBounds(CallbackInfoReturnable<AABB> cir) {
        if (simurail$modelId.isEmpty()) return;
        var offset = simurail$transform.offset();
        double horizontal = Math.max(Math.abs(offset.x()), Math.abs(offset.z())) / 16.0;
        cir.setReturnValue(cir.getReturnValue().inflate(horizontal, Math.abs(offset.y()) / 16.0, horizontal));
    }

    @Inject(method = "read", at = @At("TAIL"), require = 1)
    private void simurail$read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        simurail$setModelId(PantographAppearance.read(tag));
        simurail$setModelTransform(PantographModelTransform.read(tag));
        if (!simurail$modelId.isEmpty() && net.neoforged.fml.loading.FMLEnvironment.dist.isClient()) {
            com.crystaelix.simurail.addon.client.bbmodel.BbModelClientSync.trackBow(this);
        }
    }

    @Inject(method = "write", at = @At("TAIL"), require = 1)
    private void simurail$write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket, CallbackInfo ci) {
        simurail$transform.write(tag);
        if (!simurail$modelId.isEmpty()) tag.putString(MODEL_TAG, simurail$modelId);
    }
}
