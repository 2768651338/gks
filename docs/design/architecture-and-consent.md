# 架构与逐次授权设计说明

## 1. 总体分层与代码位置

仓库结构（Android 原生工程，Gradle 链路）：
- `androidApp/src/main/java/com/gks/campus/`
  - `core/`：领域模型（`Models.kt`）、周次与单双周过滤规则（`WeekRules.kt`）、时间与成绩格式化（`Formatters.kt`）。
  - `academic/`：教务协议与授权边界。
    - `JwcActions.kt`：只允许出现的能力注册表与 `ConsentGate`（一次性回执）。
    - `AcademicGateway.kt`：唯一持有教务 HTTP 客户端的网关，提供 `execute`（只读白名单）和 `executeLogin`（登录专用路径）。
    - `JwcParsers.kt`：基于 Jsoup 与 Gson 的页面/JSON 结构解析器，失败即抛 `JwcParseException` / `JwcSessionExpiredException`。
  - `store/`：`SecureStore`（Keystore AES-256-GCM 密文文件保险库）与 `UserSettings`（非敏感外观/统计偏好与 ETag 缓存）。
  - `remote/`：`ControlPlaneClient`，只对接 `gks-api` 的更新、公告与统计接口，不接收 Cookie 或教务数据。
  - `ui/`：NexioUI 界面（`NexioTheme`、G2 圆角、`Scaffold`、`BottomBar`、`OverlayDialog`、`NativeTextField` 等），主题色与材质在 `AppTheme.kt`；液态玻璃场景在 `GlassScene.kt`，玻璃卡片组件在 `components/Common.kt`。
  - `AppViewModel.kt`：UI 状态、提案展示、回执发放、调用网关与快照原子写入；加密读写全部放到 `Dispatchers.IO` 执行，避免阻塞主线程。

后端位于独立工程 `D:\PersonalFile\TXC\Project\gks-api`，与 Android 仓库完全分离，接口契约见 `gks-api/docs/design/api-contract.md`。

## 2. 为什么登录不用 WebView 而用原生直连 + 提案

原型阶段尝试过在 App 内嵌 WebView 打开官方登录页再提取 Cookie，但在本项目环境暴露出三个问题：
1. 学校登录页面向桌面分辨率排版，手机 WebView 中初始缩放错位，交互差；
2. 在启用了后端安全软件或特定 WebView 沙箱的环境下，WebView 与硬件合成渲染相互阻塞造成界面 ANR；
3. 让用户在网页里输入密码再抓 Cookie，用户难以确认 App 有没有读取密码。

改为 **原生掩码输入框 + 授权提案 + 只向 `jw.gxstnu.edu.cn` 发 HTTPS 请求** 后：
- 密码在点击提交时从输入框移交给一次性内存变量，界面立即清空输入框；
- 登录流程完全公开在弹窗提案中（先 `GET` 官方登录页拿当次 `scode/sxh` 编码参数，再 `POST /jsxsd/xk/LoginToXk`，然后最多跟随 4 次严格限制在 `https://jw.gxstnu.edu.cn/jsxsd/` 下的同域跳转，并访问一次主页面 `xsMainV.jsp` 完成学校角色/学期会话初始化）；
- 只要学校返回页面仍是 `loginForm` 或目标不是 `https://jw.gxstnu.edu.cn/jsxsd/`，立即失败关闭且不保存任何 Cookie；
- 登录成功后仅把 `Cookie` 字符串加密存进保险库，临时 CookieJar 随函数返回丢弃。

## 3. 逐次授权不变量

1. **无提案不请求**：所有进入 `AcademicGateway` 的方法第一个动作都是 `gate.consume(proposal, receipt)`。如果回执不存在、不是当前活动实例、指纹不匹配或超过 90 秒有效期，`consume` 返回 `false`，一行 HTTP 请求都不会发出。
2. **单次消费**：`AtomicReference.compareAndSet(current, null)` 保证同一回执只能被消费一次（历史版本在 ViewModel 与网关重复 `consume` 造成“二次消费被拒”，已在测试中定位修复为只在网关消费一次）。
3. **动作白名单**：`JwcActions.readActionIds` 只有课表、成绩、考试、学籍、公告、教学周历六项。原生网关没有通用 `openUrl(url)`，也没有写操作路由；任何新功能（例如查看公告详情）都必须先在注册表加提案并经用户确认后才能实现。
4. **域名与协议硬校验**：
   - 只允许 `https` 与主机 `jw.gxstnu.edu.cn`；
   - 路径必须 `/jsxsd/` 开头，拒绝 `..`、内嵌 `://` 与换行注入；
   - `followRedirects(false)`：任何 3xx 响应不自动跟随，除非是已批准的登录流程且跳转目标仍在上述白名单内。遇到跨域或第三方重定向立即中止。
