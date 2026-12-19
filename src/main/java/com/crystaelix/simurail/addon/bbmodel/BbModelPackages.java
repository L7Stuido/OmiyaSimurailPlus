package com.crystaelix.simurail.addon.bbmodel;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.HashSet;
import java.util.Comparator;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * 内容寻址 BBModel 包的 zip 打包/解包。
 * Zip packing for a content-addressed BBModel package.
 */
public final class BbModelPackages {

	public static final int MAX_PACKAGE_BYTES = 50 * 1024 * 1024;
	// Allow DEFLATE and ZIP headers even when the model is already compressed.
	public static final int MAX_ZIP_BYTES = MAX_PACKAGE_BYTES + 1024 * 1024;
	public static final int MAX_FILES = 97; // One model, 32 base images and 64 companions.
	public static final int CHUNK_BYTES = 16 * 1024;
	public static final int MAX_CHUNKS = (MAX_ZIP_BYTES + CHUNK_BYTES - 1) / CHUNK_BYTES;
	public static final Pattern ID = Pattern.compile("[a-z0-9._-]{1,48}-[0-9a-f]{16}");

	private BbModelPackages() {}

	public static String sha256(byte[] bytes) {
		try {
			return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
		} catch (NoSuchAlgorithmException impossible) {
			throw new IllegalStateException(impossible);
		}
	}

	// SS43 packages with external textures use their original compound digest.
	// Vehicle ZIPs embed textures, so their version is the raw model hash.
	public static boolean matchesEmbedded(String id, Path model) throws IOException {
		try (var files = Files.walk(model.getParent(), 8)) {
			if (files.anyMatch(p -> Files.isRegularFile(p) && !p.equals(model) && allowed(portable(model.getParent().relativize(p)))))
				return true;
		}
		if (Files.size(model) > MAX_PACKAGE_BYTES) return false;
		return id.endsWith("-" + sha256(Files.readAllBytes(model)).substring(0, 16));
	}

	/** 校验 {@code stem-16hex} 形式的稳定模型 ID。 / Validates the {@code stem-16hex} persistent id. */
	public static boolean isId(String id) {
		return id != null && ID.matcher(id).matches();
	}

	/** 把包目录打成 zip（仅 .bbmodel/.png/.jpg）。 / Zip a package directory (model + textures only). */
	public static byte[] zip(Path directory) throws IOException {
		Path root = directory.toAbsolutePath().normalize();
		if(!Files.isDirectory(root)) throw new IOException("missing package directory");
		List<Path> files = new ArrayList<>();
		try(var stream = Files.walk(root, 8)) {
			stream.filter(Files::isRegularFile).sorted(Comparator.comparing(Path::toString)).forEach(files::add);
		}
		if(files.isEmpty() || files.size() > MAX_FILES) throw new IOException("invalid package file count");
		ByteArrayOutputStream bytes = new ByteArrayOutputStream();
		long total = 0;
		boolean hasModel = false;
		try(ZipOutputStream zip = new ZipOutputStream(bytes)) {
			for(Path file : files) {
				String name = portable(root.relativize(file));
				if(!allowed(name)) continue;
				if(name.toLowerCase(Locale.ROOT).endsWith(".bbmodel")) hasModel = true;
				long size = Files.size(file);
				if(size <= 0 || size > MAX_PACKAGE_BYTES) throw new IOException("invalid package file size");
				total += size;
				if(total > MAX_PACKAGE_BYTES) throw new IOException("package exceeds " + MAX_PACKAGE_BYTES);
				var entry = new ZipEntry(name);
				entry.setTime(0);
				zip.putNextEntry(entry);
				try(InputStream in = Files.newInputStream(file)) {
					in.transferTo(zip);
				}
				zip.closeEntry();
			}
		}
		if(!hasModel) throw new IOException("package has no bbmodel");
		if(bytes.size() > MAX_ZIP_BYTES) throw new IOException("Compressed package exceeds 51 MiB");
		return bytes.toByteArray();
	}

