# 黑胶音乐播放器（方案 A：暗夜黑胶听音室）动效与交互规格

对应静态设计基准：`design/haoke_ui_v2/design.haoke-ui.json`（画布 `360×792 dp`，参考 `vinyl_home_A.jpg`）。
目标平台：Android Views + `AppCompat` + `Material 1.12` + `SlidingUpPanelLayout`（`minSdk 19`, `targetSdk 33`, `compileSdk 34`）。

| 动效 ID | 页面/对象 ID | 目的 | 触发与前置状态 | 起始 → 目标状态 | 变化属性/方向/锚点 | 时长与曲线 | 延迟/并发 | 手势与松手规则 | 中断/反向/取消 | 业务提交与恢复 | 减少动态效果替代 | 原型/实现/验证 |
|---|---|---|---|---|---|---|---|---|---|---|---|---|
| `MOT-01` | `home_songs/tab_strip` | 明确当前媒体库分类与水平滑动连续性 | 点击标签或横向滑动 `ViewPager` | 旧标签 `#A39B93` + 指示条 `x0` → 新标签 `#F4EFEA` + 指示条 `x1` | 指示条 `translationX`、文字色渐变 | `220ms`, `FastOutSlowInInterpolator` | 与 `ViewPager` 滑动进度 1:1 联动 | 支持横向拖动手势跟手与阈值回弹 | 连续快点立即重定位至最新选中索引 | `PreferenceUtil.setLastPage(pos)` 即时保存 | 直接切换位置与颜色 | 原栈 `LibraryFragment` |
| `MOT-02` | `home_songs/mini_player` → `player_vinyl` | 表达迷你播放条展开为全屏听音室的空间关系 | 点击浮岛胶囊或上滑手势（队列非空） | 折叠态 `64dp` 悬浮胶囊 → 展开态满屏播放页；`mini_player` `alpha: 1 → 0` | `SlidingUpPanelLayout` 纵向位移 + `alpha` + 状态栏/底栏色插值 | 手势驱动；点击约 `300ms` 平台默认滑动插值 | 同步交叉淡隐胶囊，避免重影 | 支持上/下拖动手势与返回键收起 | `ANCHORED` 或中途反向自动回落至 `COLLAPSED`/`EXPANDED` | 播放状态完全由 `MusicService` 驱动，不依赖动画回调 | 立即展开/收起 | 原栈 `AbsSlidingMusicPanelActivity` |
| `MOT-03` | `home_songs/mini_disc` | 传达正在播放的唱片仪式感且零后台耗电 | `isPlaying == true` 且面板折叠且界面可见 | `rotation: 0° → 360°` 无限匀速 | `View.rotation`（仅运行期开启 `LAYER_TYPE_HARDWARE`） | `16000ms/圈`, `LinearInterpolator` | 与播放状态 1:1 同步 | 无独立手势（随胶囊整体点击/滑动） | 暂停、展开全屏页、`onPause`/`onDestroyView` 立即 `cancel()` 并切回 `LAYER_TYPE_NONE` | 播放/暂停按钮直接调用 `MusicPlayerRemote.playPause()` | 保持静态唱片封面 + 暂停图标切换 | 原栈 `MiniPlayerFragment` |
| `MOT-04` | `home_songs/song_list` | 明确当前正在播放的曲目行 | 切歌或开始/暂停播放 | 旧行取消左琥珀竖条与音柱，标题恢复 `#F4EFEA` → 新行亮起 `#E0A458` 左竖条、音柱与标题 | 局部 `notifyItemChanged`（无整表闪动） | `150ms` 颜色/透明度淡入淡出 | 无并发重排 | 行点击播放，行右侧 `⋮` 弹出歌曲菜单，长按进入多选 | 快速切歌仅更新前后受影响行 | `MusicService` 广播驱动，封面保持真实专辑图 | 直接切换高亮状态 | 原栈 `SongAdapter` + `PlayingSongDecorationUtil` |
| `MOT-05` | `home_songs/pinyin_rail` | 高效拼音字母跳转与当前字母实时反馈 | 触摸或纵向拖动右侧 `A–Z #` 索引轨 | 静止小字母 `#A39B93`（当前 `H` 为 `#E0A458`）→ 手指按住高亮并弹出左侧圆角琥珀气泡 | 气泡 `alpha` + `translationY` 跟随手指 | 显示 `100ms` / 淡出 `180ms` | 同步 `RecyclerView.scrollToPositionWithOffset` | `ACTION_DOWN/MOVE` 跟手跳转并拦截父滚动；`ACTION_UP/CANCEL` 隐藏气泡 | 手势取消或滑出立即收起气泡 | 仅触发滚动定位，不改数据 | 立即定位且无缩放气泡 | 原栈 `PinyinIndexBar` |
| `MOT-06` | `surfaces_overlay/overflow_menu` & `dialog` | 清晰的临时弹层出现与收起层级 | 点击 `⋮` 溢出按钮 / 排序 / 关于更新 / 设置弹层 | `alpha: 0 → 1`, `scale: 0.96 → 1.0` | `AppCompat` / `MaterialDialogs` 标准进退动画 + 背景遮罩 `dimAmount` | `180ms` 进入 / `140ms` 退出 | 遮罩与面板同步 | 点外部与返回键关闭，不丢失未保存输入 | 销毁/旋转时按 `DialogFragment` 生命周期安全管理 | 所有确认/保存回调独立于关闭动画 | 瞬时显隐 | 原栈 `ThemeOverlay.Vinyl.DarkPopup` / `MaterialDialog` |
| `MOT-07` | `player_vinyl/disc` | 全屏黑胶唱盘旋转与唱臂落针反馈 | 展开播放页且 `isPlaying == true` | 唱盘匀速旋转，唱臂待机 `-24°` → 落针 `0°` | `VinylDiscView` 旋转 + 唱臂角度插值（缓存沟槽位图） | 唱臂 `280ms`；唱盘持续匀速 | 仅可见且播放时重绘，暂停/隐藏立即停帧 | 支持左右滑动切歌与点击切换沉浸歌词浮层 | 快速暂停/切歌立即中断并平滑回退 | 进度与歌词与 `MusicService` 同步 | 静止唱片与准确进度文字 | 原栈 `VinylDiscView` |

## 材质保真与流畅度平衡说明

- 首页顶部暖琥珀氛围微光采用静态 XML `layer-list` 径向渐变，**零每帧模糊与零 GPU 过绘重算**。
- 歌曲列表滚动项**禁止**挂载实时高斯模糊或大半径动态投影，保持 120Hz 高刷列表零掉帧。
- 悬浮迷你播放器采用高不透 `#EE201E24` 磨砂质感底色 + `1dp` `#3DE0A458` 方向性暖金描边，兼顾暗夜玻璃精致感与列表滚动流畅度；底部承托区渐变淡入 `#FF101012` 覆盖至系统手势栏边缘。
- 溢出菜单与 `MaterialDialog` 采用 `98%–100%` 实底（`#FA1D1B21` / `#FF1D1B21`）+ 琥珀描边，彻底阻断底层文字透字。
