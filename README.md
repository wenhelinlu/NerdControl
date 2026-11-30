# NerdControl

非官方 Android 客户端，用来管理 RackNerd VPS（走 ctrl 面板的 client API）。

仓库：<https://github.com/wenhelinlu/NerdControl>

## 功能

- **多 VPS 管理**：多台服务器并存，列表页一眼看到在线状态、IP、操作系统、流量/内存/磁盘占用。
- **电源控制**：开机 / 重启 / 关机，带二次确认，操作后自动重新拉取状态。
- **资源用量**：带宽、内存、磁盘的绝对量（按字节自动换算 GB/TB）与百分比进度条。
- **原始 API 调试台**：任意 `action` + 任意附加参数，可选 `rdtype=json` / `GET`，原样展示 HTTP 状态码、Content-Type 和响应体。
- **中/英双语 + 明暗主题**：即时切换，不需要重启 Activity。
- **两套配色**：Material You（Monet，跟随壁纸/系统主题色取色）与固定品牌绿，可与明暗主题自由组合；选择会持久化。首次启动默认 Monet。
- **自动刷新**：可设 30 / 60 / 300 秒轮询。
- **捐助页**：支付宝 / 微信赞赏码两个渠道，点击收款码全屏放大；收款码图片按文件名约定加载，换图不需要改代码。
- **关于页直达仓库**：设置 → 关于 → 源代码，一键用浏览器打开本仓库；地址写在 `res/values/strings.xml` 的 `repo_url`，Fork 后改这一行即可。
- **凭据加密存储**：API hash 用 AndroidKeyStore（AES/GCM）加密后落盘。

## 构建

```powershell
$env:JAVA_HOME='D:\Java\jdk-17'
.\gradlew.bat :app:testDebugUnitTest :app:assembleDebug --console=plain
```

产物：`app\build\outputs\apk\debug\app-debug.apk`

release 构建（开启 R8）：

```powershell
.\gradlew.bat :app:assembleRelease
```

产物 `app-release.apk`，约 4.2 MB。没配签名密钥时用 debug key 签名，能直接装机。

### 自动构建

推送到 `main` 或提 PR 时，GitHub Actions 会跑单元测试并产出 release APK，可在 Actions 页面的 Artifacts 里下载。

打 tag 会自动创建 Release 并附上 APK：

```powershell
git tag v1.0.0
git push origin v1.0.0
```

版本号从 tag 推导（`v1.2.3` → `versionName=1.2.3`、`versionCode=10203`），不需要手动改 `build.gradle.kts`。

**签名**：仓库里不放私钥，密钥只存在本地和 GitHub Secrets 里。已经配好了四项：

| Secret | 内容 |
| --- | --- |
| `KEYSTORE_BASE64` | 签名的 keystore 文件，Base64 编码后的单行文本 |
| `KEYSTORE_PASSWORD` | keystore 密码 |
| `KEY_ALIAS` | key 别名（当前为 `nerdcontrol`） |
| `KEY_PASSWORD` | key 密码 |

Fork 后要换成自己的：先生成密钥，再填 Secrets。

```powershell
# 1. 生成密钥（PKCS12，10 年有效期）
keytool -genkeypair -v -keystore release.jks -storetype PKCS12 -alias nerdcontrol `
  -keyalg RSA -keysize 4096 -validity 10000 `
  -storepass <你的密码> -keypass <你的密码> `
  -dname "CN=NerdControl, O=你的名字, C=CN"

# 2. 转 Base64，把输出粘进 KEYSTORE_BASE64
[Convert]::ToBase64String([IO.File]::ReadAllBytes('release.jks'))
```

然后在仓库 **Settings → Secrets and variables → Actions → New repository secret** 里逐条新建上面四项。命令行也行：

```powershell
gh secret set KEYSTORE_BASE64 --repo <owner>/<repo> < release.b64
gh secret set KEYSTORE_PASSWORD --repo <owner>/<repo>
```

⚠️ **`release.jks` 和密码务必备份**：丢了就无法再发布可覆盖升级的版本。`.gitignore` 已排除 `*.jks` / `*.keystore` / `keystore.properties`。

**这四项不加也能构建成功**，只是会用 debug 签名——自用侧载没问题，但不能用来升级已用正式密钥签名安装的版本。CI 日志里会出现一条 warning 提醒这件事。

## 使用

1. 打开 `https://ctrl.racknerd.com/control.php?vserverid=<你的ID>&tab=api`。
2. 如果显示 "No API settings found"，点 **Generate** 生成 key 与 hash。
3. App 里点右下角 **+**，填入 key、hash，给个易记的名字，保存。

