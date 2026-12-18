# Changelog

本项目的所有显著变更都将记录在本文件。

格式基于 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，版本号遵循[语义化版本（SemVer）](https://semver.org/lang/zh-CN/)。Release 页面的发布说明即由对应版本的章节自动生成。

## [1.0.0-alpha.4+sig] - 2026-12-19

### ⚠️ Signing key change / 签名密钥更换

- 发布包改用新的独立项目签名密钥。此前共享密钥存在泄露风险，目前没有已知的实际泄露事件。Android 不允许不同签名证书直接覆盖安装；请备份需要保留的数据，卸载旧版后安装本版。兼容设备可尝试 [LSPosed CorePatch N](https://github.com/LSPosed/CorePatch/releases)，但兼容性不作保证。
- This release uses the replacement project signing key. The previous shared key had a risk of exposure; no actual leak is known. Android may require uninstalling the previous app before installation. Compatible devices may try CorePatch N; compatibility is not guaranteed.

## [1.0.0-alpha.3] - 2026-12-05

### Fixed / 修复

- **图标**：alpha.2 的 Detector 角标锚定在画布最右下角 (1040,1040)，但自适应图标只有中央约 72dp 会通过启动器蒙版显示——角标被全部裁掉，桌面图标上看不到 Detector。现锚定到**可见区**右下角 (780,780)，经像素级验证在圆形（72dp/66dp）与方圆（MIUI 风格）蒙版下徽章与文字均 **100% 可见**；徽形整体收进 66dp 安全区

### Changed / 变更

- 提速：扫描分块 1 MiB → 2 MiB，单条目读取 syscall 减半
- 提速（体感）：扫描进行中，已检出的应用**实时上屏**（确认/疑似分组即时刷新），无需等整轮扫描结束；进度条与计数压缩为顶部一行

## [1.0.0-alpha.2] - 2026-12-05

### Added / 新增

- 签名密钥迁入 GitHub Actions secrets（`KEYSTORE_BASE64` / `KEYSTORE_PASSWORD` / `KEY_ALIAS` / `KEY_PASSWORD`），仓库不再包含任何密钥（原公开密钥已移除）。`build.gradle.kts` 中的硬编码凭据已全部移除；本地构建可用 `keystore/keystore.properties`（已 gitignore）或同名环境变量

### ⚠️ 签名变更 / Signing key changed

- 自本版本起，发布产物改用仓库 secrets 中配置的签名密钥（证书 `CN=AnythingMobile`）。**签名与历史版本（≤ v1.0.0-alpha.1）不同**：Android 不允许跨签名覆盖安装，已安装旧版本的用户需**先卸载再安装**本版本。扫描结果缓存不受影响（缓存按应用签名无关的包名/版本键存取）

### Fixed / 修复

- 竞态/主线程：扫描结果缓存改为后台线程异步持久化（原子写：临时文件 + 重命名，进程被杀不再产生损坏缓存）；应用启动时后台预热缓存，设置页与缓存命中路径不再在主线程读文件；「清除缓存」「导出报告」移入协程，主线程零文件 IO
- UI：导航栈改为可保存状态——旋转屏幕或进程重建后不再被重置回主页
- 逻辑：base.apk 判定改用路径而非文件名，规避个别 OEM 将 base 安装为其他名字时 DEX_ONLY 策略漏扫其 dex 的问题
- UI：扫描进行中时顶栏刷新按钮置为禁用态（此前是可点击但无响应）
- 文档：修正 README 置信度规则描述（组合键阈值：小 APK ≥2，大 APK ≥3，与代码一致）

## [1.0.0-alpha.1] - 2026-12-05

1.0.0 线的首个公开预览版。自本版本起版本号从 1.1.1 重排为 SemVer 预发布版（versionCode 4，保持单调递增，历史版本可直接覆盖安装）。

### Added / 新增

- 全新启动器图标：miuix 官方徽形（留白更舒展）+ 右下角贴边的红色 Detector 角标；应用内空态 logo 同步替换
- 发布流程：新增 `release.yml`，推送 `v*` tag 后由 GitHub Actions 自动构建、验证签名、生成 SHA256SUMS 并发布 Release
- 按 Keep a Changelog 规范维护本变更日志

### Changed / 变更

- 扫描引擎提速：Aho-Corasick 匹配会话与 1 MiB 读缓冲跨条目/跨 APK 复用，大型 APK 扫描不再产生逐条目分配；缓存命中路径跳过应用名解析；全量扫描时用户应用优先出结果
- README 按开源社区规范重写，新增 shields.io 徽标（CI / Release / License / Kotlin / Android / Stars）
- 版本方案：`1.1.1` → `1.0.0-alpha.1`（versionCode 3 → 4）

### Removed / 移除

- 旧的蓝色矢量应用内 logo（`ic_logo_blue`），统一为新的应用图标
