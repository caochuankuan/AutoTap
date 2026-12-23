# AutoTap

**中文** | [English](./README_EN.md)

AutoTap 是一个面向 Android 的轻量化界面自动化工具，内置 **无障碍**、**Shizuku**、**Root** 三种执行模式，共用同一套流程编排与节点匹配引擎，用于打开应用/指定 Activity、按文案查找点击、自动滚动重试与处理临时广告弹窗。

## 功能特性

- **三种执行模式**：
  - `无障碍`：基于 `AccessibilityService` 读取界面节点并执行 `ACTION_CLICK` / 手势点击，响应快，无需电脑或 Root；可启动 `exported="true"` 且无额外权限保护的 Activity。
  - `Shizuku`：通过 `dev.rikka.shizuku` 在 Shizuku 权限下运行 `am start`、`uiautomator dump` 与 `input`。
  - `Root`：通过 `su -c`（uid 0）执行命令，可直接拉起 `exported="false"` 的内部 Activity。
- **流程编排**：
  - 支持多流程管理（新建、切换、删除）与本地持久化。
  - 支持 4 种步骤：`打开应用`、`查找并点击`、`等待`、`返回`，支持上移/下移/编辑/删除。
  - 「打开应用」使用单一输入框，同时支持 `pkg`、`pkg/.SubActivity` 和 `pkg/full.Activity$Inner`；内置「选应用」和「选 Activity」选择器（支持搜索、`exported` 过滤与标签展示）。
- **智能查找与防干扰**：
  - 匹配优先级：精确 `text` > 精确 `contentDesc` > 包含 `text` > 包含 `contentDesc` > `viewId`，同时优先可点击节点并惩罚超大容器。
  - 当前屏未找到时自动向下滚动，依据页面指纹（文案 + 顶部坐标）判断是否到底，受最大滚动次数和单步超时限制。
  - 可选步骤：单个「查找并点击」支持开启「找不到跳过（可选）」，超时仅记录警告并继续后续步骤。
  - 弹窗/广告守卫：全局可配置关闭词（默认 `跳过`、`我知道了`、`暂不更新`、`以后再说`、`下次再说`、`不再提示`），精确匹配并自动避开当前步骤目标词；支持设置每步最多自动关闭次数防死循环。
- **悬浮取词球**：
  - 前台悬浮球服务（可拖拽），切到目标 App 后点击球体会自动隐藏一帧并抓取当前页节点，支持关键词筛选、可点击标记，点选即可直接追加为点击步骤。
- **Live Updates 实时进度通知**：
  - 运行期间通过 `NotificationCompat.ProgressStyle` 与 `setRequestPromotedOngoing(true)` 展示当前步骤和进度，并用 `Canvas` 绘制进度 Bitmap 图标（例如 `1/5`）。
- **导入与导出**：
  - 统一 JSON 协议（`version: 1`），支持导出当前流程或全部流程、可选是否附带弹窗守卫配置，支持复制 JSON、系统分享与 SAF 导出/导入 `.json` 文件（无需存储权限）。
  - 导入时自动识别单条或多条流程并重新生成 ID，默认追加（同名自动加 `(2)` 后缀），也可选择替换全部流程或按需覆盖守卫配置。

## 界面与使用

1. **顶栏状态胶囊**：显示当前模式与就绪状态，待配置时点击可直接跳去开启/授权；就绪时点击或点右上角 `⋮` 打开菜单。
2. **更多菜单（`⋮`）**：按「执行模式 / 流程管理 / 工具与说明」分组，包含无障碍/Shizuku/Root 切换、刷新状态、新建流程、导入/导出、删除当前流程、悬浮取词球开关、弹窗守卫设置、关于与使用说明。
3. **执行日志**：底部暗色终端区实时显示每一步耗时、匹配坐标、守卫触发和错误原因，支持一键清空。
4. **授权说明**：
   - 无障碍模式：在系统「无障碍」设置中开启「AutoTap 无障碍执行器」。
   - Shizuku 模式：先启动 Shizuku 服务，再在应用内申请授权。
   - Root 模式：在 Magisk / KernelSU 中给 AutoTap 放行 `su` 权限。
   - 悬浮取词球：首次开启会跳转至「显示在其他应用上层」权限页。
   - 实时通知：建议允许通知权限，并在系统应用通知设置中确认实时活动/通知提升开关（若 ROM 提供该选项）。

## 环境与构建

- `compileSdk` / `targetSdk`: `37`（Android 17）
- `minSdk`: `26`
- `AGP`: `9.3.1`（内置 Kotlin 支持）
- `Gradle`: `9.6.1`
- `Compose Compiler Plugin`: `2.4.0`
- `JDK`: `17+`（当前开发机使用 Android Studio 自带 JBR 21）

项目未内置 `gradlew`，请使用本机 Gradle 9.6.1 执行构建和测试：

