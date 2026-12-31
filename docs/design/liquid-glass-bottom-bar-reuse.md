# 液态玻璃底栏经验总结与跨项目复用指南

来源：`gks`（广科师教务）2026-12-31 液态玻璃底栏移植。参考实现为 `HaoZai000/NexioSchedule` 的 `LiquidGlassBottomBar`，运行依赖 `NexioUI 0.2.4` 与 `SoftGlass 0.1.15`。

本文记录“为什么这样分层、哪些地方最容易翻车、换到其它项目要改什么”，不是组件 API 大全。当前工程内的落点见文末代码地图。

---

## 1. 先记住三个结论

1. **液态玻璃不是一个毛玻璃背景**。参考效果由三层组成：底层玻璃胶囊（模糊、折射、方向光、边缘高光）、上层选中块（透镜位移与色散）、交互状态（按压缩放、拖动跟手、速度拉伸、松手吸附）。只做 `blur` 只能得到磨砂，做不出截图里的虹彩。
2. **色散是“采样错位”的结果，不是画彩虹线**。选中块把“页面 + 底栏录制副本”作为采样源，按压时用 R/G/B 七次错位取样；因此虹彩会自然出现在图标、文字、高对比边缘附近，平滑的浅色壁纸上几乎看不见。背景越干净，效果越含蓄，不是 shader 失效。
3. **真正难的不是 shader，而是状态和降级**。这次大部分返工来自：“我的”是独立圆钮时选中块如何收起、材质切换重建后页签高亮如何不漂移、隐藏的滑块不能拦截点击、拖动中和外部切页冲突、无障碍与旧 API 回退。这些逻辑决定它能不能稳定放进别的产品。

---

## 2. 可复用的分层结构

```
页面（极光壁纸 + 业务内容）
        │  录制为 chromeBackdrop
        ▼
底栏可见层 Row ─────────────────────────────┐
  drawBackdrop(chromeBackdrop)              │
  blur + SOFT_GLASS_LIVE_SHADER             │
  图标与文字（可交互、带语义）               │
                                            │
底栏录制副本 Box（真实绘制、语义清空）       │
  └ layerBackdrop(tabsBackdrop, recordKey, mustRecord)
      └ 略向内收 2.5dp 的玻璃 + 图标副本    │
        tabsBackdrop ──┐                    │
                       ▼                    ▼
        sliderBackdrop = combine(chromeBackdrop, tabsBackdrop)
                       │
选中块 Box ────────────┘
  drawBackdrop(sliderBackdrop)
  LIQUID_LENS_SHADER（按压时高度/位移/色散从 0 渐入）
  阴影、描边、按压高光、缩放与速度拉伸
```

关键点：

- **底座与滑块分开渲染**。底座负责整条胶囊的材质；滑块只负责选中态的透镜与色散。不要把所有效果塞进一个 shader，否则按压动画会推动整条底栏的 uniform 重算，难以调参。
- **滑块要采到“页面 + 底栏图标”**。所以底栏自身需要一份真实绘制、但轮廓略缩小（`2.5.dp`）的录制副本。副本不能设 `alpha=0` 或跳过绘制，否则录不到像素；它只用 `clearAndSetSemantics {}` 从无障碍树隐藏。
- **图标几何不要跟着副本缩放**。副本只内缩玻璃轮廓，图标位置与可见栏一致；按压时副本内容用 `lerp(1f, 1.2f, pressProgress)` 放大，供透镜采样，可见栏本体保持在交互层。

---

## 3. 换项目时的移植步骤

### 第 1 步：先确认能力边界，不要先写 UI

| 目标环境 | 可行路径 | 建议 |
| --- | --- | --- |
| Android + Compose + NexioUI / SoftGlass | 直接复用本工程组件结构 | 最省力，注意版本与 AGSL（API 33+） |
| Android + Compose，但不用 NexioUI | 保留 `SoftGlass`，自写拖动状态与按压高光 | 只需替代 `DampedDragAnimation` / `InteractiveHighlight` |
| Android API 26–32 或低端设备 | 有模糊、无完整实时折射 / 色散 | 必须准备静态半透明胶囊回退，并在设置里建议“无材质” |
| Web / Flutter / 鸿蒙等 | 复用分层思路、参数与验收方法，不复用 Kotlin | Web 用 WebGL/SVG 位移着色器，Flutter/ArkUI 用平台 shader；没有 AGSL 就没有同款折射 |

