# gks（广科师教务）

面向广西科技师范学院的非官方教务 Android 原生客户端，界面基于 [NexioUI](https://github.com/HaoZai000/NexioUI)（`0.2.4`）与 [SoftGlass](https://github.com/HaoZai000/SoftGlass)（`0.1.15`），采用**液态玻璃 + HyperOS 风格**：极光流体壁纸、实时采样模糊/折射的玻璃卡片、浮空渐进模糊顶栏、液态玻璃底栏与 HyperOS 大圆角按钮，默认液态材质并完整适配亮/暗主题。液态档底栏为「首页 / 课表 / 学业」三页签胶囊 + 独立「我的」玻璃圆钮；长按或拖动胶囊内的选中块时，它会放大并呈现透镜位移与 R/G/B 色散，松手吸附最近页签。本次范围聚焦 **教务系统**，不接入完美校园、今日校园。

## 核心原则

- **本地优先**：课表、成绩、考试、学籍、已收公告列表、教学周历在学校教务系统只读查询后，由 App 在本机用 Jsoup/Gson 解析并加密保存；断网仍可查看。
- **每次联网先授权**：任何教务登录或查询都会先弹出 `OverlayDialog` 提案，写清目标主机、路径、请求方法、读取的数据范围与本机用途；只有点“允许本次”才发出请求，回执单次有效、重启或登出即失效。拒绝则不发出任何网络包。
- **不做写操作**：选课、退课、评教、报名等写操作只会在用户同意后打开系统浏览器中的官方教务页面，由用户本人操作；App 不预填、不代点、不提交、不抓结果。
- **密码不落盘**：原生掩码登录表单仅将密码用于当次 HTTPS 登录内存请求，不写入存储或日志；会话 Cookie 用 Android Keystore 支持的 AES-256-GCM 加密保存。
- **低耗自有后端**：更新检查、运营公告与默认关闭的匿名统计对接独立仓库 `D:\PersonalFile\TXC\Project\gks-api`（Node 24 + Fastify + SQLite + Vue 3 管理后台）。

## 工程结构

- `androidApp/`：Android 原生应用（Kotlin、Compose、NexioUI 0.2.4，`applicationId = com.gks.campus`，`minSdk 26`，`compileSdk 37.1`）
- `scripts/build-release.ps1`：正式签名 Release 构建与验签脚本（构建缓存/临时文件落 E 盘）
- `output/`：构建好的正式 APK（已被 `.gitignore` 忽略）
- `docs/guides/`：使用手册与构建部署指南
- `docs/design/`：架构与逐次授权设计说明
- `docs/testing/`：联合测试与验收报告

## 构建 Release

1. 签名密钥已生成在项目外：`D:\PersonalFile\TXC\Keys\gks-release.jks`（密码台账在同目录 `gks-release-keystore-密码说明.txt`），工程根 `local.properties` 已配置好签名参数。
2. 在服务器部署好 `gks-api` 后运行：

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build-release.ps1 `
  -ApiBaseUrl "https://你的后端域名" `
  -VersionName "1.0.0" -VersionCode 1
```

产物位于 `output/gks_1.0.0_1_release_<时间戳>.apk`。

详细步骤见：
- [使用手册](docs/guides/user-manual.md)
- [构建与后端部署指南](docs/guides/build-and-deploy.md)
- [架构与逐次授权设计](docs/design/architecture-and-consent.md)
- [联合测试与验收报告](docs/testing/联合测试与验收报告.md)

## 免责声明

- 本项目仅供学习参考，不代表广西科技师范学院或相关系统服务商的官方产品。
- 使用过程中请遵守校方及原系统的许可、管理规定与用户协议。
- 不可将本项目用于绕过授权、滥用服务或影响校园信息系统正常运行。
- 因使用本项目产生的后果由使用者自行承担。
