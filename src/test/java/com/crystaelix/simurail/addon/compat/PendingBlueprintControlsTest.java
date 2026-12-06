package com.crystaelix.simurail.addon.compat;
import static org.junit.jupiter.api.Assertions.*;
import java.util.concurrent.atomic.AtomicInteger;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
final class PendingBlueprintControlsTest {
    private CompoundTag input() {
        CompoundTag tag = new CompoundTag(), commands = new CompoundTag();
        commands.putFloat("brake_strength", .6f); tag.put("computer_overrides", commands);
        tag.putBoolean(BlueprintLinkNbt.PENDING_CONTROL, true); return tag;
    }
    @Test void pendingCommandSurvivesSaveReloadAndOnlyAppliesOnceAfterAttachment() {
        var controls = new PendingBlueprintControls(); assertTrue(controls.read(input()));
        assertFalse(controls.restore(false, false, tag -> fail("not attached")));
        CompoundTag saved = new CompoundTag(); controls.write(saved);
        controls = new PendingBlueprintControls(); assertTrue(controls.read(saved));
        AtomicInteger calls = new AtomicInteger();
        assertTrue(controls.restore(true, false, tag -> { assertEquals(.6f, tag.getFloat("brake_strength")); calls.incrementAndGet(); }));
        assertFalse(controls.restore(true, false, tag -> calls.incrementAndGet())); assertEquals(1, calls.get());
    }
    @Test void newComputerCommandTakesPriorityOverSavedCommand() {
        var controls = new PendingBlueprintControls(); controls.read(input());
        assertTrue(controls.restore(true, true, tag -> fail("must preserve fresh command")));
        CompoundTag saved = new CompoundTag(); controls.write(saved); assertTrue(saved.isEmpty());
    }
    @Test void ordinaryWorldLoadsAreUnaffectedAndInputsAreCopied() {
        var controls = new PendingBlueprintControls(); var tag = input(); tag.remove(BlueprintLinkNbt.PENDING_CONTROL);
        assertFalse(controls.read(tag));
        tag = input(); controls.read(tag); tag.getCompound("computer_overrides").putFloat("brake_strength", 0);
        controls.restore(true, false, pending -> assertEquals(.6f, pending.getFloat("brake_strength")));
    }
}
