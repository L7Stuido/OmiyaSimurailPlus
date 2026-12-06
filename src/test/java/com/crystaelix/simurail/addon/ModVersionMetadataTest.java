package com.crystaelix.simurail.addon;

import static org.junit.jupiter.api.Assertions.*;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;

final class ModVersionMetadataTest {

	@Test
	void processedMetadataPassesTheActualNeoForgeVersionRule() throws Exception {
		String metadata;
		try(var stream = getClass().getResourceAsStream("/META-INF/neoforge.mods.toml")) {
			assertNotNull(stream, "Processed mod metadata must be on the test classpath");
			metadata = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
		}
		assertTrue(metadata.contains("modId = \"simurail_brake_weakener\""));
		var matcher = Pattern.compile("(?m)^\\s*version\\s*=\\s*\"([^\"]+)\"\\s*$").matcher(metadata);
		assertTrue(matcher.find(), "Mod version must be expanded by processResources");
		String version = matcher.group(1);
		var field = Class.forName("net.neoforged.fml.loading.moddiscovery.ModInfo")
				.getDeclaredField("VALID_VERSION");
		field.setAccessible(true);
		Pattern actualRule = (Pattern)field.get(null);
		String parsedVersion = Class.forName("org.apache.maven.artifact.versioning.DefaultArtifactVersion")
				.getConstructor(String.class).newInstance(version).toString();
		assertTrue(actualRule.matcher(parsedVersion).matches(), "NeoForge rejects internal version: " + version);
		assertFalse(actualRule.matcher("Astra1.0.13").matches(), "Regression fixture must be rejected");
	}
}
