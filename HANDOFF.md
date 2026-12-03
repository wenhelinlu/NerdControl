# HANDOFF

给下一位接手这个仓库的人（或未来的我）：当前状态、做过什么、下一步、以及踩过的坑。

**最后更新**：2026-12-02，对应 `v1.1.2`（commit `5439e57`）。

---

## 1. 这是什么

`NerdControl` —— 一个 Android 应用，用来管两台不同服务商的 VPS：

| 服务商 | API | 鉴权 | 端点 |
| --- | --- | --- | --- |
| RackNerd | ctrl 面板 client API（SolusVM 风格） | `key` + `hash` | `https://ctrl.racknerd.com/api/client/command.php` |
| 搬瓦工 BandwagonHost | KiwiVM API | `veid` + `api_key`（存在 `Server.key` 里） | `https://api.64clouds.com/v1` |

不上架应用商店，侧载自用。仓库：<https://github.com/wenhelinlu/NerdControl>（**公开**，这一点很重要，见第 6 节）。

技术栈：Kotlin + Jetpack Compose + Material 3，OkHttp 5，DataStore，AGP 9.5.3 / Gradle 9.6 / JDK 17，`compileSdk 37` / `minSdk 31`（Android 12，因为 Material You 动态取色从这里开始）。

---

## 2. 当前状态：已完成

`v1.1.2` 已发布：<https://github.com/wenhelinlu/NerdControl/releases/tag/v1.1.2>，CI 两个 job 全绿，45 项单测全过。

### 功能面

**通用**
- 多 VPS 列表 + 详情，电源控制（开机 / 重启 / 关机，搬瓦工额外有强制关机 `kill`）
- 资源用量（流量 / 内存 / 磁盘），带进度条和百分比
- 中英文即时切换、明暗主题、两套配色（品牌绿 / Material You 壁纸取色），切换不重启 Activity
- 原始 API 调试台：自定义 action + 参数，显示原始响应、格式化 JSON、可复制
- 延迟测试：真实 ICMP echo，5 次采样，给平均 / 最低最高 / 抖动；拿不到 ICMP socket 时自动退回 TCP 握手并在界面标明
- 数据时效显示（`更新于 X 分钟前`），每 15 秒自增，与网络请求无关
- 自动刷新 30 / 60 / 300 秒可调，**退到后台自动暂停**
- 添加服务器前可「测试连接」，保存后立刻拉一次数据
- 凭据用 AndroidKeyStore AES/GCM 加密落盘
- 捐助页（支付宝 / 微信收款码 + 条件性跳转钱包）

**搬瓦工专属（KiwiVM 才有）**
- 快照：列表 / 创建 / 恢复 / 删除 / 标记长期保留（备注 base64 自动解码）
- 重装系统：拉取 16 个官方模板
- 重置 root 密码（新密码只显示一次，不进日志、不进调试台）
- 设置主机名
- 机房迁移：拉取可选机房（含流量倍率）
- 展示节点 / 套餐 / SSH 端口 / 负载 / IPv6 / 流量重置日期

**防误操作**
- 重装系统、机房迁移：点确认前必须**手抄要执行的具体值**（`debian-11-x86_64`、`EUNL_2`），输错则确认键保持禁用

### 工程面

- 单一提交历史，语义化提交信息，`main` 分支
- CI（`.github/workflows/android.yml`）：push / PR / tag / 手动触发；跑单测 → 出包 → 签名 → 上传 artifact；**打 `v*` tag 时自动建 GitHub Release**
- 版本号由 tag 推导：`v1.2.3` → `versionName=1.2.3`、`versionCode=10203`（公式 `MAJOR*10000 + MINOR*100 + PATCH`）
- release 用真证书签名（不是 debug key），四个 secrets 已配好，见第 4 节
- 45 项单测：`ApiParserTest` 10、`LatencyProbeTest` 13、`ResourceStatTest` 9、`ServerCodecTest` 7、`AgeTest` 6
- `README.md` 面向使用者，含截图（`docs/screens/`，演示数据）、两家 API 能力差异表、构建说明
- `docs/v2ex-post.md` 留着一份论坛发帖草稿

---

## 3. 下一步计划

按价值排序，都是**想清楚了但没做**的，不是「应该做但没想好」。

### 3.1 真机验证机房迁移（最重要）

