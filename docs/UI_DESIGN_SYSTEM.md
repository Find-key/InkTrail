# InkTrail（墨辙）前端设计系统与交互规范

本文档记录 InkTrail v1.2.0（现代纸墨风 × Readest 表面层级/墨水屏模式 × ReadYou Material You 融合重设计）的视觉 Token、字体排版、页面结构与 Compose 交互实现细节，供后续前端或 UI 迭代参考。

---

## 1. 品牌视觉与色彩体系

- **风格定位**：保留**现代纸墨风（Modern Ink & Paper）+ 霞鹜文楷**文化质感，同时融合 **Readest** 的「内容优先、界面退隐」三层表面层级与 **E-Ink 墨水屏一等公民模式**，以及 **ReadYou** 的 **Material You（Monet 动态取色）** 可选支持与胶囊筛选交互。
- **三层表面层级与设计 Token（[Theme.kt](app/src/main/java/com/inktrail/reader/ui/theme/Theme.kt) -> `InkDesignTokens` / `LocalInkDesignTokens`）**：
  - `windowBg → viewBg → cardBg` 扁平层级，使用 `0.8.dp`（墨水屏模式下 `1.dp`）清晰细边框替代重阴影；
  - `InkTrailTheme(darkTheme, useDynamicColor, einkMode)` 优先级：`einkMode`（纯黑白高对比） > Android 12+ `useDynamicColor`（Monet 动态色板） > 默认纸墨风色板。
- **应用级主题（[Color.kt](app/src/main/java/com/inktrail/reader/ui/theme/Color.kt) & [Theme.kt](app/src/main/java/com/inktrail/reader/ui/theme/Theme.kt)）**：
  - **日间**：`InkPaperBg (#F8F6F1)`、`InkPaperSurface (#FFFEFB)`、`InkPaperSurfaceVariant (#EEEAE0)`、`InkOutline (#E0DAD0)`、`InkPrimary (#2F506E)`、`InkSealRed (#B84A39)`、`InkTextPrimary (#1E2022)`、`InkTextSecondary (#686A6E)`。
  - **夜间**：`InkNightBg (#111318)`、`InkNightSurface (#191D24)`、`InkNightSurfaceVariant (#232933)`、`InkNightOutline (#313845)`、`InkNightPrimary (#7DA7CF)`、`InkNightSealRed (#D96B59)`、`InkNightTextPrimary (#E6E4DE)`。
  - **E-Ink 墨水屏**：`EinkBg / EinkSurface (#FFFFFF)`、`EinkSurfaceVariant (#F2F2F2)`、`EinkOutline / EinkPrimary (#000000)`、`EinkTextSecondary (#3A3A3A)`，全应用零阴影、零过场动画。
- **6 套阅读器纸色（[ReaderTheme.kt](app/src/main/java/com/inktrail/reader/domain/model/ReaderTheme.kt) -> `ReaderPalette`）**：
  1. `PAPER_WHITE`（素笺纸白）：背景 `#FAF8F3`，文字 `#1F2124`，强调 `#2F506E`
  2. `PARCHMENT`（古籍羊皮）：背景 `#F2E8D2`，文字 `#3A2D1E`，强调 `#8C4A27`
  3. `EYE_CARE_GREEN`（竹青护眼）：背景 `#D6E6D4`，文字 `#1C3021`，强调 `#2B6B46`
  4. `DEEP_NIGHT`（暗夜墨灰）：背景 `#171A21`，文字 `#DADDE3`，强调 `#7DA7CF`
  5. `OLED_BLACK`（纯黑省电）：背景 `#000000`，文字 `#C8CCD4`，强调 `#7DA7CF`（自动关闭纸纹噪点层）
  6. `E_INK`（水墨屏）：背景 `#FFFFFF`，文字 `#000000`，强调 `#000000`（纯白高对比，自动关闭纸纹与翻页动画）

---

## 2. 通用原语与字体体系

- **共用 UI 原语（[InkPrimitives.kt](app/src/main/java/com/inktrail/reader/ui/components/InkPrimitives.kt)）**：
  - `InkBoxedGroup` / `InkGroupDivider`：Readest / Adwaita 风格的带细边框分组列表容器。
  - `InkActionRow` / `InkSwitchRow`：前缀图标 + 主副标题 + 右侧控件/数值的统一行结构。
  - `InkFilterPill` & `InkGhostIconButton` & `InkTieredButton`（`PRIMARY` / `SECONDARY` / `GHOST` 三级按钮权重）。
