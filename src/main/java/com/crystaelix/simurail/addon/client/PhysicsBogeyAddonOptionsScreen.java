package com.crystaelix.simurail.addon.client;

import java.util.List;
import java.util.function.IntConsumer;
import com.crystaelix.simurail.addon.PhysicsBogeyInertia;
import com.crystaelix.simurail.addon.PhysicsBogeyRailJoint;
import com.crystaelix.simurail.addon.PhysicsBogeyVerticalSuspension;
import com.crystaelix.simurail.addon.SimurailBrakeWeakener;
import com.crystaelix.simurail.addon.network.InertiaSizePacket;
import com.crystaelix.simurail.addon.network.RailJointSettingsPacket;
import com.crystaelix.simurail.addon.network.VerticalSuspensionStrengthPacket;
import com.crystaelix.simurail.content.bogey.PhysicsBogeyBaseScreen;
import com.crystaelix.simurail.gui.SLabel;
import com.simibubi.create.foundation.gui.AllIcons;
import com.simibubi.create.foundation.gui.widget.IconButton;
import com.simibubi.create.foundation.gui.widget.ScrollInput;
import com.simibubi.create.foundation.gui.widget.SelectionScrollInput;
import foundry.veil.api.network.VeilPacketManager;
import com.crystaelix.simurail.addon.mixin.PhysicsBogeyMenuAccessor;
import com.crystaelix.simurail.compat.imm_ptl.ClientLevels;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/** Shares the open menu and retains the parent's unsent native options. */
public final class PhysicsBogeyAddonOptionsScreen extends PhysicsBogeyBaseScreen {
	private static final int WINDOW_WIDTH = 295;
	private static final int WINDOW_HEIGHT = 161;
	private static final int INPUT_X = 171;
	private static final int INPUT_WIDTH = 109;
	private static final int FIRST_ROW = 26;
	private static final int ROW_SPACING = 26;
	private static final String KEY = "simurail_brake_weakener.gui.";
	private static final ResourceLocation BACKGROUND = SimurailBrakeWeakener.id(
			"textures/gui/physics_bogey_addon_options.png");
	private final PhysicsBogeyBaseScreen parent;
	private final BlockPos pos;
	private int inertia = PhysicsBogeyInertia.DEFAULT_SIZE;
	private int suspension = PhysicsBogeyVerticalSuspension.DEFAULT_STRENGTH;
	private int mode = PhysicsBogeyRailJoint.DEFAULT_MODE;
	private int sway = PhysicsBogeyRailJoint.DEFAULT_SWAY;

	public PhysicsBogeyAddonOptionsScreen(PhysicsBogeyBaseScreen parent) {
		super(parent.getMenu(), Component.translatable(KEY + "addon_options"));
		this.parent = parent;
		var menu = (PhysicsBogeyMenuAccessor)parent.getMenu();
		this.pos = menu.simurail$getPos().immutable();
		var level = ClientLevels.getLevel(menu.simurail$getDimension());
		if(level != null) {
			var bogey = level.getBlockEntity(pos);
			if(bogey instanceof PhysicsBogeyInertia value) inertia = value.simurail$getInertiaSize();
			if(bogey instanceof PhysicsBogeyVerticalSuspension value) suspension = value.simurail$getVerticalSuspensionStrength();
			if(bogey instanceof PhysicsBogeyRailJoint value) {
				mode = value.simurail$getRailJointMode();
				sway = value.simurail$getJointSwayStrength();
			}
		}
	}

