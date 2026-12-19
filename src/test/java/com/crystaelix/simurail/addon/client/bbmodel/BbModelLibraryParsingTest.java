package com.crystaelix.simurail.addon.client.bbmodel;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.io.IOException;
import java.io.Reader;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.List;
import java.util.Map;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.crystaelix.simurail.addon.PantographModelTransform;
import com.crystaelix.simurail.addon.PantographModelTransform.Axes;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import org.joml.Vector3f;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;

public final class BbModelLibraryParsingTest {

	@TempDir
	Path temporaryDirectory;

	@Test
	void parsesCuboidsMeshesAndNestedOutliner() throws Exception {
		JsonObject root = readFixture("/bbmodel/generic-complete.bbmodel");
		Class<?> modelType = nestedClass("Model");
		Object model = invokeStatic(modelType, "parse",
				new Class<?>[] {String.class, Path.class, JsonObject.class, long.class},
				"fixture", temporaryDirectory, root, 1L);

		List<?> elements = field(model, "elements");
		List<?> roots = field(model, "roots");
		assertEquals(4, elements.size());
		assertEquals(2, roots.size(), "all four elements should be represented exactly once by the outliner");

		Object cube = elements.get(0);
		assertFalse((boolean)field(cube, "mesh"));
		assertTrue((boolean)field(cube, "visible"));
		assertTrue((boolean)field(cube, "exported"));
		assertArrayEquals(new float[] {-0.5f, 0.5f, 1.5f}, field(cube, "from"));
		assertArrayEquals(new float[] {4.5f, 5.5f, 6.5f}, field(cube, "to"));
		assertArrayEquals(new float[] {10, 20, 30}, field(cube, "rotation"));

		Map<?, ?> cubeFaces = field(cube, "faces");
		Object northFace = cubeFaces.get("north");
		assertEquals(0, (int)field(northFace, "texture"));
		assertEquals(90, (int)field(northFace, "rotation"), "face rotations are normalized to quarter turns");
		assertArrayEquals(new float[] {1, 2, 9, 10}, field(northFace, "uv"));

		Object axisRotatedCube = elements.get(1);
		assertEquals("y", field(axisRotatedCube, "axis"));
		assertArrayEquals(new float[] {0, 22.5f, 0}, field(axisRotatedCube, "rotation"));

		Object mesh = elements.get(2);
		assertTrue((boolean)field(mesh, "mesh"));
		Map<?, ?> vertices = field(mesh, "meshVertices");
		assertEquals(4, vertices.size());
		assertArrayEquals(new float[] {4, 4, 0}, (float[])vertices.get("c"));
		List<?> meshFaces = field(mesh, "meshFaces");
		assertEquals(1, meshFaces.size());
		assertEquals(List.of("a", "b", "c", "d"), field(meshFaces.get(0), "vertices"));
		assertEquals(0, (int)field(meshFaces.get(0), "texture"));

		Object hidden = elements.get(3);
		assertFalse((boolean)field(hidden, "visible"));
		assertFalse((boolean)field(hidden, "exported"));

		Object rootGroup = roots.get(0);
		assertEquals("GroupNode", rootGroup.getClass().getSimpleName());
		assertArrayEquals(new float[] {0, 45, 0}, field(rootGroup, "rotation"));
		List<?> rootChildren = field(rootGroup, "children");
		assertEquals(2, rootChildren.size());
		Object nestedGroup = rootChildren.get(0);
		assertEquals("GroupNode", nestedGroup.getClass().getSimpleName());
		assertArrayEquals(new float[] {1, 2, 3}, field(nestedGroup, "origin"));
		assertArrayEquals(new float[] {10, 0, -5}, field(nestedGroup, "rotation"));
		assertEquals(2, ((List<?>)field(nestedGroup, "children")).size(),
				"UUID and numeric element references should both resolve");
		assertFalse((boolean)field(roots.get(1), "enabled"),
				"hidden/non-exported direct outliner references remain disabled");
	}

