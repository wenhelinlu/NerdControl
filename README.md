# NerdControl

非官方 Android 客户端，可同时管理 **RackNerd**（ctrl 面板 client API）和 **搬瓦工 BandwagonHost**（KiwiVM API）的 VPS。

仓库：<https://github.com/wenhelinlu/NerdControl>

## 功能

通用能力（两家都支持）：

- **多 VPS 管理**：两个服务商的机器并存，列表页一眼看到在线状态、IP、操作系统、流量/内存/磁盘占用。
- **电源控制**：开机 / 重启 / 关机，带二次确认，操作后轮询真实状态直到状态翻转。
- **资源用量**：带宽、内存、磁盘的绝对量（按字节自动换算 GB/TB）与百分比进度条。
- **原始 API 调试台**：任意 `action` + 任意附加参数，原样展示 HTTP 状态码、Content-Type 和响应体。
- **中/英双语 + 明暗主题**：即时切换，不需要重启 Activity。
- **两套配色**：Material You（Monet，跟随壁纸/系统主题色取色）与固定品牌绿，可与明暗主题自由组合；选择会持久化。首次启动默认 Monet。
- **自动刷新**：可设 30 / 60 / 300 秒轮询；**应用退到后台时自动暂停**，回到前台再继续。
- **数据时效**：列表和详情都会显示「更新于 X 分钟前」并实时递增。两家面板返回的都是缓存的用量数据，所以必须让用户看得出这组数字有多旧。
- **凭据加密存储**：密钥用 AndroidKeyStore（AES/GCM）加密后保存在本地，并排除在云备份之外。
- **添加前先测连通**：填完凭据点「测试连接」即可验证，不必先存一台坏配置；保存后也会立刻拉一次数据，卡片不会停在「未知」。
- **延迟测试**：详情页可测真实 ICMP 往返，给出每次采样、平均值、最低最高和抖动；若系统不允许打开 ICMP socket，会自动退回 TCP 握手并在界面上标明所用方式。
- **卡片分组**：详情页每个板块（电源、资源、系统、IP、延迟、快照、机房、危险操作）都有图标标题，能一眼区分标题和它下面的内容行。所有可点的行都用描边按钮承载——设置主机名、重置密码、显示原始字段是全宽行按钮，设置 rDNS 是行内小按钮——不再有「看起来像普通文字、其实是按钮」的地方。
- **启动即刷新**：打开应用进入主界面会立刻拉一次数据，不必手动点刷新，卡片不会停在「未知」。

搬瓦工额外能力（KiwiVM 才有）：

- **强制关机**：`kill`，比优雅关机更快断电。
- **机房迁移**：拉取可选机房列表（含流量倍率），二次确认后迁移。**迁移会更换 IPv4 地址并中断服务**，界面上有明确警告。
- **不可逆操作要手抄确认**：重装系统、机房迁移这两个操作，点确认按钮之前必须把要执行的**具体值**（`debian-11-x86_64`、`EUNL_2`）手输一遍，输错则按钮保持禁用。抄常量（比如 `DELETE`）只能证明人在看屏幕，抄真实值还能证明选对了对象——`debian-11` 和 `debian-12` 在一排徽章里几乎看不出区别，这才是真正会犯的错。
- **快照**：列表 / 创建 / 恢复 / 删除 / 标记长期保留，备注按 base64 存取。
- **重装系统**：拉取官方 16 个模板后选择安装。
- **重置 root 密码**：新密码只显示一次，不进日志、不进调试台。
- **改主机名**、**查看节点 / 套餐 / SSH 端口 / 负载 / 流量重置日期**、**IPv6 地址**。

## 两家 API 的能力差异

