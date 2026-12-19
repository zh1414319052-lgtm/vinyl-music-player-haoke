# Vinyl Music Player — Haoke Edition / 黑胶音乐播放器（浩科优化版）

> **当前正式版 / Current Release:** `1.11.0-haoke.3` (`versionCode 205`)  
> **浩科详情与下载页 / Haoke Page:** https://haoke.org/software/5f0894cc148d8b69  
> **许可证 / License:** GPL-3.0-only（见根目录 [`LICENSE.txt`](./LICENSE.txt)）  
> **声明 / Notice:** 本仓库为基于上游开源项目 [VinylMusicPlayer/VinylMusicPlayer](https://github.com/VinylMusicPlayer/VinylMusicPlayer)（`1.11.0`，commit `d8aeb8c65f`，源自 [Phonograph](https://github.com/kabouzeid/Phonograph)）的社区二次优化修改版，**非上游官方发布**。原项目名称、图标与商标权利归原权利人所有。

### 浩科版主要改动 / Key Enhancements
- **方案 A｜暗夜黑胶听音室 UI**：全新定制暗夜炭黑与暖琥珀视觉体系（配套自适应黑胶应用图标、透明状态栏暖光背景、圆角悬浮黑胶 MiniPlayer、暗夜琥珀描边弹出菜单/对话框、高对比开关与 Snackbar、播放页黑胶唱针与细轨进度条）。
- **17 项本地功能增强**：最短时长过滤、多文件夹白名单、中文拼音首字母排序与右侧索引条、GB18030/UTF-8 外挂歌词自动识别与全屏双语滚动歌词（点句跳转/偏移微调/字号/本地导入）、睡眠定时器 15 秒淡出与预设、0.5x–2.0x 播放倍速、耳机/蓝牙自动续播、内置轻量均衡器与低音增强、音质徽标与声道平衡、离线 ReplayGain 响度计算（可选写回 FLAC/VorbisComment 标签）、0–10 秒交叉淡入淡出、长音频断点记忆与 A-B 复读、完整迁移 ZIP 备份/恢复、首次异步读库、Android 12+ 动态取色。
- **双语本地化与 Ed25519 签名更新客户端**：严格按系统首选语言列表第 1 项自动切换简中/英文；集成零依赖纯 Java `haoke.org` v2 Ed25519 签名更新检查客户端（`About` 页手动检查 + 前景静默检查）。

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

