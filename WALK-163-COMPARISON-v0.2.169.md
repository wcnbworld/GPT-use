# v0.2.169 对照 v0.2.163 的走动回归修复

从归档 `artifacts/桌宠软件-v0.2.163-源码.zip` 提取真实源码，与当前版本逐行比较，差异保存在 `/tmp/pet163-compare`。FrameStore、ActionPlayback、DirectionalWalk、WalkPath、ActionRules、ActionCatalog、PetRotation、PetRepository、TouchableWindowRegion、FloatingChatWindow、CloudArchive 与163完全一致（比较记录见 artifacts/v0.2.169-source-comparison.json）；素材加载、动作取帧与帧就绪逻辑也一致。v166新增了始终包住角色的FrameLayout裁剪容器及逐帧裁剪窗口同步；v167新增33ms位置更新；v168新增位移强制重绘和动画刷新去重。不能仅凭代码断定MIUI上的真实卡顿原因。

本次自由形态恢复163的窗口结构：PetView直接作为WindowManager根窗口，自由走动不查询/调整裁剪边界，不经过父容器布局，也不强制额外重绘；同时跳过自由形态每帧新增的可见区域裁剪路径变换，触摸轮廓计算沿用163。保留按时间平移、停止后保存位置和单一动画刷新任务，减少主线程重复工作。

贴边head/half/tab仍使用物理裁剪容器，继续释放邻近图标的透明空白区域。只有自由/停靠状态切换时才更换窗口根节点；触摸手势进行中延后切换，避免中断拖动。转移期间保留已解码图片、动作序号和播放时钟；真正关闭才回收资源。截图遮罩读取实际使用的窗口。自由形态恢复完整逻辑矩形，精确触摸轮廓仍有效，但Android高透明度跨应用触摸保护仍按原系统限制。

同时恢复上一版修改中误删的游戏免打扰复位和角色旋转后的位置保存。

检查：OverlayWindowModeTest验证自由形态不进入裁剪路径、停靠继续裁剪；完整Java测试、Android lint、构建及原签名验证。未连接手机，无法验证MIUI合成器实际表现、停靠转移手势及最终走动流畅度；本版需与163实机对照。
