package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.client.CouplerHeadModels;
import com.crystaelix.simurail.api.coupler.CouplerType;
import com.crystaelix.simurail.content.automatic_coupler.copycat.*;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

@Mixin(CopycatAutomaticCouplerRenderer.class)
public abstract class CopycatKnuckleRendererMixin {
    @Redirect(method="renderSafe(Lcom/crystaelix/simurail/content/automatic_coupler/copycat/CopycatAutomaticCouplerBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",at=@At(value="FIELD",target="Lcom/crystaelix/simurail/content/automatic_coupler/copycat/CopycatAutomaticCouplerBlockEntity;type:Lcom/crystaelix/simurail/api/coupler/CouplerType;"),require=1)
    private CouplerType simurail$jawModel(CopycatAutomaticCouplerBlockEntity be) {
        return CouplerHeadModels.copycatType(be);
    }
}
