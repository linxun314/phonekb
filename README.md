# PhoneKB

## 正式版 · v3.0.0（108）

[下载 PhoneKB 3.0.0 正式版](https://github.com/linxun314/phonekb/releases/download/v3.0.0/PhoneKB-3.0.0.apk)

Android 9+，需支持蓝牙 HID 设备模式。点右上角齿轮切换砼境与原木，点左上角管理设备。部分手机息屏后会拦截音量键。

以下为历史版本记录。

## 本地开发版 · v3.0.0-beta.1（107）

右上角齿轮打开设置，点主题卡片即时切换。点左上角设备名进行配对或切换。帮助、反馈和更新在「关于 PhoneKB」。以下旧版条目仅作历史记录。

## 本地开发版 · v2.0.0-beta.4（106）

点右上角「…」→「设置」→「外观与反馈」，选择砼境或原木。默认砼境，点选即生效，重启后保留。

## 本地开发版 · v2.0.0-beta.3（105）

本地稳定性版本。保持原 HID 描述符和五个模式。详见 [验证记录](docs/验证记录.md) 与 [设备检查脚本](tools/device-check.ps1)。


## 本地开发版 · v2.0.0-beta.2（104）

稳定性预览版保留五个模式和原 HID 描述符。连接与输入检查已接入构建工作流，设备验证见 docs/验证记录.md。


**手机当键盘用 —— 把 Android 手机变成蓝牙键盘 / 触控板 / 媒体遥控器 / 游戏手柄，平板和电脑零安装、免 root。**

纯蓝牙 HID：被控端不装任何 App，手机端一个 APK 就是全部。

[![Release](https://img.shields.io/github/v/release/linxun314/phonekb?label=release&color=4C8DFF)](https://github.com/linxun314/phonekb/releases/latest)
[![Downloads](https://img.shields.io/github/downloads/linxun314/phonekb/total?color=3DDC84)](https://github.com/linxun314/phonekb/releases)
[![Build](https://img.shields.io/github/actions/workflow/status/linxun314/phonekb/build.yml?branch=main&label=build)](https://github.com/linxun314/phonekb/actions)
[![License](https://img.shields.io/github/license/linxun314/phonekb?color=FFB020)](LICENSE)
[![Android](https://img.shields.io/badge/Android-9%2B%20%C2%B7%20API%2028-3DDC84?logo=android&logoColor=white)](#兼容性)

> Turn your Android phone into a Bluetooth HID keyboard / trackpad / media remote / gamepad — the host device needs **zero installation and no root**.

实测组合：**Redmi K40（Android 13 / HyperOS）→ iQOO Pad2（Android 14）**。平板只做一次蓝牙配对，之后打开手机 App 就能用。

**[⬇️ 下载最新版](https://github.com/linxun314/phonekb/releases/latest)** · [快速开始](#快速开始) · [功能](#功能) · [截图](#截图) · [常见问题](#常见问题) · [文档](#文档)

---

## 测试版 v2.0.0-beta.1（Pre-release）

2.0 首个测试版保留 Java、原生 View、蓝牙 HID 描述符与现有设置。支持双手快捷键和原有媒体面板互切。旧版源码基线为 a497837。

设置页共用 SettingsRows。HidDiagnostics 集中维护输入自测，仍随测试包构建。

本轮精简手柄内部实现，五种模式、蓝牙 HID 描述符和设置格式保持不变。

长按「息屏遥控」，选择「短视频模式」并保存。默认音量＋上一条，音量－下一条。可选轻度、标准、强力，沿用反转和长按设置。短视频模式尝试分段移动光标，向右两次、向左两次，每次 10 格，等待 120 毫秒后滚动。实测未解决长时间闲置后无法切换的问题。三档力度共用此流程。短视频遥控在息屏、已连接且音频模式正常时尝试每 5 秒发一份零位移鼠标报文。系统暂停调度时不补发。Find X8 实测仍有闲置失效，未保留临时 CPU 唤醒锁。

顶栏「息屏遥控」，默认关闭。点按开关，长按设置。连接平板后停留在 PhoneKB 并让手机息屏，音量＋向上翻，音量－向下翻。息屏遥控增加实验性媒体会话路径。当前测试机锁屏后没有收到音量回调，真息屏翻页尚未通过验证。锁屏后延迟判断是否离开应用，同一进程内无障碍服务重新绑定会恢复遥控请求。

指针移动统一按发送节奏合并横纵位移，慢速移动保留小数余量，大幅斜向滑动按比例拆分。灵敏度和界面不变。

键盘上方触控区和独立触控板支持双指接管拖动。双指轻点发送右键，纵向滑动约 5 dp 即可开始滚动。开启「按下即点击」或连续点按进入拖动时，左键最多等待 75 毫秒以识别第二根手指，明显移动会提前确认。

构建号 103，测试版（GitHub Pre-release）。稳定版请到 Releases 页下载最新正式版。

竖屏键盘页在触控区上方显示五项导航，保持原键盘高度。公共顶栏在旋转和更多之间提供电源键，按住 0.6 秒发送一次，提前松开或滑出取消。全屏手柄保持原样。其余常规竖屏页面用底栏切换。横屏用紧凑顶栏。点左上角蓝牙图标、未连接或设备名打开设备管理，右上角「•••」可切换平板或电脑、调整设置、查看帮助。点旋转图标切换方向，长按恢复跟随系统。

键盘默认使用 58% 的可分配高度。触控板、媒体和双手页使用浅紫玻璃面板。键盘、触控板与媒体页的高度按新布局单独记忆。设备模式与按键映射沿用原有设置。蓝牙 HID 描述符未改。

## 30 秒了解

| 你想要的 | PhoneKB 怎么做 |
|---|---|
| 用手机给平板打字、按快捷键 | 手机注册成**标准蓝牙键盘**，平板把它当普通蓝牙键盘用，**平板不装 App** |
| 用手机当鼠标 | 单指左键、双指右键、电脑三指中键，支持点击、点按拖动、拖拽锁定、惯性滚动、双指滚动/右键、三指四指手势，速度可调（含加速度） |
| 躺床上刷视频、拖进度、切歌、调音量、调亮度、截屏 | 媒体页：上一段 / 播放暂停 / 下一段、−10s / ＋10s 快退·快进（可按住连发）、音量 ± / 静音 / 亮度 −/＋ / 截屏 / 多任务 / 返回主页菜单 |
| 用手机控制 Windows 电脑 | 从右上角「•••」切到**电脑模式**：同一套蓝牙 HID，Windows 免安装就认成键盘 + 鼠标 + 手柄，配 Win / Win+D / Win+Shift+S / Win+L 等常用组合 |
| 手机当手柄玩模拟器 | 手柄页：Xbox 固定布局，十字键+ ABXY + L1/R1/LT/RT + SELECT/START + 双模拟摇杆，大小可分别无级调节 |

| 键盘 | 触控板 |
|---|---|
| ![键盘](docs/screenshots/01-keyboard-landscape-computer.png) | ![触控板](docs/screenshots/03-touchpad-landscape.png) |

## 功能

- 键盘支持手机 26 键、九键和电脑布局。中文由被控设备输入法转换。
- 触控板支持点击、拖拽、惯性滚动、多指手势、滚轮和浮层键盘。长按滑块可拖动定位，点右上角速度倍数可设置宽度、高度和位置。
- 媒体页支持播放、切换曲目、方向键快进快退、音量和系统快捷键。平板可调亮度，兼容性取决于被控端。
- 横屏手柄顶部从左到右为全屏切换、手柄设置、浮层触控板。按键映射在手柄设置中。在设置中可编辑并保存按键位置。
- 双手模式可互换触控区和按键区。竖屏键盘、触控板和媒体页可拖动短横条调整比例，双击复位。
- 「•••」下提供问题反馈、版本检查和可选 Beta 提醒。更多操作见[使用说明](docs/使用说明.md)。

## 一条通道：蓝牙 HID

```
        ┌────────────────────────────┐
        │     平板 / 电脑 / TV        │
        │    （被控端，零安装、免 root）│
        └──────────▲─────────────────┘
             蓝牙 HID 键鼠 / 媒体 / 手柄
        ┌──────────┴─────────────────┐
        │        Android 手机         │
        │          PhoneKB            │
        └────────────────────────────┘
```

手机把自己注册成**标准蓝牙键盘 + 鼠标 + 媒体控制器 + 手柄**，被控端系统直接认成外设，所以：

- **不需要** 在被控端装 App、开调试、给权限，也不需要 root
- **不需要** 连同一个 WiFi，纯蓝牙即可
- 中文输入用被控端自己的输入法（外接键盘的身份，任何输入法都正常）

## 截图

> 以下为改版前的真机记录，v0.59.3 的真机检查见[验证记录](docs/验证记录.md)。

**电脑模式（控制 Windows 电脑）**

| 键盘（Win 快捷键条） | 媒体（截屏 / 任务视图 / 锁屏） | 触控板 |
|---|---|---|
| ![电脑模式键盘](docs/screenshots/25-pc-mode-keyboard-landscape.png) | ![电脑模式媒体](docs/screenshots/26-pc-mode-media-landscape.png) | ![电脑模式触控板](docs/screenshots/28-pc-mode-touchpad-landscape.png) |

| 竖屏键盘（电脑模式） | 电脑模式 · 竖屏触控板 | 电脑模式 · 手柄 |
|---|---|---|
| ![电脑模式竖屏键盘](docs/screenshots/27-pc-mode-keyboard-portrait.png) | ![电脑模式竖屏触控板](docs/screenshots/29-pc-mode-touchpad-portrait.png) | ![电脑模式手柄](docs/screenshots/30-pc-mode-gamepad-landscape.png) |

**设备切换（换平板 / 电脑不用重新配对，类型用图标显示）**

| 竖屏 · 设备列表（底部面板） | 横屏 · 设备列表（居中卡片） |
|---|---|
| ![设备列表竖屏](docs/screenshots/31-device-list-portrait.png) | ![设备列表横屏](docs/screenshots/32-device-list-landscape.png) |

**当前连着的那一行多一个「断开」（v0.37.7）**

| 已连接（右侧红色「断开」） | 断开之后（都变回「切换」） |
|---|---|
| ![断开按钮](docs/screenshots/36-device-disconnect.png) | ![已断开](docs/screenshots/37-device-disconnected.png) |

| 键盘（电脑布局） | 键盘（手机布局） | 数字键盘浮层 |
|---|---|---|
| ![电脑布局](docs/screenshots/01-keyboard-landscape-computer.png) | ![手机布局](docs/screenshots/02-keyboard-landscape-phone.png) | ![数字键盘](docs/screenshots/05-numpad-overlay.png) |

| 媒体 | 手柄（皮肤布局） | 双手模式 |
|---|---|---|
| ![媒体](docs/screenshots/06-media-landscape.png) | ![手柄](docs/screenshots/07-gamepad-landscape.png) | ![双手](docs/screenshots/08-twohand-landscape.png) |

| 手柄（竖屏皮肤） | 手柄设置 | 数字键盘 / 触控板浮层 |
|---|---|---|
| ![手柄竖屏](docs/screenshots/07j-gamepad-skin-portrait.png) | ![手柄设置](docs/screenshots/07e-gamepad-settings.png) | ![手柄触控板](docs/screenshots/08-gamepad-tp-overlay.png) |

**手柄按键映射（v0.38.0）**

| 按键映射（14 个键 + 三套配置 + 面键布局） | 单个键的 46 个可选目标 | 横屏同样是整块可滚动 |
|---|---|---|
| ![按键映射](docs/screenshots/38-gamepad-mapping.png) | ![目标选择](docs/screenshots/39-gamepad-mapping-picker.png) | ![横屏映射](docs/screenshots/40-gamepad-mapping-landscape.png) |

**触控板 macOS 风格滚动条（v0.40.0 / v0.40.1 / v0.40.2）**

| 竖屏滚动条（磨砂轨道 + 白滑块三条细纹） | 抓住滑块拖动（变白变大） | 横屏（轨道固定 56 dp 居中） |
|---|---|---|
| ![滚动条竖屏](docs/screenshots/49-scroll-strip-apple-portrait.png) | ![滚动条按住](docs/screenshots/51-scroll-strip-apple-active.png) | ![滚动条横屏](docs/screenshots/50-scroll-strip-apple-landscape.png) |

| 点箭头（v0.40.1：箭头提亮、滑块留在中间不动） | 抓住滑块（v0.40.1：滑块跟手走、变白变大） |
|---|---|
| ![点箭头](docs/screenshots/53-scroll-strip-tap-arrow.png) | ![抓住滑块](docs/screenshots/54-scroll-strip-grabbed.png) |

| 抓住滑块（v0.40.2：滑块变白变大，上下箭头**一点不提亮**、也不发滚轮） | 拖动中（v0.40.2：滑块跟手、箭头同样保持暗） |
|---|---|
| ![抓滑块箭头暗](docs/screenshots/55-scroll-strip-grab-arrows-dark.png) | ![拖动箭头暗](docs/screenshots/56-scroll-strip-drag-arrows-dark.png) |

**键盘（v0.41.0：按键容差 9 dp + 键盘报文保序，快按不再丢字）**

| 竖屏键盘页（手机布局） | 横屏键盘页 |
| --- | --- |
| ![键盘竖屏](docs/screenshots/76-keyboard-v0.41.0-portrait.png) | ![键盘横屏](docs/screenshots/77-keyboard-v0.41.0-landscape.png) |

**手柄页新玩意（v0.43.0）：十字功能键 + 全屏沉浸模式**

| 竖屏：十字功能键（默认发方向键） | 横屏全屏（点空白 / 右上角退出） |
| --- | --- |
| ![十字功能键](docs/screenshots/81-gamepad-cross-portrait.png) | ![全屏手柄](docs/screenshots/82-gamepad-fullscreen-landscape.png) |

**触控页滚轮条（v0.43.0：箭头永远优先，点滑块也会滚一格）**

| 竖屏触控页 |
| --- |
| ![触控页](docs/screenshots/83-touchpad-strip-v0.43.0.png) |

**手机九键（v0.42.0：3×4 宫格，点格子弹字母、右滑选字母、按住发数字）**

| 竖屏九键 | 字母条弹出（b 高亮） | 横屏九键 |
| --- | --- | --- |
| ![九键竖屏](docs/screenshots/78-keyboard-t9-portrait.png) | ![字母条](docs/screenshots/79-keyboard-t9-popup.png) | ![九键横屏](docs/screenshots/80-keyboard-t9-landscape.png) |

**手柄 Xbox 机身（v0.44.0：横屏专用，连体十字键 + 原色 ABXY）**

| 横屏 Xbox 机身 | 手柄设置里的三档布局 | 竖屏自动退回皮肤 |
| --- | --- | --- |
| ![Xbox 机身](docs/screenshots/84-gamepad-xbox-landscape.png) | ![布局三档](docs/screenshots/85-gamepad-xbox-settings.png) | ![竖屏](docs/screenshots/86-gamepad-xbox-portrait-fallback.png) |

**触控板（v0.40.7：抓取拖动已撤销，回到 v0.40.5 的样子）**

| 竖屏触控板 | 横屏触控板 |
| --- | --- |
| ![触控板竖屏](docs/screenshots/73-touchpad-v0.40.7-portrait.png) | ![触控板横屏](docs/screenshots/74-touchpad-v0.40.7-landscape.png) |

| 更多设置：长按拖拽阈值回到 250 / 350（默认）/ 450 ms |
|---|
| ![长按阈值](docs/screenshots/75-more-settings-longpress.png) |

**媒体页回到简洁样子（v0.40.6）：chip 行已移除**

| 竖屏媒体页 | 横屏媒体页 |
| --- | --- |
| ![媒体页竖屏](docs/screenshots/69-media-simplified-portrait.png) | ![媒体页横屏](docs/screenshots/70-media-simplified-landscape.png) |

**触控板底部「上一集 / 下一集」（v0.40.3 的样子，v0.40.4 已撤回到三颗键）**

| 竖屏（返回 / 主页 / 后台 / 上一集 / 下一集） | 按下「上一集」（发方向键 ↑） | 横屏 |
|---|---|---|
| ![翻页键竖屏](docs/screenshots/57-flip-keys-portrait.png) | ![上一集按下](docs/screenshots/58-flip-key-pressed.png) | ![翻页键横屏](docs/screenshots/59-flip-keys-landscape.png) |

**滚轮条顺滑度 / 震动设置（v0.40.0）**

| 指针灵敏度弹窗：顺滑度 标准 10 ms · 震动 开 |
|---|
| ![顺滑度设置](docs/screenshots/52-strip-smooth-settings.png) |

**触控板手势（v0.39.0）与上下键按住滚动（v0.39.1）**

| 竖屏触控板（手势胶囊 + 四格导航） | 手势设置（14 项独立开关） | 横屏触控板 |
|---|---|---|
| ![触控板竖屏](docs/screenshots/41-touchpad-gestures-portrait.png) | ![手势设置](docs/screenshots/42-gesture-settings-portrait.png) | ![触控板横屏](docs/screenshots/43-touchpad-gestures-landscape.png) |

| 上下键按住滚动（慢 / 中 / 快） | 横屏手势设置 | 横屏触控板 |
|---|---|---|
| ![按住滚动](docs/screenshots/45-scroll-hold-setting.png) | ![横屏手势设置](docs/screenshots/44-gesture-settings-landscape.png) | ![横屏触控板](docs/screenshots/43-touchpad-gestures-landscape.png) |

| 竖屏顶栏（设备 / 模式 / 旋转） | 横屏顶栏（同一套） | 平板 / 电脑折叠菜单 |
|---|---|---|---|
| ![竖屏顶栏](docs/screenshots/33-chrome-portrait.png) | ![横屏顶栏](docs/screenshots/34-chrome-landscape.png) | ![模式菜单](docs/screenshots/35-mode-menu.png) |

| 竖屏键盘 | 指针灵敏度入口 | 指针灵敏度设置 |
|---|---|---|
| ![竖屏键盘](docs/screenshots/12-keyboard-portrait-phone.png) | ![灵敏度胶囊](docs/screenshots/22-sensitivity-chip.png) | ![灵敏度弹窗](docs/screenshots/23-sensitivity-dialog.png) |

| 竖屏触控板 | 界面大小 | 手柄（浮键 · 竖屏） |
|---|---|---|
| ![竖屏触控板](docs/screenshots/14-touchpad-portrait.png) | ![界面大小](docs/screenshots/21-ui-size-dialog.png) | ![手柄浮键竖屏](docs/screenshots/07b-gamepad-portrait.png) |

更多截图见 [docs/screenshots/](docs/screenshots/)。

## 下载与安装

从 [Releases](https://github.com/linxun314/phonekb/releases/latest) 下载：

| 文件 | 装在哪 | 说明 |
|---|---|---|
| `PhoneKB-x.y.z.apk` | **手机** | 全部键鼠 / 媒体 / 手柄功能，一个 APK 就是全部 |

安装提示：Android 13+ 首次安装需允许「此来源的应用」；首次运行请允许通知权限（前台服务保活，否则后台会被系统回收导致蓝牙断开）。

## 快速开始

1. 手机打开 PhoneKB 并允许蓝牙连接。首次引导选平板或电脑，也可点「先体验」。
2. 点右上角「••• → 开始配对」，按提示允许手机被发现。
3. 在平板或电脑的蓝牙设置里选择手机，两端确认配对码。看到绿点和设备名后，试着在触控板上移动光标。

**连上了但按键没反应？** 在手机蓝牙设置里删掉该设备的配对，再从 App 的配对引导重新走一次（HID 需要正确的配对流程）。换了新版本如果手柄摇杆 / LT / RT 没反应，同样需要「忘记设备 → 重新配对」一次（HID 报告描述符更新过）。更多排错见 [docs/使用说明.md](docs/使用说明.md)。

**应用被系统杀掉后平板不自动重连？** 杀掉 App 等于注销了 HID 外设，平板只会在已配对列表里保留记录、不会自动把「输入设备」连回来。回到 App 后到平板蓝牙里点一下这台手机即可（必要时「取消配对」再重新配对一次）。

## 手势与快捷键速查

| 触控板 | 操作 |
|---|---|
| 移动光标 | 单指滑动（速度可在右上角速度倍数里调） |
| 左键 | 单指点击 |
| 右键 | 双指点击 |
| 三指轻点 | 电脑发鼠标中键，平板发 Alt+Tab |
| 四指左右滑 | 默认关闭，可选切歌或设备对应的切换应用、虚拟桌面 |
| 手势 | 点按拖动、拖拽锁定、惯性滚动、双指/三指/四指手势（见「更多设置 → 触控板手势」） |
| 拖拽 | 长按再移动，或开启点按拖动 |

| 键盘 | 说明 |
|---|---|
| 切换布局 | 点工具栏左端，在 26 键、九键和电脑布局间切换 |
| 符号 | 手机布局左下角「符号」页，`ABC` 返回 |
| 快捷键 | Ctrl+C / Ctrl+V / Ctrl+X / Ctrl+A / Alt+Tab 专用键 |
| 浮层键盘 / 数字键盘 | 竖屏点触控板右上角速度倍数，再选浮层键盘或数字键盘 |

| 手柄 | 说明 |
|---|---|
| 摇杆与按键大小 | 顶部齿轮 → 手柄设置 |
| 浮层触控板 | 顶部触控板图标 |

## 兼容性

| 角色 | 要求 |
|---|---|
| 手机（控制端） | Android 9（API 28）及以上；系统保留 **Bluetooth HID Device profile**（少数厂商 ROM 会屏蔽，App 会检测并提示） |
| 被控端 | 支持蓝牙键盘/鼠标的设备：Android 平板/手机、Windows、macOS、Linux；iPadOS 13+ 理论支持（未实测） |
| 界面适配 | 以 393dp 为基准自动缩放，约 320–480dp 宽度、系统字体 0.85–1.3 倍下均可用 |

## 为什么不用投屏 / 远程桌面？

| 方案 | 延迟 | 被控端安装 | 能打字/用快捷键 | 适合场景 |
|---|---|---|---|---|
| **PhoneKB（蓝牙 HID）** | 极低（HID 事件） | **不需要** | 系统级键盘，任何 App 都能输入 | 打字、快捷操作、演示、躺床操作 |
| scrcpy / 无线投屏 | 中（视频编码） | 需要开 USB/无线调试 | 部分 | 需要看屏幕、精细操作 |
| 远程桌面类 App | 较高 | 两端都装 | 部分 | 完整桌面操控 |

PhoneKB 不传输画面，只把手机当外设，所以延迟低、被控端干净；需要看屏幕时仍可配合投屏使用。

## 隐私与权限

手机端使用蓝牙、前台连接服务、通知、震动和网络权限。蓝牙控制可离线使用。手动检查版本或启用启动检查时，应用通过 HTTPS 访问 GitHub Releases。自动检查默认关闭，开启后启动时每 24 小时最多尝试一次。默认只看稳定版，可选 Beta，下载和安装由用户决定。

「••• → 问题反馈」可查看已有问题、填写描述并预览。版本、当前模式和设备类型会列在预览中，机型和 Android 版本可选。点「前往 GitHub」会将预览内容交给浏览器或 GitHub 客户端，需自行确认提交。公开问题请勿填写隐私信息。应用不附加键入记录、蓝牙地址、设备名称或截图。

## 构建

### Gradle（Android Studio 用户）

```bash
./gradlew assembleDebug        # Windows: gradlew.bat assembleDebug
```

产物：`app/build/outputs/apk/debug/app-debug.apk`。需要 JDK 17+、Android SDK Platform 36。

### 命令行（不装 Android Studio，Windows）

```powershell
powershell -ExecutionPolicy Bypass -File tools/build.ps1 -Clean -VersionName 0.59.3 -VersionCode 100
```

脚本直接调用 `aapt2 → javac → d8 → zipalign → apksigner`，产物在 `build/`。设备没有 adb 时，可用 `node tools/serve-apk.js` 起一个局域网下载页（端口 8000）。

### GitHub Actions

仓库自带 CI（[build.yml](.github/workflows/build.yml)），push / PR 自动构建 debug APK 并上传 Artifacts。发布流程见 [docs/发布指南.md](docs/发布指南.md)。

## 项目结构

```
app/src/main/java/com/phonekb/          手机端
  MainActivity.java      页面框架、顶栏、浮层、设置记忆
  HidManager.java        BluetoothHidDevice 封装：注册、连接、报文发送
  HidConstants.java      HID Report Descriptor 与键值常量
  KeyboardView.java      键盘页（三套布局 + 符号页）
  ControlPadView.java      触控板页（手势 / 滚动 / 按键）
  PadController.java     触控板手势判定
  ControlPadView.java    浮层数字键盘 / 键盘 / 触控板（含灵敏度入口）
  MediaView.java         媒体页
  GamepadView.java       手柄页（Xbox / 双摇杆 / 映射 / 触控板）
  GamepadMap.java        手柄按键映射（14 物理键 × 46 目标 × 3 套配置 + 面键布局）
  TwoHandView.java       双手模式
  PointerSettings.java   指针灵敏度 / 滚轮 / 加速度设置
  SensitivityDialog.java 指针灵敏度弹窗
  KeepAliveService.java  前台保活服务
  ModePanel.java / Ui.java / Icons.java  导航、分色、尺寸和矢量图标
  MediaLayout.java / XboxLayout.java  媒体与手柄的布局和触控区域
  Glass.java              面板和底栏的共用绘制
  Community.java / ReleaseVersion.java  公开反馈与版本检查
  IconView.java          小图标 View（设备类型角标、模式按钮的 ⌄ 等）
tools/build.ps1          无 IDE 构建脚本
tools/serve-apk.js       局域网 APK 下载页
docs/                    文档与截图
```

## 技术实现

- 手机端用 `BluetoothHidDevice`（API 28+）注册复合 HID 设备，一个 Report Descriptor 内 4 个 Report ID：
  - 键盘：8 字节，6KRO + 修饰键
  - 鼠标：按键 + 相对位移 + 滚轮
  - Consumer Control：16 位 usage（媒体、音量、亮度、浏览器/主页/返回等）
  - Gamepad：hat + 16 个按键 + 4 个轴（X / Y / Rx / Ry，-127..127，摇杆用）
- 全部 UI 为自绘 `View`（Canvas），蓝牙功能**无第三方依赖**（连 jar 都没有）；导航和触控区域按屏幕尺寸绘制
- 手势统一走 `PadController`；指针位移 = 手指数 × 1.7（基准）× 灵敏度，开启加速度时快扫最多再 ×1.9
- 手柄低延迟：HID 报告在专用线程发送、鼠标/摇杆移动 4ms 合并上报（≈250Hz）
- 前台服务保活，避免 Activity 被回收导致 HID 静默注销；注册失败自动重试

## 已知限制

- **中文输入**：蓝牙 HID 只发键码，汉字由被控端自己的输入法完成（手机端不做语音/上传，这也是 v0.36.0 移除 WiFi 伴侣后的取舍）
- **光标外观**：光标由被控端系统绘制，蓝牙鼠标只能发相对位移，无法改形状/大小；可在平板「辅助功能 / 鼠标」里调指针大小
- **亮度键**：多数 Android 平板/电视盒子响应 Consumer 亮度 usage，iQOO / vivo 等部分平板会完全忽略（属于被控端行为，App 无法绕过）
- **截屏 / 多任务**：走 PrintScreen / Alt+Tab，最终由系统决定，个别 App 可能拦截
- 少数手机 ROM 禁用 HID Device profile，只能当主机用
- 同一时间只能有一个 App 注册 HID 外设，装了其它 HID 类 App 需先停用
- 旧配对缓存会保留旧的 HID 描述符：新增摇杆 / LT / RT 后需「忘记设备 → 重新配对」一次

## 常见问题

**Q：平板需要 root 吗？手机需要 root 吗？**
A：都不需要。被控端甚至不需要装 App。

**Q：为什么平板打不出中文？**
A：蓝牙键盘只能发送键码（和外接键盘一样），平板不会把手机上的拼音变成汉字。改用平板自己的输入法即可：拼音、语音、手写都能用，键盘照常打字。

**Q：手机和平板需要连同一个 WiFi 吗？**
A：不需要。PhoneKB 只走蓝牙 HID。

**Q：手柄摇杆 / LT / RT 没反应？**
A：这几项是后加的，HID 描述符变了，需要在平板蓝牙设置里「忘记设备」，再从 App 重新配对一次。

**Q：电脑连上了，但奥日这类游戏里根本找不到手柄？**
A：Windows 只把它认成「通用 HID 游戏控制器」（DirectInput），而这些游戏只枚举 **XInput（Xbox）** 设备 —— 协议差异，App 改不了。用 Steam 输入中转：Steam → 设置 → 控制器 → 打开「通用手柄配置支持」→ 在「通用手柄 → 测试设备」里按手机上的键确认 Steam 收到 → 右键游戏 → 属性 → 控制器 →「启用 Steam 输入」；非 Steam 游戏先「添加非 Steam 游戏到我的库」。手边有真 Xbox 手柄的话，玩奥日直接用真手柄最省事。

**Q：手柄方向键整体偏一格 / 按左出下？**
A：旧配对缓存的旧描述符导致。重新配对可根治；不想重配可在 手柄设置 →「方向键方向」改成「修正一格」。

**Q：能控制 iPhone / iPad 吗？**
A：iPadOS 13+ 支持蓝牙键盘鼠标，理论上可配对使用（本仓库主要在 Android 平板实测，Apple 设备未实测）。

**Q：能反向，用平板控制手机吗？**
A：不能。PhoneKB 的方向固定：手机是外设，被控端是主机。

**Q：一次能连几台设备？**
A：HID 同一时间只保持一条连接；换设备时在系统蓝牙里切换即可，配对关系会保留。

**Q：为什么不用 scrcpy 那种方案？**
A：那是「投屏 + 注入」，需要被控端开调试；PhoneKB 追求被控端零安装、系统级键盘、低延迟。两者可以互补。

## Roadmap

- [x] 媒体页重做（截屏 / 多任务 / ±10s 长按连发）
- [x] Xbox 双摇杆与十字键
- [ ] HID 绝对触控（数字化仪）模式：触控板 1:1 映射平板屏幕，点哪打哪
- [ ] USB 通道（ADB 注入）
- [ ] Apple 设备实测（iPadOS）与兼容性说明

## 参与贡献

Issues / PR 都欢迎。提交前请先看 [docs/需求与进展.md](docs/需求与进展.md)（当前能力与待办）与 [docs/使用说明.md](docs/使用说明.md)。

## 文档

| 文档 | 内容 |
|---|---|
| [docs/使用说明.md](docs/使用说明.md) | 完整安装、配对、各页面操作、各平台注意事项、排错、卸载 |
| [docs/调试参数.md](docs/调试参数.md) | `adb am start` 调试参数（切页、模拟窄屏、浮层、灵敏度等） |
| [docs/需求与进展.md](docs/需求与进展.md) | 当前版本的能力清单、限制、待办 |
| [docs/验证记录.md](docs/验证记录.md) | 真机验证记录（Redmi K40 + iQOO Pad2） |
| [docs/发布指南.md](docs/发布指南.md) | 建仓库、构建、打 tag、发布 Release |
| [CHANGELOG.md](CHANGELOG.md) | 当前版本更新说明 |

## 致谢

实现前调研并参考了这些开源项目的行为与思路（**本仓库代码为独立实现，未复制任何 GPL/AGPL 代码**）：

- [jqssun/android-bt-remote](https://github.com/jqssun/android-bt-remote)（GPLv3，界面/交互参考）
- [arnav-kr/Bluke](https://github.com/arnav-kr/Bluke)（AGPLv3）
- [raghavk92/Kontroller](https://github.com/raghavk92/Kontroller)
- [darusc/Mousedroid](https://github.com/darusc/Mousedroid)

## License

[Apache-2.0](LICENSE) © linxun314

---

如果这个项目对你有用，欢迎点一个 ⭐ Star，让更多人看到。
