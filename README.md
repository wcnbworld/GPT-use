# 桌宠软件 · 当前源码 v0.2.281

当前版本以 `app/build.gradle` 为准：v0.2.281，versionCode 283。包名 `com.requiem.pet`。

AI 设置的「主动对话」可开启主动消息横幅，默认关闭。开启后，主动闲聊、一起看、自动新闻简讯和出门提醒可同时发送系统通知。横幅显示由安卓通知权限和通知类别设置决定。

大头 Live2D 的左右侧脸在闭眼时使用专用底图，保留腮红与头发透明轮廓。

大头 Live2D 的饼干跟随嘴部定位，加入咬合、碎屑、咀嚼与收尾表情。调整贴边弹出和闲置视线。

修复大头 Live2D 的大小即时调整、贴边尺寸同步、头发透明边缘、跳跃、追视及气泡位置。

悬浮窗新增独立大头 Live2D 模式，内置 21 张 WebP 图层素材。可在「设置 → 角色与外观 → 显示 → 悬浮窗小形象模式」切换，默认使用原有小形象。

动态壁纸新增独立 Live2D 模式，内置 19 个 WebP 部件，支持眼神跟随、语音口型、分区互动和自主动作。可在「设置 → 角色与外观 → 显示」切换，默认使用原有大形象。

修正桌面大气泡的实际高度。短消息填满约屏幕高度 13% 的圆角框并居中显示，长消息可滚动。

大形象壁纸和系统桌面均确认可见时，主动消息以底部圆角气泡显示。离开桌面时收起，点气泡可关闭。开关位于「设置 → 角色与外观 → 显示」。桌面判断复用现有无障碍前台识别。

「设置 → 主动陪伴 → 邮件提醒」可连接 Gmail 和搜狐邮箱，通过预设 IMAP/SSL 定期查信，在桌宠运行时显示新邮件数量。首次连接不提示旧邮件，凭证加密保存在本机。

新增两套接口方案和现有桌面小部件的切换按钮。聊天、一起看、联网搜索可一起切换，回复过程中排队，不切换人设或记忆。见 [接口方案与小部件切换](API-SCHEMES-v0.2.269.md)。

联网搜索新增 Google · Gemini，复用 Google 模型与密钥，支持聊天检索和自动事件追踪。见 [Gemini 联网搜索](GEMINI-SEARCH-v0.2.268.md)。

聊天与一起看接口新增 Google · Gemini 服务商，支持自动填入官方地址、图片输入和分别保存密钥。见 [Google 接口](GOOGLE-API-v0.2.267.md)。

新增贴边 A/B 窗口尺寸异常后的恢复，见 [贴边窗口恢复](DOCK-LAYOUT-RECOVERY-v0.2.266.md)。保留可选的动作脚底定位点与头顶大小基准、大形象固定动作选择、单次桌面测试及异步动画预览。旧动作默认保持原显示。见 [动作定位与大形象预览](ACTION-ALIGNMENT-v0.2.265.md)。保留 [自然眨眼](NATURAL-BLINK-v0.2.263.md) 和既有功能。

# v0.2.239 交接资料

这是持续开发中的现有安卓项目，包名 `com.requiem.pet`，版本号 **v0.2.239**，`versionCode 241`。界面采用中文绿色风格。

整理日期：2026-11-27（Asia/Singapore）。本次整理保留功能版本，新增交接文档、源码打包与构建辅助工具，并显式绑定既有调试签名；没有新增功能版本。

## 从这里开始

- [App 功能总览与使用入口](docs/APP-OVERVIEW-v0.2.239.md)
- [开发接续、构建与已知问题](docs/DEVELOPMENT-HANDOFF-v0.2.239.md)
- [版本历史与原始开发记录](README-HISTORY.md)（包含旧版本描述，请按对应版本阅读）
- [角色故事及 v0.2.239 修复记录](ROLE-STORY-v0.2.238.md)
- [完整备份与导入](FULL-BACKUP-v0.2.237.md)
- [自动记忆与事件追踪](MEMORY-AUTOMATION-v0.2.229.md)
- [人设自动成长](PERSONA-GROWTH-v0.2.232.md)

## 当前核心功能

- 桌面悬浮宠物、自由移动、贴边 A/B 状态、自定义动作形象与 GIF 导入。
- 主界面/悬浮聊天、普通与主动消息、系统及离线/在线语音、豆包复刻音色调用。
- Markdown 笔记、待办提醒、计时、Google Drive 账号与同步、长期记忆及自动事件追踪。
- 分区人设、定时自主评估及历史版本；笔记中的角色故事与周期续写。
- 经授权的相册检索、位置、手机操作、一起看和看看外面。
- 带日期的加密完整备份、校验导入、重启恢复及失败回滚。

详细支持范围、权限与后台限制见功能总览。不同功能的 Google Drive 同步和完整备份范围不同。

## 构建

需要 JDK 17、Android SDK Platform 35 / Build Tools 35.0.0、Gradle 8.9；AGP 8.7.3。依赖首次下载通常需要网络，SDK/JDK 和 Gradle 缓存不在源码包内。

Linux/macOS：配置好 `JAVA_HOME`、`ANDROID_HOME` 或 `local.properties` 后运行：

```bash
bash tools/build_source.sh
```

Windows：先配置 JDK/SDK，验证原签名，再生成 arm64 APK：

```powershell
python tools/check_original_signing.py
.\gradlew.bat --no-daemon --console=plain -I build-support/arm64.init.gradle :app:assembleDebug
```

产物为 `app/build/outputs/apk/debug/app-debug.apk`。签名文件路径为 `signing/debug.keystore`。普通源码包不含私钥，需在本机补入；用户明确授权的“含原签名”备份包已包含该文件，可直接沿用。包内 `SOURCE-MANIFEST.json` 的 `includedOriginalSigningKey` 标明实际是否包含。`app/build.gradle` 已固定使用该文件，缺失时中止，不自动生成替代签名。工作区原文件仍在 `/workspace/tooling/android-user/debug.keystore`。公开证书为 `signing/original-signing.cer`。证书 SHA256：

```text
4e1ca40d111fd295a3edbe9e53bddc26ca1a66b91403ee9dd0c124b8ebab8532
```

源码包含所需本地 AAR、内置模型资源、测试与历史文档、原签名配置及公开证书；普通源码包不含签名私钥；经明确授权的签名备份变体包含原私钥。两种包均不含构建缓存、旧 APK、开发环境工具链或手机运行数据。源码包的文件清单及哈希见 `SOURCE-MANIFEST.json`（仅在打包后生成）。

## 验证边界

v0.2.239 已有构建、lint、48项相关 Java 单元测试和角色故事浏览器模拟回归通过的记录；48项不是全项目测试总数。本次整理另检查原签名及打包完整性，并在临时目录补入原签名后完成解压源码编译；普通云端源码包不含该私钥；明确授权的“含原签名”版本备份包含该私钥。没有把历史测试当作本次重新运行。

没有连接安卓实机。角色故事的真实模型质量、厂商后台调度、完整备份的手机文件选择器/密钥恢复/重启、慢速文档导出等仍需要实机验证。约13MB GIF的每轮固定位置停顿，以及历史反馈的右侧贴边 A→B 跳动、B 拖出延迟，均不可仅凭构建通过宣称解决。
