> v0.2.153 补充：以下主要说明聊天备份。笔记连接已有目录使用 drive.file；自动导入已有 Markdown 另需 drive.readonly（全盘只读授权，代码仅扫描所选目录）。请在同项目 OAuth 数据访问中添加此 scope，详见 [Markdown 导入说明](../DRIVE-MARKDOWN-v0.2.153.md)。

# 安卓账号与 Google Drive 手动备份

入口：设置 → 账号与同步。第一版只提供 Google 登录、退出本机登录、手动上传独立备份、读取最近20份备份、选择预览、确认合并。登录后不自动上传，不持续同步，不做远程控制；宠物、动作、笔记、时钟和模型配置保持原功能。

## 已接入的项目与一次性配置

- Google Cloud 项目：`project-a8a4735f-ff9f-4feb-af6`，与用户提供的电脑版桌面 OAuth JSON 一致。
- Android 包名：`com.requiem.pet`。
- 当前实际安装包证书 SHA-1：`0F:A1:33:3B:2E:05:DF:9C:4C:1D:B4:3A:F8:59:0D:AC:05:33:0F:53`。
- 证书 SHA-256：`4e1ca40d111fd295a3edbe9e53bddc26ca1a66b91403ee9dd0c124b8ebab8532`。
- Android OAuth 客户端：用户已表示建立，应登记上面的包名与 SHA-1。Android 客户端 ID 不需要复制进 APK。
- Web OAuth Client ID：`1096646119049-576mta5sfkj070kumu696j7sfo9en5g6.apps.googleusercontent.com`，由用户提供，已放入 `res/values/google_oauth.xml` 作为公开配置。它是 Credential Manager Google 身份令牌的 audience，不是 Web 回调服务器；这版不需要 JavaScript 来源、重定向 URI 或 Web client_secret。
- 用户提供的 `installed` 类型桌面客户端 ID 仅用于项目来源参考和防误填，不用于 Android 登录。桌面 client_secret 不进入源码包或 APK。

在**同一项目**的 Google Auth Platform 检查 OAuth 受众、品牌与发布状态；测试状态须添加本次登录的 Google 邮箱。在该项目启用 Google Drive API。Android 和 Windows 须登录同一个 Google 账号。Google 身份验证器仅是账号两步验证工具，不代替这些应用OAuth客户端配置。手机需要可用的 Google Play 服务，以及能够访问 Google 的网络。

当前交付继续使用已有 Android **调试证书**，可覆盖本对话旧版。以后使用独立发布证书或 Google Play App Signing 时，在同一项目添加对应签名 SHA-1 的 Android 客户端；不能将调试指纹当成新发布签名。不要更换现有升级密钥来测试 OAuth。

官方方案参考：
- https://developer.android.com/identity/sign-in/credential-manager-siwg
- https://developers.google.com/identity/authorization/android
- https://developers.google.com/workspace/drive/api/guides/appdata

## 使用与授权边界

1. 点击登录，Google 官方 Credential Manager 返回身份凭证。身份邮箱保存在本机私有设置中，ID Token 校验 audience、nonce、issuer、过期和邮箱后丢弃，不作为 Drive 令牌。
2. 登录成功与 Drive 授权分别显示。点击备份、列表或预览时，AuthorizationClient 针对已登录账号仅请求 `https://www.googleapis.com/auth/drive.appdata`。Google登录/授权界面出现期间暂停被动识图，避免将授权画面传给模型；完成或取消后恢复既有共享会话，不重新申请录屏。访问令牌只在内存中，由官方客户端管理授权与缓存；不保存 refresh token、不启动本机 HTTP 回调、不请求整个网盘权限。
3. 上传前有确认；每次 `files.create` 创建新文件，父区域 `appDataFolder`，`appProperties.kind=requiem-backup-v1`。无覆盖其他设备备份的操作。5 MiB以内使用multipart，较大JSON使用官方resumable会话加单次PUT，上传会话地址仅接受Google API HTTPS主机；第一版不跨重启续传。
4. 列表使用 `spaces=appDataFolder`、协议规定的 kind 查询、`createdTime desc` 和 `pageSize=20`，不限定 Android 前缀。选择后按文件 ID 下载。
5. 预览显示创建时间、设备、新增/合并后消息数量、置顶记忆数量、摘要、人设与问候参数；确认前不改本地数据。“同时恢复人设和主动问候设置”默认未勾选。
6. 恢复前保存私有本地副本到 `files/cloud_before_restore/before-时间-随机编号.json`。SQLite 事务与小型恢复日志一起记录提交标记；若进程中途结束，下次启动检查标记，回滚未提交的近期记录/设置，或从已提交档案重建近期视图。副本不包含模型密钥或 Google 令牌。暂未提供单独导出/选择该回滚文件的界面。
7. 聊天、识图、新闻处理中拒绝恢复并提示稍后重试；预览后本地数据发生变化则要求重新预览。恢复过程中暂不接受新聊天或记忆编辑，其他桌宠显示、动作、笔记等不依赖网络操作。
8. 退出和账号切换清除应用内令牌、列表、预览与旧账号缓存关联，并清理官方本机凭证/已知令牌缓存。不会删除本地聊天、云端文件，备份确认会明确目标邮箱与全部本机已合并数据范围；本机历史不按Google账号自动隔离，主动选择备份到另一账号是一次显式的数据迁移，不调用 `revokeAccess()`，不撤销其他设备授权。

