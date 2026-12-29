package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.PhysicsBogeyTrackRecovery;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyAxle;
import com.crystaelix.simurail.api.track.TrackSegment;
import com.crystaelix.simurail.api.math.Frame3d;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBlockEntity;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import jp.omiyalab.osp.api.PlacementRails;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(PhysicsBogeyAxle.class)
public abstract class PhysicsBogeyAxleRecoveryMixin implements PhysicsBogeyTrackRecovery {
	@Shadow protected TrackSegment trackSegment;
	@Shadow @Final protected PhysicsBogeyBlockEntity bogey;
	@Shadow @Final protected Frame3d globalAxleFrame;
	@Unique private volatile PlacementRails.Contact omiya$contact;

	@Override
	public void simurail$bindRail(PlacementRails.Contact contact) {
		omiya$contact = contact;
		if (contact != null) trackRecheckTime = 0;
	}

	@Override
	public void simurail$commitRail() {
		var contact = omiya$contact;
		if (contact == null) throw new IllegalStateException("放车期间轴位登记丢失");
		if (!contact.keepStationaryContact(globalAxleFrame)) omiya$contact = null;
	}

	@Override
	public String simurail$railError() {
		var contact = omiya$contact;
		return contact == null ? null : contact.error((PhysicsBogeyAxle)(Object)this, trackSegment, globalAxleFrame);
	}

	@Inject(method = "updateTrack", at = @At("RETURN"), require = 1)
	private void omiya$leavePlacement(ServerSubLevel body, double step, CallbackInfo ci) {
		var contact = omiya$contact;
		if (contact != null && contact.expired(body, globalAxleFrame)) omiya$contact = null;
	}

	@Inject(method = "findTrack", at = @At("RETURN"), require = 1)
	private void omiya$lockedRoute(ServerSubLevel body, CallbackInfo ci) {
		var contact = omiya$contact;
		if (contact == null) return;
		if (contact.expired(body, globalAxleFrame)) {
			omiya$contact = null;
			return;
		}
		trackSegment = contact.select(trackSegment, globalAxleFrame, bogey);
	}

	@Shadow protected double trackRecheckTime;
	@Shadow protected double offsetTimer;
	@Shadow protected boolean yFixed;
	@Shadow protected boolean zFixed;
	@Shadow protected double yFixedTimer;
	@Shadow protected double zFixedTimer;

	@Override
	public void simurail$resetAxleForLoad() {
		// removePivot() already invalidated contacts and joints. Do not blend
		// from the default bogey's old axle position or retain its lock timers.
		offsetTimer = 0;
		yFixed = zFixed = false;
		yFixedTimer = zFixedTimer = 0;
	}

	@Override
	public void simurail$probeMissingTrack() {
		if(trackSegment == null) {
			// The next normal updateTrack() probes and updates frames/joints.
			trackRecheckTime = 0;
		}
	}
}
