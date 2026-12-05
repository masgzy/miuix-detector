# Changelog

本项目的所有显著变更都将记录在本文件。

格式基于 [Keep a Changelog](https://keepachangelog.com/zh-CN/1.1.0/)，版本号遵循[语义化版本（SemVer）](https://semver.org/lang/zh-CN/)。Release 页面的发布说明即由对应版本的章节自动生成。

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