## 本地存储与协议兼容

原工程是原生 Java + WebView，近期聊天及设置在 SharedPreferences，长期记忆由 MemoryBook 保存。新增私有 SQLite `cloud_archive.db` 保存完整消息、摘要、置顶文本和往返设置；不把数据库文件本身上传。

首次迁移和新建消息生成32位 UUID sync_id。之后备份/恢复不重新生成。安装设备号为持久随机 `android-UUID`，不读取硬件 ID。导入消息保留原 origin_device、origin_order 和 sync_id；Android local_id 是 SQLite 自增 ID，不复制电脑版数据库 ID。

只上传白名单 format/created_at/device/memory/messages/summary/pins/settings 及协议规定的消息字段。所有 JSON 由白名单重建；上传前还检查文字是否意外包含已配置模型密钥、当前Google访问令牌或内嵌图片，命中则拒绝上传并要求用户清理原文字，不静默修改聊天；不包含模型 API Key、Google 令牌、截图、素材、签名密钥、完整配置或数据库。

消息 time 固定以 **Asia/Shanghai** 写入/解释 `YYYY-MM-DD HH:mm:ss`，不因手机当前时区改变其含义。created_at 是 UTC ISO8601。协议消息 time 无时区；若 Windows 曾按其他时区生成旧备份，这版无法自动猜测，需电脑版转换为北京时间后互通，不能擅自将字段改成 ISO8601。

按 sync_id 合并；相同 ID 的 role/content 冲突会拒绝整个恢复。同 ID 相同内容保留本地已有时间与来源元数据。按 `(time, origin_device, origin_order, sync_id)` 排序，同设备同轮样例中的用户消息先于回复。原生模型上下文和聊天页面保留原来的近期窗口；完整消息在档案中，不因页面截取而被删除。超过2000字符的消息在页面明确标记为预览，SQLite 分块保留全文，后续导出仍完整。

摘要和 pins 在独立档案保留与合并；现有安卓长期记忆文本作为本机 pins 一起导出。电脑版 pins 不硬塞入160字的 MemoryBook，也不覆盖现有手动/购买记忆，避免改变来源、分类与购买去重关系；摘要/跨端 pins 本版用于备份往返，在“本机跨端档案”中可只读查看，尚未接入模型的实时长期记忆上下文或单独编辑界面。安卓原先没有消息摘要进度，不需要重置摘要 ID 游标。删除仍是本机操作，没有跨设备删除同步。

`idle_seconds` 作为现有定时主动问候间隔，单位秒，不作为必须闲置的检测条件。勾选设置恢复后更新人设、问候开关及间隔，并使用定时问候策略：普通互动不重置计时，不再被安卓旧自然闲聊30分钟/未回复两次的门槛阻止；仍遵守夜间、锁屏、静音、正在聊天及请求忙等安全门槛，[SILENT]可保持安静；人设支持8000字符，空人设可按安卓默认运行，但再次导出保留原空值。`cooldown_seconds` 没有等义的安卓现有功能，原值在档案保留用于再次导出，不冒充自然闲聊间隔。安卓现有定时问候范围1秒至24小时，超过范围时拒绝激活设置，用户可取消该选项仅恢复数据；不偷偷截短数值。

32 MiB、100000条消息、摘要12000字符、30条置顶/每条300字符等边界按协议验证。超限、冲突、错误类型/时间、错误编码均拒绝恢复，原数据保持。设备内存或存储不足会提示错误，已创建回滚副本保留。

## 验证状态与跨端验收

用户已于2026-10-14反馈0.2.80真机测试通过，并能够两端同步。以下为开发环境的自动验证范围和可继续执行的边界验收，不代表否定用户实测结果；新版最近任务功能尚无真机验证。

已实现协议样例和模拟 Drive 服务测试：电脑版样例下载→安卓合并→白名单导出、安卓生成独立上传文件→共享协议解码器读取；测试重复恢复、冲突、身份/Drive授权分离、账号切换/取消/过期、403结构化分类、隐私字段过滤、摘要/置顶超限和页面确认流程。

**这不是实际 Windows 程序互通验收。** 本会话尚未获得 Windows 备份源码/实际导出文件、真实 Google 登录环境或已连接手机。Google 真实登录、真实 Drive 授权以及 Android SQLite/进程中断恢复尚未在真机运行验证。仅凭 APK 编译和模拟双向解码不能宣称互通成功。

待实际验收：
1. Windows 用同项目同账号上传一份实际备份；安卓列表应出现该文件，预览新增数量正确，恢复后重复操作新增应为0。
2. 安卓手动上传，Windows 列表能看到 Android 文件，实际 Windows 恢复器读取角色、内容、time、sync_id、origin_device/order、summary/pins 正确。再从 Windows 上传后安卓新增不应重复。
3. 核查两端同轮用户/回复顺序，以及可选设置恢复300秒对应每5分钟问候。
4. 在手机取消登录、拒绝授权、断网、移除授权、换账号和恢复中断时检查提示与本地数据，不输出令牌或完整私人聊天到日志。