5. **只读数据的不降级语义**：解析器对课表要求存在 `table.qz-weeklyTable` 且能解析出课程项；对成绩要求响应 `code=0`、分页条数与官方 `count` 对账；学籍要求存在姓名与学号。结构不符时**整批拒绝，旧快照保持不变**。
6. **数据最小化**：`Profile` 解析器只把显式白名单的 7 个标签字段放进 `ProfileField` 列表，家庭住址、身份证编号、电话等根本不会进入快照对象，也就不会被序列化加密落盘。

## 4. 本地加密与备份防护

- 所有快照、会话 Cookie、授权审计记录放在 `filesDir/vault/` 下的加密文件中：
  - 每条写入随机生成 12 字节 IV，使用 `AndroidKeyStore` 中不可导出的 AES-256-GCM 密钥加密；
  - 先写同目录 `.tmp` 并 `fd.sync()`，再 `Files.move(..., ATOMIC_MOVE, REPLACE_EXISTING)` 原子替换；
  - 若系统密钥被重置导致旧密文无法解密（如恢复出厂或刷机），读取失败关闭返回 null，不会把半截数据当缓存用。
- AndroidManifest 设置 `allowBackup=false`、`fullBackupContent=false`，`data_extraction_rules.xml` 在云端备份和设备迁移中显式排除 `root/file/database/sharedpref/external`，防止教务快照随换机备份外泄。

## 5. 教务协议实测要点（强智 jsxsd）

在 2026-12-30 经用户逐次授权实测得到的协议行为：
1. 登录页动态生成 `scode` 与 `sxh`（长度 55 的 1~3 随机数字串）。`encodeInp` 即标准 Base64，三段为 `Base64(学号) + "%%%" + Base64(密码) + "%%%" + Base64(" ")`，前 55 字符依次插入 `scode` 前缀串后生成 `encoded` 字段，连同 `userAccount`、`userPassword=""`（密码字段被前端清空，真实密码编码在 `encoded` 内）POST 到 `/jsxsd/xk/LoginToXk`。
2. 登录后服务端首先重定向到 `/jsxsd/framework/xsrkxz.htmlx`（角色选择页，登录选课高峰时也会展示提示）。此时必须再访问一次 `/jsxsd/framework/xsMainV.jsp` 激活主会话菜单与学期上下文，否则直接请求 iframe 课表会得到不含 `qz-weeklyTable` 的中间壳页。
3. 课表入口 `/jsxsd/xskb/xskb_list.do` 返回外层标签容器（含 `viweType=0/1/2` 三个标签），真实个人课表在 iframe `/jsxsd/xskb/xskb_list.do?viweType=0` 中；且服务端按 User-Agent 返回桌面表格版，因此只读请求使用 `Mozilla/5.0`。
4. 成绩查询 `/jsxsd/kscj/cjcx_frm` 不自动出数据，需按页面表单默认值（`kksj=''`、`xsfs='all'`、`sfxsbcxq='1'` 等）POST 到 `/jsxsd/kscj/cjcx_list`，并附带 `isXsckpscj=1`、`pageSize=200`，分页参数为 `pageNum/pageSize`；响应 JSON 的 `data` 数组字段含 `kc_mc`、`xnxqid`、`xf`、`zcjstr`、`jd`、`kcsx`、`kcxzmc` 及 `xs0101id`、`jx0404id`、`cj0708id`、`zcj` 等，顶层含官方汇总 `pjcj`（平均分）、`pjxfjd`（平均绩点）、`sxzxf`（已修学分）、`tjsj`（统计时间）和总条数 `count`。列表解析成功后，对四项补查参数齐全且总成绩非空的课程，用固定线程池最多 8 并发、每门最多等待 15 秒 GET `/jsxsd/kscj/pscj_list.do`（参数 `xs0101id`、`jx0404id`、`cj0708id`、`zcj`），从返回 HTML 的 `let arr = [...]` 取第一个对象合并 `cjxm1/cjxm1bl`（期末成绩）、`cjxm2/cjxm2bl`（平时成绩）、`cjxm3/cjxm3bl`（实践成绩）；单门超时或解析失败只使该门明细缺失，不影响课程列表与总分返回。
5. 考试安排 `/jsxsd/xsks/xsksap_query` 的默认学期在 `#xnxqid option[selected]`（实测为 `2026-2027-1`），批次 `#xqlb` 默认空；列表 POST `/jsxsd/xsks/xsksap_list`（`pageNum/pageSize`）。打印准考证按钮属于另一入口（`/jsxsd/bysj/zkzPrint`），原生客户端绝不触碰。
6. 已收公告列表 `/jsxsd/ggly/ysgg_query?type=list` 以 POST 分页参数返回 `{code, data, count, msg}`；本次实测返回 `count=0`，属于真实的空数据状态。
7. 学籍卡片 `/jsxsd/grxx/xsxx` 为 SSR 页面，字段在 `.layui-form-item` 内 `label.layui-form-label` 与只读 `input[value]` 配对；院系/专业/学制/班级/学号在页面顶部文本中以 `院系：… 专业：…` 形式给出。

