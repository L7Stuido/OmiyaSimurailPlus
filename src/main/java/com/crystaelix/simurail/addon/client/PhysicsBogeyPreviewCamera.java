package com.crystaelix.simurail.addon.client;

/** Camera state exposed by the bogey-preview screen mixin to UI input events. */
public interface PhysicsBogeyPreviewCamera {
	boolean simurail$cameraActive();
	boolean simurail$cameraFocused();
	boolean simurail$cameraDragging();
	void simurail$cameraFocus(boolean focused);
	void simurail$cameraBeginDrag(double x, double y);
	void simurail$cameraDrag(double x, double y);
	void simurail$cameraEndDrag();
	void simurail$cameraReset();
}