移植前先定三件事：最低支持 API、是否允许依赖 AGSL、低能力设备是否必须“看起来也像玻璃”。

### 第 2 步：把参考导航映射成产品自己的信息架构

参考截图是“两页签 + 独立设置圆钮”，gks 原有四个入口：首页、课表、学业、我的。最终选择“三页签胶囊 + 我的圆钮”，保留了全部功能，也保留了参考的视觉关系。

可复用规则：

- 胶囊里放**同级、平级切换的内容页**；独立圆钮放**角色不同的入口**（设置、我的、个人中心）。不要把四个完全平级的 Tab 硬塞成胶囊再额外复制一个圆钮入口。
- 独立圆钮对应的页面打开时，胶囊里的选中块应**收起**，不能继续停在旧页签上假装选中。
- 圆钮必须有明确激活态：本项目用主色图标 + 4.dp 主色圆点 + 无障碍描述“我的，当前页面”，不单靠颜色。
- 不要忘记其他入口：顶栏设置钮、首页快捷入口也要能切到“我的”，并触发同一套圆钮激活态。

### 第 3 步：接入录制层，先保证“不采到自己”

1. 页面层录制成 `chromeBackdrop`，底栏可见层和圆钮都画在它之外。
2. 新建 `tabsBackdrop` 只录底栏副本，再用 `rememberCombinedBackdrop(chromeBackdrop, tabsBackdrop)` 给滑块采样。
3. 所有传给 `drawBackdrop` 的 `shape`、`effects`、`onDrawSurface`、`mustRecord` lambda 用 `remember` 或顶层常量稳定引用；否则重组后会被判为变更，持续重录、重配效果链。
4. 录制键包含真正影响像素的状态：`currentIndex`、亮暗、模糊档、是否启用效果；`mustRecord` 逐帧比较拖动值、按压进度、高光进度、面板位移，以及**采样源 `backdrop.contentVersion`**（页面内容会从玻璃下方滚过时必须随内容重录副本，静止时绝不重录；否则切换主题/页面后选中滑块会残留旧画面）。
5. 玻璃 shader 的缓存 key 带上尺寸与 padding。可见栏和录制副本尺寸不同，共用 key 会互相覆盖 uniform。

### 第 4 步：分别配好底座和滑块的 shader

**底座**

- `blur(NexioMaterial.glassBlurDp().dp.toPx())`。
- `SOFT_GLASS_LIVE_SHADER` + `applySoftGlassLive(style, panelWidth = size.width, panelHeight = size.height, padding = padding)`。
- 样式用 `NexioMaterial.chromeGlassStyle(base = NexioGlassStyle, isDark, fill = BarFill, tone = BrightLargeTone)`；不同项目可替换 fill/tone，但要保证轮廓与 `ContinuousCapsule` 一致。
- 不给底栏整体加投影；投影只给选中滑块，避免拖起来时底座和滑块各投一圈阴影。

**选中块**

- 复用 `LIQUID_LENS_SHADER`（本工程 `LiquidGlassBottomBar.kt` 末尾）。它根据 G2 胶囊距离场求法线，沿法线与向心方向合成位移，边缘颜色分 7 次错位采样，再做权重混合。
- uniform 必须用 `G2CapsuleField.of(width, height)` 生成的真实端头几何（`edgeUniform`、`radiusUniform`、`bezierUniform`、`arcStartUniform`），不要用普通圆角矩形近似；否则透镜轮廓和 `ContinuousCapsule` 裁剪对不上，端头会出现跳变或凸出。
- padding = 0 时不要开启底座的模糊叠加给滑块；滑块只对组合采样做位移与色散。静止时 `heightPx = 0`、`amountPx = 0`、`dispersion = 0`，相当于原样输出。

