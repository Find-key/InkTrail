<div align="center">

# InkTrail（墨辙）

**专注本地长篇阅读的原生 Android 离线阅读器**

现代纸墨风 × 霞鹜文楷 · 大文件流式加载 · 排版清洗与重排锚点 · E-Ink 墨水屏适配 · 防剧透检索 · EPUB/MOBI 导入 · 本地大模型辅助阅读

![Kotlin](https://img.shields.io/badge/Kotlin-2.2.10-7F52FF?logo=kotlin&logoColor=white)
![Jetpack Compose](https://img.shields.io/badge/Jetpack_Compose-Material_3-4285F4?logo=jetpackcompose&logoColor=white)
![Min SDK](https://img.shields.io/badge/Min_SDK-26-3DDC84?logo=android&logoColor=white)
![Release](https://img.shields.io/badge/Release-v1.3.0-111111)

</div>

---

## 为什么做 InkTrail

阅读几十 MB 的本地小说时，常见阅读器经常遇到几个烦人的问题：一次性加载导致卡顿甚至 OOM、老旧 GBK 文本乱码、硬换行造成满屏断句、调整字号后阅读位置跳丢；重温前面剧情搜索关键词时，还很容易被后续章节剧透。

**InkTrail** 围绕这些高频痛点设计，纯离线运行、零广告，在原生性能与阅读质感之间取得平衡。

## 界面预览

<table>
  <tr>
    <td align="center" width="20%">
      <img src="docs/screenshots/bookshelf.png" width="170" alt="书架与实体书封面" />
      <br /><sub>书架与统一搜索栏</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/book_detail.png" width="170" alt="书籍详情与封面配色" />
      <br /><sub>书籍详情与封面配色</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/settings.png" width="170" alt="全局设置与墨水屏模式" />
      <br /><sub>外观、墨水屏与默认设置</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/reader.png" width="170" alt="沉浸阅读与排版调节" />
      <br /><sub>竹青护眼与三段式排版面板</sub>
    </td>
    <td align="center" width="20%">
      <img src="docs/screenshots/search.png" width="170" alt="防剧透全书检索" />
      <br /><sub>全书检索与防剧透保护</sub>
    </td>
  </tr>
</table>

## 核心特性

### 1. 百兆大文件按章懒加载
* 导入本地文件时通过 SAF 复制至应用私有目录，单遍流式扫描记录各章起止字节偏移（无标准目录或单章过长时，自动按 `24–32KB` 在换行符边界切分，避免截断多字节字符）；EPUB/MOBI 会先解包为章节结构再进入同一流程。
* 阅读时仅通过 `FileChannel` 按需加载当前章及相邻缓存（最多保留 3 章），大文件秒开且内存占用恒定。

### 2. 编码探测与可控排版清洗
* 基于 `juniversalchardet` 结合 BOM 校验，自动识别 `UTF-8`、`GBK`、`GB18030`、`UTF-16` 等常见编码。
* 内置四项可独立开关的文本清洗规则：**合并多余空行**、**修复异常硬换行**、**中西文混排加空格**、**段首缩进规范**，随时可关闭以对照原文。

### 3. 现代纸墨风 × 实体书封面与三栏主页
* **书架 / 统计 / 设置三栏主页**：顶部整合书库实时检索、排序切换、网格/列表视图与阅读状态胶囊筛选（全部 / 在读 / 未读 / 已读完）；独立「统计」页展示单书与当日/累计阅读时长；「设置」页集中管理 **E-Ink 墨水屏全局模式**（纯白高对比、1 dp 边框、零阴影、无 Ripple 与无动画切页）、**Material You 动态取色** 与默认排版偏好。
* **统一纸墨设计系统与主题隔离**：基于 `InkDesignTokens`、`InkPrimitives`（含 `48 dp` 无障碍触控热区与可取消 `InkSlider`）及 `InkOverlays`（抽屉、底部面板、独立 Dialog 窗口、排序菜单与 Snackbar）全面统一 Paper / Dark / E-Ink 视觉表现；阅读纸色与全局 E-Ink 模式解耦，支持亮色宿主下隔离渲染深色阅读器及系统栏状态同步。
* **实体书造型封面（`BookCoverCard`）**：`0.68f` 比例与 `2/2/8/8 dp` 不对称书脊圆角，叠加左侧书脊压痕渐变与底部阅读进度条；内置 6 套低饱和度纸墨配色按书名稳定映射，并支持长按在详情卡片中切换配色或导入相册自定义封面。

### 4. 字符偏移锚点与沉浸式阅读体验
* 进度持久化锚定在 `(chapterIndex, charOffset)` 而非页码；调整字号、字体（内置 `LXGWWenKaiLite-Regular.ttf` 霞鹜文楷 / 宋体 / 黑体 / 系统默认）、行距、页边距或切换清洗规则触发重排时，自动精准定位回当前阅读句。
* 内置 **素笺纸白 / 古籍羊皮 / 竹青护眼 / 暗夜墨灰 / 纯黑省电 / 水墨屏** 6 套主题，提供 **平滑平移（`HorizontalPager`）/ 覆盖翻页 / 极速无动画** 3 种整页翻页模式，支持左边缘滑动调亮度、实体音量键翻页及 **焦点行高亮** 防走神模式。

### 5. 区间化划线批注与防剧透检索
* 长按正文滑动选段即可呼出悬浮胶囊工具栏，支持 4 色划线、扩句、记笔记、复制或局部擦除；底层区间管理器自动处理同色重叠/相接合并与异色覆盖拆分。
* 全书搜索与书签/笔记列表内置 **防剧透模式**：开启后严格按当前 `(chapterIndex, charOffset)` 截断结果，绝不泄露未读章节。

### 6. EPUB / MOBI 富文本导入
* 导入时自动探测容器格式，解包 EPUB/MOBI 提取章节结构与插图，并自动抽取封面写入书库。
* 内嵌图片通过行内占位标记参与分页与清洗，排版时与文字一同居中呈现，不会被分页逻辑截断或重复渲染。
* 富格式书籍保留原文强调信息，在阅读页以对应样式还原。

### 7. 一体化文本坐标体系
* 持久化统一采用 **SourceText 源文本坐标**，解决历史版本显示文本偏移与清洗规则不一致导致的锚点漂移。
* 纯 Kotlin `TextOffsetMapping` 提供源文本与显示文本的双向映射，正确处理 UTF-16 代理对与行内标记；数据库以 `coordSpace` 字段隔离历史数据并通过分步迁移升级。
* 阅读进度、书签、划线、防剧透过滤与全书检索跳转共用同一套坐标语义，避免跨模块偏移错乱。

### 8. 本地大模型辅助阅读
* 兼容 OpenAI 风格接口的自定义端点（可配置 Base URL / API Key / 模型名），支持明文 HTTP 端点以便接入本地推理服务。
* 提供 **无剧透剧情梗概**、**人物关系图谱** 与 **选段术语解释**，均以当前阅读锚点为上限构建上下文，绝不引用未读章节。
* 术语解释结果可一键存为书籍笔记；请求失败支持自动与手动重试。

### 9. 阅读时长统计与简繁转换
* 记录单本书、当日与累计阅读时长，书架详情与独立统计页集中呈现。
* 内置简繁双向转换词表，可在清洗选项中随时切换「繁转简 / 简转繁」，与分页缓存同步失效重排。

### 10. 焦点行与手势阅读
* **焦点行防走神模式**支持全屏环形手势调节当前行，握持手机单手拇指旋转即可逐行移动，跨页时保持连续。
* 首读引导覆盖层介绍手势与排版入口，可在设置中随时重放。
* E-Ink 模式下统一关闭翻页、弹层与滑块动画。

## 系统架构

项目采用 **MVVM + Clean Architecture** 分层设计。所有核心算法下沉至不依赖任何 Android SDK 的纯 Kotlin `engine/` 模块，可在本地 JVM 上直接运行单元测试。

```mermaid
flowchart LR
    UI["ui/\nJetpack Compose + ViewModel"] --> Domain["domain/\nModel · UseCase · Repo Interface"]
    Domain --> Data["data/\nRoom · DataStore · FileChannel"]
    Domain --> Engine["engine/ (Pure Kotlin)\nEncoding · Splitter · Cleaner\nPaginator · Interval · SpoilerFilter"]
    Data --> Engine
```

```text
app/src/main/java/com/inktrail/reader/
├── engine/   # 纯 Kotlin 核心引擎（零 Android 依赖，完整单测覆盖）
├── data/     # Room 数据库（含自定义封面字段）、DataStore 偏好、SAF 拷贝与 FileChannel 读取
├── domain/   # 领域模型、Repository 接口与业务 UseCase
├── ui/       # 书架/统计/设置主页、沉浸式阅读页、共用原语及目录/排版/搜索/批注/AI 组件
└── di/       # Hilt 依赖注入模块
```

## 技术栈与构建环境

| 维度 | 选型 / 版本 |
| :--- | :--- |
| **UI 与架构** | Jetpack Compose + Material 3（无 XML）、MVVM + Clean Architecture |
| **依赖注入与异步** | Hilt + KSP、Kotlin Coroutines + Flow |
| **本地存储** | Room（书籍、章节字节偏移、高亮与书签，schema v5）、DataStore Preferences |
| **导入格式** | TXT（编码自动探测）、EPUB、MOBI |
| **编码识别** | `com.github.albfernandez:juniversalchardet` |
| **网络与大模型** | `HttpURLConnection` + OpenAI 兼容接口（可自定义端点，纯 Kotlin JSON 解析） |
| **单元测试与 UI 验收** | JUnit 4、MockK、`kotlinx-coroutines-test`、Compose UI Instrumented Tests |
| **构建基线** | AGP `9.1.1`（内置 Kotlin `2.2.10`）、Gradle `9.3.1`、`minSdk 26` / `targetSdk 36` / `compileSdk 37` |

## 本地构建与测试

**环境要求**：JDK 11+、Android SDK Platform 37（建议使用最新版 Android Studio 打开）。

```bash
# 运行核心引擎与业务逻辑单元测试（纯 JVM 离线执行）
./gradlew testDebugUnitTest

# 运行 Compose UI 与系统栏集成测试（需连接 Android 设备或模拟器）
./gradlew connectedDebugAndroidTest

# 构建 Debug 安装包
./gradlew assembleDebug
```

## 下载与版本

最新版本 **[v1.3.0](../../releases)** 在 v1.2.0 基础上同时完成了 **Modern Ink & Paper 设计系统统一**、**一体化文本坐标体系** 与 **富格式导入 / 大模型辅助阅读**：

**阅读稳定性与坐标体系**
- **全局统一 SourceText 坐标**：阅读进度、书签、划线、防剧透过滤与全书检索跳转共用同一套源文本坐标，修复重排后锚点漂移；新增纯 Kotlin `TextOffsetMapping` 双向映射，正确处理 UTF-16 代理对与行内标记。
- **数据库升级至 schema v5**：以 `coordSpace` 字段隔离历史显示文本坐标，按 `MIGRATION_2_3` / `3_4` / `4_5` 分步升级，旧版本平滑迁移不丢数据。
- **并发与状态一致性修复**：拆分 `CoverPageTurnController` 消除封面翻页动画与拖拽竞态；引入 `ReadingProgressWriter` 串行化进度写入、去重与退出合并；批注仓储增加章节级 `Mutex` 保护。

**设计系统与弹层统一**
- **主题与状态边界修复**：彻底解耦全局 E-Ink 模式与阅读纸色偏好，统一 `ReaderPalette` 语义配色与宿主/阅读器系统栏生命周期所有权（`SystemBarCoordinator`）。
- **核心 UI 原语统一（`InkPrimitives` & `InkSlider`）**：补全 `enabled` / `loading` / `48 dp` 最小触控热区与 TalkBack 无障碍语义，明确区分 `InkSlider` 的正常提交、手势取消与禁用中断。
- **全量弹层与容器适配（`InkOverlays`）**：统一阅读器底部面板（搜索 / 批注 / 排版 / AI）、章节抽屉、业务 Dialog、书架排序菜单、Snackbar 及书籍详情 `ModalBottomSheet` 在 Paper / Dark / E-Ink 下的边框、透明遮罩、零阴影与无 Ripple 表现。

**新功能**
- **EPUB / MOBI 富格式导入**：自动解包提取章节与插图并抽取封面，内嵌图片参与分页与居中排版。
- **本地大模型辅助阅读**：兼容 OpenAI 风格自定义端点，提供无剧透剧情梗概、人物关系图谱与选段术语解释，支持失败重试与存为笔记。
- **阅读时长统计与简繁转换**：按书 / 当日 / 累计统计阅读时长（独立统计页），内置简繁双向转换词表。
- **环形手势焦点行与首读引导**：全屏环形手势单手旋转逐行调节，跨页保持连续；首读引导可随时重放。

**质量保障**：217 项 JVM 单元测试与 62 项 Android Instrumented Tests（覆盖主题隔离、像素采样、迁移正确性与无障碍语义），全部通过。

可在右侧 **Releases** 页面下载 APK 安装体验。

<details>
<summary>历史版本：v1.2.0</summary>

**[v1.2.0](../../releases/tag/v1.2.0)** 在 v1.0.0 基础上完成了「现代纸墨风 × Readest / ReadYou」视觉重设计，新增内置霞鹜文楷、书架与设置双栏主页、程序化/自定义实体封面、全局 E-Ink 墨水屏模式、Material You 动态取色及三种全页翻页模式。

</details>
