package com.crystaelix.simurail.addon.mixin;

import java.util.Set;

import com.crystaelix.simurail.addon.FreeBogeyCompat;
import com.crystaelix.simurail.api.bogey.BogeySubtype;
import com.simibubi.create.content.trains.track.TrackMaterial.TrackType;

import net.minecraft.nbt.CompoundTag;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * 完全自由转向架按 extra 限制标准轨或窄轨。
 * Fully-free bogies pin standard or narrow gauge from extra NBT.
 */
@Mixin(BogeySubtype.class)
public abstract class BogeySubtypeFreeGaugeMixin {

	@Shadow
	public abstract CompoundTag extra();

	@Inject(method = "trackTypes", at = @At("HEAD"), cancellable = true, require = 0)
	private void simurail$animatedGauge(CallbackInfoReturnable<Set<TrackType>> callback) {
		Set<TrackType> types = FreeBogeyCompat.trackTypes(extra());
		if(types != null) {
			callback.setReturnValue(types);
		}
	}

	@Inject(method = "axleCount", at = @At("HEAD"), cancellable = true, require = 0)
	private void simurail$freeAxleCount(CallbackInfoReturnable<Integer> callback) {
		CompoundTag extra = extra();
		if(FreeBogeyCompat.isFree(extra)) {
			callback.setReturnValue(FreeBogeyCompat.axleCount(extra));
		}
	}

	@Inject(method = "axlePositions", at = @At("HEAD"), cancellable = true, require = 0)
	private void simurail$freeAxlePositions(CallbackInfoReturnable<double[]> callback) {
		CompoundTag extra = extra();
		if(FreeBogeyCompat.isFree(extra)) {
			callback.setReturnValue(FreeBogeyCompat.axlePositions(extra));
		}
	}
}