### 第 5 步：接交互，而不是只接动画

推荐状态关系：

```
按压进度 pressProgress = DampedDragAnimation.pressProgress
  ├─ 滑块 scaleX/scaleY → 78/56 ≈ 1.393
  ├─ 底栏 scale = 1 + 0.04 * pressProgress
  ├─ 透镜 heightPx = 10dp * density * pressProgress
  ├─ 透镜 amountPx = 14dp * density * pressProgress
  ├─ 色散 dispersion = pressProgress
  ├─ 描边透明度 = 0.5 * pressProgress
  └─ 阴影透明度 = pressProgress（半径 24dp，黑色 10%）

拖动位移 value
  ├─ 滑块 translationX = value * tabWidth + 面板惯性偏移
  ├─ 副本背景随按压/位移重录
  └─ 松手：目标 index → 弹簧吸附；面板偏移用 spring(1, 300, 0.5) 回 0
```

容易漏的细节：

- **快速连续切页**：更新的是“当前值/目标值”同一状态机，不叠加独立补间。`collectLatest` + 带互斥的动画保证最后一次操作生效；gks 实测连续六次点击最终落点正确。
- **拖动与外部切页冲突**：短按圆钮或顶栏设置时，不能允许拖动收尾再把页面切回内容页。代码里在 `onDragStopped` 和 `currentIndex` 提交前检查外部选中值是否仍非空；为 `null` 就只回弹、不提交页签。
- **隐藏滑块要彻底退出交互**：透明度为 0 不够，必须移除/禁用它的 pointerInput，否则它会盖住胶囊中间三分之一并吃掉点击。用 `sliderVisible` 控制 `then(if (sliderVisible) Modifier.then(gesture).then(drag) else Modifier)`，并让隐藏后 alpha 渐隐到 0。
- **主题/材质切换导致组合树重建**：gks 用 `key(dark, materialLevel)` 重建 `MainShell` 以重录玻璃。此时任何只放在 `MainShell` 内的“上次内容页签”都会重置；要把 `lastContentTab` 上提到 `key` 外面，或放到 ViewModel/SavedState。本项目上提后，从“我的”切柔光，底栏仍高亮切换前的“课表”。
- **圆钮默契**：选中“我的”时让滑块渐隐（140ms），回到内容页时渐显（180ms）；如果从“我的”直接点另一个内容页，让滑块从上次停留的位置动画过去，体验会比“突然出现在新位置”更完整。

---

## 4. 参数基线（gks 实测可用，可作其它项目起点）

| 类别 | 参数 | 基线值 | 说明 |
| --- | --- | --- | --- |
| 布局 | 底栏高 / 滑块高 | 56dp / 48dp | 滑块在胶囊内上下各留 4dp |
| 布局 | 页签胶囊宽度 | 0.21 × 页数 × 可用宽度 | 三页签即 63%，左右留白自然 |
| 布局 | 圆钮 / 间距 | 56dp / 10dp | 圆钮与胶囊同高 |
| 布局 | 图标 / 标签 / 圆钮图标 | 24dp / 11sp / 28dp | 圆钮选中圆点 4dp、距底 7dp |
| 录制 | 副本玻璃内缩 | 2.5dp（水平、垂直） | 减宽减高，不缩放；否则胶囊端头变椭圆 |
| 录制 | 副本图标按压缩放 | 1 → 1.2 × 按压进度 | 仅在录制副本里缩放 |
| 底座 | 填充 / 基调 | `BarFill` / `BrightLargeTone` | 由 `NexioMaterial.chromeGlassStyle` 按档位解析 |
| 透镜 | 折射带高度 | 10dp × 按压进度 | 乘 density 转 px |
| 透镜 | 最大位移 | 14dp × 按压进度 | 写入 shader 时取负值 |
| 透镜 | 色散强度 | = 按压进度（0–1） | 7 次错位采样：0、±1/3、±2/3、±1 的 spread |
| 透镜 | depthEffect | 1.0 | 向心位移叠加边缘法线 |
| 按压 | 滑块缩放 | 78/56 ≈ 1.393 | 滑块视觉尺寸超过底栏，形成“水滴” |
| 按压 | 底栏缩放 | 1 + 0.04 × pressProgress | 整体只轻轻放大 |
| 按压 | 速度形变 | 速度/10 后，X 最大 ±20%，Y 最大 ±10% | 拖动越快拖尾越明显，松手回弹 |
| 按压 | 静止面 / 按压面 | 亮：黑 6% → 收起；暗：白 10% → 收起；按压叠黑 3%×进度 | 只作用于滑块 |
| 按压 | 描边 | 1.2dp，α = 0.5×进度 | 亮白、暗灰；用 `drawWithContent` 才能随进度渐显 |
| 按压 | 滑块阴影 | 半径 24dp、黑 10%、α = 进度 | 给足浮起感，但静止时无阴影 |
| 回弹 | 位移回正 | `spring(1f, 300f, 0.5f)` | 面板惯性偏移归零 |
| 退场 | 滑块渐隐 / 渐显 | 140ms / 180ms | 配合“我的”选中态 |