| 能力 | RackNerd ctrl | 搬瓦工 KiwiVM |
| --- | --- | --- |
| 可用动作 | `info` `status` `boot` `reboot` `shutdown` | `start` `stop` `restart` `kill` + 全套运维调用 |
| 机型位置 | 从不返回 | `node_alias`（`node_location` 在本套餐为空） |
| 内存实时用量 | 有时返回 `总量,0,总量,0` 假零值 | `mem_available_kb` 可信 |
| 反向解析 | 本套餐返回 `This action is unavailable.` | 可用（`rdns_api_available`） |
| 快照 / 重装 / 密码 / 主机名 / IPv6 / 机房迁移 | 不支持 | 支持 |
| 响应格式 | XML，`rdtype=json` 可切 JSON | 固定 JSON，`error: 0` 表示成功 |

`info` 里 `statusmsg` 常常是空串、真实状态在 `vmstat`；ctrl 面板的用量数字是**缓存值**，短时间内重复请求逐字节相同。这些都已在解析层处理。

## 界面

<table>
  <tr>
    <td align="center"><img src="docs/screens/list.png" width="240" alt="服务器列表"><br><sub>多机列表 · 状态与用量一览</sub></td>
    <td align="center"><img src="docs/screens/detail.png" width="240" alt="服务器详情"><br><sub>详情 · 电源控制与资源用量</sub></td>
    <td align="center"><img src="docs/screens/console.png" width="240" alt="API 调试台"><br><sub>原始 API 调试台</sub></td>
  </tr>
</table>

截图用的是演示数据，主机名和 IP 均为 RFC 5737 文档地址（`203.0.113.0/24`），不含任何真实服务器信息。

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

## 使用

### 添加 RackNerd

1. 打开 `https://ctrl.racknerd.com/control.php?vserverid=<你的ID>&tab=api`。
2. 如果显示 "No API settings found"，点 **Generate** 生成 key 与 hash。
3. App 里点右下角 **+**，服务商选 **RackNerd**，填入 key、hash，保存。

### 添加搬瓦工

1. 登录 KiwiVM，进 **API** 页，抄下 VEID 与 API Key。
2. App 里点 **+**，服务商选 **BandwagonHost (KiwiVM)**，只填 API Key 与 VEID 两项即可（端点固定，不需要填）。

### 关于能力边界

RackNerd 面板 API 不提供重装系统、VNC、防火墙、快照等操作；搬瓦工 KiwiVM 则全都提供。本 App 只做各家电 API 真正开放的能力，不会假装支持。

## 代码结构

```
app/src/main/java/com/lm/ll/nerdcontrol/
├── MainActivity.kt
├── data/
│   ├── api/CtrlApiClient.kt      # RackNerd ctrl：OkHttp 调用 + ApiResult 封装
│   ├── api/ApiParser.kt          # XML/JSON 双格式解析（SAX + org.json）
│   ├── api/KiwiVmClient.kt       # 搬瓦工 KiwiVM：快照/重装/密码/主机名/机房迁移
│   ├── api/VpsProvider.kt        # 服务商抽象 + PowerAction 映射
│   ├── model/Server.kt           # 服务器条目 + Vendor 枚举 + 端点常量
│   ├── model/VpsInfo.kt          # ResourceStat 解析与 formatBytes
│   └── store/                    # DataStore 持久化 + Keystore 加密
└── ui/
    ├── App.kt                    # NavHost + 主题/语言注入
    ├── MainViewModel.kt          # 状态、轮询、电源与各服务商动作
    ├── i18n/Strings.kt           # 中英文案表
    ├── theme/Theme.kt            # Monet / 品牌绿 + 明暗，StatusColors
    ├── components/Widgets.kt     # StatusPill / ResourceBar / UsageBar
    └── screens/                  # 列表 / 详情 / 编辑 / 调试台 / 设置 / 捐助
```

## 测试