- **内置字体文件**：[lxgw_wenkai_lite.ttf](app/src/main/res/font/lxgw_wenkai_lite.ttf)（`LXGWWenKaiLite-Regular.ttf`，v1.530，约 13.9MB）。
- **字体映射（[Type.kt](app/src/main/java/com/inktrail/reader/ui/theme/Type.kt)）**：
  - `LxgwWenKaiFontFamily`：用于书架标题、书封、章节名、弹窗标题及阅读正文默认字体。
  - `ReaderFontFamily` 枚举（[ReaderPreferences.kt](app/src/main/java/com/inktrail/reader/domain/model/ReaderPreferences.kt)）：
    - `WENKAI`（霞鹜文楷，默认）
    - `SERIF`（经典宋体 -> `FontFamily.Serif`）
    - `SANS`（现代黑体 -> `FontFamily.SansSerif`）
    - `SYSTEM`（系统默认 -> `FontFamily.Default`）

---

## 3. 书架页（`ui/bookshelf/`）

- **状态与逻辑（[BookshelfUiState.kt](app/src/main/java/com/inktrail/reader/ui/bookshelf/BookshelfUiState.kt) & [BookshelfViewModel.kt](app/src/main/java/com/inktrail/reader/ui/bookshelf/BookshelfViewModel.kt)）**：
  - 采用 **书架 / 设置** 双栏 Material 3 `NavigationBar` 主页架构（`HomeTab.BOOKSHELF` / `HomeTab.SETTINGS`）：书架页整合 Readest 式嵌入搜索框、排序/视图 Ghost 按钮簇与轻量 `InkFilterPill` 状态筛选行（`全部` / `在读` / `未读` / `已读完`），配合右下角快捷导入 `FloatingActionButton`；独立「设置」页使用 `InkBoxedGroup` 集中管理全局外观（E-Ink / Material You / 默认纸色）、默认翻页与交互、智能清洗规则及本地书库统计。
  - 默认网格模式 `isGridMode = true`（3 列自适应 `GridCells.Adaptive(minSize = 102.dp)`）。
- **实体书造型封面（`BookCoverCard` - [BookCoverArt.kt](app/src/main/java/com/inktrail/reader/ui/bookshelf/BookCoverArt.kt)）**：
  - 固定宽高比 `0.68f`，不对称书脊圆角（`topStart = 2.dp, bottomStart = 2.dp, topEnd = 8.dp, bottomEnd = 8.dp`），最左侧叠加 `10.dp` 横向渐变（黑 12% → 白 15% → 透明）模拟书脊压痕。
  - 内置 6 套低饱和度纸墨配色（宣纸米 `#EDE7DC`、竹青灰 `#D8E0DC`、黛蓝 `#2C3E50`、松烟墨 `#2B2B2E`、陶土棕 `#DFCFC2`、雾霾蓝 `#D6DEE6`），按书名 hash 稳定映射；标题使用 `FontFamily.Serif` SemiBold 居上排版（最多 3 行），下方 `24×1.dp` 细分割线，底部紧贴 `3.dp` 极简进度条。
  - 支持自定义封面图片（`book.coverPath` 存在有效文件时优先加载并保留不对称圆角、书脊光影与进度条）及长按/详情弹窗内切换配色或重置。

---

## 4. 阅读页与交互组件（`ui/reader/`）

### 4.1 主画布与人体工学交互（[ReaderScreen.kt](app/src/main/java/com/inktrail/reader/ui/reader/ReaderScreen.kt)）
- **沉浸状态栏**：正文阅读态通过 `WindowInsetsControllerCompat` 隐藏状态栏（保持 `displayCutoutPadding()` 避让挖孔区与 `navigationBarsPadding()`），呼出菜单或打开面板时显露状态栏；离开阅读页时在 `onDispose` 恢复显示。
- **左边缘亮度调节**：左侧 `28.dp` 垂直滑动热区调节 `window.attributes.screenBrightness`（`0.05f..1.0f`），同步展示居中半透明亮度反馈胶囊并持久化到 DataStore。
- **物理音量键翻页**：通过 `LocalVolumeKeyInterceptor` 仅在无弹窗/无面板/开关开启时接管 `KEYCODE_VOLUME_UP`（上一页）与 `KEYCODE_VOLUME_DOWN`（下一页）。
- **翻页动效（`PageTurnMode`）与整页联动（`ReaderPageTurner`）**：
  - 将页眉（`ReaderHeaderStrip`）与页脚（`ReaderFooterStrip`）内置于每一页 `ReaderPageCanvas` 中，彻底消除翻页时顶部与底部冻结带来的割裂感；
  - `SLIDE`（平滑平移）：基于 Jetpack Compose 原生 `HorizontalPager`（`beyondViewportPageCount = 1` 预渲染相邻页 + 同步代际锚点对齐），拥有原生惯性 Fling 与连续快速滑页手感；
  - `COVER`（覆盖翻页）：双页栈覆盖动效（拖拽期间同步追踪偏移，新页滑入覆盖旧页 / 旧页向右滑出露出底页，带左边缘阴影或墨水屏 `1.5.dp` 黑线）；
  - `NONE`（极速无动画）：点击、音量键与横向滑动均零动画瞬时切页，适合墨水屏与极速阅读。
