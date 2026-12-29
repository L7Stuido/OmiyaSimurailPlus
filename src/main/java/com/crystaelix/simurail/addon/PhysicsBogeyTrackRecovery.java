package com.crystaelix.simurail.addon;

import jp.omiyalab.osp.api.PlacementRails;

public interface PhysicsBogeyTrackRecovery {
    void simurail$bindRail(PlacementRails.Contact contact);
    String simurail$railError();
    void simurail$commitRail();
	void simurail$resetAxleForLoad();
	void simurail$probeMissingTrack();
}
