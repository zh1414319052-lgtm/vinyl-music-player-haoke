# Vinyl Music Player — Haoke Edition / 黑胶音乐播放器（浩科优化版）

> **当前正式版 / Current Release:** `1.11.0-haoke.3` (`versionCode 205`, tag [`1.11.0-haoke.3`](https://github.com/zh1414319052-lgtm/vinyl-music-player-haoke/tree/1.11.0-haoke.3), commit `83a1eb27552377beaaec474ad85b25f2c8ec795b`)  
> **官方下载入口 / Official Download Page:** https://www.haoke.org/software/5f0894cc148d8b69  
> **许可证 / License:** `GPL-3.0-only`（见根目录 [`LICENSE.txt`](./LICENSE.txt)）  
> **声明 / Notice:** 本仓库为基于上游开源项目 [VinylMusicPlayer/VinylMusicPlayer](https://github.com/VinylMusicPlayer/VinylMusicPlayer)（`1.11.0`，commit `d8aeb8c65f`，源自 [Phonograph](https://github.com/kabouzeid/Phonograph)）的社区二次优化修改版，**非上游官方发布**。原项目名称、原有图标与商标权利归原权利人所有。

### 浩科版主要改动 / Key Enhancements
- **方案 A｜暗夜黑胶听音室 UI（Scheme A — Warm Dark Vinyl Studio UI）**：全新炭黑与暖琥珀视觉体系、配套自适应黑胶应用图标、透明状态栏暖光背景、圆角悬浮黑胶 MiniPlayer、暗夜琥珀描边弹出菜单/对话框、高对比开关，以及播放页黑胶唱针与细轨进度条。
- **17 项本地功能增强（17 Local Upgrades）**：最短时长过滤（关闭/15s/30s/60s/2min）、多文件夹白名单、中文拼音首字母排序与右侧索引条、GB18030/UTF-8/UTF-16 外挂歌词自动识别与全屏双语滚动歌词（点句跳转/逐曲 ±0.5s 偏移/字号调节/本地导入）、睡眠定时器 15/30/45/60 分钟预设与 15 秒渐弱淡出、0.5x–2.0x 播放倍速（Android 6.0+）、耳机/蓝牙自动续播、内置轻量均衡器与低音增强（系统缺失时兜底）、音质徽标与左右声道平衡、离线 ReplayGain 响度计算（-18 LUFS 目标，默认写入本地缓存，可选写回 FLAC/VorbisComment 标签）、0–10 秒交叉淡入淡出、长音频断点记忆与 A-B 复读、完整迁移 ZIP 备份/恢复、首次异步读库、Android 12+ Material You 动态取色。
- **双语本地化与稳定性修复**：严格按系统首选语言列表第 1 项自动切换简体中文/英文；修复睡眠定时器栈溢出、ReplayGain 比较与 `peak=0` 保护、并发扫库、设置页默认主题覆写、弹窗多重边框与唱针遮挡等隐患。
- **Ed25519 签名更新客户端（v2）**：集成零依赖纯 Java RFC 8032 Ed25519 签名更新检查客户端（`About` 页手动检查 + 前台静默冷却检查），仅校验 `haoke.org` v2 签名元数据，不自动下载或安装；保留原版免费 Pro 全部功能。

### 产物信息、构建与校验 / Artifact, Build & Verification (`1.11.0-haoke.3`)
- **安装包下载 / Download:** 本仓库 GitHub Release 仅发布对应源码，正式 APK 与无密码开源合规包请通过 [浩科工具站详情页](https://www.haoke.org/software/5f0894cc148d8b69) 获取。
- **Package ID:** `com.poupa.vinylmusicplayer.haoke`（可与上游 `com.poupa.vinylmusicplayer` 共存）
- **架构与系统 / ABI & OS:** 通用纯 DEX APK（无原生 `.so` 库，覆盖 `arm64-v8a` / `armeabi-v7a` / `x86` / `x86_64`）；APK `minSdk 19`（Android 4.4+）、`targetSdk 33`、`compileSdk 34`（倍速需 Android 6.0+，动态取色需 Android 12+）。
- **APK 大小与校验 / Size & SHA-256:** `7,924,467` bytes（约 `7.56 MiB`），SHA-256 `3de4c910f57f929e4616dada445990fc5cd26059ff885f0405ff3f8f109f2a17`
- **签名身份 / Signing Certificate:** `haoke-vinylmusicplayer-release`（APK 签名方案 `v1/v2/v3`），SHA-256 `54005dd55c3a8787ee40c8418ffec43ebce0579b3553d28758edb67259ae2548`
- **构建方式 / Build:** `./gradlew :app:assembleFdroidRelease`（Gradle 源码构建，新增 17 项功能与 Ed25519 验签客户端均未引入额外第三方运行时依赖）。
- **验证摘要 / Verification:**
  - 单元测试：`19/19` 通过（`StaticPlayingQueueTest` 11、`HaokeUpdatesTest` 6、`AppLocaleHelperTest` 2）。
  - Lint：`14` 项上游存量 Error（`0` 新增）。
  - 真机实测（OnePlus `PKG110`，Android 17 / SDK 37，120 Hz）：冷启动 `238 ms`（`WaitTime 242 ms`）；`dumpsys gfxinfo` 采样 `688` 帧，`Janky frames: 4 (0.58%)`，`p95 = 11 ms`，`p99 = 20 ms`；`logcat` 无 `Skipped/Davey!/ANR/FATAL` 命中。
  - 签名更新通道：`haoke.org` Android v2 `stable` 公开 feed 已注册并发布（`revision 1`），使用固定公钥 `haoke-updates-000ef7a45a5a58d5` 对原始载荷字节完成 Ed25519 验签通过。

### 已知限制与边界 / Known Limits
- **联网说明 / Network:** 核心播放、过滤、歌词、均衡器、响度扫描与迁移备份均为本地离线完成，无广告弹窗或遥测；但保留网络权限用于可选在线艺术家/封面获取及 `haoke.org` 签名更新元数据校验，因此不宣称“完全不联网”。
- **更新通道最低 API / Update Feed `minOS`:** APK `minSdk` 为 `19`（Android 4.4），但 `haoke.org` v2 更新接口要求 Android `minOS >= 21`，因此公开更新 feed 的 `minOS` 字段为 `21`（API 19–20 设备可手动安装 APK，但不会收到应用内自动更新提示）。
- **测试边界 / Testing Scope:** `Snackbar` 深底白字修复（`VinylSnackbarText`）已完成源码实现与打包，但真机复拍时被系统权限弹窗遮挡，尚未完成无遮挡肉眼复核；本轮仅在 Android 17 真机完成核心界面与流畅度验收，未在模拟器、低版本 Android 或独立录音链路上逐项复测全部 17 项细分功能的边界（例如双 FLAC ReplayGain 实测声压差、极端 GB18030 歌词样本等）。
- **历史基线 / Upstream Baseline:** 保留 14 项上游存量 Lint Error、`targetSdk 33` 与 `android.enableJetifier=true`。

---

# Vinyl Music Player (Upstream README)

[![License: GPL v3](https://img.shields.io/badge/License-GPL%20v3-blue.svg)](https://github.com/VinylMusicPlayer/VinylMusicPlayer/blob/master/LICENSE.txt)

[![GithubActions CI](https://github.com/VinylMusicPlayer/VinylMusicPlayer/actions/workflows/ci.yml/badge.svg)](https://github.com/VinylMusicPlayer/VinylMusicPlayer/actions/workflows/ci.yml)

[![Get it on Github](https://img.shields.io/badge/Download_from_Github-pre--release-brightgreen?logo=github&logoColor=lightgrey)](https://github.com/VinylMusicPlayer/VinylMusicPlayer/releases/tag/pre-release)
[![Get it on F-Droid](https://img.shields.io/f-droid/v/com.poupa.vinylmusicplayer?color=brightgreen&logo=f-droid&logoColor=lightgrey)](https://f-droid.org/packages/com.poupa.vinylmusicplayer/)
[![Get it on Google Play](https://img.shields.io/endpoint?color=brightgreen&logo=google-play&logoColor=lightgrey&url=https%3A%2F%2Fplay.cuzi.workers.dev%2Fplay%3Fi%3Dcom.poupa.vinylmusicplayer%26l%3DGoogle%2520Play%2520Store%26m%3D%24version)](https://play.google.com/store/apps/details?id=com.poupa.vinylmusicplayer)
<!--
Above: Dynamic badge based on https://shields.io/endpoint (the badge service) and https://play.cuzi.workers.dev/ (play 
store scraper)
See https://github.com/badges/shields/issues/358#issuecomment-806235967
-->

**A material designed local music player for Android.**

**Forked from [Phonograph](https://github.com/kabouzeid/Phonograph); makes all Pro features free, as they used to be.**

Additional features:
* Android Auto support
* ReplayGain
* SD Card write access
* [...and more!](https://github.com/VinylMusicPlayer/VinylMusicPlayer/blob/master/CHANGELOG.md)

![Screenshots](./art/art.png?raw=true)

Icon made by [Nikita Golubev](https://www.flaticon.com/authors/nikita-golubev) from www.flaticon.com

Album image by [Virginia State Parks](https://www.flickr.com/photos/vastateparksstaff/38645226714/) (CC BY 2.0)