迁移的确认框我只点过「取消」，`migrate/start` **从未真正执行过**。手抄确认是纯客户端逻辑，已实测；但迁移真实施后的行为（换 IP、中途关机多久、面板如何回报状态、`refreshServer` 的 3 秒延迟够不够）完全没验证过。

`MainViewModel.migrate()` 现在是 `delay(3000)` 然后 `refreshServer(server)`。真机上如果 3 秒不够，用户会看到旧 IP 或者报错，得改成轮询。

**建议**：找一次真要搬家的机会，第一次手动盯完全程，再决定要不要加轮询。

### 3.2 `VpsInfo` 里两个没人渲染的字段

`VpsInfo.template` 和 `VpsInfo.statusMessage` 解析了但 UI 从不使用（`template` 在 RackNerd 是 `linux-ubuntu-24.04-x86_64-minimal-latest-v1` 这种，比 `os` 更精确；`statusMessage` 在 `info` 调用里通常是空串）。

要么在「系统」卡片里展示 `template`，要么删掉字段。留着解析不渲染是负担。

### 3.3 ConsoleScreen 的响应没有历史

`ConsoleScreen.kt` 用 `remember` 存响应，**旋转屏幕就丢**；请求字段却用了 `rememberSaveable`，两边不一致。而且没有请求历史，调 API 时想对比两次响应只能重发。

改成 `rememberSaveable` + 一个最多 N 条的历史列表。

### 3.4 RackNerd 侧还有两个未接的能力

面板网页端有、但 client API 不开放（实测过，别浪费时间）：
- `action=rdns` 对这台套餐返回 `This action is unavailable.`——是套餐限制，不是代码问题
- `location` 字段任何参数组合都不返回，所以 RackNerd 详情里没有机房那一行

**不要**去试探别的端点（`stats.php` / `info.php` / `vnc` / `hostname` / `firewall` 等），实测全是 `Invalid request` 或 `Invalid action`。README 的历史版本里记过完整清单。

### 3.5 依赖可注入性

`MainViewModel` 里直接 `ServerStore(app)` 和 `CtrlApiClient()` 构造，不是注入的，所以状态机无法单测。目前测试只覆盖纯函数（解析器、字节格式化、年龄格式化、编解码）。

要提升覆盖率得先引入构造注入（不一定要上 Hilt，手写一个 `AppContainer` 就够）。

### 3.6 小的

- `gradle/libs.versions.toml` 里 `okhttp-logging` 声明了但从未引用，删掉或接上
- 没有下拉刷新、没有触感反馈、没有列表/详情切换动画
- `app/src/androidTest/.../ExampleInstrumentedTest.kt` 还是模板，没删

---

## 4. 关键操作

### 打正式包

**必须**先导出四个环境变量，否则 `assembleRelease` 产出的是 **debug 签名**的包（这个坑踩过两次，APK 名字一样、大小接近，只有 `apksigner` 能看出来）：

```powershell
$env:JAVA_HOME = 'D:\Java\jdk-17'
$pw = (Get-Content 'D:\Work\AndroidStudioProjects\NerdControl-release\release-password.txt' -Raw).Trim()
$env:KEYSTORE_PATH     = 'D:\Work\AndroidStudioProjects\NerdControl-release\release.jks'
$env:KEYSTORE_PASSWORD = $pw
$env:KEY_ALIAS         = 'nerdcontrol'
$env:KEY_PASSWORD      = $pw
.\gradlew.bat :app:testDebugUnitTest :app:assembleRelease --console=plain
```

产物：`app/build/outputs/apk/release/app-release.apk`。

**签名材料在仓库目录之外**（`D:\Work\AndroidStudioProjects\NerdControl-release\`），刻意如此，避免误提交。**丢了就无法再发布可覆盖升级的新版本**，请自行备份。

### 发版

```powershell
# 1. 改 app/build.gradle.kts 里的默认版本号（保持和 tag 一致）
# 2. 提交
git add -A; git commit -F .tmp\msg.txt   # 注意用 -F，不要用 -m（见第 6 节）
# 3. 打 annotated tag（v1.0.0 是轻量 tag，之后都是 annotated）
git tag -a v1.1.3 -F .tmp\tag.txt
git push origin main --follow-tags
```

CI 会自动建 Release。但**自动生成的 release body 只有一行 compare 链接**，需要手动补：

```powershell
$rel = Invoke-RestMethod -Uri 'https://api.github.com/repos/wenhelinlu/NerdControl/releases/tags/v1.1.3' -Headers $h
# PATCH 必须用 /releases/{数字 id}，用 /releases/tags/{tag} 会 404
$payload = @{ body = $body } | ConvertTo-Json
Invoke-RestMethod -Method Patch -Uri "https://api.github.com/repos/wenhelinlu/NerdControl/releases/$($rel.id)" `
  -Headers $h -Body ([Text.Encoding]::UTF8.GetBytes($payload)) -ContentType 'application/json; charset=utf-8'
```

