# miuix-detector

> 检测你手机里有几个使用 miuix 主题的 app。

**一个用 miuix 构建的 miuix 检测器。**

扫描设备上已安装的应用（APK），通过 **DEX / 资源字节特征** 判断哪些应用在使用 [miuix](https://github.com/compose-miuix-ui/miuix) —— Compose Multiplatform 生态中的 HyperOS / MIUI 风格 UI 库。检测器自身也使用 miuix 构建，并且会被同一套特征逻辑检出：**全程零包名硬编码、零特殊处理**。

An Android app — built with the miuix UI library itself — that scans every installed app for the miuix signature. The detector shows up in its own scan results, found purely by signature; no package name is ever special-cased.

## 功能 / Features

- 🔍 **特征检测**：分层签名（确认 / 疑似），对真实世界 APK（含 R8 混淆构建）实测验证
- 🔑 **Compose 组合键特征**：332 个 miuix 可组合函数的编译期组合键整数——**免疫任何混淆**，R8 全量混淆 + 树摇后依然命中
- 🚀 **并行流式引擎**：Aho-Corasick 自动机单遍扫描（每字节一次查表），2–8 并行 worker、1 MiB 流式分块、毫秒级取消
- ☑️ **应用选择器**：全量扫描或勾选部分应用扫描（搜索、全选、系统应用过滤）
- 📂 **三级扫描策略**：仅 DEX（最快）· 均衡（默认，DEX + resources.arsc + 全部分包）· 全量（所有条目，含 entry-name 特征）
- ⚙️ **扫描设置**：包含系统应用开关、策略切换、扫描缓存（未变更应用即时复用）
- 🎛️ **显示设置**：胶囊徽章三档大小、版本号规范（避免 “vv2.30”）
- 📋 **详情页**：命中特征明细（每条特征 × 次数 × 所在文件 + 组合键样例）、完整 APK 信息
- 📤 **导出分享**：单应用详情分享、整次扫描文本报告导出
- 🌐 **中英双语**
- 🧑‍💻 **自检演示**：检测器自身使用 miuix 0.9.4 构建，未混淆发布，它就在检测结果列表里

## 检测原理 / How detection works

所有特征均为**库内禀字节特征**（类描述符、Kotlin 元数据、导航键、AGSL 着色器缓存键、作者引用、Compose 组合键），不包含任何目标应用包名。R8 混淆会重命名类名，但**不会改写字符串常量的值，也不会改写整数常量**，因此混淆构建也能命中。

All signatures are intrinsic to the library itself. R8 renames classes but keeps string *values* and integer *literals*, so minified builds still match the metadata / shader / group-key signatures.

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

**置信度规则**：命中任一确认级字符串特征 → **确认**；组合键特征 ≥3 个（大 APK ≥2）独立命中 → **确认**（单个组合键 + 其他确认特征同样确认）；仅命中疑似级特征 → **疑似**；否则 → 未检出。

签名经过 7 个已知 miuix 应用（KernelSU、SukiSU-Nova、NPatch、LSPrivilege、NekoPort、AnythingMobile 等，含 R8 混淆版）与 3 个非 miuix 应用（NewPipe、ReadYou、LibreTube）实测验证：正例全部检出，负例零误报。

**已知局限**：对 miuix-ui 且开启 R8 且不使用 nav/glass/blur-shader 代码路径的应用（如 AnythingMobile），字符串特征会被全部树摇/重命名——此时 **Compose 组合键**（整数常量，无法被改名）仍能独立确认检出，只有连组合键都被内联消除的极端构建才会降级为「疑似」。

## 为什么它能检测出自己 / Self-detection

- 检测器自身依赖 `top.yukonga.miuix.kmp:miuix-ui` / `miuix-preference`（未混淆发布）
- 扫描引擎对**每个**应用（包括自己）走完全相同的代码路径
- 特征表里没有任何包名，也没有任何 `if (pkg == 自身)` 之类的捷径
- 因此它对自己的判定和其他应用一样：DEX 中存在 `Ltop/yukonga/miuix/kmp/` → **确认**

## 构建 / Build

```bash
./gradlew assembleDebug   # debug APK
./gradlew assembleRelease  # release APK（仓库内公开签名密钥，见下）
```

需要 JDK 21。GitHub Actions（[ci.yml](.github/workflows/ci.yml)）会在每次 push 后自动构建 debug + release APK 并上传为 workflow 产物。

## 说明 / Notes

- `QUERY_ALL_PACKAGES`：扫描器必须能看到全部已安装应用；本项目仅在 GitHub 分发，不受商店政策约束。
- **公开签名密钥**：`keystore/miuix-detector.jks` 有意提交进仓库（本应用无任何机密、无危险权限），保证 CI 构建的 release APK 拥有稳定签名、可直接覆盖升级。若要自行分发，请替换为自己的密钥。
- 本项目 UI 使用 [miuix](https://github.com/compose-miuix-ui/miuix)（Apache-2.0 的 UI 库），本项目代码以 GPL-3.0 许可发布。

## 许可证 / License

[GPL-3.0](LICENSE)
