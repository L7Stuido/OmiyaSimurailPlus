# OmiyaSimurailPlus

本页源码对应 SS43 1.0.55。车辆字段、示例和跨模组调用可在[旺宫车辆接口索引](https://github.com/L7Stuido/OmiyaVehicle)查阅。自有代码采用 [GPL-3.0-only](LICENSE)，[许可范围与第三方声明](LICENSING.md)。

OmiyaSimurailPlus（OSP）是 Minecraft 1.21.1 的 Create Simurail 附属。你可以为物理列车选择自由转向架，调整惯量与悬挂，用 BBModel 自定义外观，并分别调整车钩、贯通道和座椅的位置。当前版本 **Astra 1.0.41-1205** 适配 **Simurail 0.1.6**。

A NeoForge add-on for Create Simurail with configurable physical bogies, wheel adhesion, suspension, coupler and gangway offsets, and BBModel support.

## 安装

1. 在 Minecraft 1.21.1 的 NeoForge 实例中安装下表所列依赖。
2. 下载 `OmiyaSimurailPlus-vAstra1.0.41-1205.jar`，放入实例的 `mods` 目录。多人游戏的客户端和服务端使用同一版本。升级时替换原有 OSP JAR，模组 ID 沿用 `simurail_brake_weakener`。[已发布版本](https://github.com/L7Stuido/OmiyaSimurailPlus/releases)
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

## 自定义风挡

每个车端在通道脚下放一块 OSP「自定义风挡」，面朝车外。配方为上排两片机械动力铁板，下排两块黑色羊毛，一次产出两块。默认显示一块可通行的踏板。用机械动力扳手右键踏板，绑定本车端的车钩，选择连接模式、导入整圈风挡模型，并拖动 XYZ 轴校准位置。

**只有两端绑定的车钩实际连挂，风挡才能对接。** 双端选择「连挂后主动连接」时自动接通。任一端设为手动时，连挂后空手右键任一端的踏板即可接通。摘钩后两端收回。

时装工坊「单节装配」中，进入 OSP 页的前车钩或后车钩，点击「添加绑定风挡」即可分别装配。安装格默认在车钩上方一格。[折棚示例](examples/custom-gangway.bbmodel) · [接缝与装配说明](docs/模型导入与分组.md#4-自定义风挡)

## 手动和自动发烟器

用机械动力扳手右键发烟器，在「位移」下拖动彩色箭头，在「旋转」下拖动圆环。红、绿、蓝分别对应 X、Y、Z 轴，也可以点各轴的加减按钮。每轴最多偏移 ±3 格。默认步长为 1/16 格或 1°，按住 Shift 可精调至 1/64 格或 0.1°。「重置」只清零当前模式的三轴数值。

每台发烟器独立保存位移和旋转。调整时模型、发烟点和喷射方向实时联动，已喷出的烟继续飘散。用滚轮调整上方四项烟雾参数后，点击「完成」保存。碰撞、红石和扳手交互都在原安装格，移动模型后请对准原安装格重新打开设置。

用 DriveBySable 线缆先右键 Dashpanels 开关，再右键发烟器任意一面。SOD 黑色开关选择 `signal` 通道。线缆和剪线钳可以点移位后的模型，也可以点原安装格。连接保存在安装格上，调整喷口后仍然有效。

手动发烟器收到线缆或红石信号时持续喷烟，两路都断开后停止生成新烟。自动发烟器按行驶里程排烟，有信号时暂停。需要用开关直接控制喷烟时选手动发烟器。

启用 Iris 光影时，发烟器在世界画面合成后绘制多层烟雾。主世界的烟色根据太阳高度、月相和天气估算，再按喷口周围的天空光与方块光调整。默认密度下，核心烟团和外围薄雾交替生成，每刻复用粒子的光照采样。已在 Sable 物理体上使用 Revelation-dev-AW-train 验证面板接线、开关控制和实体方块遮挡。

## CEE 单臂受电弓

潜行时持机械动力扳手右键单臂受电弓，在「受电弓位移」窗口下方点击「导入模型」，选择 Blockbench Generic 的 `.bbmodel` 即可应用。导入后，在「模型位移」「模型旋转」行点击轴名切换 X/Y/Z，用加减按钮调整这只弓的外观，按住 Shift 可大步调整。窗口上方的 XYZ 控件仍编辑整弓安装位置。未安装提供位移窗口的 ShanhaiiOmiyaDashpanels 时，同一手势打开外观窗口。每个受电弓独立保存外观。点模型名称可切换已导入模型，选「CEE 原生模型」可以恢复。手动放入 `config/omiya_simurail/models/` 的模型可通过「刷新」选用。联机共用转向架的模型传输机制。

模型需有可见贴图几何、非循环的 `raise` 动画和名为 `contact` 的组，组原点放在滑板接触面。从折叠到完全升起，组原点的高度必须持续上升。可直接导入[单臂弓示例](examples/cee-single-arm.bbmodel)。从旧版升级后，原有弓使用 CEE 原生外观，按需逐弓选择模型。自行制作过旧覆盖材质包的玩家应在资源包列表中停用它，以显示原生底座。

## 模型示例

从新建 Generic 工程到游戏内校准，请参阅[模型导入与分组教程](docs/模型导入与分组.md)。项目包含转向架、单臂受电弓和风挡的 Blockbench 模型。受电弓示例还提供姿态图和升弓动画，便于对照模型挂点与运动方向。[查看示例](examples/)

## 从源码构建

使用 JDK 21 和仓库内的 Gradle Wrapper。构建会读取本地模组依赖。将下列 JAR 放入项目根目录的 `compile-deps/`，文件名与构建脚本一致。

```text
compile-deps/
  simurail-0.1.6+mc1.21.1.jar
  sable-neoforge-1.21.1-2.0.6.jar
  simulated-neoforge-1.21.1-1.3.2.jar
  photomancy-1.0.27.jar
  ShanhaiiOmiyaDashpanels-1.1.159+neoforge1.21.1.jar
```

`photomancy-1.0.27.jar` 用于蓝图兼容与测试。将 Create 安装包内的 Ponder、Registrate JAR 也放入 `compile-deps/`。构建脚本会从 Create 和 Sable 自动提取 Flywheel、Veil 等内嵌依赖。通过 `minecraftModsDir` 指定开发用的模组目录，其中应包含 Create、Steam ’n’ Rails、DriveBySable 1.3.0、Iris 和受电弓兼容所用的 Create: Electro Energetics 等依赖。

```powershell
.\gradlew.bat build "-PminecraftModsDir=C:/Minecraft/dev-mods"
```

产物位于 `build/libs/`。普通 JAR 用于游戏，`-sources.jar` 用于查阅源码。此版通过 103 项自动化测试。隔离客户端与内置服务器验证了风挡的主动和手动连接、摘钩收回、偏移拾取、接缝碰撞和单节装配的蓝图回读。

使用 Simurail 0908 / 0908B 的旧整合包可查阅对应版本的说明与下载。[0908 版项目快照](https://github.com/L7Stuido/OmiyaSimurailPlus/tree/42246df06059b48c869b2b3012b02b49f529dd89)
