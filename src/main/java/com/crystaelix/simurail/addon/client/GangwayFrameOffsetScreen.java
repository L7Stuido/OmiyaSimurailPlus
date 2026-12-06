package com.crystaelix.simurail.addon.client;

import java.util.Locale;

import com.crystaelix.simurail.addon.GangwayFrameOffset;
import com.crystaelix.simurail.addon.GangwayFrameOffsetUtil;
import com.crystaelix.simurail.addon.network.GangwayFrameOffsetPacket;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockEntity;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameBlockShape;
import com.crystaelix.simurail.content.gangway_frame.GangwayFrameOptionsPacket;
import com.crystaelix.simurail.gui.SLabel;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.widget.IconButton;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import com.simibubi.create.foundation.gui.widget.SelectionScrollInput;

import foundry.veil.api.network.VeilPacketManager;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * 风挡 XYZ 偏移编辑界面。
 * Gangway XYZ offset editor.
 */
public final class GangwayFrameOffsetScreen extends OffsetEditorScreen {

	private static final int WINDOW_WIDTH = 220;
	private static final int WINDOW_HEIGHT = 175;
	private static final int MIN_OFFSET_STATE = (int)-Math.round(GangwayFrameOffset.MAX_OFFSET * 16);
	private static final int MAX_OFFSET_STATE = (int)Math.round(GangwayFrameOffset.MAX_OFFSET * 16) + 1;

	private final net.minecraft.resources.ResourceKey<net.minecraft.world.level.Level> dimension;
	private GangwayFrameBlockShape shape;
	private float restLength;

	public GangwayFrameOffsetScreen(BlockPos pos, GangwayFrameBlockEntity frame) {
		super(Component.translatable("simurail_brake_weakener.gui.gangway_offset"), pos);
		dimension = frame.getLevel().dimension();
		shape = frame.getGangwayShape();
		restLength = frame.restLength;
		if(frame instanceof GangwayFrameOffset offset) {
			this.offset[0] = offset.simurail$getGangwayOffsetX();
			this.offset[1] = offset.simurail$getGangwayOffsetY();
			this.offset[2] = offset.simurail$getGangwayOffsetZ();
		}
	}

	@Override
	protected void init() {
		setWindowSize(WINDOW_WIDTH, WINDOW_HEIGHT);
		super.init();
		guiLeft = 6;
		int x = guiLeft;
		int y = guiTop;

		SLabel shapeLabel = label(x + 60, y + 24);
		SelectionScrollInput shapeInput = new SelectionScrollInput(x + 60, y + 24, 130, 18);
		shapeInput.forOptions(GangwayFrameBlockShape.NORMAL.stream().map(GangwayFrameBlockShape::getDisplayName).toList());
		shapeInput.titled(Component.translatable("gui.simurail.gangway_frame.shape"));
		shapeInput.writingTo(shapeLabel);
		shapeInput.setState(Math.max(0, GangwayFrameBlockShape.NORMAL.stream().toList().indexOf(shape)));
		shapeInput.calling(i -> shape = GangwayFrameBlockShape.NORMAL.stream().toList().get(Math.clamp(i, 0,
				GangwayFrameBlockShape.NORMAL.size() - 1)));
		addRenderableWidget(shapeInput);
		addRenderableWidget(shapeLabel);

		SLabel restLabel = label(x + 60, y + 46);
		ScrollInput restInput = new ScrollInput(x + 60, y + 46, 130, 18);
		restInput.withRange(0, 15);
		restInput.withShiftStep(4);
		restInput.titled(Component.translatable("gui.simurail.gangway_frame.rest_length"));
		restInput.format(i -> Component.literal(String.valueOf(i * 0.0625 + 0.125)));
		restInput.writingTo(restLabel);
		restInput.setState((int)(restLength * 16));
		restInput.calling(i -> restLength = i * 0.0625F);
		addRenderableWidget(restInput);
		addRenderableWidget(restLabel);

		addAxisInput(x + 60, y + 72, "simurail_brake_weakener.gui.gangway_offset.x", 0);
		addAxisInput(x + 60, y + 94, "simurail_brake_weakener.gui.gangway_offset.y", 1);
		addAxisInput(x + 60, y + 116, "simurail_brake_weakener.gui.gangway_offset.z", 2);

		IconButton confirm = new IconButton(x + 184, y + 143, AllIcons.I_CONFIRM);
		confirm.setToolTip(Component.translatable("create.action.confirm"));
		confirm.withCallback(this::confirm);
		addRenderableWidget(confirm);
	}

	private SLabel label(int x, int y) {
		SLabel label = new SLabel(x, y, 130, 18);
		label.withMargin(5);
		label.withShadow();
		return label;
	}

	private void addAxisInput(int x, int y, String title, int axis) {
		SLabel label = label(x, y);
		ScrollInput input = new ScrollInput(x, y, 130, 18);
		input.withRange(MIN_OFFSET_STATE, MAX_OFFSET_STATE);
		input.withShiftStep(8);
		input.titled(Component.translatable(title));
		input.format(value -> Component.literal(String.format(Locale.ROOT, "%.4f", value * 0.0625D)));
		input.writingTo(label);
		input.setState(toOffsetState(offset[axis]));
		axes[axis] = input;
		input.calling(value -> change(axis, value * 0.0625D));
		addRenderableWidget(input);
		addRenderableWidget(label);
	}

	@Override
	protected void renderWindow(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		graphics.fill(guiLeft, guiTop, guiLeft + WINDOW_WIDTH, guiTop + WINDOW_HEIGHT, 0xEE1B1B1B);
		graphics.fill(guiLeft, guiTop, guiLeft + WINDOW_WIDTH, guiTop + 2, 0xFF8F8F8F);
		graphics.fill(guiLeft, guiTop + WINDOW_HEIGHT - 2, guiLeft + WINDOW_WIDTH, guiTop + WINDOW_HEIGHT, 0xFF4A4A4A);
		graphics.fill(guiLeft, guiTop, guiLeft + 2, guiTop + WINDOW_HEIGHT, 0xFF8F8F8F);
		graphics.fill(guiLeft + WINDOW_WIDTH - 2, guiTop, guiLeft + WINDOW_WIDTH, guiTop + WINDOW_HEIGHT, 0xFF4A4A4A);
		for(int i = 0; i < 3; i++) graphics.drawString(font, "XYZ".substring(i,i+1), guiLeft+16, guiTop+77+22*i, 0xffeeeeee);
		graphics.drawString(font, title, guiLeft + 14, guiTop + 8, 0xFFF3F3F3, false);
	}

	private void confirm() {
		if(minecraft.level == null || minecraft.level.dimension() != dimension) { finish(); return; }
		if(minecraft.level.getBlockEntity(pos) instanceof GangwayFrameBlockEntity frame) {
			frame.restLength = restLength;
			if(frame instanceof GangwayFrameOffset) {
				GangwayFrameOffsetUtil.setOffset(frame, minecraft.level, this.offset[0], this.offset[1], this.offset[2]);
			}
		}
		VeilPacketManager.server().sendPacket(new GangwayFrameOptionsPacket(dimension, pos, shape, restLength));
		VeilPacketManager.server().sendPacket(new GangwayFrameOffsetPacket(pos, this.offset[0], this.offset[1], this.offset[2]));
		finish();
	}

	private static int toOffsetState(double value) {
		return Math.clamp((int)Math.round(GangwayFrameOffset.clamp(value) * 16), MIN_OFFSET_STATE, MAX_OFFSET_STATE - 1);
	}
}
