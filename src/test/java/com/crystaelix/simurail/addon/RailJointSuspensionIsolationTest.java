package com.crystaelix.simurail.addon;

import static org.junit.jupiter.api.Assertions.*;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.AnnotationVisitor;
import org.objectweb.asm.ClassVisitor;
import org.objectweb.asm.MethodVisitor;
import org.objectweb.asm.Opcodes;

/** Checks the production mixins without requiring a running Minecraft/Rapier world. */
final class RailJointSuspensionIsolationTest {

	private static final String ADDON = "com/crystaelix/simurail/addon/";
	private static final String JOINT_AXIS =
			"dev/ryanhcode/sable/api/physics/constraint/ConstraintJointAxis";

	@Test
	void railJointEffectsLeaveTheLoadBearingVerticalMotorAlone() throws IOException {
		var references = inspectMixin("PhysicsBogeyRailJointMixin");
		assertEquals(Set.of("ANGULAR_X"), references.motorAxes,
				"Rail joint effects may overlay roll, but must never soften/retarget LINEAR_Y");
		assertFalse(references.methods.stream().anyMatch(name -> name.startsWith("applyImpulse")
				|| name.startsWith("addForce") || name.startsWith("setLinearVelocity")),
				"Rail-joint audio and sway must never kick the car body vertically");
		assertFalse(references.owners.contains(ADDON + "RailJointBump"));
	}

	@Test
	void legacyBumpSettingsCannotReenableVerticalImpulses() {
		assertEquals(0, PhysicsBogeyRailJoint.DEFAULT_BUMP);
		for(int strength : new int[]{Integer.MIN_VALUE, -1, 0, 40, 100, 500, Integer.MAX_VALUE}) {
			assertEquals(0, PhysicsBogeyRailJoint.clampBump(strength));
		}
	}

	@Test
	void suspensionCannotVaryItsSupportWithRailJointBumpState() throws IOException {
		var references = inspectMixin("PhysicsBogeySuspensionMixin");
		assertEquals(Set.of("LINEAR_Y"), references.motorAxes);
		assertFalse(references.owners.contains(ADDON + "PhysicsBogeyRailJoint"),
				"The suspension must not read bump state to weaken its spring or move its rest target");
		assertFalse(references.owners.contains(ADDON + "RailJointBump"));
	}

	@Test
	void supportRestorationCoversTheNativeInactiveEarlyReturn() throws IOException {
		Set<String> injectionPoints = new HashSet<>();
		try(var stream = getClass().getResourceAsStream("/" + ADDON + "mixin/PhysicsBogeySuspensionMixin.class")) {
			assertNotNull(stream);
			new ClassReader(stream).accept(new ClassVisitor(Opcodes.ASM9) {
				@Override
				public MethodVisitor visitMethod(int access, String name, String descriptor,
						String signature, String[] exceptions) {
					if(!name.equals("simurail$applyVerticalSuspension")) return null;
					return new MethodVisitor(Opcodes.ASM9) {
						@Override
						public AnnotationVisitor visitAnnotation(String descriptor, boolean visible) {
							if(!descriptor.endsWith("/Inject;")) return null;
							return new AnnotationVisitor(Opcodes.ASM9) {
								@Override
								public AnnotationVisitor visitArray(String name) {
									if(!name.equals("at")) return null;
									return new AnnotationVisitor(Opcodes.ASM9) {
										@Override
										public AnnotationVisitor visitAnnotation(String name, String descriptor) {
											return new AnnotationVisitor(Opcodes.ASM9) {
												@Override
												public void visit(String name, Object value) {
													if(name.equals("value")) injectionPoints.add((String)value);
												}
											};
										}
									};
								}
							};
						}
					};
				}
			}, ClassReader.SKIP_CODE | ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		}
		assertEquals(Set.of("RETURN"), injectionPoints,
				"TAIL misses the native return that disables the spring on single-axle contact loss");
		assertTrue(inspectMixin("PhysicsBogeySuspensionMixin").owners.contains(ADDON + "VerticalSuspensionSupport"));
	}

	private References inspectMixin(String name) throws IOException {
		var references = new References();
		try(var stream = getClass().getResourceAsStream("/" + ADDON + "mixin/" + name + ".class")) {
			assertNotNull(stream, "Production mixin must be present: " + name);
			new ClassReader(stream).accept(new ClassVisitor(Opcodes.ASM9) {
				@Override
				public MethodVisitor visitMethod(int access, String name, String descriptor,
						String signature, String[] exceptions) {
					return new MethodVisitor(Opcodes.ASM9) {
						@Override
						public void visitTypeInsn(int opcode, String type) {
							references.owners.add(type);
						}

						@Override
						public void visitFieldInsn(int opcode, String owner, String name, String descriptor) {
							references.owners.add(owner);
							if(JOINT_AXIS.equals(owner)) {
								references.motorAxes.add(name);
							}
						}

						@Override
						public void visitMethodInsn(int opcode, String owner, String name,
								String descriptor, boolean isInterface) {
							references.owners.add(owner);
							references.methods.add(name);
						}
					};
				}
			}, ClassReader.SKIP_DEBUG | ClassReader.SKIP_FRAMES);
		}
		return references;
	}

	private static final class References {
		final Set<String> motorAxes = new HashSet<>();
		final Set<String> owners = new HashSet<>();
		final Set<String> methods = new HashSet<>();
	}
}
