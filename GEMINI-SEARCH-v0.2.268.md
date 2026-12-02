# Gemini 联网搜索 · v0.2.268

versionName `0.2.268-gemini-search`，versionCode 270。

设置 → 聊天与记忆 → 联网搜索：选择「Google · Gemini（复用已有Key）」，开启允许联网并保存。先在日常沟通或一起看接口保存 Google 官方接口的 Gemini 模型和 Key。Google预设默认模型按用户要求改为 `gemini-4-hydrogen`；不覆盖已保存的模型。搜索复用当前 Google 配置中的模型，不额外填写 Tavily Key。若两个入口都配置 Google，聊天优先使用本次对话选中的 Google 接口，自动追踪优先使用日常接口，其次一起看接口。

搜索使用 Google 原生 `models/{model}:generateContent` 和 `googleSearch` 工具，以 `x-goog-api-key` 认证；聊天仍使用既有 OpenAI 兼容接口。固定官方 HTTPS 主机，拒绝模型ID内的路径、查询参数和凭证，跳过非标准端口配置。只发送已经过现有隐私检查的公开查询及日期，不附带聊天历史、长期记忆或截图。

沿用原有明确搜索／自动判断／优先联网模式、自动事件追踪、资源限额、重试和失败保护；不重置已保存的服务商及开关。Google 搜索的模型调用次数和 usageMetadata 用量接入现有自动任务统计。没有搜索查询记录、有效来源，或返回被拦截／截断时不视为搜索成功，不使用模型知识冒充联网结果。

保留最多5个有效且去重的网页来源。Gemini 总结标记为综合总结，仅传一次，不标成单个网页的原文。忽略 thought 内容。Google 返回的搜索建议在禁止脚本、禁止表单、无同源权限的独立 iframe 内显示，不传给后续模型或自动记忆整理。

## 检查

- 新增 GeminiSearchTest：原生请求格式、固定地址及密钥作用域、模型ID校验、来源去重、总结标记、思考文本隔离、无搜索依据／拦截／截断失败、错误信息处理、用量转换。
- 扩充 tests/web_search_smoke.py：Google选项保存、不要求Tavily Key、状态显示、搜索建议沙箱及清理；保留既有搜索UI检查。
- 构建、Java测试、lint及版本／原证书／源码资源一致性检查见 artifacts 下本次日志和版本校验报告。

未使用真实Google API Key，没有在线调用及安卓实机验证。Google模型的搜索权限与计费按账号实际支持情况执行。

官方协议依据：[Google Search Grounding](https://aistudio.google.com/docs/google-search)、[GenerateContent](https://aistudio.google.com/api-reference/generate-content/generate-content)、[GroundingMetadata](https://aistudio.google.com/api-reference/generate-content)。

## Gemini 输出截断

Google原生搜索与兼容聊天均使用最低通用思考档 `low`（原生 `LOW`），并将包含隐藏思考的输出总额度至少设为8192。原来聊天1024、一起看160等额度不足以覆盖Gemini默认高档思考。2.5 Flash-Lite 可明确关闭时发送 `none`／`thinkingBudget:0`，额度至少4096；不将新版Gemini宣传为关闭推理。不重置用户保存的模型，维持短回复的人设与画面评价规则，不自动续写或重试截断输出。

修改了截断提示，去掉必须换非推理模型的误导表述。Java模拟传输分别覆盖流式和非流式最终发送的Google参数、非Google接口不受影响，以及2.5 Flash-Lite关闭思考参数。依据：[Google兼容接口思考控制](https://aistudio.google.com/docs/openai#thinking)。
