# NerdControl

非官方 Android 客户端，用来管理 RackNerd VPS（走 ctrl 面板的 client API）。

仓库：<https://github.com/wenhelinlu/NerdControl>

本项目在真机凭据下对着 `ctrl.racknerd.com` 做过实测，下面所有接口细节都来自实际抓包，不是猜的。

## 功能

- **多 VPS 管理**：多台服务器并存，列表页一眼看到在线状态、IP、操作系统、流量/内存/磁盘占用。
- **电源控制**：开机 / 重启 / 关机，带二次确认，操作后自动重新拉取状态。
- **资源用量**：带宽、内存、磁盘的绝对量（按字节自动换算 GB/TB）与百分比进度条。
- **原始 API 调试台**：任意 `action` + 任意附加参数，可选 `rdtype=json` / `GET`，原样展示 HTTP 状态码、Content-Type 和响应体。
- **中/英双语 + 明暗主题**：即时切换，不需要重启 Activity。
- **两套配色**：Material You（Monet，跟随壁纸/系统主题色取色）与固定品牌绿，可与明暗主题自由组合；选择会持久化。
- **自动刷新**：可设 30 / 60 / 300 秒轮询。
- **捐助页**：支付宝 / 微信赞赏码两个渠道，点击收款码全屏放大；收款码图片按文件名约定加载，换图不需要改代码。
- **关于页直达仓库**：设置 → 关于 → 源代码，一键用浏览器打开本仓库；地址写在 `res/values/strings.xml` 的 `repo_url`，Fork 后改这一行即可。
- **凭据加密存储**：API hash 用 AndroidKeyStore（AES/GCM）加密后落盘。

### 添加捐助收款码

把你的收款码图片放到 `app/src/main/res/drawable/`，并命名为：

```
donate_alipay.png    # 支付宝收款码
donate_wechat.png    # 微信赞赏码
```

App 运行时用 `resources.getIdentifier(...)` 按名字查找，所以：

- 不放图片也能正常编译运行，捐助页显示「尚未添加收款码」占位；
- 只放其中一个也可以，另一个保持占位；
- 换图只替换文件，不需要改任何代码。

建议使用正方形、白底、边距留白的 PNG（支付宝/微信导出的原图即可，建议 ≥ 500×500）。

### 直达钱包的链接

手机上没法扫自己屏幕上的码，所以捐助页在二维码下方额外提供「打开支付宝 / 打开微信 / 打开链接」按钮。链接就写在 `app/src/main/res/values/strings.xml`：

```xml
<string name="donate_alipay_link" translatable="false">https://qr.alipay.com/…</string>
<string name="donate_wechat_link" translatable="false">wxp://…</string>
```

这两个值就是从收款码里解出来的内容（可用任意扫码工具读出）。**换收款码时记得同步改这里**，否则按钮会指向旧账户；留空则该按钮自动隐藏。

行为说明：

- 装了支付宝 → 按钮文案「打开支付宝」，走 `alipays://platformapi/startapp?saId=10000007&qrcode=<链接>` 直接进扫码结果页；
- 装了微信 → 「打开微信」，直接打开 `wxp://` 链接；
- 都没装、但链接是 `https://` → 「打开链接」，交给浏览器；
- `wxp://` 没有可用的浏览器回退，所以没装微信时**不显示**微信按钮，避免点了没反应。
- `AndroidManifest.xml` 里的 `<queries>` 声明是必需的：Android 11+ 的包可见性限制会让「是否安装了支付宝/微信」的检查恒为 false，没有它按钮根本不会出现。

### 实测的能力边界

真实面板（`ctrl.racknerd.com`）只开放了下面这些能力，App 也严格只做这些：

| 能用 | 不能用（面板返回 `Invalid action`） |
| --- | --- |
| `info` 读取主机与用量 | `vnc` / `console` |
| `status` 读取在线状态 | `hostname` 改主机名 |
| `boot` / `reboot` / `shutdown` | `firewall`、`reinstall`、`rescue` |
| `rdns` 改反向解析（**看套餐**） | `listips`、`bw`、`stats`、`usage` |

另外几条限制实测确认：