中文 body 必须走 `[Text.Encoding]::UTF8.GetBytes()`，否则 PowerShell 会把 CJK 塞成乱码。

### GitHub API 取 token

```powershell
$tok = (("protocol=https`nhost=github.com`n`n" | git credential fill) -split "`n" | Where-Object { $_ -like 'password=*' }) -replace '^password=',''
$h = @{ 'User-Agent'='dsh'; 'Authorization'="Bearer $tok" }
```

token 是 40 字符 `gho_…`，权限 `gist, repo, workflow`。

### 模拟器

AVD `NerdTest`（android-35 google_apis_playstore x86_64），adb 在 `D:\Android\Sdk\platform-tools\adb.exe`，设备 1080x2400。

```powershell
Start-Process 'D:\Android\Sdk\emulator\emulator.exe' -ArgumentList '-avd','NerdTest','-no-snapshot','-no-boot-anim','-gpu','swiftshader_indirect','-no-audio' -WindowStyle Hidden
```

**装包前一定要先 `adb uninstall`**，并且**检查 `adb install` 的退出码**（见第 6 节第 1 条）。

`uiautomator dump` 经常返回 `ERROR: null root node returned by UiTestAutomationBridge.`，重试即可。仓库里 `.tmp/ui.ps1` 是个带重试的封装（`dump` / `tap` / `text` / `key` / `clear` / `shot`），但 `.tmp` 在 `.gitignore` 里，不随仓库走。

---

## 5. 卡住的问题

### 5.1 模拟器完全无法测试 ICMP

模拟器 NAT 只对网关 `10.0.2.2` 回 ICMP，对真实公网地址 100% 丢包（`ping 8.8.8.8` 无响应）。所以**延迟测试的 ICMP 路径在模拟器上永远测不出真实 VPS 的延迟**，只能用 `10.0.2.2` 验证逻辑正确。

这导致一个真实的历史事故：我一开始在模拟器上测不出来，错误地断言「Android 应用发不出 ICMP」，改用 TCP 握手实现了一版（commit `fbd6e59`）。直到用户反馈「瓦工助手+ 可以 ping」才推翻重做（`43ae888`）。

**真机验证只能靠用户**：`v1.1.1` 发布时用户回复「在手机上安装测速正常」，才算闭环。

### 5.2 模拟器 DNS 曾彻底失效且无法修复

某次 `ping api.64clouds.com` / `ping github.com` 全部 `unknown host`，`getprop net.dns1` 为空，DNS 服务器 `10.0.2.3` 本身可 ping 通。`svc wifi disable/enable`、`cmd connectivity airplane-mode enable/disable`、切换 WiFi 全部无效。最终靠重启模拟器恢复。

期间 `http://10.0.2.2:8765` 的本地 mock 仍可用（不需要 DNS），所以还能做 UI 验证。

### 5.3 无法运行 instrumented test

`:app:connectedDebugAndroidTest` 会失败：

```
Could not resolve com.android.tools.utp:gradle-work-action:32.5.3
```

AGP 9.5 依赖的 UTP 构件在 Google Maven 和 Maven Central 都拉不到。所以所有测试都是 JVM 单测。想验证设备能力（比如 ICMP socket 是否可用），只能**把探针代码临时放进 `main` 里加个调用点**，从界面触发，看日志——不要试图用 androidTest。

另外 AGP 9.5 配 configuration cache 时 `--no-configuration-cache` 有时是必须的。

### 5.4 面板返回的是缓存用量

两家面板都会返回缓存的用量数据：同一台机器连续多次 `info`，`bw` 字节数**完全不变**。所以资源数字天然滞后于机器真实状态。

这直接催生了「数据时效」功能（`VpsInfo.updatedAt` + 每 15 秒刷新一次的 `rememberNow()`）。如果以后有人想让数字「变准」，先想清楚：**这不是 App 的 bug，是面板的行为**，App 只能诚实标注有多旧。