	/** 解压到目标目录，拒绝 {@code ..} 路径穿越。 / Unzip into dest; rejects zip-slip paths. */
	public static void unzip(byte[] zipBytes, Path directory) throws IOException {
		if(zipBytes == null || zipBytes.length == 0 || zipBytes.length > MAX_ZIP_BYTES) {
			throw new IOException("invalid package payload");
		}
		Path root = directory.toAbsolutePath().normalize();
		Files.createDirectories(root);
		int files = 0;
		var paths = new HashSet<String>();
		long total = 0;
		boolean hasModel = false;
		try(ZipInputStream zip = new ZipInputStream(new ByteArrayInputStream(zipBytes))) {
			ZipEntry entry;
			while((entry = zip.getNextEntry()) != null) {
				if(entry.isDirectory()) continue;
				String name = entry.getName().replace('\\', '/');
				if(!allowed(name)) throw new IOException("rejected package path");
				Path target = root.resolve(name).normalize();
				if(!target.startsWith(root) || !paths.add(target.toString().toLowerCase(Locale.ROOT)))
					throw new IOException("duplicate or invalid package path");
				if (hasModel && name.toLowerCase(Locale.ROOT).endsWith(".bbmodel"))
					throw new IOException("multiple models in a package");
				if(name.toLowerCase(Locale.ROOT).endsWith(".bbmodel")) hasModel = true;
				files++;
				if(files > MAX_FILES) throw new IOException("too many package files");
				Files.createDirectories(target.getParent());
				try(OutputStream out = Files.newOutputStream(target)) {
					byte[] buffer = new byte[8192];
					int read;
					while((read = zip.read(buffer)) >= 0) {
						if(read == 0) continue;
						total += read;
						if(total > MAX_PACKAGE_BYTES) throw new IOException("package exceeds " + MAX_PACKAGE_BYTES);
						out.write(buffer, 0, read);
					}
				}
				zip.closeEntry();
			}
		}
		if(!hasModel) throw new IOException("package has no bbmodel");
	}

	/** 在包内找第一份 .bbmodel。 / First {@code .bbmodel} under the package directory. */
	public static Path findBbmodel(Path directory) throws IOException {
		Path root = directory.toAbsolutePath().normalize();
		if(!Files.isDirectory(root)) return null;
		try(var stream = Files.walk(root, 8)) {
			return stream.filter(p -> Files.isRegularFile(p)
					&& p.getFileName().toString().toLowerCase(Locale.ROOT).endsWith(".bbmodel"))
					.findFirst().orElse(null);
		}
	}

	/** 按 16KiB 切片，适配原版自定义包体积。 / Split into 16 KiB chunks for vanilla custom payloads. */
	public static byte[][] chunks(byte[] payload) {
		if(payload == null || payload.length == 0) return new byte[0][];
		int total = (payload.length + CHUNK_BYTES - 1) / CHUNK_BYTES;
		byte[][] parts = new byte[total][];
		for(int i = 0; i < total; i++) {
			int start = i * CHUNK_BYTES;
			int length = Math.min(CHUNK_BYTES, payload.length - start);
			byte[] part = new byte[length];
			System.arraycopy(payload, start, part, 0, length);
			parts[i] = part;
		}
		return parts;
	}

	/** 按序拼接分片。 / Concatenate chunks in index order. */
	public static byte[] join(byte[][] parts) throws IOException {
		if(parts == null || parts.length == 0 || parts.length > MAX_CHUNKS) throw new IOException("invalid chunk count");
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		long total = 0;
		for(byte[] part : parts) {
			if(part == null || part.length == 0 || part.length > CHUNK_BYTES) throw new IOException("invalid chunk");
			total += part.length;
			if(total > MAX_ZIP_BYTES) throw new IOException("package exceeds " + MAX_ZIP_BYTES);
			out.write(part);
		}
		return out.toByteArray();
	}

	private static boolean allowed(String name) {
		if(name == null || name.isBlank() || name.startsWith("/") || name.contains("..")) return false;
		String lower = name.toLowerCase(Locale.ROOT);
		return lower.endsWith(".bbmodel") || lower.endsWith(".png")
				|| lower.endsWith(".jpg") || lower.endsWith(".jpeg");
	}

	private static String portable(Path path) {
		StringBuilder result = new StringBuilder();
		for(Path segment : path) {
			if(!result.isEmpty()) result.append('/');
			result.append(segment);
		}
		return result.toString();
	}
}