	@Test
	void persistentIdsAreStableSafeAndContentAddressed() throws Exception {
		Path source = temporaryDirectory.resolve("My Bogey (v1).bbmodel");
		Files.writeString(source, "{\"elements\":[]}", StandardCharsets.UTF_8);

		String first = invokeLibrary("persistentId", new Class<?>[] {Path.class}, source);
		String second = invokeLibrary("persistentId", new Class<?>[] {Path.class}, source);
		assertEquals(first, second);
		assertTrue(first.matches("my_bogey_v1_-[0-9a-f]{16}"), first);
		String legacyHash = java.util.HexFormat.of().formatHex(
				MessageDigest.getInstance("SHA-256").digest(Files.readAllBytes(source))).substring(0, 16);
		assertTrue(first.endsWith("-" + legacyHash),
				"models without external textures retain the legacy raw-byte id");

		Files.writeString(source, "{\"elements\":[{}]}", StandardCharsets.UTF_8);
		String changed = invokeLibrary("persistentId", new Class<?>[] {Path.class}, source);
		assertFalse(first.equals(changed), "changing model content must change the persisted id");
	}

	@Test
	void persistentIdsIncludeReferencedTextureContent() throws Exception {
		Path firstDirectory = temporaryDirectory.resolve("first");
		Path secondDirectory = temporaryDirectory.resolve("second");
		Files.createDirectories(firstDirectory.resolve("textures"));
		Files.createDirectories(secondDirectory.resolve("textures"));

		JsonObject model = new JsonObject();
		JsonArray textures = new JsonArray();
		textures.add(texture("relative_path", "textures/atlas.png"));
		model.add("textures", textures);
		model.add("elements", new JsonArray());
		Path firstModel = firstDirectory.resolve("bogey.bbmodel");
		Path secondModel = secondDirectory.resolve("bogey.bbmodel");
		Files.writeString(firstModel, model.toString(), StandardCharsets.UTF_8);
		Files.writeString(secondModel, model.toString(), StandardCharsets.UTF_8);
		Files.write(firstDirectory.resolve("textures/atlas.png"), new byte[] {1, 2, 3});
		Files.write(secondDirectory.resolve("textures/atlas.png"), new byte[] {4, 5, 6});

		String first = invokeLibrary("persistentId", new Class<?>[] {Path.class}, firstModel);
		String second = invokeLibrary("persistentId", new Class<?>[] {Path.class}, secondModel);
		assertFalse(first.equals(second),
				"identical model JSON with different external textures must use separate packages");

		Files.write(secondDirectory.resolve("textures/atlas.png"), new byte[] {1, 2, 3});
		assertEquals(first, invokeLibrary("persistentId", new Class<?>[] {Path.class}, secondModel),
				"matching model and texture bytes must produce a portable id");
	}

	@Test
	void usesStableIdsForConfiguredModels() throws Exception {
		Path config = temporaryDirectory.resolve("models");
		String expected = "bogey-0123456789abcdef";
		Path packaged = config.resolve(expected).resolve("bogey.bbmodel");
		Path ordinary = config.resolve("ordinary-folder").resolve("bogey.bbmodel");
		Files.createDirectories(packaged.getParent());
		Files.createDirectories(ordinary.getParent());
		Files.writeString(packaged, "{\"elements\":[]}", StandardCharsets.UTF_8);
		Files.writeString(ordinary, "{\"elements\":[]}", StandardCharsets.UTF_8);

		assertEquals(expected, invokeLibrary("configuredPreferredId",
				new Class<?>[] {Path.class, Path.class}, packaged, config));
		String ordinaryId = invokeLibrary("configuredPreferredId",
				new Class<?>[] {Path.class, Path.class}, ordinary, config);
		assertTrue(ordinaryId.matches("bogey-[0-9a-f]{16}"), ordinaryId);
		assertEquals(invokeLibrary("persistentId", new Class<?>[] {Path.class}, ordinary), ordinaryId);
	}

	@Test
	void copiesAdjacentTexturesAndRejectsEscapes() throws Exception {
		Path sourceDirectory = temporaryDirectory.resolve("source");
		Path texture = sourceDirectory.resolve("textures").resolve("wheel.png");
		Path outside = temporaryDirectory.resolve("outside.png");
		Files.createDirectories(texture.getParent());
		Files.write(texture, new byte[] {1, 3, 3, 7});
		Files.write(outside, new byte[] {9, 9, 9});

		JsonArray textures = new JsonArray();
		textures.add(texture("relative_path", "textures/wheel.png"));
		textures.add(texture("name", "textures/wheel.png"));
		textures.add(texture("source", "data:image/png;base64,AQIDBA=="));
		textures.add(texture("path", "../outside.png"));
		textures.add(texture("path", outside.toAbsolutePath().toString()));
		JsonObject model = new JsonObject();
		model.add("textures", textures);
		model.add("elements", new JsonArray());
		Path source = sourceDirectory.resolve("bogey.bbmodel");
		Files.writeString(source, model.toString(), StandardCharsets.UTF_8);

		Path destination = temporaryDirectory.resolve("package");
		Files.createDirectories(destination);
		invokeLibrary("copyReferencedTextures", new Class<?>[] {Path.class, Path.class}, source, destination);

		Path copied = destination.resolve("textures").resolve("wheel.png");
		assertArrayEquals(Files.readAllBytes(texture), Files.readAllBytes(copied));
		try(var files = Files.walk(destination)) {
			assertEquals(1, files.filter(Files::isRegularFile).count(),
					"embedded, absolute, duplicate, and escaping references must not add files");
		}
	}

