package com.crystaelix.simurail.addon.mixin;

import com.crystaelix.simurail.addon.PhysicsBogeyTrackRecovery;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyAxle;
import com.crystaelix.simurail.api.track.TrackSegment;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;

@Mixin(PhysicsBogeyAxle.class)
public abstract class PhysicsBogeyAxleRecoveryMixin implements PhysicsBogeyTrackRecovery {
	@Shadow protected TrackSegment trackSegment;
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
