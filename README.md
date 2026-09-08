# OmiyaSimurailPlus (Simurail 0908)

NeoForge 1.21.1 附属，给 **Create Simurail 0908 / 0908B**（`f05f6d1` / `00ac242`）加自由转向架、再生制动、惯性、可选黏着限幅、悬挂覆盖、风挡/车钩偏移、BBModel 外观。

NeoForge 1.21.1 addon for **Create Simurail 0908 / 0908B**. Adds free bogies, regenerative braking, inertia, optional adhesion limiter, suspension override, gangway/coupler offsets, and BBModel appearance.

独立 jar，不改 Simurail 本体。去掉后未知 NBT 会被忽略。  
Standalone jar; unknown NBT is ignored if this addon is removed.

旧版附属源码仍在 `../Simurail-Brake-Weakener`（未适配 0908 API）。  
The pre-0908 addon source remains at `../Simurail-Brake-Weakener`.

## 目标版本 / Target

| 依赖 / Dependency | 版本 / Version |
|---|---|
| Minecraft | 1.21.1 |
| NeoForge | 21.1.x |
| Create | 6.x |
| Simurail | `0.0.0-a+mc1.21.1+f05f6d1` 或 `00ac242`（0908B 只改 motor 接触） |
| Sable | 2.x |
| Veil | 4.x |
| Steam 'n' Rails | 0.3.x（required） |

不要和旧 `OmiyaSimurailPlus` / `simurail_brake_weakener` 一起装。  
Do not install beside the old addon jar.

## 0908 适配要点 / 0908 notes

- `BogeyRenderedType` → `BogeySubtype`
- 惯性质量打在 `BoxAuxiliaryPhysicsBody` 构造参数上
- `addonAdhesionLimiterEnabled` **默认关**，避免和 0908 本体黏着叠两层
- `addonSuspensionOverrideEnabled` 默认开
- 护目镜第一行显示附属黏着开/关；关时显示本体 `slipSpeed`
- 完全自由标准轨用 `BogeyPropertyOverrides.setTrackTypesOverride` 钉标准轨

## 构建 / Build

```
.\gradlew.bat build --no-daemon
```

把 Simurail 0908 jar 放到 `compile-deps/simurail-0908.jar`（不要提交到 Git）。  
Place the Simurail 0908 jar at `compile-deps/simurail-0908.jar` (do not commit it).

产出 / output: `build/libs/OmiyaSimurailPlus-v1.0.1-0908.jar`

## 源码结构 / Layout

```
src/main/java/com/crystaelix/simurail/addon/
  SimurailBrakeWeakener.java     入口 / entry
  FreeBogeyCompat.java           菜单条目 / menu entries
  mixin/                         Simurail / Sable / Flywheel mixins
  network/                       Veil packets
  bbmodel/                       服务端模型包 / server packages
  client/bbmodel/                客户端解析 / client parser
```

自由转向架维护说明：`docs/free-bogies.md`。

## 上传 GitHub / Upload to GitHub

1. 在 GitHub 新建 **空仓库**（不要勾 README / .gitignore / license）。  
   Create an **empty** repository (no README / .gitignore / license).
2. 仓库名建议：`OmiyaSimurailPlus` 或 `simurail-brake-weakener-0908`。
3. 本机（在本目录打开终端）：

```bat
git init
git add src docs gradle gradlew gradlew.bat build.gradle settings.gradle gradle.properties README.md .gitignore
git commit -m "Initial Simurail 0908 addon source"
git branch -M main
git remote add origin https://github.com/YOUR_USER/YOUR_REPO.git
git push -u origin main
```

4. **不要提交** `.gradle/`、`build/`、`compile-deps/`、`logs/`、Simurail/Create 原版 jar。  
   **Do not commit** those folders or upstream jars.
5. Release：把 `build/libs/OmiyaSimurailPlus-v1.0.1-0908.jar` 挂到 GitHub Release，说明依赖 Simurail 0908。

若 GitHub 要登录，用 Personal Access Token 当密码，或安装 GitHub CLI：`gh auth login` 后 `gh repo create`。