	@Test
	void ignoresStaleAdjacentPathWhenTextureSourceIsEmbedded() throws Exception {
		Path sourceDirectory = temporaryDirectory.resolve("embedded-source");
		Path adjacent = sourceDirectory.resolve("textures").resolve("stale.png");
		Files.createDirectories(adjacent.getParent());
		Files.write(adjacent, new byte[] {9, 8, 7});

		JsonArray textures = new JsonArray();
		JsonObject texture = texture("source", "data:image/png;base64,AQIDBA==");
		texture.addProperty("relative_path", "textures/stale.png");
		textures.add(texture);
		JsonObject model = new JsonObject();
		model.add("textures", textures);
		model.add("elements", new JsonArray());
		Path source = sourceDirectory.resolve("bogey.bbmodel");
		Files.writeString(source, model.toString(), StandardCharsets.UTF_8);

		Path destination = temporaryDirectory.resolve("embedded-package");
		Files.createDirectories(destination);
		invokeLibrary("copyReferencedTextures", new Class<?>[] {Path.class, Path.class}, source, destination);
		try(var files = Files.walk(destination)) {
			assertEquals(0, files.filter(Files::isRegularFile).count(),
					"embedded source must not copy a stale adjacent texture");
		}
		String id = invokeLibrary("persistentId", new Class<?>[] {Path.class}, source);
		Files.write(adjacent, new byte[] {1, 1, 1});
		assertEquals(id, invokeLibrary("persistentId", new Class<?>[] {Path.class}, source),
				"unused adjacent files must not affect the persistent id");
	}

	@Test
	void resolvesTextureReferenceFieldsInBlockbenchPriorityOrder() throws Exception {
		JsonObject texture = new JsonObject();
		texture.addProperty("source", "embedded-or-old-source.png");
		texture.addProperty("path", "old-path.png");
		texture.addProperty("name", "display-name.png");
		texture.addProperty("relative_path", "textures/actual.png");

		assertEquals("textures/actual.png",
				invokeLibrary("textureReference", new Class<?>[] {JsonObject.class}, texture));
		texture.remove("relative_path");
		assertEquals("display-name.png",
				invokeLibrary("textureReference", new Class<?>[] {JsonObject.class}, texture));
	}

	@Test
	void decodesEmbeddedTextureWithoutInitializingMinecraft() throws Exception {
		assertArrayEquals(new byte[] {1, 2, 3, 4}, invokeLibrary("embeddedTextureBytes",
				new Class<?>[] {String.class}, "data:image/png;base64,AQIDBA=="));
		assertNull(invokeLibrary("embeddedTextureBytes", new Class<?>[] {String.class}, "textures/wheel.png"));
	}

	@Test
	void usesRootResolutionWhenTextureHasNoUvDimensions() throws Exception {
		JsonObject resolution = new JsonObject();
		resolution.addProperty("width", 48);
		resolution.addProperty("height", 96);

		Object model = parseMinimalModel(new JsonObject(), resolution);
		Object texture = ((List<?>)field(model, "textures")).get(0);
		assertEquals(48f, (float)field(texture, "width"));
		assertEquals(96f, (float)field(texture, "height"));
	}

	@Test
	void textureUvDimensionsOverrideRootResolution() throws Exception {
		JsonObject resolution = new JsonObject();
		resolution.addProperty("width", 48);
		resolution.addProperty("height", 96);
		JsonObject textureJson = new JsonObject();
		textureJson.addProperty("uv_width", 128);
		textureJson.addProperty("uv_height", 256);

		Object model = parseMinimalModel(textureJson, resolution);
		Object texture = ((List<?>)field(model, "textures")).get(0);
		assertEquals(128f, (float)field(texture, "width"));
		assertEquals(256f, (float)field(texture, "height"));
	}