## 6. 与自有后端的边界

- App 编译时通过 `GKS_API_BASE_URL` 写入 `BuildConfig.API_BASE_URL`。未配置真实域名时默认值使用保留域 `https://gks-api.example.invalid`，而 `ControlPlaneClient` 对 `.invalid` 直接拒绝联网，确保发布包在未配置域名前不会连到任何占位服务或模拟器回环地址。
- 生产 `release` 网络安全配置禁止一切明文 HTTP；`debug` 配置只允许 `10.0.2.2`、`127.0.0.1`、`localhost` 用于本地联调。
- 更新包三重防线：服务端上传重算 SHA-256 → 客户端下载核对 `sizeBytes/sha256` → 用 `PackageManager` 读取 APK 包名、版本与签名证书指纹，必须同时等于当前已安装应用的证书指纹和清单声明值才启动系统安装。

## 7. 液态玻璃 + HyperOS 界面架构

界面在保留 NexioUI 组件与 G2 连续圆角的前提下，按“极光壁纸 → 独立采样层 → 实时玻璃表面”三层组织：

1. **极光流体壁纸（`GlassScene.kt`）**
   - `GksAuroraBackground` 用静态 Compose Canvas 绘制冷调极光：亮色为冷白底叠加冷蓝、青绿、紫罗兰与暖杏光斑，暗色为墨蓝底叠加低透明度蓝/青/紫/暖橙光斑，并绘制细圆环与光点高光。
   - 静态绘制避免持续动画电量消耗，同时为玻璃采样提供足够色彩层次；配色随 `NexioTheme.isDark` 切换。
2. **独立玻璃采样层（`GlassScene.kt` / `GksApp.kt`）**
   - `GlassStage` 为欢迎页与登录页建立 `rememberLayerBackdrop()`，先用 `Modifier.layerBackdrop(backdrop)` 录制极光壁纸，再通过 `CompositionLocalProvider(LocalGlassBackdrop provides backdrop)` 下发给页面内容。
   - `MainShell` 建立两份采样源：`auroraBackdrop` 只录制极光壁纸，供 `GksCard` 与课表等页面卡片采样，避免卡片采样到自身产生自反馈糊团；`chromeBackdrop` 录制“极光 + 当前页面内容”，供 `ProgressiveBlurTopBar`、`IconButton` 与底栏采样，使顶栏/底栏能随页面滚动产生真实背景模糊。
   - 液态玻璃底栏在内部再建两份录制层：`tabsBackdrop` 录制一份真实绘制但略向内收的底栏副本（含图标与选中态），`sliderBackdrop = rememberCombinedBackdrop(chromeBackdrop, tabsBackdrop)` 供选中块采样，因此选中块的折射与色散会读取页面和底栏图标的真实像素。
   - 切换主题或材质时，`GksApp` 用 `key(dark, state.materialLevel)` 重建 `MainShell`，强制重新录制采样层，避免深色/浅色切换后顶栏残留旧壁纸采样。
