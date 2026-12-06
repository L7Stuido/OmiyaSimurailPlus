package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.OffsetRenderState;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.contraptions.actors.seat.SeatBlock;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.*;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(ModelBlockRenderer.class)
public class VanillaSeatMeshMixin {
    @Inject(method="tesselateBlock(Lnet/minecraft/world/level/BlockAndTintGetter;Lnet/minecraft/client/resources/model/BakedModel;Lnet/minecraft/world/level/block/state/BlockState;Lnet/minecraft/core/BlockPos;Lcom/mojang/blaze3d/vertex/PoseStack;Lcom/mojang/blaze3d/vertex/VertexConsumer;ZLnet/minecraft/util/RandomSource;JILnet/neoforged/neoforge/client/model/data/ModelData;Lnet/minecraft/client/renderer/RenderType;)V",
            at=@At("HEAD"), cancellable=true, require=1)
    private void simurail$hideOriginalSeat(BlockAndTintGetter level, BakedModel model, BlockState state, BlockPos pos,
            PoseStack pose, VertexConsumer consumer, boolean cull, RandomSource random, long seed, int overlay,
            ModelData data, RenderType renderType, CallbackInfo ci) {
        if (state.getBlock() instanceof SeatBlock && OffsetRenderState.hidesOriginalMesh(state,pos,level)) ci.cancel();
    }
}