- **微排版与纸纹**：支持 `TextAlign.Justify` 两端对齐开关、`PaperGrainOverlay` 确定性微颗粒纸纹（E-Ink 与 OLED 纯黑下关闭），以及可选的底部 `1.5.dp` 整书阅读进度细线（默认关闭，可在设置或版面细节按需开启）。

### 4.2 悬浮胶囊 HUD、排版面板与无打断批注
- **悬浮胶囊菜单 HUD（`ReaderOverlayBars`）**：
  - 遵循 Readest「内容优先、界面退隐」原则：顶部与底部均采用**离边悬浮圆角胶囊容器**（`24.dp` 圆角 + `1.dp` 细边框），点击顶栏书名/章名可直接打开目录。
  - 底部悬浮面板配备全书章节进度 `InkSlider` Scrubber：拖动时上方悬浮当前章节标题与百分比预览气泡；完成跳章后记录 `JumpReturnAnchor` 并浮现「返回跳前位置」撤销胶囊。
- **排版设置面板（[TypographySettingsSheet.kt](app/src/main/java/com/inktrail/reader/ui/reader/components/TypographySettingsSheet.kt)）**：
  - 采用 `460.dp` 限高的 **3-Tab 布局**（`样式` / `版面` / `辅助与净化`），使用 `InkBoxedGroup` + `InkSwitchRow` 分组呈现，配合低遮罩透明度（`0.16f`，E-Ink 模式下为透明）实现实时重排预览；支持 6 套阅读纸色及全球化 `E-Ink 墨水屏模式`、`Material You 动态取色` 开关。
- **无打断悬浮批注条（`FloatingSelectionToolbar`）**：
  - 长按正文拖拽选段松手后，在选区上/下方动态定位悬浮胶囊工具条：4 色圆点点击即划线、扩句、记笔记（仅此时弹出 [AnnotationDialogs.kt](app/src/main/java/com/inktrail/reader/ui/reader/components/AnnotationDialogs.kt) 的 `AddNoteForSelectionDialog`）、系统剪贴板复制、局部擦除（存在重叠高亮时显示）。
- **目录与检索**：
  - [ChapterDrawerSheet.kt](app/src/main/java/com/inktrail/reader/ui/reader/components/ChapterDrawerSheet.kt) 支持章节关键词实时过滤、定位当前章与正/倒序切换。
  - [BookSearchSheet.kt](app/src/main/java/com/inktrail/reader/ui/reader/components/BookSearchSheet.kt) 与 [AnnotationsListSheet.kt](app/src/main/java/com/inktrail/reader/ui/reader/components/AnnotationsListSheet.kt) 共用 `InkBoxedGroup` + `InkSwitchRow` 风格的「防剧透进度保护」开关，实时联动更新列表与搜索结果。

---

## 5. Compose UI 开发注意事项

1. **禁止在带边框的可点击小按钮上使用 `Surface(onClick = ..., modifier = Modifier.border(...))`**：Material 3 的 `minimumInteractiveComponentSize()` 会把 `Modifier.border` 撑到 `48.dp` 外框，与内层圆角背景错位产生“双层框”。统一改用 `Box(Modifier.clip(...).background(...).border(...).clickable(...))`（或直接复用 [InkPrimitives.kt](app/src/main/java/com/inktrail/reader/ui/components/InkPrimitives.kt) 中的组件）。
2. **自定义控件优先保持轻量**：滑块统一使用 [InkSlider.kt](app/src/main/java/com/inktrail/reader/ui/components/InkSlider.kt)，分组设置列表统一使用 `InkBoxedGroup` + `InkActionRow` / `InkSwitchRow`。
3. **剪贴板与图标**：复制功能使用 `Context.CLIPBOARD_SERVICE` 避免 Compose `LocalClipboardManager` 弃用警告；书籍/列表/返回等方向性图标优先使用 `Icons.AutoMirrored.Outlined.*`。
