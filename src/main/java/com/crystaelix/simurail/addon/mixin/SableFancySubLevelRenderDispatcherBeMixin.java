package com.crystaelix.simurail.addon.mixin;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import dev.ryanhcode.sable.mixinterface.BlockEntityRenderDispatcherExtension;
import dev.ryanhcode.sable.sublevel.ClientSubLevel;
import dev.ryanhcode.sable.sublevel.render.SubLevelRenderData;
import dev.ryanhcode.sable.sublevel.render.dispatcher.SubLevelRenderDispatcher;
import foundry.veil.api.client.render.MatrixStack;
import foundry.veil.api.client.render.VeilRenderBridge;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;
import org.joml.Vector3d;
import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Fancy 路径补画编译 section 里的方块实体。
 * Fancy path actually renders BEs from compiled sections.
 */
@Mixin(targets = "dev.ryanhcode.sable.sublevel.render.dispatcher.FancySubLevelRenderDispatcher", remap = false)
public abstract class SableFancySubLevelRenderDispatcherBeMixin {

	@Inject(method = "renderBlockEntities(Ljava/lang/Iterable;Ldev/ryanhcode/sable/sublevel/render/dispatcher/SubLevelRenderDispatcher$BlockEntityRenderer;DDDF)V",
			at = @At("HEAD"), require = 0)
	private void simurail$renderFancyBlockEntities(Iterable<ClientSubLevel> sublevels,
			SubLevelRenderDispatcher.BlockEntityRenderer blockEntityRenderer, double cameraX, double cameraY,
			double cameraZ, float partialTick, CallbackInfo callbackInfo) {
		if(blockEntityRenderer == null) {
			return;
		}
		Vector3f cameraPosition = new Vector3f();
		Vector3d chunkOffset = new Vector3d();
		Matrix4f transformation = new Matrix4f();
		Matrix4f transformationInverse = new Matrix4f();
		BlockEntityRenderDispatcherExtension dispatcher =
				(BlockEntityRenderDispatcherExtension)blockEntityRenderer.getBlockEntityRenderDispatcher();
		PoseStack matrices = new PoseStack();
		MatrixStack matrixStack = VeilRenderBridge.create(matrices);
		try {
			for(ClientSubLevel sublevel : sublevels) {
				if(sublevel == null) continue;
				SubLevelRenderData data = sublevel.getRenderData();
				if(!(data instanceof FancySubLevelRenderDataAccessor fancy)) continue;
				List<?> sections = fancy.simurail$getAllRenderSections();
				if(sections == null || sections.isEmpty()) continue;
				sublevel.renderPose().rotationPoint().negate(chunkOffset.zero());
				data.getTransformation(cameraX, cameraY, cameraZ, transformation);
				transformation.invert(transformationInverse).transformPosition(cameraPosition.zero());
				dispatcher.sable$setCameraPosition(new Vec3(
						(double)cameraPosition.x - chunkOffset.x(),
						(double)cameraPosition.y - chunkOffset.y(),
						(double)cameraPosition.z - chunkOffset.z()));
				matrixStack.clear();
				matrices.last().pose().mul(transformation);
				for(Object section : sections) {
					if(!(section instanceof FancyRenderSectionAccessor renderSection)) continue;
					Object compiled = renderSection.simurail$getCompiledSection();
					if(!(compiled instanceof FancyCompiledSectionAccessor compiledSection)) continue;
					List<BlockEntity> blockEntities = compiledSection.simurail$getRenderableBlockEntities();
					if(blockEntities == null || blockEntities.isEmpty()) continue;
					blockEntityRenderer.renderBlockEntities(blockEntities, matrices, partialTick,
							-chunkOffset.x, -chunkOffset.y, -chunkOffset.z);
				}
			}
		}
		finally {
			dispatcher.sable$setCameraPosition(null);
		}
	}
}
