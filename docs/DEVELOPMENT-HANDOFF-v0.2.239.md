# 开发接续说明 v0.2.239

整理日期：2026-11-27，时区 Asia/Singapore。请在现有项目继续修改，不要重新搭建。

## 1. 基线与交付偏好

| 项目 | 当前值 |
|---|---|
| 包名 | `com.requiem.pet` |
| App功能版本 | `0.2.239` |
| Gradle完整版本名 | `0.2.239-drive-backup-web-search-outside` |
| versionCode | `241` |
| 下次功能更新建议 | `0.2.240` / `242`，以届时实际版本为准 |
| 既有工作目录 | `/workspace/requiem-pet`，源码包可解压到其他位置 |
| 最新已交付APK | [v0.2.239 Google Drive](https://drive.google.com/file/d/1tXFtetbKOIqkMgZOEQl0AHa_VQgzD6q8/view?usp=drivesdk) |
| APK SHA256 | `13b5a75e85bae7fda4820e508331ad8361d9cee0a78612d4ca214fc9a0526d5a` |
| 目标交付架构 | arm64-v8a |

常规修改直接执行、按影响范围验证、打包；用户偏好减少无关测试。平时只上传安装包到已连接Google Drive，不每次上传源码；本次源码包是用户明确要求的例外。中文绿色UI，字体清楚，避免堆说明。

必须保留原签名、素材、设置和记录；不要以开发方便为由清空用户数据。升级时补缺失项，不重复套用默认值。用户手机数据不在此源码目录，源码包不等于App完整备份。

## 2. 原签名

本机 `signing/debug.keystore` 从原 `/workspace/tooling/android-user/debug.keystore` 复制，没有重新生成。普通源码包不含签名私钥，包含公开证书 `signing/original-signing.cer`；用户于2026-11-27明确授权将原签名私钥上传到其Google Drive，作为当前版本备份，对应“含原签名”备份包包含 `signing/debug.keystore`。以包内清单为准。`app/build.gradle` 已明确绑定该文件，缺失则构建报错，不使用新环境默认debug签名。

- 别名：`androiddebugkey`
- keystore密码 / key密码：`android` / `android`
- SHA256：`4e1ca40d111fd295a3edbe9e53bddc26ca1a66b91403ee9dd0c124b8ebab8532`
- SHA1：`0F:A1:33:3B:2E:05:DF:9C:4C:1D:B4:3A:F8:59:0D:AC:05:33:0F:53`

检查命令：`python tools/check_original_signing.py`。这只检查，不生成密钥。Google OAuth配置依赖包名与签名SHA1，详见同目录账号说明。

## 3. 工具链与构建

固定基线：JDK 17、Gradle 8.9、AGP 8.7.3、Android SDK Platform 35、Build Tools 35.0.0，minSdk 26。

源码包包含 Gradle Wrapper、本地 `sherpa-onnx-static-2.0.1.aar`、内置小雅/唤醒模型、其已有MODEL_CARD/来源/许可证和测试资料；可选Kokoro模型由运行时下载或导入，不在源码包内。SDK、JDK、Gradle发行版/依赖缓存不打包，首次在新电脑构建可能需要联网。

本工作区既有环境：

```text
JAVA_HOME=/workspace/tooling/jdk17
GRADLE_USER_HOME=/workspace/tooling/gradle-home
ANDROID_USER_HOME=/workspace/tooling/android-user
Android SDK=/workspace/tooling/android-sdk
Gradle=/workspace/tooling/gradle-8.9/bin/gradle
```

`local.properties` 与上述绝对路径有关，已从源码包排除。在新电脑配置 `ANDROID_HOME`（或 `ANDROID_SDK_ROOT`），或由Android Studio生成指向本机SDK的 `local.properties`。保留项目目录结构，根目录应包含 `settings.gradle`、`app/`、`gradle/` 和 `signing/`。普通源码包需另行在本机补入 `signing/debug.keystore` 后构建；含原签名备份包已包含该文件。公开证书不能代替私钥签名。

Linux/macOS，已配置 JDK/SDK：

```bash
bash tools/build_source.sh
```

脚本先验证签名，再使用Wrapper生成arm64 APK；设置 `GRADLE_BIN` 可指定已有Gradle，后续参数原样传给Gradle。已有缓存的工作区可：

```bash
JAVA_HOME=/workspace/tooling/jdk17 \
GRADLE_USER_HOME=/workspace/tooling/gradle-home \
ANDROID_USER_HOME=/workspace/tooling/android-user \
GRADLE_BIN=/workspace/tooling/gradle-8.9/bin/gradle \
bash tools/build_source.sh --offline :app:assembleDebug
```

Windows终端，配置好JDK 17和Android SDK：

```powershell
python tools/check_original_signing.py
.\gradlew.bat --no-daemon --console=plain -I build-support/arm64.init.gradle :app:assembleDebug
```

输出路径：`app/build/outputs/apk/debug/app-debug.apk`。不加arm64构建profile可能生成更大的多ABI包。Android Studio直接构建也会沿用项目已绑定的原签名，但不自动限制ABI。

定向检查示例：

```bash
bash tools/build_source.sh :app:testDebugUnitTest --tests '*StoryBookTest' --tests '*MemoryReviewTest' --tests '*PersonaBookTest' :app:lintDebug
```

浏览器模拟依赖Python Playwright及Chromium；已有环境：

```bash
PLAYWRIGHT_BROWSERS_PATH=/workspace/tooling/playwright python tests/role_story_smoke.py
```

首次安装Playwright需按其官方方式准备依赖。不要把浏览器模拟解释为手机验证。

旧 `tools/verify_release.py` 汇总多个历史模块的日志，`tools/package.py` 会生成旧样本/源码混合包，不是本次精简源码包入口。当前源码交付使用 `tools/package_source.py`；原 `tools/package_arm64.py` 依赖既有tooling路径与发布验证报告，适合原工作区发布流程。新电脑可先使用上述构建脚本获取已签名arm64 APK，后续按需要适配工具路径。

## 4. 代码地图

Java代码位于 `app/src/main/java/com/requiem/pet/`；网页控制台位于 `app/src/main/assets/`。

| 模块 | 主要文件 |
|---|---|
| App入口/原生桥 | `MainActivity.java`、`PetApplication.java` |
| 桌面悬浮/贴边 | `PetService.java`、`PetOverlayWindow.java`、`PetView.java`、`OverlayCrop.java`及相关锚点规则 |
| 动作与素材 | `ActionCatalog.java`、`ActionRules.java`、`PetRepository.java`、`FrameStore.java`、`GifImage.java`、`FrameTiming.java`、`GifPlayback.java` |
| 缓存/加载 | `FrameCache.java`、`FrameLoadPolicy.java`、`PetView.java` |
| 对话/接口/历史 | `AiController.java`、`AiSettings.java`、`AiProtocol.java`、`AiHttpClient.java`、`CloudArchive.java`、`FloatingChatWindow.java` |
| 语音 | `VoiceAssistant.java`、`DoubaoChatSpeech.java`、`DoubaoTtsProtocol.java`、`DoubaoVoiceSettings.java`、`KokoroVoicePack.java`、`WakeWordService.java` |
| 人设 | `PersonaBook.java`、`PersonaObservations.java`、`persona.js` |
| 记忆/追踪 | `MemoryBook.java`、`MemoryReview.java`、`MemoryAutomation.java`、`AutomationState.java`、`MemoryAutomationJob.java`、`MemoryAutomationReceiver.java`、`memory-automation.js` |
| 角色故事 | `StoryBook.java`、`StoryStore.java`、`AiController.java`、`role-story.js` |
| 笔记/待办 | `ReminderStore.java`、`TaskBook.java`、`NoteProtocol.java`、`notes.js` |
| Drive | `CloudController.java`、`DriveApi.java`、`cloud.js`及笔记同步模块 |
| 完整备份 | `FullBackup.java`、`FullBackupArchive.java`、`BackupSwap.java`、`FullBackupActivity.java`、`FullBackupRestartActivity.java`、`full-backup.js` |
| 图片/相册与系统能力 | `PhotoQuery.java`及Photo相关类、`PhoneControlService.java`、`ScreenService.java`、`OutsideCameraActivity.java` |
| 页面/样式 | `index.html`、`style.css`、`app.js`、`ai.js`、`action-model.js` |

### 持久化边界

- 设置以SharedPreferences为主，原接口Key用Android Keystore AES-GCM保护并按主机隔离。
- `files/frames`与frames偏好保存导入动作。素材路径/时长/版本不能在升级时丢失或跨动作混用。
- `cloud_archive.db` 保存完整消息、元数据、自动记忆状态；`meta.role_story`和 `role_story_chapters` 保存故事状态与所有章节，更新须保持事务一致性。
- 内置模型在assets，可选声音包/唤醒与剪贴资源还可能在 `no_backup`。
- 完整恢复必须在新主进程初始化任何仓库/偏好缓存之前执行，不允许直接替换正在运行的XML/DB再继续用旧缓存。

## 5. 当前重点及不能破坏的行为

### 角色故事

- 底稿只由用户编辑；续写仅保存章节、当前剧情与梗概。不要把生成内容写成用户真实经历或自动改写人设。
- v0.2.239排队标志持久化，真正开始时消费；取消后旧回调不强制执行。没有底稿不调用模型。
- 普通保存不无故推迟定时；只改内容保留原到期时刻，改周期/开关等才重新安排。
- 历史章节完整保存，给模型的上下文只带梗概和最近片段；不要以省Token为由删旧章节。
- 故事导出流式写入，不能在文档服务写入期间持有阻塞页面读取的Store锁。
- 页面刷新保留未保存草稿、阅读展开状态和分页连续性。

### 人设/记忆

- 人设定期自主评估与手动重新评估共用机制；手动需回看最近聊天，不是只看已前移游标之后的空增量。
- 保留初始基线及最近修改共20版本。清除的记忆和取消的追踪应有删除/停止保护，不能被后台重新摘要恢复。
- 长期记忆文档、人设和故事是不同用途；后台任务应复用既有接口/档案/JobScheduler，避免建第二套互不一致的系统。
- 不重新加入已取消的每日模型/Token/查询硬预算；统计与去重/退避保留。

### 桌面与语音

- 自由角色沿用直接悬浮窗口结构，裁剪容器用于贴边。不要让自由走动每帧重排裁剪窗口。
- 素材大小、FPS按实际显示的形象/动作取参，包含回退到待机的情况。
- GIF保留原始帧时长，统一帧率为显式播放模式，不要直接修改原始时序。
- 声音名称、人设约定、实际TTS音色资源是不同字段；豆包ICL V3不应错误拼成未授权的TTS 3.0资源。

## 6. 真实验证状态与待查问题

最近一次功能发布 v0.2.239：构建、lint、48项相关单元及角色故事浏览器回归通过。包中 `verification/` 是该次已存在记录，不应当作本次重新执行了全量测试。

本次源码整理只新增交接/构建/打包资料及签名显式配置，另运行原证书检查、Gradle签名配置检查、临时目录解压编译、源包CRC/逐文件哈希完整性验证。解压编译时临时目录具备原签名，普通源码交付排除私钥，经用户明确授权的版本备份变体包含原私钥。没有新增功能APK，也未重复跑无关大套测试。

必须保留的未知项：

1. 没有连接安卓实机，真实模型也未联调。后台调度、厂商窗口行为、SAF、Keystore跨安装、独立进程恢复和音频路由需实机验证。
2. 约13MB GIF每轮固定帧停顿：用户无法提供原文件，未确认是长帧/重复画面还是绘制问题。先用统一帧率20 FPS与本地帧时长报告判断，不连续无证据归因。
3. 左右贴边差异、右侧 A→B 间隙/跳动、B拖出初始停顿等历史反馈未得到确定实机闭环；需要实际设备日志和可复现素材，不能声称全部解决。
4. 故事/人设的自然程度、剧情矛盾和长期记忆语义准确性需要模型观察，程序格式校验不等于内容质量验证。
5. 普通Drive聊天/笔记同步不包含故事全文；完整备份包含。请勿在文档或UI中混淆同步范围。

优先跟进用户对最新角色故事、完整备份的实机反馈；用户提出新需求时继续按其范围修改，不擅自重做已有功能。
