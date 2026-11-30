# V2EX 发帖草稿 · NerdControl

发帖地址：https://www.v2ex.com/new/create （或先选节点再发）
建议节点：`/go/android`（Android）或 `/go/developer`，也可以发 `/go/share`

---

## 标题

NerdControl —— 一个管理 RackNerd VPS 的 Android 客户端（走官方 client API）

备选标题：

- 给自己的 RackNerd 小鸡写了个 Android 客户端，顺手支持了 Monet 取色
- [开源] NerdControl：在手机上开关机、看流量、调 API

## 正文

RackNerd 的 ctrl 面板在手机上用着挺难受——要开浏览器、登录、翻好几层才能点一次重启。我把自己那两台小鸡的管理需求做成了一个原生 Android App，开源出来了。

**做了什么**

- 多台 VPS 并存，列表页直接看到在线状态、IP、系统、流量/内存/磁盘占比
- 开机 / 重启 / 关机，带二次确认，点完自动刷新状态
- 带宽、内存、磁盘的绝对量 + 进度条
- 一个原始 API 调试台：任意 action、任意附加参数，原样显示 HTTP 状态码和响应体
- 中英双语 + 明暗主题 + 两套配色（Material You 壁纸取色 / 固定品牌绿），切换即时生效
- API hash 用 AndroidKeyStore 加密后再落盘

**几个踩过的坑（可能对同样想折腾的人有用）**

1. 面板返回的 `bw` / `hdd` / `mem` 单位是**字节**，不是 GB/MB。文档里完全没写，拿真实数据一算才发现 `2147483648000` 正好是 2000 GB。
2. 凭据无效时 `rdtype=json` 会被忽略，面板照样返回 XML。所以解析器不能信请求参数，得看响应体开头是不是 `<`。
3. 拿不到 `location`。`location=true`、`locationname`、`region=true` 之类的参数全试了，一个都不返回。面板里显示的那个机房位置，API 里根本没有。
4. `action=rdns` 在我这两台上都返回 `This action is unavailable.`。不是"Invalid action"，是动作存在但这个套餐禁用了。App 里做了降级：不报错，只把入口收起来。
5. 有一台的 `mem` 永远是 `<总量>,0,<总量>,0`，另一台同面板就正常。是面板侧的采样缓存问题，不是解析 bug——所以 App 遇到这种桩数据会显示「容量 + 用量未上报」，而不是假装 0%。

**已知边界**

客户端 API 只开放了 `info` / `status` / `boot` / `reboot` / `shutdown`（`rdns` 看套餐）。重装系统、VNC、防火墙、快照这些只能走网页面板，API 里没有对应 action，全试过了。

**截图**

用下面这三行（Markdown 图片语法，每张单独占一行）：

![服务器列表](https://cdn.jsdelivr.net/gh/wenhelinlu/NerdControl@main/docs/screens/list.png)

![服务器详情](https://cdn.jsdelivr.net/gh/wenhelinlu/NerdControl@main/docs/screens/detail.png)

![API 调试台](https://cdn.jsdelivr.net/gh/wenhelinlu/NerdControl@main/docs/screens/console.png)

如果想让三张图并排成一行，可以改用下面这个 HTML 表格。**注意：V2EX 的 Markdown 渲染器对原始 HTML 支持不保证，很可能被转义成纯文本显示出来**。发帖前一定要在预览里确认；一旦表格没渲染，就退回上面那三行。

```html
<table>
  <tr>
    <td align="center"><img src="https://cdn.jsdelivr.net/gh/wenhelinlu/NerdControl@main/docs/screens/list.png" width="240" alt="服务器列表"><br><sub>多机列表 · 状态与用量一览</sub></td>
    <td align="center"><img src="https://cdn.jsdelivr.net/gh/wenhelinlu/NerdControl@main/docs/screens/detail.png" width="240" alt="服务器详情"><br><sub>详情 · 电源控制与资源用量</sub></td>
    <td align="center"><img src="https://cdn.jsdelivr.net/gh/wenhelinlu/NerdControl@main/docs/screens/console.png" width="240" alt="API 调试台"><br><sub>原始 API 调试台</sub></td>
  </tr>
</table>
```

截图里是演示数据，主机名和 IP 用的都是 RFC 5737 文档地址，没有真实服务器信息。

**链接**

- 源码：https://github.com/wenhelinlu/NerdControl
- 直接下载 APK：https://github.com/wenhelinlu/NerdControl/releases
- 没上架应用商店，侧载安装。最低 Android 12。

---

## 发帖时的注意事项

1. **语法选 Markdown**。V2EX 现在发帖默认就是 Markdown，回帖也支持了。Markdown 模式下图片用 `![说明](链接)`，任意图床都行——但**很多图床有防盗链**（微博那类直接不显示），所以下面的链接我都选了正经 CDN。
2. **图片链接必须单独占一行**，前后不要和其他文字挤在一起，否则可能被当成普通链接。
3. **jsdelivr 在国内偶尔会被墙**。如果预览时图片出不来，把 `cdn.jsdelivr.net/gh/wenhelinlu/NerdControl@main/` 换成 `raw.githubusercontent.com/wenhelinlu/NerdControl/main/`，或者干脆把图传到 [V2EX 自己的图库](https://www.v2ex.com/i)（需要 Pro 会员）或 imgur，再换链接。
4. 如果换成 imgur，链接要用 `https://i.imgur.com/xxxx.png` 这种带 `i.` 子域名和扩展名的形式——原生格式下不带 `i.` 和扩展名的链接不会自动展开成图片。
5. 发帖前用编辑器右侧的预览确认一遍，尤其是图片和代码块。
