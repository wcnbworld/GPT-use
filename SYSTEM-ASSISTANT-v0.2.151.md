# v0.2.151 默认助理设置入口修正

用户截图显示“未确认桌宠为默认助理”。v0.2.150错误地以RoleManager.createRequestRoleIntent(ROLE_ASSISTANT)作为首选设置入口；Android roles.xml 的 ASSISTANT 是 requestable=false，即使isRoleAvailable为真也不能据此推定可通过此请求更改默认助理。它可能立即返回RESULT_CANCELED；单凭截图无法排除未选择/取消等其他原因，但入口用法应修正。

修复：SystemAssistant.request始终使用公开的Settings.ACTION_VOICE_INPUT_SETTINGS，供用户在系统内选择；启动失败仍回退ACTION_MANAGE_DEFAULT_APPS_SETTINGS。设置按钮更名“选择系统默认助理”，新增可单独打开的“默认应用设置”备用按钮。返回时只重新读取真实选择状态，不将设置页正常返回的RESULT_CANCELED当作授权失败并反复Toast。

ASSIST与VOICE_ASSIST活动声明、锁屏阻止、三分之二屏聊天与快捷方式沿用上版，不自动改变默认助理、不写Secure设置、不新增全屏监听/麦克风/读屏。仍需用户在系统列表选择桌宠软件，再设置MIUI指纹轻拍两下→语音助手。

验证：Android编译/单元测试/lint，模拟界面按钮与取消后仍未选中状态，APK原签名和助理入口声明。MIUI真实设置跳转、列表是否出现桌宠、实际指纹动作是否跟随系统默认助理仍未验证。

官方依据：https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/res/xml/roles.xml （ASSISTANT requestable=false）；https://android.googlesource.com/platform/packages/modules/Permission/+/refs/heads/main/PermissionController/src/com/android/permissioncontroller/role/ui/behavior/AssistantRoleUiBehavior.java （管理入口为VOICE_INPUT_SETTINGS）。
