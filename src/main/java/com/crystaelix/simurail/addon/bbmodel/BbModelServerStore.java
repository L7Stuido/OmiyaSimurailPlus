package com.crystaelix.simurail.addon.bbmodel;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import net.neoforged.fml.loading.FMLPaths;

/**
 * 服务器共享目录 config/omiya_simurail/shared/。
 * Server shared BBModel packages under config/omiya_simurail/shared/.
 */
public final class BbModelServerStore {

	private BbModelServerStore() {}

	public static Path directory() {
		return FMLPaths.CONFIGDIR.get().resolve("omiya_simurail").resolve("shared").toAbsolutePath().normalize();
	}

	public static Path packageDir(String id) throws IOException {
		if(!BbModelPackages.isId(id)) throw new IOException("invalid model id");
		Path root = directory();
		Files.createDirectories(root);
		Path dir = root.resolve(id).normalize();
		if(!dir.startsWith(root)) throw new IOException("invalid model id");
		return dir;
	}

	public static boolean has(String id) {
		try {
			return BbModelPackages.findBbmodel(packageDir(id)) != null;
		}
		catch(IOException ignored) {
			return false;
		}
	}

	public static void save(String id, byte[] zip) throws IOException {
		Path dir = packageDir(id);
		if(BbModelPackages.findBbmodel(dir) != null) return;
		BbModelPackages.unzip(zip, dir);
		if(BbModelPackages.findBbmodel(dir) == null) throw new IOException("saved package has no bbmodel");
	}

	public static byte[] load(String id) throws IOException {
		Path dir = packageDir(id);
		if(BbModelPackages.findBbmodel(dir) == null) throw new IOException("missing shared model");
		return BbModelPackages.zip(dir);
	}
}