```bash
# 运行单元测试并构建 Debug / Release 包
gradle --no-daemon testDebugUnitTest assembleDebug assembleRelease

# 仅构建 Release 包（已启用 R8 混淆、优化与资源压缩）
gradle --no-daemon assembleRelease
```

### 签名配置

`debug` 和 `release` 默认共用 `keystore.properties` 指向的 `app/release.jks`：

```properties
storeFile=app/release.jks
storePassword=<your-store-password>
keyAlias=<your-key-alias>
keyPassword=<your-key-password>
```

`*.jks`、`*.keystore`、`keystore.properties` 已在 `.gitignore` 中忽略，请勿提交到版本库。如果拉取代码后没有本地签名文件，可自行用 `keytool` 生成并创建 `keystore.properties`。

## 自动发布（GitHub Actions）

仓库已配置 [.github/workflows/release.yml](./.github/workflows/release.yml)，支持在推送 `v*` 标签或手动触发 `workflow_dispatch` 时自动运行单元测试、构建并签名 Release APK（已开启 R8 混淆、优化与资源压缩），然后发布到 [GitHub Releases](https://github.com/caochuankuan/AutoTap/releases)。

需要预先在仓库 `Settings -> Secrets and variables -> Actions` 中配置以下 4 个 Secrets：

- `KEYSTORE_BASE64`：`release.jks` 的 Base64 字符串
- `KEYSTORE_PASSWORD`：签名库密码（`storePassword`）
- `KEY_ALIAS`：密钥别名（`keyAlias`）
- `KEY_PASSWORD`：密钥密码（`keyPassword`）

发布新版本示例：

```bash
git tag v1.0.1
git push origin v1.0.1
```

## 目录结构

```text
app/src/main/java/com/autotap/app/
├── MainActivity.kt              # 主界面、顶栏与更多菜单、SAF/分享/权限回调
├── MainViewModel.kt             # 状态管理、流程/守卫持久化、悬浮球桥接、导入导出
├── model/
│   └── AutomationModels.kt      # 模式、步骤、节点、守卫配置、LaunchTarget 解析
├── data/
│   ├── FlowCodec.kt             # JSON 导入导出编解码与校验
│   └── FlowRepository.kt        # SharedPreferences 持久化与预设流程
├── backend/
│   ├── AutomationBackend.kt     # 后端统一接口
│   ├── FlowRunner.kt            # 线性流程执行、滚动重试、可选步骤与弹窗守卫
│   ├── NodeMatcher.kt           # 节点打分匹配、守卫精确匹配与页面指纹
│   ├── UiDumpParser.kt          # uiautomator XML 解析
│   ├── AutoTapAccessibilityService.kt
│   ├── AccessibilityAutomationBackend.kt
│   ├── ShellAutomationBackend.kt
│   ├── ShizukuAutomationBackend.kt
│   ├── RootAutomationBackend.kt
│   ├── ProcessUtils.kt          # 进程与 ShizukuRemoteProcess 超时处理
│   ├── FloatingPickerService.kt # 前台悬浮取词球与选词面板
│   ├── PickerBridge.kt          # 服务与 ViewModel 状态通信
│   └── LiveUpdateNotifier.kt    # Live Updates 进度通知与 Bitmap 图标绘制
└── ui/
    ├── theme/Theme.kt           # 色彩、字号与圆角体系
    └── components/
        ├── AutoTapControls.kt   # 自定义分段控件、弹窗、输入框、开关与按钮
        ├── StepEditorDialog.kt  # 步骤编辑、应用选择与 Activity 选择弹窗
        ├── FlowDialogs.kt       # 新建流程、弹窗守卫、关于与使用说明弹窗
        └── TransferDialog.kt    # 导入/导出弹窗
```

## 已知限制

- `uiautomator dump` 与无障碍仅能获取当前已加载的节点树（`RecyclerView` / `LazyColumn` 未滚动到的条目需依赖向下滚动查找）。
- 纯自绘界面（Canvas、游戏、部分 WebView/Flutter 页面）可能无法读取到文本节点，当前版本未内置 OCR 兜底。
- `Shizuku/Root` 模式下若页面持续播放动画，`uiautomator dump` 可能耗时变长或偶发失败（已内置 2 次重试）。
- 无障碍模式无法启动 `exported="false"` 或受系统权限保护的 Activity，此类页面需切换至 Root 模式（或 Root 权限的 Shizuku）。
- 节点匹配暂未过滤屏外坐标，若页面使用 `ScrollView` 提前渲染屏外节点，可能会尝试点击屏外位置。

## 相关文件

- [proguard-rules.pro](./app/proguard-rules.pro)：保留反射调用的 `Shizuku.newProcess` 及相关类，确保 Release 混淆后 Shizuku 模式正常。
- 单元测试位于 `app/src/test/`，覆盖节点匹配与守卫避让（`NodeMatcherTest`）、启动组件解析（`LaunchTargetTest`）及 JSON 导入导出校验（`FlowCodecTest`）。

## 开源协议

本项目基于 [GNU General Public License v3.0 (GPL-3.0)](./LICENSE) 开源。
