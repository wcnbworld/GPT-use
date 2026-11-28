# v0.2.140 蓝牙耳机唤醒修复

用户实测：长按语音正常，只有蓝牙耳机唤醒不行。源码检查发现原有AudioRecord没有蓝牙路由选择，并且把所有MODE_IN_COMMUNICATION都当作外部占用，可能在自己开启蓝牙通话收音后反而暂停。

## 修改

- 设置 → 语音唤醒增加“唤醒收音”：默认自动，优先可用蓝牙耳机麦克风；可选手机麦克风以保持音乐音质。状态显示实际AudioRecord路由及失败原因，不把蓝牙播放连接当作收音成功。
- Android12/API31及以上使用AudioManager.getAvailableCommunicationDevices/setCommunicationDevice，选输出端口，由系统配对输入；只选择SCO或BLE_HEADSET，排除只有播放能力的A2DP和BLE_SPEAKER。Android10/11使用SCO兼容路径，实际能否接通仍取决于系统与耳机。
- 连接蓝牙时才请求本应用的MODE_IN_COMMUNICATION，实际录音采用VOICE_COMMUNICATION；等待系统选路和AudioRecord真实输入确认，最长约8秒。未取得蓝牙输入不把手机麦克风伪报为耳机。
- 输入切换会重建AudioRecord并清空旧PCM和关键词状态。蓝牙16kHz录音失败时尝试8kHz单声道，线性补点为模型所需16kHz。绑定输入端口失败或连接超时，会明确退回系统/手机麦克风，约60秒后重试；只支持播放的设备使用默认收音。稳定路由每秒确认，实际录音端口约500ms确认，避免每个音频块枚举设备。
- 音频模式判断区分本应用申请的通信模式与外部通话；外部电话/语音占用、系统静音录制、锁屏、相机或语音会话仍暂停。停止/切换/交给系统ASR时停止自身录音并清除自身通信设备请求、释放自身SCO请求和模式。不会强制打开扬声器，不修改耳机配对或其他App的通信设备请求。
- 唤醒成功在释放自己的通信模式之前先通过唤醒校验，避免切换瞬间被误当作外部通话而丢掉唤醒。唤醒交接后恢复原有系统语音识别；已有长按识别代码未改，蓝牙录音释放后交接留约250ms间隔。仍需唤醒后停顿一下，等待系统聆听。
- 增加普通MODIFY_AUDIO_SETTINGS权限，旧系统BLUETOOTH仅声明到API30。不扫描、不配对、不读取蓝牙名称/MAC地址；现代选路用AudioManager，不调用需要附近设备权限的BluetoothAdapter连接接口。环境录音仍完全本地，不落盘、不上传。

蓝牙麦克风需要耳机支持通话音频并在系统蓝牙设置开启。持续蓝牙收音可能使音乐进入通话音质、增加耳机耗电；用户可随时选择手机麦克风或关闭唤醒。系统/OEM及耳机对连续SCO支持不一，不能保证所有设备可用。

## 验证

纯Java测试覆盖SCO/BLE输入筛选、输出播放设备排除、现代API端口方向、稳定路由选择、本应用通信模式与电话模式区分、8kHz补点的幅度/数量/缓冲隔离、唤醒判定与模式释放顺序。UI模拟验证收音选择保存及快照刷新不覆盖草稿。编译、全部单元测试、lint、原证书与APK资产校验见artifacts/v0.2.140-verification.json。

没有真机蓝牙硬件：未真实验证MIUI蓝牙连接、耳机唤醒准确率、SCO/LEAudio实际收音、音质/耗电、断连重连及与系统ASR交接。上述代码和模拟检查不能视为蓝牙实测通过。

官方依据：https://developer.android.com/reference/android/media/AudioManager#setCommunicationDevice(android.media.AudioDeviceInfo)
https://developer.android.com/develop/connectivity/bluetooth/ble-audio/audio-manager
