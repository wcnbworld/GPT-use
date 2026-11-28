# v0.2.149 三分之二屏聊天与外部快捷入口

## 已实现

- FloatingComposeLayout.panel 目标高度从二分之一改为三分之二屏，保持120dp紧凑输入区、键盘可用高度裁剪和主动作小气泡原尺寸。
- 新增 ChatShortcutActivity，可直接打开同一个悬浮聊天窗口。已有悬浮权限时用户显式启动此活动，由可见活动启动原PetService，并在活动退出后等宠物窗口就绪再打开聊天；已有宠物不重新创建。无悬浮权限或系统不允许启动时退回软件内聊天并说明原因。锁屏不展示聊天记录。
- MainActivity静态快捷方式“悬浮聊天”，以及ACTION_CREATE_SHORTCUT兼容入口，便于支持应用快捷方式的桌面/手势工具选择“打开悬浮聊天”。活动只接受固定打开动作，不读取/发送任意Intent文本、文件或手机操作指令。
- 设置 → 看看外面与手势新增“试开悬浮聊天”和“添加聊天快捷方式”。添加只是请求桌面确认，不宣称已绑定任何手势；请求/显示失败给出提示。

## 尚未实现或验证

用户希望屏幕任意位置双指上/下划。普通悬浮窗口只能收到自身区域触摸。Android AccessibilityService.onMotionEvent相关系统源监听会接管事件，使其不再发送给其他应用，不能当作透明、无干扰的全局双指监听。本版没有开启触摸探索、全屏拦截层、全局双指监听，也没有保留此前草拟的宠物单指上划。

全局双指必须由用户所用的系统或第三方手势工具识别，再启动上述快捷入口；该工具是否支持双指全局手势和启动快捷方式尚未确认。快捷入口不等于双指手势已经可用，不能仅凭入口创建就声称完成全局识别。现有双击宠物入口照常可用。

官方参考：
- https://developer.android.com/reference/android/accessibilityservice/AccessibilityService#onMotionEvent(android.view.MotionEvent)
- https://developer.android.com/develop/ui/compose/system/shortcuts/creating-shortcuts

## 检查

布局单元测试覆盖三分之二屏、键盘裁剪、横屏和极小高度；设置模拟验证测试/固定快捷方式按钮的桥接；Android编译/单元测试/lint、APK证书及资源检查。真实MIUI启动器添加图标、外部手势工具绑定、快捷活动到悬浮窗口的端到端启动、FGS限制与原生键盘布局未真机验证。