3. **实时液态玻璃卡片（`components/Common.kt` 的 `GksCard`）**
   - 从 `LocalGlassBackdrop.current` 取得采样源，通过 `Modifier.drawBackdrop(shape = { ContinuousRoundedRectangle(26.dp) }, effects = ...)` 在绘制期真实模糊并折射背后的极光；效果链为 `blur(NexioMaterial.glassPanelBlurDp())` + SoftGlass 的 `SOFT_GLASS_LIVE_SHADER` / `applySoftGlass`（`NexioMaterial.chromeGlassStyle` 按亮暗主题与 `GlassFill` 生成填充、色调与边缘高光）。
   - `applySoftGlass` 必须显式传入与裁剪形状一致的 `radiusPx = radius.toPx()`（`GksCard` 为 26.dp）。SoftGlass 0.1.13 在未传 `radiusPx` 时默认取面板短边的一半作为圆角半径，着色器会把卡片画成胶囊/椭圆，与 `drawBackdrop` 的 26.dp 裁剪轮廓脱节；这是 2026-12-31 空态卡片被拉成巨大椭圆的根因。
   - 按压时使用 `MutableInteractionSource` + `spring` 轻缩放（0.985f）；`onClick` 保留无障碍 `Role.Button`。无采样源或 `NexioMaterial` 为“无材质”时退化为 `continuousSurface` 不透明表面，不执行模糊/着色器。
4. **HyperOS 风格框架**
   - 顶栏：`ProgressiveBlurTopBar` + `chromeBackdrop`，亮色 `tintColor=#F6FAFF / tintIntensity=0.36`、暗色 `#0C111A / 0.46`，配合品牌字标、品牌图标、状态胶囊与 NexioUI 玻璃 `IconButton`。
   - 底栏（`components/LiquidGlassBottomBar.kt` + `GksApp.kt` 的 `GksBottomNavigation`）：液态档为三页签胶囊（首页 / 课表 / 学业）加独立「我的」玻璃圆钮。页签胶囊与选中滑块使用同一 `ContinuousCapsule` 轮廓：胶囊本体接 `blur(NexioMaterial.glassBlurDp())` + `SOFT_GLASS_LIVE_SHADER`（`BarFill` + `BrightLargeTone`，`applySoftGlassLive` 带 `padding`），选中滑块接自定义 `LIQUID_LENS_SHADER`，按 G2 胶囊距离场做折射位移，并在按压缩放时叠加 7 次错位采样的 R/G/B 色散。交互复用 `DampedDragAnimation`、`InteractiveHighlight` 与 `ProvideGlassPressLight`：点按切换、拖动跟手、松手吸附最近页签并回弹（按下放大 78/56、速度拉伸、按压边线与投影渐显）。底栏容器用 `navigationBarsPadding()` 与 8.dp 底部留白。
   - 「我的」圆钮：复用 NexioUI 玻璃 `IconButton(backdrop = chromeBackdrop)`，尺寸与胶囊同高 56.dp、图标 28.dp；当前页为「我的」时图标切换为主色并显示 4.dp 选中圆点，胶囊内选中滑块隐藏，页面仍可点任一页签返回；从顶栏设置钮进入「我的」时同样联动。页签使用 `Role.Tab`、`selected` 语义与点击动作，圆钮在选中时提供“我的，当前页面”描述。
   - 材质档位兼容：只有 `NexioMaterial.isLiquid()` 时使用新底栏；柔光 / 磨砂 / 无材质继续使用 NexioUI `BottomBar` + 同一玻璃圆钮，`GksApp` 在主题/材质重建之外记住上次内容页签（`lastContentTab`），切换材质时底栏高亮不漂移。新底栏在缺少 `RenderEffect` 或实时着色器的设备上退回静态底色与基础按压高亮，不执行透镜色散。切换主题或材质时仍由 `key(dark, state.materialLevel)` 重建 `MainShell` 并重新录制采样层。
   - 主色冷蓝：亮色 `#1D6BF3`、暗色 `#7AB4FF`，背景冷白 `#EEF3FB` / 墨蓝 `#0C111A`；主按钮与次按钮 `cornerRadius = 24.dp`，卡片、菜单胶囊、输入井统一使用连续圆角。
   - 首页 Hero 使用蓝—紫—青渐变与半透明水泡/高光环 Canvas 装饰；欢迎页、登录页去除不透明页面底色，直接透出极光；登录输入框为玻璃卡片内的内嵌半透明输入井。
5. **默认材质与降级**
   - `UserSettings.materialLevel` 使用新键 `material_level_v2` 默认 `"liquid"`（避免旧版 `soft` 偏好覆盖新默认），`AppUiState` 默认值同为 `"liquid"`。
   - `none` 材质下 `GksCard`、顶栏渐变遮罩、底栏与按钮自动退回纯色/渐变遮罩；在 API 36 模拟器上已验证亮色液态、暗色液态、暗色无材质及亮暗热切换四种路径截图与零崩溃。