调参经验：想更“水”，先调透镜高度与位移（10/14dp 是较克制且能看清的程度），再调缩放；想更“彩”，不要靠把底色画艳，而是提高色散进度或采样内容对比度；想更“稳”，模糊半径与缩放不要同时加。

---

## 5. 兼容、降级与无障碍

### 5.1 能力判定

```kotlin
val liveGlassSupported = remember { isRenderEffectSupported() && isSoftGlassShaderAvailable() }
val glassEffectsOn = liveGlassSupported && NexioMaterial.glassEffectsEnabled()
```

- 实时路径需要 RenderEffect（模糊，API 31+）与 AGSL RuntimeShader（折射/色散，API 33+）。
- 不满足时：`onDrawSurface` 画不透明静态底色，滑块只保留基础按压反馈，不启用透镜/色散。不要假设软降级一定发生：若你在样式里仍设置 `glassEffectsOn = NexioMaterial.glassEffectsEnabled()`，旧 API 上可能只是“透明消失”。要单独测试 API 26–32。
- 非液态档位（柔光/磨砂/无材质）不要继续复用新液态交互。gks 的做法是回到原 `BottomBar` + 同一个圆钮，既保留原档位设计语言，也避免给磨砂档误加透镜色散。无材质档必须是实色可读。
- 深色主题下色散条纹会偏白、对比更低，这是参考材质在深底上的自然结果；不要把暗色镜片误判为 shader 没运行，亮色下验证虹彩更直观。

### 5.2 无障碍

- 页签：`clickable(role = Role.Tab, interactionSource = null, indication = null)` + `semantics { selected = ... }`。用 `selectable` 也可，但本工程为避免和 SoftGlass 内部语义节点叠加，最终用 `clickable + selected`。
- 录制副本外框加 `clearAndSetSemantics {}`，否则读屏会读两套图标/标签。
- 圆钮激活态：`contentDescription = "我的，当前页面"`，仅靠视觉蓝点不够；图标与标签色保持足够对比。
- 本次 uiautomator 实测的映射现象：页签选中节点 `selected=true`、`focusable=true`，但在系统 XML 中 `clickable=false`；未选中页签 `clickable=true`。功能上不影响点按切换，但做自动化或读屏验收时要按实际无障碍树判断，不要只看截图；若项目要求“选中页签也必须可点击”，需要进一步改成语义节点与手势层分离或自写 `SemanticsModifier`。

---

## 6. 验证方法（这次真正有用的做法）