	@Test
	void usesBitmapDimensionsWhenUvMetadataIsAbsent() throws Exception {
		Class<?> modelType = nestedClass("Model");
		float width = invokeStatic(modelType, "resolveUvDimension",
				new Class<?>[] {JsonObject.class, JsonObject.class, String.class, String.class, float.class},
				null, null, "uv_width", "width", 80f);
		float height = invokeStatic(modelType, "resolveUvDimension",
				new Class<?>[] {JsonObject.class, JsonObject.class, String.class, String.class, float.class},
				null, null, "uv_height", "height", 40f);
		assertEquals(80f, width);
		assertEquals(40f, height);
	}

	@Test
	void sortsBothCrossedQuadOrdersLikeBlockbench() throws Exception {
		Map<String, float[]> square = Map.of(
				"a", new float[] {0, 0, 0},
				"b", new float[] {1, 0, 0},
				"c", new float[] {1, 1, 0},
				"d", new float[] {0, 1, 0});

		Object firstBranch = sortMeshFace(parseMeshFace("a", "b", "d", "c"), square);
		assertEquals(List.of("d", "a", "b", "c"), field(firstBranch, "vertices"));

		Object secondBranch = sortMeshFace(parseMeshFace("a", "c", "b", "d"), square);
		assertEquals(List.of("a", "b", "c", "d"), field(secondBranch, "vertices"));
	}

	@Test
	void leavesTriangleAndFiveVertexFaceOrderUntouched() throws Exception {
		Map<String, float[]> vertices = Map.of(
				"a", new float[] {0, 0, 0},
				"b", new float[] {1, 0, 0},
				"c", new float[] {1, 1, 0},
				"d", new float[] {0, 1, 0},
				"e", new float[] {2, 1, 0});

		Object triangle = sortMeshFace(parseMeshFace("a", "c", "b"), vertices);
		assertEquals(List.of("a", "c", "b"), field(triangle, "vertices"));

		Object pentagon = sortMeshFace(parseMeshFace("a", "c", "b", "d", "e"), vertices);
		assertEquals(List.of("a", "c", "b", "d", "e"), field(pentagon, "vertices"));
	}

	@Test
	void acceptsNumericMeshVertexReferencesAndRejectsDegenerateFaces() throws Exception {
		JsonObject faceJson = new JsonObject();
		JsonArray vertices = new JsonArray();
		vertices.add(0);
		vertices.add(1);
		vertices.add(2);
		faceJson.add("vertices", vertices);
		JsonObject uv = new JsonObject();
		uv.add("0", vector2(2, 3));
		uv.add("1", vector2(4, 5));
		uv.add("2", vector2(6, 7));
		faceJson.add("uv", uv);
		faceJson.addProperty("texture", 0);

		Class<?> meshFaceType = nestedClass("MeshFace");
		Object face = invokeStatic(meshFaceType, "parse", new Class<?>[] {JsonObject.class}, faceJson);
		assertEquals(List.of("0", "1", "2"), field(face, "vertices"));
		Map<?, ?> parsedUv = field(face, "uvByVertex");
		assertArrayEquals(new float[] {2, 3}, (float[])parsedUv.get("0"));

		Map<String, float[]> valid = Map.of(
				"0", new float[] {0, 0, 0},
				"1", new float[] {1, 0, 0},
				"2", new float[] {0, 1, 0});
		Map<String, float[]> degenerate = Map.of(
				"0", new float[] {0, 0, 0},
				"1", new float[] {1, 0, 0},
				"2", new float[] {2, 0, 0});
		Method renderable = meshFaceType.getDeclaredMethod("hasRenderableTriangle", Map.class);
		renderable.setAccessible(true);
		assertTrue((boolean)renderable.invoke(face, valid));
		assertFalse((boolean)renderable.invoke(face, degenerate));
	}

	@Test
	void resolvesBlockbenchFiveSeparateGroupsTableMetadata() throws Exception {
		JsonObject root = readFixture("/bbmodel/generic-groups-table.bbmodel");
		Class<?> modelType = nestedClass("Model");
		Object model = invokeStatic(modelType, "parse",
				new Class<?>[] {String.class, Path.class, JsonObject.class, long.class},
				"groups-fixture", temporaryDirectory, root, 2L);
		List<?> roots = field(model, "roots");
		assertEquals(2, roots.size());
		Object rotated = roots.get(0);
		assertEquals("GroupNode", rotated.getClass().getSimpleName());
		assertArrayEquals(new float[] {3, 4, 5}, field(rotated, "origin"));
		assertArrayEquals(new float[] {0, 30, 0}, field(rotated, "rotation"));
		assertEquals(1, ((List<?>)field(rotated, "children")).size());
		Object hidden = roots.get(1);
		assertFalse((boolean)field(hidden, "enabled"));
	}