### 5.5 搬瓦工某台机器的内存用量是假的

某台 KVM 机器的 `mem` 字段永远是 `<总量>,0,<总量>,0`（总量 1 GB，已用 0），换 key、重新生成 API 都不变；而同一面板下另一台机器 `mem` 正常返回 `1073741824,288358400,785383424,27`。

结论是**单机采样缺失**，不是机型/虚拟化规则。代码里用 `ResourceStat.usageKnown` 识别这种桩数据，UI 显示「容量 + 用量未上报」而不是「0%」。

（早期我错误地在 UI 文案里写成「KVM 只在 OpenVZ 上统计内存」，被第二台机器的数据推翻，已改。）

### 5.6 `migrate/start` 无法非破坏性探测

传一个明显非法的 `location=NOT_A_REAL_LOC`，返回的是：

```json
{"error":734104,"message":"Region is full. Please try again in a few hours."}
```

也就是说服务端**先校验容量、后校验名字**。非法名字和机房满了返回同一个错误，无法用它来试探接口行为。所以迁移只能靠确认框拦住误操作，没法在实现阶段验证。

---

## 6. 踩过的坑

按「再踩一次会浪费时间」排序。

### 6.1 `adb install -r` 静默失败，看到的是旧界面

签名不一致时它输出：

```
Failure [INSTALL_FAILED_UPDATE_INCOMPATIBLE: Existing package com.lm.ll.nerdcontrol signatures do not match newer version; ignoring!]
```

但**退出码常被管道吞掉**，于是截图显示旧 UI，我误判「功能没生效」，白查了好几轮。

规则：切签名（debug ↔ release）前**先 `adb uninstall`**，并且每次都检查 `adb install` 的返回。

### 6.2 资源被 R8 裁掉，捐助收款码在正式包里变回占位符

`DonateScreen` 用 `resources.getIdentifier("donate_alipay", "drawable", ...)` **按名字运行时查找**——这样设计是为了让没有图片的 fork 也能编译。代价是 R8 资源裁剪器看不到任何引用，直接把两张 PNG 从 release 包里删了。debug 包正常，release 包显示「尚未添加收款码」。

修复：`app/src/main/res/raw/keep.xml`：

```xml
<resources xmlns:tools="http://schemas.android.com/tools"
    tools:keep="@drawable/donate_alipay,@drawable/donate_wechat" />
```

**还有一个二次坑**：验证时我直接扫 APK 里的 zip 条目名，看到 `STILL MISSING` 就以为没修好。其实 AGP 9.5 在 release 里**还混淆资源文件名**（`res/se.png`、`res/pa.png`），条目名对不上但资源表是对的。正确验证方式是 `aapt2 dump resources`，看**逻辑资源名**：

```powershell
& 'D:\Android\Sdk\build-tools\35.0.0\aapt2.exe' dump resources app-release.apk | Select-String 'donate_'
```

### 6.3 `git commit -m` 会把多行中文消息搅成 pathspec

带 `\"` 转义、引号、换行的消息在 PowerShell 下会被拆开，报：

```
fatal: ... did not match any file(s) known to git
```

规则：**把消息写进文件，用 `git commit -q -F .tmp\msg.txt`**。

### 6.4 `AlertDialog` 的 `text` 槽只有一个滚动容器

重装系统的对话框要放 16 个模板徽章 + 确认输入框。用 `material3.AlertDialog` 时，内容超高会把输入框和按钮**悄悄裁掉**（Material 不报错、不显示滚动条），弹窗变成无法确认的死路。中文界面因为多折一行，每次都触发；英文只是侥幸。

在 `text` 槽里再套一层 `verticalScroll` **没用**，反而更糟：嵌套同向滚动导致测量错乱，模板徽章整个消失。

修复：换成自绘 `Dialog`（`TypedConfirmDialog`，在 `Widgets.kt`），标题和按钮固定、只有内容区滚动。

### 6.5 两个对话框叠在一起

重装流程里曾经同时存在一个占位 `AlertDialog`（只有警告文字 + 取消）和真正的选择框，占位框在上层。点进去看到的永远是「只有取消」的死路，看起来像功能没做完。已删除占位框。

教训：**一个流程只留一个对话框**；发现「点了没反应」时，先 dump 一次看是不是有两个弹窗。

### 6.6 Compose 里不能在默认参数里读 `LocalStrings.current`

