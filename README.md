<div align="center">

<img src="desktop/src/main/resources/icon.png" width="120" alt="云析 YunX-Desktop" />

# 云析 macOS 版 · YunX-Desktop for macOS

**粘贴分享链接，直接高速下载 —— 云析桌面版的 macOS 社区移植**

网盘：夸克 / UC / 迅雷 / 百度 / 139 / 123 / 115 / 光鸭 / 蓝奏云 / 蓝奏云优享版；
视频：哔哩哔哩 / 小红书 / 抖音 / 微博 / 快手 / AcFun / Pixiv；另支持磁力 / BT 种子 / ed2k 等 P2P 链接。
Range 分片并发 + 断点续传，B 站高清自动合轨。

[![Release](https://img.shields.io/github/v/release/0xSelenicDove/YunX-Desktop?style=flat-square\&label=release\&color=4C8BF5)](https://github.com/0xSelenicDove/YunX-Desktop/releases/latest)
[![License](https://img.shields.io/badge/license-AGPL--3.0-blue?style=flat-square)](./LICENSE)
[![Platform](https://img.shields.io/badge/platform-macOS%20(Apple%20Silicon)-000000?style=flat-square\&logo=apple\&logoColor=white)](#安装)
[![Kotlin](https://img.shields.io/badge/Kotlin-7F52FF?style=flat-square\&logo=kotlin\&logoColor=white)](https://kotlinlang.org/)
[![Compose](https://img.shields.io/badge/Compose%20Multiplatform-Desktop-4285F4?style=flat-square\&logo=jetpackcompose\&logoColor=white)](https://www.jetbrains.com/lp/compose-multiplatform/)

[下载最新版](https://github.com/0xSelenicDove/YunX-Desktop/releases/latest) · [安装](#安装) · [功能](#功能) · [浏览器插件](#浏览器插件) · [构建](#构建) · [常见问题](#常见问题) · [Windows 官方版](https://github.com/tidain/YunX-Desktop)

</div>

***

> **云析永远免费开源。** 如果你是在任何地方「花钱买到」的，说明你被骗了，请立即退款。
> 任何收费版本均为二次打包的诈骗版本，与本项目无关。

> **这是社区移植版，不是官方发行版。** 基于官方 Windows 桌面版 [tidain/YunX-Desktop](https://github.com/tidain/YunX-Desktop) 修改，
> macOS 版的问题请反馈到[本仓库](https://github.com/0xSelenicDove/YunX-Desktop/issues)，不要打扰上游。

> **本项目使用 AGPL-3.0 开源协议。** 若你使用了本项目的代码，请同样以 AGPL-3.0 开放源代码。

## 简介

把云析 YunX 桌面版带到 Mac：粘贴**网盘分享链接**或**视频作品链接**，即可浏览内容、在线预览并直接高速下载；
也支持**磁力 / BT 种子 / ed2k** 等 P2P 链接下载。
网盘与视频平台都支持多账号（主账号 / 备注），登录凭证加密存本机，并可导出加密备份换机恢复。

相比 Windows 版，这里改用 macOS 自己的机制：系统 WebKit、程序坞进度条与速度角标、菜单栏图标、访达、钥匙串，以及 Homebrew 安装的 FFmpeg。

## 安装

需要搭载 **Apple 芯片**（M1 或更新）的 Mac 和 **macOS 13 或更新**，暂不提供 Intel 版。目前只在 macOS 27 上测试过。

1. 从 [Releases](https://github.com/0xSelenicDove/YunX-Desktop/releases/latest) 下载 `.dmg`，打开后把 **YunX-Desktop** 拖进「应用程序」
2. 首次打开时，macOS 会提示无法验证开发者（本应用没有 Apple 公证）。确认文件来自本仓库后，
   到「系统设置 → 隐私与安全性」底部点「仍要打开」
3. 可选：安装 FFmpeg，用于视频边下边播、合轨和 TS 转 MP4

```sh
brew install ffmpeg
```

4. 可选：要下载磁力 / BT / ed2k 链接，到「设置 → 引擎管理」点「从官方下载内核」

## 截图

|  |  |
| :---: | :---: |
| <img src="docs/images/macos/解析.png" width="430" alt="解析" /> | <img src="docs/images/macos/网盘.png" width="430" alt="网盘" /> |
| 解析 | 网盘 |
| <img src="docs/images/macos/设置.png" width="430" alt="设置" /> | <img src="docs/images/macos/关于.png" width="430" alt="关于" /> |
| 设置 | 关于 |

## 支持平台

- 夸克网盘

- UC 网盘

- 迅雷网盘

- 百度网盘

- 139 网盘（和彩云）

- 123 云盘

- 115 网盘

- 光鸭云盘

- 蓝奏云 / 蓝奏云优享版

- GitHub（仓库 / 账号 / 文件直链；支持浏览器登录与私有仓库只读访问）

- 视频解析：抖音 / 快手 / 微博 / 小红书 / 哔哩哔哩 / AcFun / Pixiv

- 磁力 / BT 种子 / ed2k（P2P 下载，可导入本地种子文件）

> \[!WARNING]
> **不建议使用百度网盘，可能导致账号被风控！**

## 浏览器插件

仓库 `browser-extension/` 内含 Chrome / Edge 扩展「**云析下载助手**」（Manifest V3）—— 让浏览器下载接管到云析的多线程下载。

- **嗅探页面资源**：列出当前网页里可下载的媒体与文件，按图片 / 视频 / 音频 / 文档 / 压缩包 / 程序 / 字体分类，图片与视频支持卡片预览。
- **接管浏览器下载**：浏览器开始下载时自动接管（取消浏览器下载并抹掉记录），由云析弹窗询问保存目录与线程数（最高 512，超过 32 需二次确认）。
- **归还浏览器下载**：点「归还浏览器下载」后重新发起浏览器原生下载，并对该页面网站（根域名及其子域名）写入 **5 分钟冷却**；冷却期内打开插件可看到「还有 X 分 YY 秒」倒计时，并可点「立即重新开始」单独解除当前网站的冷却。
- **视频平台卡片**：B 站视频页可选清晰度与下载方式；抖音 / 微博 / AcFun 视频页可一键交给云析解析下载。
- **安全**：扩展与云析通过本机回环 HTTP（`127.0.0.1`，随机 token）通信，网页脚本无法伪造请求；**云析没运行时探测不到端口，扩展完全不干预浏览器下载**。

安装、开关与工作原理见 [浏览器插件说明](browser-extension/README.md)。

## 功能

- **分享链接解析** —— 识别夸克 / UC / 迅雷 / 百度 / 139 / 123 / 115 / 光鸭 / 蓝奏云 / 蓝奏云优享版 分享链接并自动匹配提取码，另支持 GitHub 仓库 / 账号 / 文件直链

- **视频解析与预览** —— 粘贴抖音 / 快手 / 微博 / 小红书 / B站 / AcFun / Pixiv 作品链接（短链、口令、整段文案均可）即可解析；在线预览优先用 **ffplay** 直读直链（真·边下边播，HLS 原生支持），在独立窗口播放；本机没装 FFmpeg 时回退内置播放器；图集可放大查看，下载支持 DASH 合轨（优先 ffmpeg `-c copy`）与 Live Photo 动图合成（可存动态照片 / 静图 / 视频）

- **高速下载** —— Range 分片并发 + 断点续传 + 慢连接自动换线 + 全局限速；B 站高清分轨两轨并行下载后自动合轨

- **P2P 下载** —— 磁力 / BT 种子 / ed2k 电驴链接交给 Gopeed 引擎下载；支持导入本地 `.torrent` 种子文件、BT Tracker 服务器二级页管理与 DHT 开关，下载中可查看「种子 / 连接 / 节点」概览

- **GitHub 浏览与 README 渲染** —— 浏览仓库文件树 / Releases / 账号仓库列表，README 与更新说明以 GFM Markdown 渲染；登录后支持只读访问私有仓库（文件 / 源码 ZIP / Release 附件直连 GitHub API，不走镜像）

- **GitHub 下载镜像自动测速** —— 内置五个 gh-proxy 系镜像，下载前并发实测每个镜像的延迟与下载速度，按速度自动选最快（设置页可看 ping / 速度、手动刷新、固定某个或自定义前缀），更新包 / 视频引擎 / Gopeed 内核 / README 图片统一走该镜像

- **程序坞进度** —— 程序坞图标上直接显示下载进度条和实时速度（速度角标需在系统设置里允许 YunX-Desktop 的通知角标）

- **多种登录方式** —— 内嵌浏览器登录（系统 WebKit）/ 一键导入本机浏览器 Cookie（Firefox / Chrome / Edge / Brave / Vivaldi / Opera）/ 手动粘贴 Cookie；GitHub 支持浏览器登录（GitHub App）与手动 Personal Access Token

- **macOS 系统集成** —— 菜单栏图标、原生文件对话框、在访达中显示、下载时阻止休眠、剪贴板分享链接检测；凭证主密钥可存入钥匙串

- **多账号与认证备份** —— 网盘与视频平台都支持多账号（主账号 / 备注 / 逐个退出）；「设置 → 认证备份」可加密导出 / 导入全部账号，换机免重登

- **桌面体验** —— 深色模式 + 自定义种子色、链接收藏、解析历史、窗口内弹窗覆盖层

- **网络** —— GitHub 下载镜像（自动测速选最快 / 固定预选 / 自定义前缀）、HTTP 代理（便于加速或直连受限的场景）

- **引擎管理** —— 下载引擎（Gopeed 官方 macOS 内核，可下载 / 更新 / 删除）与视频预览引擎（自动使用本机的 FFmpeg）集中管理

完整功能清单见 **[功能清单](docs/FEATURES.md)**（上游文档，按 Windows 版编写）。

## 与 Windows 版的差异

- 「检查更新」查询本仓库的 [Releases](https://github.com/0xSelenicDove/YunX-Desktop/releases)；点「更新并重启」会自动下载、校验并替换旧版本，也可以下载 `.dmg` 手动替换
- 登录网页和抖音解析使用系统自带的 WebKit，应用不附带 Chromium
- FFmpeg 不在应用内下载，改用 Homebrew / MacPorts 安装的版本；ffplay 在独立窗口播放
- 没有「下载完成后关机」、「应用目录」储存位置和自定义窗口位置
- 下载不会覆盖同名的已有文件，会另存为带时间戳的名字

## 技术栈

| 分类          | 选型                                                 |
| ----------- | -------------------------------------------------- |
| 语言          | Kotlin                                             |
| UI          | Compose Multiplatform（Desktop）+ Material 3         |
| 持久化         | `sqlite-jdbc`（SQLite）+ `java.util.prefs` |
| 网络          | OkHttp 4.12.0（请求 + 分片下载）                           |
| 内嵌浏览器       | 系统 WebKit（WKWebView）                               |
| 视频预览        | ffplay（FFmpeg 套件，边下边播）+ JavaFX Media（兜底）        |
| 原生桥接        | JNA（AppKit / IOKit / Security.framework）           |
| 构建分发        | Gradle + jlink + jpackage                          |
| Markdown 渲染 | multiplatform-markdown-renderer（GFM：README / 更新说明） |

## 使用

1. 在「网盘」页登录需要使用的网盘账号（推荐内嵌浏览器登录）；视频解析平台的登录在「解析」页对应平台卡片或结果页里完成
2. 在「解析」页粘贴分享链接或视频链接（可带提取码，支持从剪贴板一键粘贴）
3. 网盘分享会进入文件浏览页，视频链接会进入结果页（可选清晰度 / 图集 / 预览）
4. 在「下载」页查看进度，支持暂停 / 继续 / 删除 / 打开；进度同步显示在程序坞图标上

应用数据保存在 `~/.yunx-desktop`，内嵌浏览器的 Cookie 和网页数据由系统保存在 `~/Library/WebKit/com.yunx.desktop` 和 `~/Library/HTTPStorages`。其余设置项见 **[使用说明](docs/USAGE.md)**（上游文档，按 Windows 版编写）。

## 构建

需要 Apple 芯片的 Mac、Xcode 命令行工具（`xcode-select --install`）和 JDK 17；打包需要支持 jpackage 的发行版，例如 Eclipse Temurin 17。

```sh
git clone https://github.com/0xSelenicDove/YunX-Desktop.git
cd YunX-Desktop

./run.sh :desktop:run    # 编译并启动（开发）

# 打包 .app
JAVA_HOME=/path/to/temurin-17/Contents/Home ./run.sh :desktop:createDistributable
open desktop/build/compose/binaries/main/app/
```

macOS 相关说明见 **[构建与打包](docs/BUILD.md)**。

## 常见问题

<details>
<summary><b>提示「无法验证开发者」或「未打开」？</b></summary>

安装包只有本地签名，没有经过 Apple 公证，所以首次打开会被拦下。确认文件来自本仓库的 Releases 后，
到「系统设置 → 隐私与安全性」底部点「仍要打开」。

</details>

<details>
<summary><b>导入浏览器 Cookie 时要求访问钥匙串？</b></summary>

Chrome、Edge 等浏览器用钥匙串里的密钥加密 Cookie，读取前 macOS 会询问你，需要选择允许。
Firefox 不加密，不会询问。

</details>

<details>
<summary><b>登录网页一直是白的？</b></summary>

部分网站加载较慢（例如 139 网盘），请稍等片刻。仍打不开时，可以改用「自动导入浏览器 Cookie」或「手动粘贴」。

</details>

<details>
<summary><b>从 1.3.4-macos.2 或更早的版本更新后，<code>~/.yunx-desktop/cache</code> 里还有几百 MB？</b></summary>

那是旧版附带的 Chromium，新版不再使用。退出云析后，可以删除其中名字以 `jcef` 开头的文件夹，已保存的账号不受影响。

</details>

<details>
<summary><b>百度网盘下载 / 转存不了？</b></summary>

账号被风控了，详见安卓版 issue #9。

</details>

<details>
<summary><b>程序坞图标上看不到下载速度？</b></summary>

到「系统设置 → 通知 → YunX-Desktop」允许通知并打开角标。进度条不受这个设置影响。

</details>

<details>
<summary><b>需要 Windows 版？</b></summary>

请使用官方版 [tidain/YunX-Desktop](https://github.com/tidain/YunX-Desktop/releases/latest)。

</details>

## 支持开发

- **GitHub Star**：给上游 [tidain/YunX-Desktop](https://github.com/tidain/YunX-Desktop) 点个 Star ⭐

- **提交 Issues**：macOS 版的 Bug 或建议请反馈到[本仓库](https://github.com/0xSelenicDove/YunX-Desktop/issues)

## 文档

除「构建与打包」外，以下文档来自上游，按 Windows 版编写。

| 文档                              | 内容                             |
| ------------------------------- | ------------------------------ |
| [功能清单](docs/FEATURES.md)        | 全部功能与细节                        |
| [使用说明](docs/USAGE.md)           | 快速上手、登录方式、设置项、数据目录、托盘操作        |
| [构建与打包](docs/BUILD.md)          | 环境要求、命令、版本号、打包产物、目录结构          |
| [与安卓版的差异](docs/UPSTREAM-DIFF.md) | 桌面版相对安卓版的新增 / 重做 / 移除 |
| [免责声明](docs/DISCLAIMER.md)      | 免责声明、协议逆向说明、反倒卖、开源协议           |

## 开源协议

本项目基于 [tidain/YunX-Desktop](https://github.com/tidain/YunX-Desktop) 修改，与安卓版 [CYQawa/YunX](https://github.com/CYQawa/YunX) 一样以
[GNU AGPL-3.0](https://www.gnu.org/licenses/agpl-3.0.html) 协议开源，详见 [LICENSE](LICENSE)。
完整的免责与合规说明见 **[免责声明](docs/DISCLAIMER.md)**。

## 更多

- 安卓版仓库：<https://github.com/CYQawa/YunX>

- Windows 官方版仓库：<https://github.com/tidain/YunX-Desktop>

- macOS 版问题与建议：<https://github.com/0xSelenicDove/YunX-Desktop/issues>

## 友情链接
- 云析的Docker社区移植版（基于上游修改）：[mu-zi-lee/YunX-Docker](https://github.com/mu-zi-lee/YunX-Docker)
- 云析的Linux社区移植版（基于上游修改）：[suz20090912-hub/YunX-Linux](https://github.com/suz20090912-hub/YunX-Linux)

## 贡献者

<sub><sup>Contributors</sup></sub>

<a href="https://github.com/tidain/YunX-Desktop/graphs/contributors">
  <img alt="contributors" src="https://contrib.rocks/image?repo=tidain/YunX-Desktop" />
</a>
