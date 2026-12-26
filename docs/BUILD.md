# 构建与打包

> 概览见 [README](../README.md)

## 环境要求

要求：Apple 芯片的 Mac。

| 依赖 | 说明 |
| --- | --- |
| JDK 17 | 开发运行用任意 JDK 17；打包需要支持 jpackage 的发行版（例如 Eclipse Temurin 17），通过 `JAVA_HOME` 指定 |
| Gradle | 由 wrapper 自动拉取，无需手动安装 |

Windows 版的源码和打包脚本请见上游 [tidain/YunX-Desktop](https://github.com/tidain/YunX-Desktop)。

## 版本号

根目录 `version.txt` 是**唯一版本来源**：jpackage 版本和
应用内「关于页 / 更新检测」全部由它派生。**发版只需改这一个文件。**

```
1.3.1            ← 第一行：版本号（必填）
Beta=0           ← 第二行：Beta=1 预览版 / Beta=0 正式版（缺省 = 正式版）
```

macOS 版的发布标签为 `v<版本号>-macos`，例如 `v1.3.5-macos`。如果同一版本号要再发一次 macOS 版，
在 `version.txt` 加一行 `Mac=2`（之后依次加 1），标签相应为 `v1.3.5-macos.2`，否则已安装的用户收不到更新；
升到新版本号时删掉这一行。

第二行写 `Beta=1` 时，构建出的 `APP_IS_PREVIEW = true`，关于页版本号旁会显示**黄色 Beta 标记**。
jpackage 只用第一行作为版本号。

### 自动更新对发布的要求

- 安装包文件名以 `arm64.dmg` 结尾，里面的应用名为 `YunX-Desktop.app`，版本号与标签一致（标签 `v1.3.5-macos` 对应 `1.3.5`）
- 校验值取自 GitHub API 的 `digest` 字段，上传后自动生成，不需要额外操作
- 发布后不要替换安装包：正在更新的用户会因为校验不通过而更新失败

### 发布说明里的强制更新字段

`Releases.md`（GitHub Release 正文）开头可以写两个字段，客户端据此决定是否**强制更新**：

```
> 强制更新：1
> 最低强制更新版本：v1.3.0
```

- 只有 `强制更新 = 1` **且** 当前版本 ≥ 最低强制更新版本 **且** 当前版本 < 新版本 时才强制；
  例如新版本 v1.3.1、最低强制 v1.3.0 时，1.2.9 不会被拦，1.3.0 会被拦。
- 两个字段缺任意一个 / 为空 / 解析不出来 → 一律**不强制**（老用户不会被锁死）。
- 强制更新时更新弹窗不可关闭、没有「稍后 / 不再提示该版本」，且不受用户之前「不再提示该版本」的影响。

## 体积与本地裁剪包

`desktop/libs/` 下有两个**随仓库分发**的 jar，都是为了压缩体积或规避仓库坐标问题，改动前先读各自的说明：

| 文件 | 作用 | 重新生成 |
| --- | --- | --- |
| `material-color-utilities-1.0.0.jar` | 主题种子色（该库无公开 Maven 坐标，从 material 1.14.0 AAR 解包 `classes.jar`） | 升级 material 依赖时需重新解包 |
| `material-icons-extended-trimmed-1.7.3.jar` | 只保留项目实际引用的图标（官方包 36 MB → 219 KB） | 见下 |

### 图标裁剪包

项目**不再**依赖 `compose.materialIconsExtended`（完整包 5000+ 图标、36 MB）。裁剪包只保留源码里
`Icons.Outlined/Filled/Rounded/AutoMirrored.*` 实际引用到的图标类（约 92 个）。

新增图标时：**先在代码里直接写** `Icons.Outlined.Xxx`，如果编译报 `Unresolved reference`，说明裁剪包里没有，
按下面步骤重新生成（PowerShell，JDK 17）：

```powershell
# 1) 从源码收集引用到的图标类名
$rx = [regex]'Icons\.(AutoMirrored\.)?(Outlined|Filled|Rounded|TwoTone|Default)\.([A-Za-z0-9_]+)'
$need = New-Object 'System.Collections.Generic.HashSet[string]'
Get-ChildItem desktop\src\main\kotlin -Recurse -Filter *.kt | ForEach-Object {
  foreach ($m in $rx.Matches((Get-Content $_.FullName -Raw))) {
    $auto = if ($m.Groups[1].Value) { "automirrored/" } else { "" }
    $style = $m.Groups[2].Value.ToLower(); if ($style -eq "default") { $style = "filled" }
    $null = $need.Add("androidx/compose/material/icons/$auto$style/$($m.Groups[3].Value)Kt.class")
  }
}
# 2) 从 Gradle 缓存里的官方 jar 中挑出这些 class（外加 META-INF/MANIFEST.MF 与 *.kotlin_module）
#    写成 desktop\libs\material-icons-extended-trimmed-<版本>.jar，并同步 build.gradle.kts 的文件名
```

> 说明：`material-icons-core`（几百 KB）仍由 `compose.material3` 传递引入，核心图标（Add / Close / Search …）
> 的 Filled 版本来自它，不在裁剪包范围内。

## 目录结构

| 目录 | 说明 |
| --- | --- |
| `desktop/` | 应用本体（Kotlin + Compose Multiplatform） |
| `desktop/macos/` | 签名 helper 的补丁与构建脚本 |
| `browser-extension/` | 浏览器插件 |
| `docs/` | 文档（见 [README](../README.md#文档)） |

## 运行、测试与打包

```sh
./run.sh :desktop:run    # JVM 开发运行；签名校验应使用下方的 .app 构建验证
./run.sh :desktop:test --tests '*MacRuntimeTest' --tests '*DbKeyStoreTest' --tests '*SecureAccountDaosTest'
# 打包需要受 jpackage 支持的发行版（例如 Eclipse Temurin 17），通过 JAVA_HOME 指定：
JAVA_HOME=/path/to/temurin-17/Contents/Home ./run.sh :desktop:createDistributable
open desktop/build/compose/binaries/main/app/YunX-Desktop.app
```

本工作区可用的 Temurin 路径为 `.tmp/jdk-17.0.21+9/Contents/Home`。
macOS 使用对应架构的 SQLite 和 JavaFX 原生库。

内嵌浏览器是系统 WebKit，应用包不含 Chromium：
- `desktop/macos/webkit/YunXWebView.m` 由构建任务 `compileWebKitBridge` 用 clang 编译（需要 Xcode 命令行工具），
  打进 jar，运行时由 JNA 释放并加载，Kotlin 侧入口为 `ui/webkit/WebKitBridge.kt`。
- 上游的 JCEF（Chromium）代码保留下来，便于合并上游改动，但只参与编译。引用 `org.cef` 的代码都放在单独的类里，
  由 `BrowserEngine` / `HiddenPage` 决定用哪个引擎；`MacRuntimeTest` 会检查实际用到的类不依赖它。
- 抖音会拒绝被脚本改动过的 WebKit 页面，所以 macOS 只读取页面自己显示的数据（`DouyinPageState.kt`）。
- 网页登录态由系统保存在 `~/Library/WebKit/com.yunx.desktop`，不在应用的数据目录里。

`.app` 构建后会规范化 Info.plist 并重新做本地签名，通过 `codesign --verify --deep --strict`；
本地签名不是 Developer ID 公证发行签名。

macOS 的“普通”档使用 IOPlatformUUID 派生密钥；“较为严格”档通过 Security.framework 的
SecItem API 将随机凭证主密钥保存在当前用户的 Keychain，`credential.key` 只保存随机项目引用。
钥匙串锁定、拒绝授权或项目丢失时不轮换主密钥、不覆盖引用文件。历史项目保留供旧数据库备份使用。
仅复制数据库与引用文件不足以在另一台 Mac 恢复账号；换机前应导出应用内的加密账号备份。
这些档位均不会加密数据库中的文件名、URL 等元数据，SQLCipher 整库加密仍未实现。

## GitHub 浏览器登录（GitHub App）

网盘页的 GitHub 卡片支持 GitHub App 的 Device Flow：用户在系统浏览器里确认验证码，应用内不输入 GitHub 密码。
该功能需要项目维护者注册自己的 GitHub App；未配置时登录弹窗只提供手动 Personal Access Token。

1. 在 GitHub「Settings → Developer settings → GitHub Apps」新建 App，勾选 **Enable Device Flow**，关闭 Webhook。
2. 仓库权限只选 **Contents: Read-only**（Metadata: Read-only 会自动附带）。
3. 「Where can this GitHub App be installed」选择 **Any account**，否则只有 App 所有者能授权私有仓库。
4. 把公开的 Client ID 和 App 的 URL 名称填入 `GitHubDeviceAuth.kt` 的 `CLIENT_ID` 与 `APP_SLUG`。
   不需要生成或内置 client secret、私钥。

凭证使用现有的加密存储，过期后需重新登录（不保存 refresh token）。私有仓库下载直接请求 GitHub API，
不经过镜像；凭证在请求时读取，不写入下载任务的 URL 或请求头。

本 fork 已填入自己的 GitHub App `yunx-for-mac`。自行 fork 并发布时，请注册自己的 App 并替换这两个值。
