package com.crystaelix.simurail.addon.bbmodel;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

public final class BbModelPackagesTest {

	@TempDir
	Path temporaryDirectory;

	@Test
	void roundTripsPackageAndRejectsZipSlip() throws Exception {
		assertTrue(BbModelPackages.isId("steamwheeltest-0123456789abcdef"));
		assertFalse(BbModelPackages.isId("../evil-0123456789abcdef"));
		assertFalse(BbModelPackages.isId("nohash"));

		Path source = temporaryDirectory.resolve("pkg");
		Files.createDirectories(source);
		Files.writeString(source.resolve("model.bbmodel"), "{\"elements\":[]}", StandardCharsets.UTF_8);
		Files.write(source.resolve("atlas.png"), new byte[] {1, 2, 3, 4});
		byte[] zip = BbModelPackages.zip(source);
		assertTrue(zip.length > 0);

		Path dest = temporaryDirectory.resolve("out");
		BbModelPackages.unzip(zip, dest);
		assertEquals("{\"elements\":[]}", Files.readString(dest.resolve("model.bbmodel")));
		assertEquals(4, Files.size(dest.resolve("atlas.png")));

		java.io.ByteArrayOutputStream poisoned = new java.io.ByteArrayOutputStream();
		try(ZipOutputStream stream = new ZipOutputStream(poisoned)) {
			stream.putNextEntry(new ZipEntry("../escape.bbmodel"));
			stream.write("{}".getBytes(StandardCharsets.UTF_8));
			stream.closeEntry();
		}
		assertThrows(Exception.class, () -> BbModelPackages.unzip(poisoned.toByteArray(), dest));
	}
}
