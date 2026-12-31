# App 构建与后端部署指南（给开发者）

本仓库包含 Android 原生客户端；管理后端在独立仓库目录 `D:\PersonalFile\TXC\Project\gks-api`。

## 一、Android 环境要求

- JDK 17（本机为 Eclipse Adoptium 17.0.19）。
- Android SDK `platforms;android-37.1`（NexioUI 0.2.4 的 AAR 声明 `minCompileSdk=37.1`）与 `build-tools` 35/36。
- Gradle 9.9.3、AGP 9.5.3、Kotlin 2.5.0、Compose 1.13.0（已锁定在 `gradle/libs.versions.toml` 与 `gradle-wrapper.properties`）。

## 二、签名密钥

本项目的正式签名密钥库（按你的选择新生成）保存在项目仓库之外：

- 密钥库路径：`D:\PersonalFile\TXC\Keys\gks-release.jks`（PKCS12，别名 `gks`，4096 位 RSA，有效期 30 年）
- 密钥口令与使用说明：`D:\PersonalFile\TXC\Keys\gks-release-keystore-密码说明.txt`
- 工程内的 `local.properties` 已经写好 `RELEASE_STORE_FILE`、`RELEASE_STORE_PASSWORD`、`RELEASE_KEY_ALIAS`、`RELEASE_KEY_PASSWORD` 四项（该文件和 `*.jks` 已加入 `.gitignore`，不会进入 Git）。

> **重要提醒**：请务必把 `gks-release.jks` 和上面的密码说明文件另外备份到安全的地方（U 盘或密码管理器）。Android 的更新规则要求签名证书必须一致；一旦丢失这把钥匙，以后的新版本将无法覆盖安装已安装的旧版。

## 三、配置生产 gks-api 地址并构建正式 Release APK

App 的运营公告、版本更新和统计需要连到你自己的服务器域名。该地址在编译时写进 `BuildConfig.API_BASE_URL`（Release 强制要求 `https://`）：

```powershell
powershell -ExecutionPolicy Bypass -File scripts\build-release.ps1 `
  -ApiBaseUrl "https://你的-api-域名" `
  -VersionName "1.0.0" -VersionCode 1
```

- 如果你只是先构建一个不连任何公网后端测试包的本地包，可以不传真实域名：默认 `ApiBaseUrl` 指向保留域 `https://gks-api.example.invalid`，App 会识别为“尚未配置服务地址”，公告/更新/统计安静停用，不影响教务本地功能。
- 脚本会把 Gradle 缓存、临时目录、构建输出全部放到 E 盘 `E:\dsh\Workspace\gks-build\release-build`（可传 `-WorkspaceRoot` 修改），**不会把构建缓存写到 C 盘**。
- 正式 APK 输出在工程根 `output/` 目录，文件名为 `gks_<versionName>_<versionCode>_release_<时间戳>.apk`。脚本结尾会运行 `apksigner verify --print-certs` 和 `aapt dump badging` 自检并打印 SHA-256 与字节数。

**调试包构建**（模拟器联调，允许通过 `adb reverse tcp:8787 tcp:8787` 访问本机 `gks-api`）：

```powershell
$env:GKS_API_BASE_URL = "http://127.0.0.1:8787"
$env:GRADLE_USER_HOME = "E:\dsh\Workspace\gks-build\gradle-home"
java -Dorg.gradle.appname=gks -cp gradle/wrapper/gradle-wrapper.jar org.gradle.wrapper.GradleWrapperMain :androidApp:assembleDebug --no-daemon
```

### 覆盖安装规则

- 当前仓库初始状态只有 README，因此没有历史正式包。
- 本机之前装过用 Android 默认调试证书签名的 `com.gks.campus` 调试版。**Release 正式包与调试包签名证书不同，直接 `adb install -r` 会报 `INSTALL_FAILED_UPDATE_INCOMPATIBLE`**；在手机上安装前请先卸载调试版（卸载会清除该应用本机数据），或用不同包名测试。
- 之后用同一把 `gks-release.jks` 且 `versionCode` 更高的 Release 包即可直接覆盖安装并保留数据。

## 四、后端 `gks-api` 部署（你自己部署）

后端发布包已经生成并放在：

- `D:\PersonalFile\TXC\Project\gks-api\release\gks-api-0.1.0.tar.gz`（约 0.98 MB）
- 同目录的 `.sha256` 校验文件

上传到你的 Linux 服务器后，只需解压到 `/opt/gks-api`、配置环境变量、启动 systemd 并配 Nginx HTTPS，服务器上**不需要安装 npm 依赖、不需要 Docker 或 MySQL**（仅需 Node.js ≥ 24）。完整逐步命令、宝塔面板接法、管理员初始密码改密、发布令牌与 CLI 上传 APK、自动备份与恢复步骤，全部写在：

- **`gks-api\docs\guides\deployment.md`**（部署与运维指南）
- **`gks-api\docs\guides\admin-guide.md`**（管理后台使用手册）

简要上线顺序：
1. 域名解析到你的服务器 IP，并在 Nginx / 宝塔申请 SSL 证书。
2. 服务器装 Node 24，解压 `gks-api-0.1.0.tar.gz` 到 `/opt/gks-api`（`--strip-components=1`）。
3. 复制 `deploy/gks-api.env.example` 到 `/etc/gks-api/gks-api.env`，填写：
   - `PUBLIC_BASE_URL=https://你的域名`
   - `GKS_BOOTSTRAP_ADMIN_PASSWORD=初始强密码`
4. 执行 `deploy/gks-api.service` 启动服务，配 Nginx 反代 `http://127.0.0.1:8787`（注意 `client_max_body_size 210m;`）。
5. 浏览器访问 `https://你的域名/admin/` 登录并改初始密码；创建发布令牌，用发布包里的 `tools/release-cli.mjs` 把刚才的 Release APK 发布上去。
6. 确认 App 编译时 `-ApiBaseUrl` 用的就是这个域名（或者为了先联调、后部署，先用 `adb reverse` 让调试版连本地服务验证，验证通过后再用真实域名打正式包）。
