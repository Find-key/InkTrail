# InkTrail（墨辙）核心工程与数据架构说明

本文档面向接手后端逻辑、存储层、分页引擎或 CI/CD 发布流程的 Agent，概述关键契约与不变量。

---

## 1. 纯 Kotlin 核心引擎（`engine/`）

> **铁律**：`app/src/main/java/com/inktrail/reader/engine/` 下禁止出现任何 `android.*` / `androidx.*` import，所有模块均可通过 JVM 单元测试离线验证。

| 模块 | 文件 | 核心职责与关键逻辑 |
| :--- | :--- | :--- |
| 编码探测 | `engine/encoding/CharsetDetector.kt` | 基于 `juniversalchardet` + BOM 校验自动识别 UTF-8 / GBK / GB18030 / UTF-16 / Big5 |
| 流式分章 | `engine/splitter/ChapterSplitter.kt` | 缓冲字节流单遍扫描，按行记录精确 `[startByteOffset, endByteOffset)`；无目录或单章超 64KB 时按 24–32KB 在换行边界兜底切分，防多字节截断 |
| 文本清洗 | `engine/cleaner/TextCleaner.kt` | 4 项可开关清洗规则：合并多余空行、修复异常硬换行、中西文与数字混排加空隙、正文段首缩进规范 |
| 逻辑分页 | `engine/paginator/Paginator.kt` | 依赖 `MeasureCallback`（UI 层由 `ComposeTextMeasureCallback` 实现）将清洗后文本按视口切分为 `PageSlice`，并提供 `findPageIndexForOffset` 锚点定位 |
| 区间批注 | `engine/annotation/HighlightIntervalManager.kt` | 半开区间 `[startOffset, endOffset)` 管理：同色重叠/首尾相接自动合并、异色覆盖裁剪、局部擦除拆分 |
| 防剧透检索 | `engine/search/BookSearchEngine.kt` & `SpoilerFreeFilter` | 严格过滤 `(chapterIndex < anchor.chapterIndex) || (chapterIndex == anchor.chapterIndex && endOffset <= anchor.charOffset)` |

---

## 2. 数据层与持久化契约（`data/` & `domain/`）

### 2.1 Room 数据库（[InkTrailDatabase.kt](app/src/main/java/com/inktrail/reader/data/local/db/InkTrailDatabase.kt)）
- 数据库名：`inktrail.db`（当前 `version = 2`，`exportSchema = false`，已配置 `MIGRATION_1_2` 自动向 `books` 表新增可空字段 `coverPath`）。
- 三张表：`books`（`BookEntity`，含 `currentChapterIndex`、`currentCharOffset`、`charsetName`、`coverPath` 等）、`chapters`（`ChapterEntity`，记录每章 `startByteOffset` / `endByteOffset`，级联删除）、`annotations`（`AnnotationEntity`，存储划线与书签区间及笔记）。
- 若后续业务升级需要修改表结构，需妥善处理 Room Migration（避免直接破坏用户本地已有藏书索引）。

### 2.2 文件存储与流式读取
- `AndroidBookFileStorage`：通过 SAF 读取后拷贝至 `context.filesDir/books/{bookId}.txt`，规避 URI 临时权限失效；自定义封面图片压缩（最大边 720px JPEG）存储于 `context.filesDir/covers/`，并在重置或删书时自动清理旧文件。
- `FileChannelChapterReader`：按需定位 `[startByteOffset, endByteOffset)` 字节区间解码为单章文本，对丢失文件抛出 `BookFileMissingException`（UI 层提供移除失效记录兜底）。

### 2.3 DataStore 阅读偏好（[ReaderPreferencesDataStore.kt](app/src/main/java/com/inktrail/reader/data/local/prefs/ReaderPreferencesDataStore.kt)）
- 存储名：`reader_preferences`。
- 除基础字号/行距/边距/段间距/主题/清洗开关/焦点行/防剧透外，v1.2.0 新增键：
  - `font_family_name`（默认 `WENKAI`）
  - `page_turn_mode`（默认 `SLIDE`）
  - `volume_key_page_turn`（默认 `true`）
  - `justified_alignment`（默认 `true`）
  - `show_paper_texture`（默认 `true`）
  - `show_bottom_progress_line`（默认 `false`，可选开启底部进度细线）
  - `reader_brightness`（默认 `-1f` 跟随系统，自定义范围 `0.05f..1.0f`）
  - `use_dynamic_color`（默认 `true`，Android 12+ Material You 动态取色）
  - `eink_mode`（默认 `false`，全局墨水屏高对比模式）

---

## 3. 分页缓存与重排锚点机制（重要不变量）

- `ReaderViewModel` 维护 `ChapterLruCache(maxCapacity = 3)`，预加载当前章及前后各 1 章，保证 `HorizontalPager` 跨章滑动零卡顿且内存可控。
- 缓存命中条件：`cached.cleanerOptions == cleanerOptions && cached.paginationSpec == spec`。
- `PaginationSpec` 包含：`contentWidthPx`、`contentHeightPx`、`fontSizeSp`、`lineHeightMultiplier`、`horizontalMarginDp`、`paragraphSpacingDp`、`fontFamily`、`justifiedAlignment`。
- 修改清洗开关导致 `cleanedText` 变化时，`ReaderViewModel.remapAnchorForTextChange` 会按上下文文本片段 + 比例映射迁移 `anchorCharOffset`，确保当前阅读句不漂移。
- 修改正文样式时，[ComposeTextMeasureCallback.kt](app/src/main/java/com/inktrail/reader/ui/reader/ComposeTextMeasureCallback.kt) 与 `ReaderPageCanvas` 必须共用同一份 `bodyTextStyle`（含 `fontFamily`、`textAlign`、`fontSize`、`lineHeight`）以及相同的 `paragraphSpacingPx` / `blankLineHeightPx`，做到测量与绘制像素级一致。

---

## 4. 构建与 CI/CD 发布（[.github/workflows/release.yml](.github/workflows/release.yml)）

- **依赖注入**：[AppModule.kt](app/src/main/java/com/inktrail/reader/di/AppModule.kt) 使用 Hilt `@Singleton` 绑定全部引擎、Room DAO、DataStore 与 Repository。
- **自动发布触发**：推送 `v*` 标签或手动 `workflow_dispatch`，环境为 `ubuntu-latest` + JDK 21 + Android SDK。
- **流水线步骤**：
  1. `./gradlew testDebugUnitTest --no-daemon --stacktrace`
  2. 签名准备：若仓库配置了 `KEYSTORE_BASE64`、`KEYSTORE_PASSWORD`、`KEY_ALIAS`、`KEY_PASSWORD` Secrets 则解码正式密钥；否则使用 `keytool` 生成临时 PKCS12 密钥。
  3. 通过 `-Pandroid.injected.signing.*` 参数调用 `./gradlew assembleRelease`，输出 `InkTrail-${TAG}.apk` 与 `.sha256` 至 GitHub Release。
- **发布注意点**：当前 `app/build.gradle.kts` 中 `release` 构建 `isMinifyEnabled = false`。若后续开启 R8 混淆（`true`），务必在 `app/proguard-rules.pro` 补全并实测 Room / Hilt / `juniversalchardet` 混淆规则。
