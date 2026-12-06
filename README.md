# OmiyaSimurailPlus

OmiyaSimurailPlus（OSP）是 Minecraft 1.21.1 的 Create Simurail 附属。你可以为物理列车选择自由转向架，调整惯量与悬挂，用 BBModel 自定义外观，并分别调整车钩、贯通道和座椅的位置。当前版本 **Astra 1.0.33-1205** 适配 **Simurail 0.1.6**。

A NeoForge add-on for Create Simurail with configurable physical bogies, wheel adhesion, suspension, coupler and gangway offsets, and BBModel support.

## 安装

1. 在 Minecraft 1.21.1 的 NeoForge 实例中安装下表所列依赖。
2. 下载 `OmiyaSimurailPlus-vAstra1.0.33-1205.jar`，放入实例的 `mods` 目录。多人游戏的客户端和服务端使用同一版本。升级时替换原有 OSP JAR，模组 ID 沿用 `simurail_brake_weakener`。[下载当前版本](https://github.com/L7Stuido/OmiyaSimurailPlus/releases/tag/vAstra1.0.33-1205)
3. 进入游戏后，打开物理转向架的设置页，点击「附属设置」调整惯量、竖向悬挂和轨缝反馈。

| 组件 | 本版验证环境 |
| --- | --- |
| Minecraft / Java | 1.21.1 / 21 |
| NeoForge | 21.1.248 |
| Create / Create Simurail | 6.0.10 / 0.1.6 |
| Sable / Simulated | 2.0.6 / 1.3.2 |
| Steam ’n’ Rails | 0.3.0-beta.2 |
| Veil | 4.x，由 Sable 提供 |

## 车钩与贯通道

- 用扳手或铁镐打开普通自动车钩的位置编辑器，调整 XYZ 偏移、钩头外观、长度和电气装备。空手点击钩舌可以开闭，点击底座可以摘钩。双头车钩在解挂后可以切换钩头。
- 本版保留长、短、加长三档。普通及 Copycat 车钩读入旧存档时，加长档沿用原来的 `1.9375` 格。编辑其他设置时也会保留 Simurail 0.1.6 自定义的钩长。
- 贯通道偏移会同步到通行碰撞。旧剪贴板中的转向架和车钩设置仍可读取。

## 模型示例

项目包含转向架和单臂受电弓的 Blockbench 模型。受电弓示例还提供姿态图和升弓动画，便于对照模型挂点与运动方向。[查看示例](examples/)

## 从源码构建

使用 JDK 21 和仓库内的 Gradle Wrapper。构建会读取本地模组依赖。将下列 JAR 放入项目根目录的 `compile-deps/`，文件名与构建脚本一致。

```text
compile-deps/
  simurail-0.1.6+mc1.21.1.jar
  sable-neoforge-1.21.1-2.0.6.jar
  simulated-neoforge-1.21.1-1.3.2.jar
  photomancy-1.0.27.jar
```

`photomancy-1.0.27.jar` 用于蓝图兼容与测试。将 Create 安装包内的 Ponder、Registrate JAR 也放入 `compile-deps/`。构建脚本会从 Create 和 Sable 自动提取 Flywheel、Veil 等内嵌依赖。通过 `minecraftModsDir` 指定开发用的模组目录，其中应包含 Create、Steam ’n’ Rails 和受电弓兼容所用的 Create: Electro Energetics 等依赖。

```powershell
.\gradlew.bat build "-PminecraftModsDir=C:/Minecraft/dev-mods"
```

产物位于 `build/libs/`。普通 JAR 用于游戏，`-sources.jar` 用于查阅源码。此版通过 91 项自动化测试，并在隔离客户端和专服中验证了设置界面、旧车钩长度迁移和偏移贯通道的碰撞。

使用 Simurail 0908 / 0908B 的旧整合包可查阅对应版本的说明与下载。[0908 版项目快照](https://github.com/L7Stuido/OmiyaSimurailPlus/tree/42246df06059b48c869b2b3012b02b49f529dd89)
