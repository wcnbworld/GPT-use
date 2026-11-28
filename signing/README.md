# 原签名与构建要求

存在两种源码包：普通源码包只含公开证书和签名配置；用户明确授权的“含原签名”版本备份还包含 `debug.keystore`。包内 `SOURCE-MANIFEST.json` 的 `includedOriginalSigningKey` 标明实际内容。

此版本备份中的 `debug.keystore` 与原工作区 `/workspace/tooling/android-user/debug.keystore` 是同一文件，没有新生成或替换。项目已固定使用本目录文件签名，可在新工作区继续同签名构建。

- alias：`androiddebugkey`
- store password / key password：`android` / `android`
- SHA256：`4e1ca40d111fd295a3edbe9e53bddc26ca1a66b91403ee9dd0c124b8ebab8532`

运行 `python tools/check_original_signing.py` 核对，再按根目录说明构建。

2026-11-27，用户明确授权将原签名私钥上传到其连接的Google Drive，作为当前版本备份。普通打包仍默认排除私钥，只有显式传入 `--include-signing-key` 才纳入原文件。

这份签名文件用于APK升级，与手机运行时模型/语音API Key、Google登录令牌和Android Keystore密钥不同；源码包不含手机运行凭据和个人数据。