- **内存用量可能是空的（按机器而异）。** 一台机器上 `mem` 一直是 `<总量>,0,<总量>,0`，同一面板的另一台机器却能正常返回 `<总量>,已用,可用,百分比`。两台机器的 `bw` 在连续多次采样中也逐字节不变，说明面板的用量数据是**缓存值**——缓存里有读数就正常显示，缓存里是 0 就一直是 0。App 遇到"总量大于 0 但已用为 0 且可用等于总量"的体时，不显示 `0%`，而是显示容量加"用量未上报"，并在资源区附一行说明。
- **机房位置读不到。** `location=true`、`locationname`、`region`、`node`、`serverlocation` 逐个试过，返回体里都没有位置字段。所以详情页默认不显示"机房位置"这一行。
- **rDNS 可能是套餐级禁用。** 两台测试机上都这样：调用返回 `{"status":"error","statusmsg":"This action is unavailable."}` —— 不是 `Invalid action`，说明动作存在但该套餐未开通。App 遇到这个会记住状态，隐藏设置入口，并在 IP 卡片下提示"该套餐不支持通过 API 修改反向解析"。
- 老域名 `https://nerdvm.racknerd.com/api/client/command.php` **已下线**，访问会返回一个"We've Moved"的 HTML 页面。端点里保留它只是为了兼容，正常填 `ctrl.racknerd.com`。

## API 契约

端点（每台 VPS 独立凭据）：

```
https://ctrl.racknerd.com/api/client/command.php
```

每个请求都必须带 `key`、`hash`、`action`；GET 与 POST 表单都接受；默认返回 XML，加 `rdtype=json` 请求 JSON。

`action=info`（带全部 flag）的真实返回：

```xml
<ctrl>
  <status>success</status>
  <statusmsg></statusmsg>
  <hostname>racknerd-1a2b3c4</hostname>
  <ipaddress>203.0.113.10</ipaddress>
  <template>linux-ubuntu-24.04-x86_64-minimal-latest-v1</template>
  <os>Ubuntu 24.04 64 Bit</os>
  <vmstat>online</vmstat>
  <ipaddr>203.0.113.10</ipaddr>
  <bw>2147483648000,18454937600,2129028710400,1</bw>
  <hdd>26843545600,4993318912,21850226688,19</hdd>
  <mem>1073741824,0,1073741824,0</mem>
</ctrl>
```

> 上面这些返回体是实测抓包，只把主机名和 IP 换成了文档保留地址（RFC 5737）。用量数字是原样保留的。

同一账号下另一台 VPS 的 `action=info`（内存有真实读数）：

```xml
<ctrl>
  <status>success</status>
  <statusmsg></statusmsg>
  <hostname>racknerd-5d6e7f8</hostname>
  <ipaddress>203.0.113.11</ipaddress>
  <os>Ubuntu 24.04 64 Bit</os>
  <vmstat>online</vmstat>
  <bw>3221225472000,1714421760,3219511050240,0</bw>
  <hdd>21474836480,2435842048,19038994432,11</hdd>
  <mem>1073741824,288358400,785383424,27</mem>
</ctrl>
```

对比两台机器可以看出：`mem` 为 `<总量>,0,<总量>,0` 是**这台机器**的问题，不是 KVM 机型的通病——另一台同样是 KVM，`mem` 正常返回 275 MB 已用、27%。

`action=status`：

```json
{"status":"success","statusmsg":"online","vmstat":"online"}
```

`action=boot` / `reboot` / `shutdown`：

```json
{"status":"success","statusmsg":"booted"}
```

### 实测出来的坑，代码里都已处理

1. **`bw` / `hdd` / `mem` 的单位是字节，不是 GB/MB。** 上例 `bw` 总量 2147483648000 = 正好 2000 GB，`mem` 总量 1073741824 = 正好 1 GB。所以直接按字节格式化，不能乘任何系数。
2. **`mem` 的已用值可能是写死的 0。** 总量大于 0、已用 0、可用等于总量——这个组合代表面板这次没拿到读数，不代表机器空闲。`ResourceStat.usageKnown` 专门识别这种桩数据，UI 据此显示容量而不显示 0%。
3. **凭据无效时面板无视 `rdtype=json`**，一律返回 XML。解析器按**内容**判断格式（首个非空字符是不是 `<`），而不是按请求参数。
4. **fail 不只一种写法**：`<status>` 可能是 `error`、`failed`，也可能是 `success` + 非空 errors；都按失败处理。
5. **`info` 的 `statusmsg` 是空串**，在线状态在 `vmstat` 里。只看 `statusmsg` 会把在线机器显示成"未知"。解析顺序是 `vmstat` → `statusmsg` → `state` → `status`。
6. **凭据留空不是返回业务错误，而是直接 HTTP 403。** 面板只在权限校验通过后才会走到 action。
7. **凭据刚 Generate 出来时可能短暂被拒**，返回 `Invalid key or hash`；过几分钟即可用。别急着怀疑参数名或编码。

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

产物 `app-release-unsigned.apk`，约 3.8 MB。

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
