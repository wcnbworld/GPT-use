# 桌宠软件 · 当前源码 v0.2.256

当前版本以 `app/build.gradle` 为准：v0.2.256，versionCode 258。包名 `com.requiem.pet`。

本版使用“互动动态壁纸＋自选背景”，移除透明前景大形象。角色位于桌面图标下方，所有页面显示，接入现有动作库、摸头及回复时动作。本版进一步修正连续触摸推迟绘制的问题，按屏幕刷新节奏合并请求，优先硬件绘制，并将壁纸触摸轮廓计算移到点击时。见 [v0.2.256 追视优化](WALLPAPER-PACING-v0.2.256.md) 和 [v0.2.255 功能说明](INTERACTIVE-WALLPAPER-v0.2.255.md)。

下文保留v0.2.239交接资料及其历史验证记录。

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