```kotlin
fun ResourceBar(detail: (ResourceStat) -> String = { ... LocalStrings.current ... })  // 编译失败
```

报 `@Composable invocations can only happen from the context of a @Composable function`。默认值不是 composable 上下文。

正确写法：默认值设 `null`，在函数体里 `val render = detail ?: { ... }`。

### 6.7 `KeyboardArrowRight` 的 import

必须**同时**有：

```kotlin
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
```

然后写 `Icons.AutoMirrored.Filled.KeyboardArrowRight`。少任何一个都解析不出来，且报错信息不直观。

### 6.8 `adb shell input text` 是追加不是替换，且空格变 `%s`

- 输入 `'Tokyo Web'` 得到的是 `Tokyo`（空格被当参数分隔）
- 往已有内容的输入框输入会**追加**：VEID `600752` → `6007523`
- 清空输入框：`input keycombination 113 29`（Ctrl+A）+ 一次 `keyevent 67` **在 release 包上不可靠**，得循环 45 次 `keyevent 67`
- 分多次输入长字符串会拼成乱码，**整个字符串一次输入**

### 6.9 点击坐标必须现 dump，不能复用

设备是 1080x2400，但我看到的截图会被降采样。更麻烦的是**同一个按钮会移动**：表单的 Save 在键盘弹起时是 `797,1477`，键盘收起时是 `797,398`。

规则：先 `uiautomator dump` 解析出 `bounds`，再点；不要凭截图估算。

### 6.10 GitHub 网络间歇性 TLS 失败

```
fatal: unable to access '...': TLS connect error: error:0A000126:SSL routines::unexpected eof while reading
```

`Test-NetConnection github.com -p 443` 一直通，但 git 默认的 OpenSSL 后端对这个半开连接比 Windows schannel 敏感。

修复（已持久化在 `.git/config`）：

```powershell
git config http.sslBackend schannel
git config http.version HTTP/1.1
```

仍可能失败，重试通常就好。

### 6.11 `run-as` 的 SELinux 域比应用本身宽松

排查 ICMP 能力时，我用 `adb shell run-as com.lm.ll.nerdcontrol ...` 做的探针，结论不可信：`run-as` 跑在 `u:r:runas_app:s0`，比真实应用的 `u:r:untrusted_app:s0` **更宽松**。必须在应用进程内验证。

### 6.12 主线程网络会伪装成「权限被拒绝」

第一次在 `MainActivity.onCreate` 里同步发 ICMP/TCP 探针，三个都「失败」，看起来像权限问题。实际全是 `NetworkOnMainThreadException`（StrictMode）。挪到后台线程后全部成功。

### 6.13 `DatagramSocket` 无法发 ICMP

```kotlin
DatagramSocket()  // 发 ICMP 会 IOException: sendto failed: EINVAL
```

构造器写死了 `IPPROTO_UDP`，跟权限无关。必须用 `Os.socket(AF_INET, SOCK_DGRAM, IPPROTO_ICMP)` 显式指定协议。

### 6.14 内层 `create("release") { }` 里属性名遮蔽

```kotlin
signingConfigs.create("release") {
    storePassword = storePassword   // 'val' cannot be reassigned
}
```

左边是 config 的属性，右边因为同名解析成了它自己，而不是外层变量。把局部变量改名（`ksPassword` 等）。

### 6.15 CI 里 `System.getenv` 对「空字符串」和「未设置」不区分

workflow 总是 export 四个签名环境变量，没配 secret 时值是 `""` 而不是 `null`，于是 `if (x != null)` 放行，最后 `file("")` 报：

```
* What went wrong: Cannot convert '' to File.
```

改成 `!ksPath.isNullOrBlank()`。

### 6.16 `android-actions/setup-android@v3` 已失效

它会执行 `sdkmanager --install tools`，而 `tools` 这个包早就从 Google 仓库下架了，直接 exit 1。用 `@v4`。

### 6.17 `gradlew` 提交时是 `100644`，Linux runner 上 `Permission denied`

```powershell
git update-index --chmod=+x gradlew
```

### 6.18 仓库是公开的

`https://github.com/wenhelinlu/NerdControl` **public**。任何提交进去的东西全网可见，包括截图。

已经做过的处理：
- README 里抓包样例的主机名和 IP 换成了 RFC 5737 文档地址（`203.0.113.x`）
- 截图用本地 mock（`10.0.2.2:8765`）的演示数据，不是真机
- 签名材料在仓库外，`.gitignore` 里有 `*.jks` / `*.keystore` / `keystore.properties`

