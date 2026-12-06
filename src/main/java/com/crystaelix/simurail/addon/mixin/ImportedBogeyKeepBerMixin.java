package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.FreeBogeyRenderer;
import com.crystaelix.simurail.addon.OffsetRenderState;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import com.crystaelix.simurail.addon.AutomaticCouplerOffset;

/**
 * 导入 mesh
 * 偏移方块必须走原版 BER，Flywheel 不得跳过。 / Keep vanilla BER for imported meshes and offset blocks.
 */
@Mixin(targets = "dev.engine_room.flywheel.lib.visualization.VisualizationHelper", remap = false)
public abstract class ImportedBogeyKeepBerMixin {

	@Inject(method = "skipVanillaRender(Lnet/minecraft/world/level/block/entity/BlockEntity;)Z",
			at = @At("HEAD"), cancellable = true, require = 0)
	private static void simurail$keepImportedBer(BlockEntity be, CallbackInfoReturnable<Boolean> callback) {
		if(simurail$keepImported(be)) {
			callback.setReturnValue(false);
		}
	}

	@Inject(method = "tryAddBlockEntity(Lnet/minecraft/world/level/block/entity/BlockEntity;)Z",
			at = @At("HEAD"), cancellable = true, require = 0)
	private static void simurail$keepImportedCompiled(BlockEntity be, CallbackInfoReturnable<Boolean> callback) {
		if(simurail$keepImported(be)) {
			callback.setReturnValue(false);
		}
	}

	@Unique
	private static boolean simurail$keepImported(BlockEntity be) {
		if(be instanceof PhysicsBogeyBlockEntity bogey
				&& FreeBogeyRenderer.hasRenderableImportedModel(bogey.getBogeyData())) {
			return true;
		}
		return (be instanceof AutomaticCouplerOffset offset && offset.simurail$customHead())
				|| OffsetRenderState.hidesOriginalMesh(be);
	}
}