	@Override
	protected void init() {
		setWindowSize(WINDOW_WIDTH, WINDOW_HEIGHT);
		super.init();
		ScrollInput inertiaInput = addInput(FIRST_ROW, "inertia_size", inertia, PhysicsBogeyInertia.MIN_SIZE,
				PhysicsBogeyInertia.MAX_SIZE, 25, value -> {
					if(inertia == value) return;
					inertia = value;
					VeilPacketManager.server().sendPacket(new InertiaSizePacket(pos, value));
				});
		inertiaInput.addHint(Component.translatable(KEY + "inertia_box_only"));
		addInput(FIRST_ROW + ROW_SPACING, "suspension_strength", suspension, PhysicsBogeyVerticalSuspension.MIN_STRENGTH,
				PhysicsBogeyVerticalSuspension.MAX_STRENGTH, 5, value -> {
					if(suspension == value) return;
					suspension = value;
					VeilPacketManager.server().sendPacket(new VerticalSuspensionStrengthPacket(pos, value));
				});
		int jointY = FIRST_ROW + ROW_SPACING * 2;
		SLabel label = label(jointY);
		SelectionScrollInput joint = new SelectionScrollInput(guiLeft + INPUT_X, guiTop + jointY, INPUT_WIDTH, 18);
		joint.forOptions(List.of(Component.translatable(KEY + "rail_joint.off"),
				Component.translatable(KEY + "rail_joint.seamed"),
				Component.translatable(KEY + "rail_joint.seamless")));
		joint.titled(Component.translatable(KEY + "rail_joint"));
		joint.writingTo(label);
		joint.setState(mode);
		joint.calling(value -> {
			if(mode == value) return;
			mode = PhysicsBogeyRailJoint.clampMode(value);
			sendJointSettings();
		});
		addRenderableWidget(joint);
		addRenderableWidget(label);
		addInput(FIRST_ROW + ROW_SPACING * 3, "joint_sway", sway, PhysicsBogeyRailJoint.MIN_SWAY,
				PhysicsBogeyRailJoint.MAX_SWAY, 25, value -> {
					if(sway == value) return;
					sway = value;
					sendJointSettings();
				});
		String[] keys = {"inertia_size", "suspension_strength", "rail_joint", "joint_sway"};
		for(int i = 0; i < keys.length; i++) {
			SLabel name = new SLabel(guiLeft + 31, guiTop + FIRST_ROW + i * ROW_SPACING, 132, 18);
			name.text = Component.translatable(KEY + keys[i]);
			name.withShadow();
			name.withOverflowTooltip();
			if(i == 0) {
				name.withTooltip(List.of(Component.translatable(KEY + "inertia_size").withColor(0x5391E1),
						Component.translatable(KEY + "inertia_box_only").withColor(0x96B7E0)));
			}
			addRenderableWidget(name);
		}
		IconButton back = new IconButton(guiLeft + 262, guiTop + 137, AllIcons.I_CONFIRM);
		back.setToolTip(Component.translatable(KEY + "back_to_bogey"));
		back.withCallback(this::onClose);
		addRenderableWidget(back);
	}

	private SLabel label(int y) {
		SLabel label = new SLabel(guiLeft + INPUT_X, guiTop + y, INPUT_WIDTH, 18);
		label.withMargin(5);
		label.withShadow();
		return label;
	}

	private ScrollInput addInput(int y, String key, int initial, int min, int max, int step, IntConsumer setter) {
		SLabel label = label(y);
		ScrollInput input = new ScrollInput(guiLeft + INPUT_X, guiTop + y, INPUT_WIDTH, 18);
		input.withRange(min, max + 1);
		input.withShiftStep(step);
		input.titled(Component.translatable(KEY + key));
		input.format(value -> Component.translatable(KEY + key + ".value", value));
		input.writingTo(label);
		input.setState(initial);
		input.calling(setter::accept);
		addRenderableWidget(input);
		addRenderableWidget(label);
		return input;
	}

	private void sendJointSettings() {
		VeilPacketManager.server().sendPacket(new RailJointSettingsPacket(pos, mode, 0, sway));
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	@Override
	protected void renderWindow(GuiGraphics graphics, int mouseX, int mouseY, float partialTicks) {
		graphics.blit(BACKGROUND, guiLeft, guiTop, 0, 0, WINDOW_WIDTH, WINDOW_HEIGHT, 512, 256);
		graphics.drawString(font, title, guiLeft + (WINDOW_WIDTH - 8 - font.width(title)) / 2,
				guiTop + 4, 0x592424, false);
		SLabel.drawScrollingString(graphics, font, Component.translatable(KEY + "back_to_bogey"),
				SLabel.Alignment.RIGHT, guiLeft + 14, guiLeft + 254, guiTop + 142, 0x555555, false);
	}
}