**提交前请 grep 一遍**真实凭据和真实 IP：

```powershell
git grep -nE 'ZR7YK-VPG1T|fb2c018d|ca7a16ec|ecbc3e44|640becac|private_1nyF|107\.150\.19\.|23\.226\.135\.|172\.96\.248\.'
```

（上面这些 token 是历史凭据的**前缀特征**，不是完整值，用来抓泄漏。真实凭据只在设备 DataStore 和聊天记录里。）

---

## 7. 关键代码位置

| 关心什么 | 看哪里 |
| --- | --- |
| 两家 API 的分发 | `data/api/VpsProvider.kt`（`Vendors.forServer`） |
| RackNerd 解析 | `data/api/ApiParser.kt`（XML/JSON 按负载形状判断，不看请求头） |
| 搬瓦工调用 | `data/api/KiwiVmClient.kt`（22 KB，最重的一个文件） |
| 延迟测量 | `data/api/LatencyProbe.kt`（ICMP + TCP 回退） |
| 凭据加密 | `data/store/CredentialCipher.kt` + `ServerStore.kt` 的 `ServerCodec` |
| 明暗 / 配色 | `ui/theme/Theme.kt`（`Palette` 枚举 + `paletteScheme()`） |
| 文案（唯一来源） | `ui/i18n/Strings.kt`（`Strings` 数据类 + `En` / `Zh` 两个实例） |
| 详情页（51 KB，最大） | `ui/screens/ServerDetailScreen.kt` |
| 危险操作确认 | `ui/components/Widgets.kt` 的 `TypedConfirmDialog` |

**改文案的唯一正确做法**：在 `Strings` 数据类加字段，然后 `En` 和 `Zh` 两个实例都要赋值。少一个就编译失败——这是有意的，防止漏翻译。

---

## 8. 已知的设计取舍（别当成 bug 改掉）

- **`rdtype=json` 对 RackNerd 不可靠**：凭据无效时面板无视这个参数、照样返回 XML。所以解析器按负载形状判断，不看请求偏好。别「优化」成相信请求参数。
- **RackNerd 没有 `location`**：不是漏解析，是面板根本不返回。别去加「未知」以外的占位。
- **RackNerd 没有强制关机**：SolusVM 的 `shutdown` 是优雅关机，`kill` 不存在。所以 `PowerAction.Kill` 在 RackNerd 上降级成 `shutdown`，界面上也不显示「强制关机」按钮。
- **内存可能显示「用量未上报」而非 0%**：见 5.5，是面板桩数据。
- **`Byte` 单位**：两家都返回**字节**数（不是 GB/MB）。早期实现按 GB/MB 换算，把真实数字放大了 2^20 倍。现在统一 `formatBytes`。
- **状态色全是固定色，不跟配色走**：online / offline / unknown 在两套 palette、明暗两种主题下都取自 `Color.kt` 里的六个固定值（`StatusOnline` / `StatusOffline` / `StatusUnknown` 及各自 `…Dark`），`Theme.kt` 的 `statusColorsFor(dark)` 只按明暗挑一组。理由有两个：绿色本身就是「运行中」的含义，用壁纸主题色的点表示在线会被读成装饰甚至警告（旧实现里 Monet 取 `colorScheme.primary`，壁纸是蓝紫时点也是蓝紫）；而且旧实现让 offline 取 `error`、unknown 取 `outline`，那两个值本是填充色和分隔线，药丸却用同一颜色写文字，实测暗色 error 只有 2.0:1、亮色 outline 只有 3.3:1，根本读不清。别「统一」回 `colorScheme.primary` / `error` / `outline`。
- **状态色分亮暗两值，对比度按 tint 后的药丸底色算**：药丸用 `color.copy(alpha = 0.14f)` 画自己的底、同一颜色写文字，所以每个状态色其实是个文字色，必须对**自己 tint 过的那层底**过 4.5:1（不是对卡片底）。旧的中间调值当初当填充色挑的，实测 2.9:1（亮）、2.0:1（暗）。现在的六个值在两套 palette 上都实测 ≥4.5:1，最差的是 Monet 亮 4.56。改色时请用 `.tmp/pillprobe.py`（截图 + uiautomator dump，逐药丸算 WCAG 对比度）复测，别只看卡片。
