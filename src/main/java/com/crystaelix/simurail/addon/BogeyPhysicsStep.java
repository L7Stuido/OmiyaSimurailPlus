package com.crystaelix.simurail.addon;

import org.joml.Vector3dc;

/** Read-only body properties shared by the bogeys in one Sable actor pass. */
public interface BogeyPhysicsStep {
	double simurail$bodyMass();
	Vector3dc simurail$bodyGravity();
}