	@Test
	void parsesLoopingLinearBoneAnimation() throws Exception {
		JsonObject root = readFixture("/bbmodel/generic-animation.bbmodel");
		Class<?> modelType = nestedClass("Model");
		Object model = invokeStatic(modelType, "parse",
				new Class<?>[] {String.class, Path.class, JsonObject.class, long.class},
				"anim-fixture", temporaryDirectory, root, 3L);
		List<?> clips = field(model, "animations");
		assertEquals(1, clips.size(), "zero-length clips should be dropped");
		Object clip = clips.get(0);
		assertEquals("spin", invoke(clip, "name"));
		assertEquals(2.0, (double)invoke(clip, "length"), 1e-6);
		assertTrue((boolean)invoke(clip, "loop"));
		float[] rotation = invoke(clip, "rotation", new Class<?>[] {String.class, double.class},
				"wheel-bone", 0.5);
		assertEquals(-90f, rotation[0], 1e-3f);
		float[] position = invoke(clip, "position", new Class<?>[] {String.class, double.class},
				"wheel-bone", 0.5);
		assertEquals(4f, position[1], 1e-3f);
		Object wrapped = invoke(clip, "wrap", new Class<?>[] {double.class}, 2.5);
		assertEquals(0.5, (double)wrapped, 1e-6);
	}

	@Test
	void translatesMeshLocalVerticesToTheirElementOrigin() throws Exception {
		Method transform = BbModelLibrary.class.getDeclaredMethod("transformMesh", PoseStack.class,
				float[].class, float[].class, String.class);
		transform.setAccessible(true);
		PoseStack pose = new PoseStack();
		transform.invoke(null, pose, new float[] {19, 10, -20}, new float[] {0, 0, 0}, "");

		org.joml.Vector4f point = new org.joml.Vector4f(4, 9, 8, 1);
		pose.last().pose().transform(point);
		assertEquals(23, point.x(), 1.0E-6f);
		assertEquals(19, point.y(), 1.0E-6f);
		assertEquals(-12, point.z(), 1.0E-6f);
	}

	private static JsonArray vector2(float x, float y) {
		JsonArray result = new JsonArray();
		result.add(x);
		result.add(y);
		return result;
	}