面板 API 不提供重装系统、VNC、防火墙、快照等操作——那些只能在网页面板里做。本 App 只覆盖 API 真正开放的能力。

## 代码结构

```
app/src/main/java/com/lm/ll/nerdcontrol/
├── MainActivity.kt
├── data/
│   ├── api/CtrlApiClient.kt      # OkHttp 调用 + ApiResult 封装
│   ├── api/ApiParser.kt          # XML/JSON 双格式解析（SAX + org.json）
│   ├── model/Server.kt           # 服务器条目 + 端点常量
│   ├── model/VpsInfo.kt          # ResourceStat 解析与 formatBytes
│   └── store/                    # DataStore 持久化 + Keystore 加密
└── ui/
    ├── App.kt                    # NavHost + 主题/语言注入
    ├── MainViewModel.kt          # 状态、轮询、电源与 rDNS 动作
    ├── i18n/Strings.kt           # 中英文案表
    ├── theme/Theme.kt            # Monet / 品牌绿 + 明暗，StatusColors
    ├── components/Widgets.kt     # StatusPill / ResourceBar / UsageBar
    └── screens/                  # 列表 / 详情 / 编辑 / 调试台 / 设置 / 捐助
```

## 测试

```
ApiParserTest      10 项   XML/JSON 成功与失败、重复标签、空响应、畸形 XML
ResourceStatTest    9 项   真实抓包数据、内存桩数据识别、单位换算、纯百分比、缺省百分比
```

## 说明

- `minSdk 31`（Android 12），`targetSdk 37`。
- 生产环境只允许 HTTPS；`res/xml/network_security_config.xml` 仅对 `10.0.2.2` / `127.0.0.1` / `localhost` 放行明文，方便本地 mock 联调。
- 收款码图片是运行时按名字查找的（`Resources.getIdentifier`），R8 看不到引用会把它当无用资源删掉，所以 `res/raw/keep.xml` 里用 `tools:keep` 保留了这两个文件名。**新增同类"按名字加载"的资源时要一起加进去**，否则 release 包会静默丢图（debug 包正常，只有 release 才暴露）。
- 本项目与 RackNerd 无隶属关系。

## 构建环境

| 项目 | 版本 |
| --- | --- |
| JDK | 17 |
| Gradle | 9.6（wrapper 已内置） |
| AGP | 9.5.3 |
| Kotlin | 2.2.10 |
| Compose BOM | 2026.02.01 |

克隆后需要在项目根目录建 `local.properties`（已被 git 忽略）：

```properties
sdk.dir=/path/to/Android/Sdk
```

---

## ☕ 请我喝杯咖啡

这个 App 免费、无广告、不收集任何数据。如果它帮你省下了几次打开浏览器翻面板的时间，可以扫码支持一下后续维护——完全自愿，不扫码也不影响任何功能。

扫码后金额自定，一两块钱就够买杯速溶了。

<table>
  <tr>
    <td align="center" width="50%">
      <img src="app/src/main/res/drawable/donate_alipay.png" alt="支付宝收款码" width="260"><br>
      <b>支付宝</b>
    </td>
    <td align="center" width="50%">
      <img src="app/src/main/res/drawable/donate_wechat.png" alt="微信赞赏码" width="260"><br>
      <b>微信赞赏</b>
    </td>
  </tr>
</table>

不方便扫码？也可以在 App 里打开 **设置 → 请我喝杯咖啡**，点「打开支付宝」直接跳到付款页。

感谢每一位使用和反馈的朋友。