1. **先 debug 跑完整矩阵，再用 Release 验主路径。** Debug 覆盖亮/暗 × 液态/柔光/磨砂/无材质、顶栏入口、快速连点、圆钮拖动；Release（同一源码，未混淆）覆盖冷启动、欢迎页、默认亮色液态下的按住色散、拖动换页、圆钮进“我的”。
2. **要看到色散，必须在按压过程中抓帧。** 用 `adb shell input swipe x1 y1 x2 y2 duration` 在后台跑，主线程同时 `screencap`，在约 0.6–1.1s 抓取。松手后的静帧只验证最终状态，验证不了透镜。
3. **硬件 GPU 与软件 GPU 分开看。** 本任务隔离 AVD（API 36，1080×2400，420dpi）在 `-gpu swiftshader_indirect` 下发生过重装后首次冷启动首帧超过输入调度 5s 阈值、系统弹“应用无响应”；选择等待后能恢复，复测冷启动 3.486s，旧基线包 3.367s。仅重启本任务 AVD 为 `-gpu host`（NVIDIA OpenGL）后，Release 冷启动 1.864s，全程无 ANR/崩溃。结论：软件 GPU 的 ANR 不能直接归罪于底栏逻辑，也不能拿硬件 GPU 单次结果宣称所有低端机都流畅；两个环境都要如实记录。
4. **冷启动与基线对比。** 新包与旧包在同模拟器、同安装状态下各测一次，不拿不同时间/不同负载的数字直接下结论。
5. **单元测试的环境坑。** 本机 `PATH` 含损坏的 Maven/Java 引号路径，会被 Gradle worker 拼进 `java.library.path`，导致测试执行器 `ClassNotFoundException` 而非用例失败；用干净 `PATH` 重跑后构建成功。证据解析类 JUnit 因未提供 `GKS_EVIDENCE_DIR` 跳过（6 skipped / 0 failed），这要写清是“未执行”不是“通过”。
6. **测试产物集中清理。** 本任务在 `E:\dsh\Workspace\gks-liquid-glass` 下保存 AVD、Gradle 输出、截图与 XML，验收后整目录删除并复核；`output\` 的 APK 不在清理范围。仓库构建产生的 `.kotlin` 缓存也要删，旧日期 `androidApp\build` 不应误删。

---

## 7. 常见翻车清单

| 现象 | 根因 | 处理 |
| --- | --- | --- |
| 玻璃像糊团、越来越糊或发黑 | 玻璃层采样到了自己 | 让玻璃节点画在被录制层之外，只录页面/副本 |
| 拖动时卡顿、静止也掉帧 | `effects`/`mustRecord` 每次重组新建 lambda，导致持续重录/重配 | 用 `remember` 固定引用，录制键只含稳定状态，`mustRecord` 检查真实变化 |
| 滑块和底栏颜色互相污染 | 两条 shader 用同一个缓存 key | key 加入尺寸与 padding；底座与滑块分开 key |
| 透镜端头突兀、像圆角矩形而不是胶囊 | 用近似胶囊距离场，和 G2 裁剪不一致 | 用 `G2CapsuleField.of(...)` 的真实几何 uniform |
| 背景很亮很干净时看不到虹彩 | 色散只在采样错位处有颜色差 | 对着图标、文字、边界观察；需要更明显可适度提高色散/位移 |
| 选中“我的”后旧页签仍高亮 | 独立圆钮没有被纳入选中态 | 选中值可为 `null`，滑块隐藏并移除指针输入；圆钮主色+圆点+描述 |
| 切到柔光后底栏高亮跑回首页 | 材质切换 `key()` 重建把 `lastContentTab` 重置 | 把状态上提到重建范围之外，或 ViewModel/SavedState |
| 在“我的”页无法点胶囊 | 隐藏滑块透明度 0 但仍拦截触摸 | 隐藏时禁用其手势层，不只改 alpha |
| 按住拖动中途点圆钮，松手又跳回旧页 | 拖动收尾无条件提交目标页 | 提交前确认外部选中仍非空；否则只回弹 |
| API 31/32 或低端机上底栏消失 | 无 AGSL 时仍把 `glassEffectsOn` 当 true，没画表面底色 | 以 RenderEffect+RuntimeShader 双重能力门控，无条件画静态表面 |
| 编译报 `@Composable invocations can only happen...` | 在非组合 lambda 中读 `NexioTheme.isDark` | 组合期先取 `val dark = NexioTheme.isDark`，lambda 只捕获值 |
| 自动化里选中页签 clickable=false | Compose 语义/底栏图形层映射差异 | 保留选中/点击语义，读屏或 UiAutomator 实测，必要时重构语义层 |

---

## 8. 换到其它仓库时直接复用什么

**同一套技术栈（Android + Compose + NexioUI 0.2.4 + SoftGlass 0.1.15）**

1. 复制 `androidApp/src/main/java/com/gks/campus/ui/components/LiquidGlassBottomBar.kt`，改包名与固定 key 前缀（`Gks...`）。
2. 把 `gradle/libs.versions.toml` 的 `softglass = "0.1.15"` 与依赖声明带过去；若主项目使用不同版本，先在测试工程里确认 `SOFT_GLASS_LIVE_SHADER`、`applySoftGlassLive`、`drawBackdrop`、`G2CapsuleField` 的 ABI 一致，不要只凭版本号猜。
3. 在目标底栏容器中照 `GksBottomNavigation` 的结构组合：外层 `BoxWithConstraints` 算位置，液态分支传 `LiquidGlassBottomBar`，圆钮独立叠放。页签数量通过 `tabsCount` 与 `content` 适配。
4. 如果目标项目已有自己的材质档位，把 `NexioMaterial.isLiquid()`、`glassEffectsEnabled()`、`glassBlurDp()` 映射到它；别把 `gks` 的档位名带过去。
5. 保留 `onTabSelected` 的回调语义：内容页在胶囊里，圆钮回调到独立页时外部选中要能变成 `null`。

**不同 UI 框架 / 没有 SoftGlass**

- 可以复用：三层结构、双录制层采样思路、状态机与参数基线、兼容/无障碍/验收清单。
- 不可直接复用：Kotlin/Compose API 与 AGSL shader 字符串。需替换为平台对应的运行时 shader 与模糊 API；没有实时 shader 就做静态玻璃回退，不要用一张彩虹贴图冒充交互透镜。
- Web 端 CSS `backdrop-filter` 只能提供模糊，边缘位移与色散要用 WebGL/Canvas 或 SVG 位移滤镜；注意 Safari 支持与性能预算。鸿蒙/Flutter 同理，先确认能否运行自定义 fragment shader。

**许可证提醒**

- 参考仓库 `NexioSchedule` 的源文件头注明 `AGPL-3.0-only`；`SoftGlass` README 标注 Apache-2.0；`NexioUI` 的使用条款以该仓库 LICENSE 为准。把本实现复制到闭源或商业项目之前，先确认这些许可证与目标项目的兼容性；不兼容时只借鉴不构成表达的思想与参数，或取得授权/换用自研实现。

---

## 9. 本工程代码地图

- 底栏组件：[LiquidGlassBottomBar.kt](../../androidApp/src/main/java/com/gks/campus/ui/components/LiquidGlassBottomBar.kt)
  - 主组合与录制/滑块：94 行起
  - 按压缩放：180 行附近
  - `recordKey` / `mustRecord`：248 / 252 行
  - 页签交互层与无障碍：413 行
  - 透镜 uniform 与 shader：496 / 520 行
- 接入、圆钮、材质分支与 `lastContentTab`：[GksApp.kt](../../androidApp/src/main/java/com/gks/campus/ui/GksApp.kt)
  - `lastContentTab` 状态：100 行
  - `GksBottomNavigation`：264 行
  - 页签内容：366 行
- 材质档映射与主题：[AppTheme.kt](../../androidApp/src/main/java/com/gks/campus/ui/AppTheme.kt)
- 依赖版本：[libs.versions.toml](../../gradle/libs.versions.toml)、[androidApp/build.gradle.kts](../../androidApp/build.gradle.kts)
- 完整验收记录（含失败与环境异常）：[联合测试与验收报告](../testing/联合测试与验收报告.md) 的 5.6 / 6 / 7 / 8 节

一句话复用口诀：**底座和滑块分开渲染，副本要真画、语义要清空；静止不重录、按压才起透镜；选中态可为空，状态要活在重建之外；先保静态回退，再谈虹彩。**