```
ApiParserTest      10 项   XML/JSON 成功与失败、重复标签、空响应、畸形 XML
ResourceStatTest    9 项   真实抓包数据、内存桩数据识别、单位换算、纯百分比、缺省百分比
ServerCodecTest     7 项   两家密钥分别落在哪个字段、旧数据默认服务商、VEID 兜底显示名
LatencyProbeTest   13 项  平均值/最低最高/抖动计算、本机监听端口实测、拒绝连接算可达、空主机名、ICMP 校验和与报文格式、IPv6 字面量、ICMP 无回包时回退 TCP
AgeTest             6 项   刚刚/秒/分/时/天分档、单位向下取整、时钟偏斜不显示负数、中英文案齐全
```

## 说明

- `minSdk 31`（Android 12），`targetSdk 37`。
- 生产环境只允许 HTTPS；`res/xml/network_security_config.xml` 仅对 `10.0.2.2` / `127.0.0.1` / `localhost` 放行明文，方便本地 mock 联调。
- 收款码图片是运行时按名字查找的（`Resources.getIdentifier`），R8 看不到引用会把它当无用资源删掉，所以 `res/raw/keep.xml` 里用 `tools:keep` 保留了这两个文件名。**新增同类"按名字加载"的资源时要一起加进去**，否则 release 包会静默丢图（debug 包正常，只有 release 才暴露）。
- 凭据不参与云备份：`res/xml/data_extraction_rules.xml` 与 `backup_rules.xml` 都排除了 DataStore 文件。加密密钥在 AndroidKeyStore 里，不会跟着备份走，恢复到新机只会得到一串解不开的 `enc:v1:…`，所以干脆不备份。
- KiwiVM 的 `getLiveServiceInfo` 会顺带返回一张 base64 截图（`screendump_png_base64`，十几 KB），原始字段面板和调试台都会把超长行截断到 120 / 160 字符，避免刷屏。
- 机房迁移的 `migrate/getLocations` 在本套餐返回的 `currentLocation` 是**空串**（`node_location` / `node_datacenter` 同样为空），所以界面显示「当前：未上报」而不是猜一个机房。`migrate/start` 会先校验容量再校验机房名，所以拿不存在的机房去探测只会得到 `734104 Region is full`——无法非破坏性地测试这个动作，因此迁移入口必须二次确认。
- 延迟测试用**真实 ICMP echo**。非 root 应用也能发 ICMP：内核的 `/proc/sys/net/ipv4/ping_group_range`（本机实测是 `0 2147483647`）允许非特权进程打开 `IPPROTO_ICMP` 的 **datagram** socket，`/system/bin/ping` 自己走的就是这条路——不需要 raw socket，也就不需要 `CAP_NET_RAW`。已在本应用的 `untrusted_app` 进程里验证过，能拿到真实回包。两个坑：`DatagramSocket()` 无法指定 `IPPROTO_ICMP`（会 `EINVAL`），必须用 `android.system.Os.socket`；所有 socket 调用必须离开主线程，否则只会得到 `NetworkOnMainThreadException`。若某些 OEM 收窄了 `ping_group_range` 导致 ICMP 不可用，会自动退回 TCP 握手，并在界面上把测量方式标出来。TCP 回退时端口拒绝连接（RST）算成功，因为响应回来了就证明这一趟往返存在；只有完全超时才计为失败。
- 本项目与 RackNerd、BandwagonHost 均无隶属关系。
- 自动刷新的定时器放在 `App.kt` 的 `repeatOnLifecycle(RESUMED)` 里，不在 `MainViewModel`。`viewModelScope` 会活到进程结束，放进去等于退到后台还继续按秒轮询两家面板——既耗电，也会把 KiwiVM 的账号级限流额度浪费在没人看的请求上。
- 两家面板返回的都是**缓存的用量**（同一台机器的 `bw` 在多次采样间字节完全相同），所以界面必须显示「更新于 X 前」。这个时间戳由 `VpsInfo.updatedAt` 提供，`rememberNow()` 每 15 秒推一次，让数字自己往前走，而不是停在数据到手的那一刻。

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

---

## 许可协议

[MIT License](LICENSE) © 2026 wenhelinlu

简单说：可以自由使用、修改、分发，也可以商用，保留版权声明即可。本项目与 RackNerd 官方无关。
