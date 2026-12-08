# InkTrail（墨辙）Agent 开发与交接指南

本文档为接手 `InkTrail` 仓库的 AI Agent 提供架构红线、环境基线、模块入口与常见踩坑提示。当前实时工作区进度、未提交变更与下一步待办请同步查阅 [docs/HANDOFF.md](docs/HANDOFF.md)。

---

## 1. 项目定位与核心亮点

**InkTrail（墨辙）** 是一款专注本地 `.txt` 长篇离线阅读的原生 Android 应用（包名 `com.inktrail.reader`），设计美学为**“现代纸墨风 + 霞鹜文楷”**，核心工程能力包括：
1. **百兆大文件秒开与流式加载**：SAF 导入拷贝至应用私有目录，单遍流式扫描记录章节字节偏移；阅读时通过 `FileChannel` 按章按需解码，配合 3 章 LRU 缓存（[ChapterLruCache.kt](app/src/main/java/com/inktrail/reader/ui/reader/ChapterLruCache.kt)）。
2. **字符偏移锚点分页**：阅读进度持久化在 `(currentChapterIndex, currentCharOffset)`，调整字号、字体、行距、边距、对齐或清洗规则重排后自动锚定回原句。
3. **可控排版清洗与护眼质感**：自动探测编码（`juniversalchardet`），内置 4 项可独立开关的排版清洗规则、5 套护眼纸色主题、内置 `LXGWWenKaiLite-Regular.ttf`、焦点行防走神模式、边缘滑动调亮度与音量键翻页。
4. **区间化划线批注与防剧透检索**：同色区间合并/异色覆盖/局部擦除拆分；全书检索与批注列表支持防剧透进度截断。

---

## 2. 不可违背的工程红线

1. **构建基线严禁破坏**（详见 [gradle/libs.versions.toml](gradle/libs.versions.toml) 与 [app/build.gradle.kts](app/build.gradle.kts)）：
   - AGP `9.1.1` 内置 Kotlin `2.2.10`：**严禁**添加 `org.jetbrains.kotlin.android` 插件。
   - 保持 `compileSdk = 37`（minorApiLevel 1）、`targetSdk = 36`、`minSdk = 26`、`JavaVersion.VERSION_11` 与 JDK 21 Gradle Daemon 基线（见 [gradle/gradle-daemon-jvm.properties](gradle/gradle-daemon-jvm.properties)）。
   - 纯 Jetpack Compose + Material 3（严禁引入传统 XML 视图布局），依赖注入使用 Hilt + KSP（严禁使用 `kapt`）。
2. **分层边界严禁跨越**：
   - `app/src/main/java/com/inktrail/reader/engine/` 为**纯 Kotlin 核心引擎层**，**严禁**引入任何 `android.*` 或 `androidx.*` 依赖，保证全部核心算法可在本地 JVM 离线单测。
   - **禁止**将整本 TXT 一次性读入内存 `String` 或使用 `Text` + `verticalScroll` 渲染整本书。
3. **排版重排不变量**：
   - 若新增任何会影响文字折行或段落高度的偏好项（如字体族、两端对齐、字距等），**必须**同步加入 `PaginationSpec`（[ChapterLruCache.kt](app/src/main/java/com/inktrail/reader/ui/reader/ChapterLruCache.kt)）及 `ReaderViewModel.observeBookAndPreferences` 的 `paginationInputsChanged` 判定中，否则切换设置不会触发分页缓存失效与重排。
4. **仓库隐私边界**：
   - [SPEC.md](SPEC.md)（已写入 `.gitignore`）与 [docs/HANDOFF.md](docs/HANDOFF.md)（已写入 `.git/info/exclude`）仅作本地规范与交接参考，切勿强行提交到远程公开仓库。

---

## 3. 目录与关键文档索引

```text
InkTrail/
├── AGENTS.md                        # 本文件：Agent 快速接手入口与开发红线
├── SPEC.md                          # 本地原始需求规范（.gitignore 已忽略）
├── README.md                        # 对外仓库介绍（含 docs/screenshots/ 三图）
├── docs/
│   ├── HANDOFF.md                   # 当前工作区状态、未提交变更、阻塞与待办
│   ├── UI_DESIGN_SYSTEM.md          # 现代纸墨风设计系统、手势与 Compose 避坑指南
│   ├── ENGINEERING_NOTES.md         # 核心引擎、Room/DataStore Schema 与 CI 发布说明
│   └── screenshots/                 # README 展示截图（bookshelf / reader / search）
└── app/src/main/java/com/inktrail/reader/
    ├── engine/                      # 纯 Kotlin：encoding / splitter / cleaner / paginator / annotation / search
    ├── data/                        # Room / DataStore / SAF 存储 / FileChannel 读取 / Repository 实现
    ├── domain/                      # 领域模型 / Repository 接口 / UseCase
    ├── di/                          # Hilt DI 模块（EngineAndStorageModule / RepositoryBindingsModule）
    └── ui/                          # theme / components / navigation / bookshelf / reader
```

---

## 4. 构建与测试命令

在 Windows 环境（PowerShell）下执行验证：

```powershell
# 运行全部 JVM 单元测试 + 构建 Debug APK
.\gradlew.bat testDebugUnitTest assembleDebug --no-daemon --offline --console=plain
```

> **Windows 沙箱提示**：若在受限沙箱中运行 `.\gradlew.bat` 遇到卡死或无法读取 `C:\Users\key\.gradle` / Android SDK（`local.properties`），可放行沙箱后执行；常规业务与单测校验优先加 `--offline` 避免无谓网络探测。
> 若需执行 `git` 操作（`.git/` 目录写权限）或远程访问，同样需注意工作区外权限边界。

---

## 5. Compose UI 关键踩坑记录

- **可点击 `Surface` 与 `Modifier.border` 双层框问题**：Material 3 的 `Surface(onClick = ...)` 会自动注入 `48.dp` 最小触摸热区（`minimumInteractiveComponentSize`），若同时在 `modifier` 中传入 `.border(...)`，边框会画在外层 `48.dp` 框上而背景色画在内层胶囊上，造成“两层框”与高度膨胀。**规范做法**：带边框的可点击胶囊/标签统一使用 `Box(modifier = Modifier.clip(...).background(...).border(...).clickable(...))`（参见 [TypographySettingsSheet.kt](app/src/main/java/com/inktrail/reader/ui/reader/components/TypographySettingsSheet.kt)）。
- **自定义滑块规范**：项目统一使用 [InkSlider.kt](app/src/main/java/com/inktrail/reader/ui/components/InkSlider.kt) 替代 Material 3 默认 `Slider`（M3 默认带粗圆点与竖条滑块，破坏纸墨阅读质感）。
- **实体音量键拦截**：[MainActivity.kt](app/src/main/java/com/inktrail/reader/MainActivity.kt) 通过 `LocalVolumeKeyInterceptor` 提供音量键拦截能力，仅在阅读页处于前台且无弹窗/面板遮挡时接管上下翻页，退出阅读页时通过 `DisposableEffect` 释放处理器。
