<div align="center">

# miuix-detector

**一个用 miuix 构建的 miuix 检测器。**

检测你手机里有几个 app 在使用 [miuix](https://github.com/compose-miuix-ui/miuix) —— Compose 生态中的 HyperOS / MIUI 风格 UI 库。

[![CI](https://github.com/masgzy/miuix-detector/actions/workflows/ci.yml/badge.svg)](https://github.com/masgzy/miuix-detector/actions/workflows/ci.yml)
[![Release](https://img.shields.io/github/v/release/masgzy/miuix-detector?include_prereleases&sort=semver)](https://github.com/masgzy/miuix-detector/releases)
[![License](https://img.shields.io/github/license/masgzy/miuix-detector)](LICENSE)
[![Kotlin](https://img.shields.io/badge/Kotlin-2.4.21-7F52FF?logo=kotlin&logoColor=white)](https://kotlinlang.org)
[![Android](https://img.shields.io/badge/Android-8.0%2B%20(API%2026)-3DDC84?logo=android&logoColor=white)](https://developer.android.com)
[![Stars](https://img.shields.io/github/stars/masgzy/miuix-detector?style=flat&color=FFAC33)](https://github.com/masgzy/miuix-detector/stargazers)

*An Android app — built with the miuix UI library itself — that scans every installed
app for the miuix signature. It shows up in its own results, found purely by
signature; no package name is ever special-cased.*

</div>

> [!CAUTION]
> **签名密钥更换（alpha.4+sig 起）**：此前版本使用的共享签名密钥存在泄露风险；目前没有已知的实际泄露事件。Android 不允许不同签名证书的 APK 覆盖安装。升级前请备份扫描设置等需要保留的数据，卸载旧版后再安装新 APK。若不想卸载，可在兼容设备上尝试 [LSPosed CorePatch N](https://github.com/LSPosed/CorePatch/releases) 的签名校验补丁；需要相应系统支持，项目未保证所有设备都可用。CI 测试包使用独立 `.ci` 包名和 CI 签名，可与正式版并装。

## ✨ 功能特性 / Features

- 🔍 **字节特征检测**：分层签名（确认 / 疑似），对真实世界 APK（含 R8 混淆构建）实测验证
- 🔑 **Compose 组合键特征**：332 个 miuix 可组合函数的编译期组合键整数——**免疫任何混淆**，R8 全量混淆 + 树摇后依然命中
- 🚀 **并行流式引擎**：Aho-Corasick 全 DFA 单遍扫描（每字节一次查表），2–8 并行 worker、2 MiB 流式分块、匹配会话与读缓冲跨 APK 复用（零逐条目分配）、毫秒级取消
- ⚡ **实时结果**：扫描进行中，已检出的应用逐个实时上屏，不用等整轮扫完
- ⚡ **持久化扫描缓存**：结果按「包名 × versionCode × 更新时间 × 策略」落盘，未变更的应用重扫即时返回；缓存命中路径连应用名解析都跳过
- ☑️ **应用选择器**：全量扫描或勾选部分应用扫描（搜索、全选、系统应用过滤）；全量扫描时用户应用优先出结果
- 📂 **三级扫描策略**：仅 DEX（最快）· 均衡（默认，DEX + resources.arsc + 全部分包）· 全量（所有条目，含 entry-name 特征）
- 🎛️ **扫描设置**：包含系统应用开关、策略切换、扫描缓存开关
- 🖼️ **全新图标**：miuix 官方徽形 + 右下角 Detector 红色角标，应用内空态 logo 同步
- 🎛️ **显示设置**：胶囊徽章三档大小、版本号规范（避免 “vv2.30”）
- 📋 **详情页**：命中特征明细（每条特征 × 次数 × 所在文件 + 组合键样例）、完整 APK 信息
- 📤 **导出分享**：单应用详情分享、整次扫描文本报告导出
- 🌐 **中英双语**

## 📲 下载安装 / Install

前往 [**Releases**](https://github.com/masgzy/miuix-detector/releases) 页面下载最新的 `miuix-detector-<version>.apk` 直接安装，无需额外权限确认（本应用不申请任何危险权限）。

完整性校验（Release 附带 `SHA256SUMS.txt`）：

```bash
sha256sum -c SHA256SUMS.txt
```

> [!TIP]
> 签名密钥只存于 GitHub Actions secrets（`KEYSTORE_BASE64` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD`），仓库内不含任何密钥。自 `v1.0.0-alpha.2` 起签名密钥已更换（证书 `CN=AnythingMobile`），与更早版本（≤ `v1.0.0-alpha.1`）**签名不同**：从旧版本升级需先卸载再安装，`v1.0.0-alpha.2` 起的版本之间可直接覆盖升级。

## 🔍 检测原理 / How detection works

所有特征均为**库内禀字节特征**（类描述符、Kotlin 元数据、导航键、AGSL 着色器缓存键、作者引用、Compose 组合键），不包含任何目标应用包名。R8 混淆会重命名类名，但**不会改写字符串常量的值，也不会改写整数常量**，因此混淆构建也能命中。

| 特征 / Signature | 字节模式 / Pattern | 层级 | 混淆存活 |
| --- | --- | --- | --- |
| miuix 类描述符 | `Ltop/yukonga/miuix/kmp/` | 确认 | ❌（被重命名） |
| 包名字符串（斜杠形式，Compose source info） | `top/yukonga/miuix/kmp` | 确认 | ❌ |
| 包名字符串（点分形式，Kotlin @Metadata） | `top.yukonga.miuix.kmp` | 确认 | ❌ |
| miuix-nav 导航元数据键 | `top.yukonga.miuix.kmp.nav.*`、`miuix-nav-entry-stores:` | 确认 | ✅ |
| miuix-blur/material 着色器缓存键 | `MiBlendModes*` | 确认 | ✅ |
| miuix-glass/material 玻璃着色器键 | `MiuixGlass*`、`MiuixEdgeStroke` | 确认 | ✅ |
| miuix Composable 组合键 | 332 个 `const/32` 组合键字面量（验证操作码前缀） | 确认 | ✅ |
| miuix 仓库 URL 引用 | `github.com/compose-miuix-ui/` | 疑似 | ✅ |
| miuix 作者引用 | `YuKongA` | 疑似 | ✅ |

**置信度规则**：命中任一确认级字符串特征 → **确认**；组合键特征 ≥3 个（小 APK ≥2）独立命中 → **确认**（单个组合键 + 其他确认特征同样确认）；仅命中疑似级特征 → **疑似**；否则 → 未检出。

签名经过 7 个已知 miuix 应用（KernelSU、SukiSU-Nova、NPatch、LSPrivilege、NekoPort、AnythingMobile 等，含 R8 混淆版）与 3 个非 miuix 应用（NewPipe、ReadYou、LibreTube）实测验证：正例全部检出，负例零误报。

**已知局限**：对 miuix-ui 且开启 R8 且不使用 nav/glass/blur-shader 代码路径的应用（如 AnythingMobile），字符串特征会被全部树摇/重命名——此时 **Compose 组合键**（整数常量，无法被改名）仍能独立确认检出，只有连组合键都被内联消除的极端构建才会降级为「疑似」。

## 🪞 为什么它能检测出自己 / Self-detection

- 检测器自身依赖 `top.yukonga.miuix.kmp:miuix-ui` / `miuix-preference`（未混淆发布）
- 扫描引擎对**每个**应用（包括自己）走完全相同的代码路径
- 特征表里没有任何包名，也没有任何 `if (pkg == 自身)` 之类的捷径
- 因此它对自己的判定和其他应用一样：DEX 中存在 `Ltop/yukonga/miuix/kmp/` → **确认**

## ⚙️ 从源码构建 / Build

需要 JDK 21 与 Android SDK（compileSdk 37）。

```bash
./gradlew assembleDebug    # debug APK
./gradlew assembleRelease  # release APK（环境变量或 keystore/keystore.properties 签名，见下）
```

### CI / CD

| 工作流 | 触发 | 作用 |
| --- | --- | --- |
| [ci.yml](.github/workflows/ci.yml) | push / PR | 构建 debug + release APK，校验签名，上传为 workflow 产物 |
| [release.yml](.github/workflows/release.yml) | 推送 `v*` tag | 自动构建、校验签名、生成 SHA256 校验和，发布 GitHub Release |

发布新版本：

```bash
# 1. 更新 app/build.gradle.kts 中的 versionName / versionCode
# 2. 在 CHANGELOG.md 记录本次变更
git commit -am "release x.y.z"
git tag vX.Y.Z && git push origin main vX.Y.Z
# Actions 完成后 Release 自动发布
```

## 🗺️ 版本 / Versioning

自 `v1.0.0-alpha.1` 起遵循[语义化版本（SemVer）](https://semver.org/lang/zh-CN/)；预发布版以 `-alpha.N` 后缀标识。`versionCode` 始终单调递增，保证任意历史版本可直接覆盖升级。变更记录见 [CHANGELOG.md](CHANGELOG.md)。

## 🤝 参与贡献 / Contributing

欢迎 Issue 与 PR！提交前请：

1. 描述复现步骤或目标设备环境（机型 / 系统 / MIUI 版本）
2. 涉及签名规则的新增或调整，请附上可验证的 APK 样本结论（检出 / 未检出）
3. 保持「零包名硬编码」的检测原则——任何对特定应用的特殊处理都不会被接受

## ❓ FAQ

**Q: 会误报吗？** 负例实测（NewPipe、ReadYou、LibreTube）零误报。所有确认级特征都要求库内禀字节模式出现。

**Q: 检测结果能作为"实锤"吗？** 确认级命中的证据都会列在详情页（特征 × 次数 × 所在文件），可自行核对。

**Q: 为什么需要"查看所有已安装应用"权限？** `QUERY_ALL_PACKAGES` 是扫描器工作的前提；本项目仅在 GitHub 分发，不受商店政策约束。

## 📜 说明 / Notes

- **签名密钥管理**：密钥不入库。CI 从 secrets（`KEYSTORE_BASE64` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD`）解码注入；本地构建可在 `keystore/keystore.properties`（已 gitignore）配置 `storeFile` / `storePassword` / `keyAlias` / `keyPassword`，或通过同名环境变量提供；两者都没有时 release APK 保持未签名。注意 `v1.0.0-alpha.2` 更换了签名密钥，更早的安装需先卸载（详见 CHANGELOG）。
- 本项目 UI 使用 [miuix](https://github.com/compose-miuix-ui/miuix)（Apache-2.0），项目代码以 [GPL-3.0](LICENSE) 许可发布。

## 🙏 致谢 / Acknowledgements

- [miuix](https://github.com/compose-miuix-ui/miuix) — 本项目的检测目标，也是它的构建材料
- 所有提供真实 APK 样本用于签名验证的社区项目