	@Test
	void companionPixelsSurviveTransparentPngRoundTrip() throws Exception {
		int zeroEmissionMetal = MaterialImages.pack(MaterialImages.Role.MER, 0xff800020);
		assertEquals(0x00dfff00, zeroEmissionMetal);
		assertEquals(0xfe000a00, MaterialImages.pack(MaterialImages.Role.MER, 0xff7fffff));
		assertEquals(0xff11ddff, MaterialImages.pack(MaterialImages.Role.NORMAL, 0xff112233));
		assertEquals(0xff1122ff, MaterialImages.pack(MaterialImages.Role.NORMAL_DX, 0xff112233));
		var root = JsonParser.parseString("""
			{"textures":[{"name":"wheel.png"},{"name":"wheel_mer.png"}]}
			""").getAsJsonObject();
		var pixel = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		pixel.setRGB(0, 0, 0xff800020);
		javax.imageio.ImageIO.write(pixel, "png", temporaryDirectory.resolve("wheel_mer.png").toFile());
		var image = new MaterialImages(root).companion(0, false, MaterialImages.directory(temporaryDirectory));
		assertEquals(zeroEmissionMetal, javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(image.png())).getRGB(0,0));
	}

	@Test
	void compactsOnlyOpaqueAffineMeshQuadsAndKeepsBothLightingTriangles() throws Exception {
		JsonObject root = readFixture("/bbmodel/generic-complete.bbmodel");
		root.getAsJsonArray("textures").add(texture("name", "mesh.png"));
		var image = new java.awt.image.BufferedImage(1, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		for(int variant = 0; variant < 3; variant++) {
			image.setRGB(0, 0, variant == 1 ? 0x7fffffff : 0xffffffff);
			javax.imageio.ImageIO.write(image, "png", temporaryDirectory.resolve("mesh.png").toFile());
			if(variant == 2) {
				var vertex = root.getAsJsonArray("elements").get(2).getAsJsonObject()
						.getAsJsonObject("vertices").getAsJsonArray("d");
				vertex.set(2, new com.google.gson.JsonPrimitive(1));
			}
			var model = BbModelLibrary.Model.parse("mesh", temporaryDirectory, root, variant);
			List<?> geometry = field(model, "geometry");
			List<?> batches = field(geometry.get(2), "batches");
			List<?> quads = field(batches.getFirst(), "quads");
			assertEquals(variant == 0 ? 1 : 2, quads.size());
			TrainModelFrame.NodeMesh mesh = field(geometry.get(2), "mesh");
			assertEquals(2, mesh.triangles().size());
			assertEquals(mesh.triangles().getFirst().surfaceId(), mesh.triangles().getLast().surfaceId());
			model.close();
		}
	}

	@Test
	void groupHasPrecedenceAndLateTextureIndicesSurvive() throws Exception {
		var root = JsonParser.parseString("""
			{"texture_groups":[{"uuid":"steel","is_material":true}],"elements":[],"textures":[]}
			""").getAsJsonObject();
		var textures = root.getAsJsonArray("textures");
		var png = new java.awt.image.BufferedImage(2, 1, java.awt.image.BufferedImage.TYPE_INT_ARGB);
		png.setRGB(1,0,0x7f123456);
		javax.imageio.ImageIO.write(png,"png",temporaryDirectory.resolve("base.png").toFile());
		javax.imageio.ImageIO.write(png,"png",temporaryDirectory.resolve("arbitrary.png").toFile());
		for(int i=0;i<48;i++) textures.add(texture("pbr_channel", "mer"));
		for(int i=0;i<30;i++) textures.add(new JsonObject());
		textures.add(com.google.gson.JsonNull.INSTANCE);
		textures.add(JsonParser.parseString("{\"name\":\"base.png\",\"group\":\"steel\"}"));
		textures.add(JsonParser.parseString("{\"name\":\"arbitrary.png\",\"group\":\"steel\",\"pbr_channel\":\"normal\"}"));
		var model = BbModelLibrary.Model.parse("late",temporaryDirectory,root,42);
		List<?> slots = field(model,"textures");
		assertEquals(81, slots.size());
		TrainModelFrame.Material m = field(slots.get(79),"material");
		assertEquals(79,m.sourceIndex);
		assertEquals(0,m.alphaAt(.25f,.5f));
		assertEquals(127,m.alphaAt(.75f,.5f));
		assertTrue(m.translucent);
		assertTrue(m.normal.getPath().endsWith("/42/79_n.png"));
		assertNull(field(slots.get(80),"material"));
		model.close();
	}

	@Test
	void adjacentMapsAreHashedAndSurviveServerPackage() throws Exception {
		Path dir=temporaryDirectory.resolve("source"), dst=temporaryDirectory.resolve("copied");
		Files.createDirectories(dir); Files.createDirectories(dst);
		Path model=dir.resolve("wheel.bbmodel");
		Files.writeString(model,"{\"textures\":[{\"relative_path\":\"wheel.png\"}],\"elements\":[]}");
		Files.write(dir.resolve("wheel.png"),new byte[]{1});
		Files.write(dir.resolve("wheel_mer.png"),new byte[]{2});
		String first=invokeLibrary("persistentId",new Class<?>[]{Path.class}, model);
		Files.write(dir.resolve("wheel_mer.png"),new byte[]{3});
		assertFalse(first.equals(invokeLibrary("persistentId",new Class<?>[]{Path.class},model)));
		invokeLibrary("copyReferencedTextures",new Class<?>[]{Path.class,Path.class},model,dst);
		Files.copy(model,dst.resolve("wheel.bbmodel"));
		var archive=com.crystaelix.simurail.addon.bbmodel.BbModelPackages.zip(dst);
		var received=temporaryDirectory.resolve("received");
		com.crystaelix.simurail.addon.bbmodel.BbModelPackages.unzip(archive,received);
		assertArrayEquals(new byte[]{3}, Files.readAllBytes(received.resolve("wheel_mer.png")));
	}

	@Test
	void pantographValidatesEachImportedModelSeparately() throws Exception {
		JsonObject sample = JsonParser.parseString(Files.readString(Path.of("examples/cee-single-arm.bbmodel"))).getAsJsonObject();
		var good = BbModelLibrary.Model.parse("single", temporaryDirectory, sample, 1L).pantograph();
		assertTrue(good.error().isEmpty());
		assertEquals(0, good.skin().timeAt(-100));
		assertEquals(2, good.skin().timeAt(1000));

		var clip = sample.getAsJsonArray("animations").get(0).getAsJsonObject();
		clip.addProperty("loop", "loop");
		var loop = BbModelLibrary.Model.parse("loop", temporaryDirectory, sample, 2L);
		assertEquals("raise", loop.pantograph().error());
		clip.addProperty("loop", "once");
		for (var group : sample.getAsJsonArray("groups")) {
			if (group.getAsJsonObject().get("name").getAsString().equals("contact"))
				group.getAsJsonObject().addProperty("name", "wrong");
		}
		assertEquals("contact", BbModelLibrary.Model.parse("no_contact", temporaryDirectory, sample, 3L).pantograph().error());
		assertEquals(2, good.skin().timeAt(1000));
	}

	@Test
	void pantographAdjustmentsPersistIndependentlyAndAcceptOldSaves() {
		var zero = PantographModelTransform.IDENTITY;
		var tag = new CompoundTag();
		tag.putString("OmiyaPantographModel", "legacy");
		assertEquals(zero, PantographModelTransform.read(tag));
		assertEquals(zero, PantographModelTransform.read(null));
		var pose = zero.adjust(false, 0, 16).adjust(false, 0, 1).adjust(false, 1, -1).adjust(false, 2, -16)
				.adjust(true, 0, -15).adjust(true, 1, 15).adjust(true, 1, 1).adjust(true, 2, -1);
		assertEquals(new Axes(17, -1, -16), pose.offset());
		assertEquals(new Axes(-15, 16, -1), pose.rotation());
		pose.write(tag);
		assertEquals(pose, PantographModelTransform.read(tag));
		assertEquals(pose, pose.adjust(true, 0, Integer.MIN_VALUE));
		assertEquals(pose, pose.adjust(false, 3, 1));
		assertEquals(new PantographModelTransform(Axes.ZERO, pose.rotation()), pose.adjust(false, 1, 0));
		assertEquals(new PantographModelTransform(pose.offset(), Axes.ZERO), pose.adjust(true, 1, 0));
		tag.putIntArray("OmiyaPantographTransform", new int[]{1, 2});
		assertEquals(zero, PantographModelTransform.read(tag));
		tag.putIntArray("OmiyaPantographTransform", new int[]{999, -999, 0, -999, 999, 0});
		var clamped = PantographModelTransform.read(tag);
		assertEquals(new Axes(256, -256, 0), clamped.offset());
		assertEquals(new Axes(-180, 180, 0), clamped.rotation());
		assertEquals(clamped, clamped.adjust(false, 0, 16).adjust(true, 0, -15));
		zero.write(tag);
		assertEquals(1, tag.size());
		assertEquals("legacy", tag.getString("OmiyaPantographModel"));
	}

	@Test
	void modelTurnsAroundItsOwnOriginAndOffsetFollowsMountFacing() throws Exception {
		var json = JsonParser.parseString(Files.readString(Path.of("examples/cee-single-arm.bbmodel"))).getAsJsonObject();
		var skin = BbModelLibrary.Model.parse("single", temporaryDirectory, json, 1L).pantograph().skin();
		var placement = new PantographModelTransform(new Axes(8, 16, -4), new Axes(0, 90, 0));
		for (Direction facing : Direction.Plane.HORIZONTAL) {
			var original = new PoseStack();
			skin.applyMount(facing, PantographModelTransform.IDENTITY, original);
			var adjusted = new PoseStack();
			skin.applyMount(facing, placement, adjusted);
			var expectedOrigin = original.last().pose().transformPosition(new Vector3f(.5f, 1f, -.25f));
			var expectedTip = original.last().pose().transformPosition(new Vector3f(.5f, 1f, -1.25f));
			assertTrue(expectedOrigin.equals(adjusted.last().pose().transformPosition(new Vector3f()), 1e-5f));
			assertTrue(expectedTip.equals(adjusted.last().pose().transformPosition(new Vector3f(1, 0, 0)), 1e-5f));
		}
	}

	@Test
	void failedGeometryVisitUnwindsNestedPoses() throws Exception {
		var model = BbModelLibrary.Model.parse("nested", temporaryDirectory, readFixture("/bbmodel/generic-complete.bbmodel"), 1L);
		var visitorType = nestedClass("Visitor");
		var error = new IllegalStateException("interrupted draw");
		var visitor = java.lang.reflect.Proxy.newProxyInstance(getClass().getClassLoader(), new Class<?>[]{visitorType},
				(proxy, method, args) -> switch (method.getName()) {
					case "include" -> true;
					case "element" -> throw error;
					default -> null;
				});
		var visit = model.getClass().getDeclaredMethod("visit", PoseStack.class, BbModelAnimation.class,
				double.class, org.joml.Matrix4f.class, visitorType);
		visit.setAccessible(true);
		var pose = new PoseStack();
		pose.translate(2, 3, 4);
		var initial = new org.joml.Matrix4f(pose.last().pose());
		var thrown = org.junit.jupiter.api.Assertions.assertThrows(java.lang.reflect.InvocationTargetException.class,
				() -> visit.invoke(model, pose, null, 0.0, null, visitor));
		assertEquals(error, thrown.getCause());
		assertTrue(pose.clear());
		assertEquals(initial, pose.last().pose());
	}

	private Object parseMinimalModel(JsonObject texture, JsonObject resolution) throws Exception {
		JsonObject root = new JsonObject();
		if(resolution != null) root.add("resolution", resolution);
		JsonArray textures = new JsonArray();
		textures.add(texture);
		root.add("textures", textures);
		root.add("elements", new JsonArray());
		return invokeStatic(nestedClass("Model"), "parse",
				new Class<?>[] {String.class, Path.class, JsonObject.class, long.class},
				"uv-fixture", temporaryDirectory, root, 17L);
	}

	private static Object parseMeshFace(String... vertexIds) throws Exception {
		JsonObject face = new JsonObject();
		JsonArray vertices = new JsonArray();
		for(String vertexId : vertexIds) vertices.add(vertexId);
		face.add("vertices", vertices);
		return invokeStatic(nestedClass("MeshFace"), "parse", new Class<?>[] {JsonObject.class}, face);
	}

	private static Object sortMeshFace(Object face, Map<String, float[]> vertices) throws Exception {
		Method sorted = face.getClass().getDeclaredMethod("sorted", Map.class);
		sorted.setAccessible(true);
		return sorted.invoke(face, vertices);
	}

	private static JsonObject texture(String key, String value) {
		JsonObject texture = new JsonObject();
		texture.addProperty(key, value);
		return texture;
	}

	private static JsonObject readFixture(String name) throws IOException, URISyntaxException {
		try(Reader reader = Files.newBufferedReader(
				Path.of(BbModelLibraryParsingTest.class.getResource(name).toURI()), StandardCharsets.UTF_8)) {
			return JsonParser.parseReader(reader).getAsJsonObject();
		}
	}

	private static Class<?> nestedClass(String simpleName) {
		for(Class<?> candidate : BbModelLibrary.class.getDeclaredClasses()) {
			if(candidate.getSimpleName().equals(simpleName)) return candidate;
		}
		throw new AssertionError("missing nested class " + simpleName);
	}

	@SuppressWarnings("unchecked")
	private static <T> T field(Object target, String name) throws ReflectiveOperationException {
		Field field = target.getClass().getDeclaredField(name);
		field.setAccessible(true);
		return (T)field.get(target);
	}

	@SuppressWarnings("unchecked")
	private static <T> T invokeLibrary(String name, Class<?>[] parameterTypes, Object... arguments)
			throws ReflectiveOperationException {
		return (T)invokeStatic(BbModelLibrary.class, name, parameterTypes, arguments);
	}

	@SuppressWarnings("unchecked")
	private static <T> T invokeStatic(Class<?> owner, String name, Class<?>[] parameterTypes, Object... arguments)
			throws ReflectiveOperationException {
		Method method = owner.getDeclaredMethod(name, parameterTypes);
		method.setAccessible(true);
		return (T)method.invoke(null, arguments);
	}

	@SuppressWarnings("unchecked")
	private static <T> T invoke(Object target, String name) throws ReflectiveOperationException {
		return invoke(target, name, new Class<?>[0]);
	}

	@SuppressWarnings("unchecked")
	private static <T> T invoke(Object target, String name, Class<?>[] parameterTypes, Object... arguments)
			throws ReflectiveOperationException {
		Method method = target.getClass().getDeclaredMethod(name, parameterTypes);
		method.setAccessible(true);
		return (T)method.invoke(target, arguments);
	}
}
