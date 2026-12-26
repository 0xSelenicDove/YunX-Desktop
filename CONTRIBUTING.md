# 参与贡献

本仓库是 [tidain/YunX-Desktop](https://github.com/tidain/YunX-Desktop)（Windows 版）的 macOS 社区移植。

## 先确认该提交到哪里

- **macOS 版的问题和改动**：提交到[本仓库](https://github.com/0xSelenicDove/YunX-Desktop/issues)。
- **Windows 版的问题和改动**：提交到[上游仓库](https://github.com/tidain/YunX-Desktop)，本仓库不接收。

## 分支

| 分支 | 用途 | 如何更新 |
| --- | --- | --- |
| `macos-main`（默认） | macOS 版 | 只能通过 PR，以 squash 方式合并 |
| `upstream` | 上游 `main` 的镜像，只有 Windows 版代码 | 只从上游同步，不接收 PR 和直接推送 |

macOS 版以 `upstream` 为基础移植。移植上游改动时，请从 `macos-main` 新建分支，在其中完成 macOS 适配，再向 `macos-main` 提 PR。

## 提交 Issue

请写明：

- 应用版本、macOS 版本和 Mac 芯片型号
- 复现步骤、预期结果和实际结果
- 相关日志或截图

公开前请去掉 Cookie、Token、账号信息和私人分享链接。

## 开发环境

需要 Apple 芯片的 Mac 和 JDK 17，以及 Xcode 命令行工具。

```sh
./run.sh :desktop:run     # 编译并启动
./run.sh :desktop:test    # 运行测试
```

打包方法见[构建与打包](docs/BUILD.md)。

## 提交 PR

1. Fork 本仓库，从 `macos-main` 新建分支。
2. 一个 PR 只做一件事。修复 Bug 或新增功能时，请尽量附上测试。
3. 运行 `./run.sh :desktop:test`，确认全部通过。目前没有针对 `macos-main` 的自动检查，请在本地运行。
4. 涉及界面或系统集成的改动，请在 Mac 上实际运行确认，并在 PR 中附上截图。
5. 提 PR 时，确认目标是 `0xSelenicDove/YunX-Desktop` 的 `macos-main`。GitHub 可能默认选中上游仓库。

PR 说明请写清改了什么、为什么改、怎么验证的。移植上游改动时，请附上对应的上游提交或 PR 链接。

提交信息和 PR 标题使用 `<类型>: <说明>` 格式，例如 `fix: 修复菜单栏图标不显示`。常用类型有 `feat`、`fix`、`refactor`、`docs`、`test`、`chore`、`perf` 和 `ci`。

## 许可证

本项目使用 [AGPL-3.0](LICENSE) 协议。提交贡献即表示你同意以相同协议发布你的代码。
