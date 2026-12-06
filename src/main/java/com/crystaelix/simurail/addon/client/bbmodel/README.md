# BBModel client library

`BbModelLibrary` is a client-side loader for Blockbench **generic** `.bbmodel`
files. Its mesh parsing follows Armourer's Workshop's `BlockBenchPackReader`,
`BlockBenchMesh`, and `BlockBenchMeshFace`. It supports cuboid and polygon mesh
elements (including local mesh vertices positioned by the element origin), nested outliner groups,
including Blockbench 5.x files whose group metadata is stored in a separate
top-level `groups` table and referenced by UUID from `outliner`,
Blockbench's three-axis element rotations (plus the legacy angle/axis form),
per-group rotations, face UV quarter-turns, `inflate`, visibility/export flags,
embedded `data:image/png;base64,...` textures, and textures next to the model
file. Invalid files are rejected with an `IOException`
describing the file and validation error.

The loader is deliberately independent of the physics and menu code. A caller
can import a file, store the returned id in its own option/NBT data, and render
it from a renderer:

```java
String id = BbModelLibrary.importFile(path);
BbModelLibrary.render(id, poseStack, bufferSource, packedLight, overlay);
```

`importFile` only accepts regular files up to 8 MiB. Embedded textures and
external texture files use the same limit. Model ids are derived from the file
name and restricted to lower-case letters, digits, `_`, `-`, and `.`.
Importing the same normalized path again replaces its model while preserving
the original id.

`loadConfiguredModels()` scans the client game directory at
`config/omiya_simurail/models/**/*.bbmodel`. The free-bogey GUI can import a
selected file with `importPersistentFile`, create and open that directory,
reload it on demand, and present every successfully parsed model in a
scrollable selector. Each file is isolated during scanning, so an unreadable or
malformed model is skipped without preventing later files from loading. The
first entry explicitly selects the built-in generated
axles. A saved id that is missing locally remains visible as a missing entry
and falls back to the generated appearance until its file is restored. Models
without a usable textured face, including degenerate polygon meshes, also fall
back to the generated appearance.
Directly placed files also use a filename plus SHA-256 prefix. Models without
external textures keep the legacy raw model-byte hash; when safe relative
external textures are used, their paths and bytes are included so adding
another same-name file cannot renumber ids stored in bogies or blueprints.
Two matching model files with different external texture bytes remain
separate; the selector shows a short hash to distinguish such entries.
Embedded `data:image/...` sources are authoritative and stale adjacent paths
are ignored for both copying and the hash.

`importPersistentFile(path)` copies a selected model into a
content-addressed subdirectory below the configured location and copies safe
relative external textures beside it. The copied model receives an id of the
form `<safe-name>-<sha256-prefix>`; importing the same model and referenced
texture bytes again reuses the same directory, while changed model or texture
content gets a new id. Absolute texture
paths and `..` escapes are ignored. The current integration can call
`BbModelLibrary.clear()` before a resource/config reload to release all
generation-scoped SimpleTexture resources. The required in-memory client pack exposes the
base PNG and matching LabPBR companions to Iris. Releasing the generation also removes
these resources on the render thread.

Looping Generic `animations` are parsed as linear position/rotation/scale
keyframes on group or element UUIDs. Molang and bezier handles are ignored.
`render(id, pose, buffers, light, overlay, animation, time)` samples the named
clip (or the first playable loop). Fully-free bogies drive `time` from carriage
`visualSpeed` through `FreeBogeyAnimationClock`.

The model is rendered in Blockbench pixel coordinates with a `1/16` scale,
using the cutout or translucent entity pass selected from the base image alpha. Polygon faces are triangulated as a fan
and use the per-vertex UV map supplied by Generic exports. Imports are bounded
to 512 elements, 8192 mesh vertices/faces per element, and 64 vertices per
face. Place the desired model origin and any additional translation/rotation
on the caller's `PoseStack`.

## Synchronization
Bogey NBT still stores only `bbmodel_id`. On a multiplayer server the importing
client offers that id; if the server does not yet have the package it asks the
client to upload a zip of `config/omiya_simurail/models/<id>/` in 16 KiB
chunks. The server writes it to its own `config/omiya_simurail/shared/<id>/`.
Other clients that cannot resolve the id request it from the server and install
the files into their local models folder. Missing ids still skip rendering until
the download finishes. Path traversal, non-id names, and payloads over 8 MiB
are rejected. Admin-copied packages in the server shared folder are also
served.

Since Astra1.0.20, Sable Photomancy blueprints preserve the containing physics
bogey's complete `options.type.extra` and embed each referenced persistent model
package once, including external textures. Export reads server `shared/<id>`
first, then local `models/<id>`; missing packages fail export with an error.
Each package retains the 8 MiB/97-file limits and the blueprint's combined
compressed model archives are limited to 12 MiB (the blueprint itself must still
fit Photomancy's overall limit). Placement validates and stages packages before
publishing them to the server shared folder, then serves clients through the
existing download protocol. Existing installed packages are not overwritten.
Old blueprints contain only IDs; resave the original train with the new addon
to include resources and portable links. The optional implementation is compiled
against the installed Photomancy 1.0.27 API.

## Parser regression tests

`BbModelLibraryParsingTest` runs without starting Minecraft and exercises
Generic fixtures containing cuboids, polygon meshes, nested groups, separate
Blockbench 5.x group metadata, UUID and
numeric references, rotations, UV rotation, visibility flags, persistent ids,
safe adjacent texture copying, and embedded Base64 extraction. Run it with
`./gradlew.bat bbmodelTest -PminecraftModsDir=compile-mods-sable205`.
