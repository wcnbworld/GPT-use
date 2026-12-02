# Google Gemini 接口 · v0.2.267

版本号 0.2.267-google-api，versionCode 269。

## 使用入口

- 设置 → 聊天与记忆 → 日常沟通接口 → 服务商选择「Google · Gemini」。
- 设置 → 画面与语音 → 一起看接口 → 服务商选择「Google · Gemini」。

自动填入 `https://generativelanguage.googleapis.com/v1beta/openai/chat/completions`，默认模型 `gemini-flash-latest`，启用图片输入。填写 Google AI Studio 的 Gemini API Key 并分别保存；可以手动填写账号可用的其他 Gemini 模型。此入口接入既有聊天和画面理解，不增加视频生成或上传完整视频功能。

沿用已有 OpenAI 兼容协议、流式回复、人设和记忆上下文。日常沟通和一起看保持各自的配置与加密密钥存储；切换服务商清空未保存的密钥输入，不将其他主机的密钥发送到 Google。曾以自定义地址保存的 Google 官方主机配置可直接识别，无需迁移数据。没有重置原有配置。

Google 使用默认思考行为，不发送 DeepSeek/豆包专用参数。一起看仍按照现有取图流程发送画面图片。

## 验证

新增 Java 用例覆盖官方地址规范化、严格主机识别、密钥作用域隔离、文本及图片请求兼容性。`tests/google_provider_smoke.py` 使用模拟安卓桥验证两个入口、地址和模型填入、图片开关、密钥清空、分别保存、自定义模型和仿冒域名识别。

打包检查记录于 artifacts/android-build.log、artifacts/google-provider-tests.log 与版本校验报告。没有真实 Gemini API Key，没有进行在线接口调用或安卓实机验证。安装包使用原有签名，可覆盖安装。

官方依据：[OpenAI 兼容接口](https://aistudio.google.com/docs/openai)、[模型命名及 latest 别名](https://aistudio.google.com/docs/models)。
