# 随言 AI 键盘 · Android

一款参考 KeycoBoard 公开交互设计、独立开发的中文安卓输入法。支持普通话听写、风格改写、翻译和选区替换。

**[下载 Android 8.0 及以上安装包（v0.1.2）](https://github.com/mjm257/keycoboard/raw/refs/heads/main/downloads/suiyan-0.1.2.apk)**

1. 在手机上安装 APK，打开「随言 AI 键盘」，点「启用输入法」，按系统提示启用随言。
2. 使用原来的键盘，在「连接设置」填入服务地址、模型名和自己的 API Key，保存。默认配置为 DeepSeek，也可使用兼容 Chat Completions 的 HTTPS 服务。
3. 需要听写时，先点「允许语音输入」授予麦克风权限。在「试写」或其他应用的输入框中切换到随言。
4. 点「听写」后讲话，或先选中文字再点「读取选区」。展开「风格 / 翻译」可以选择日常、正式、精简预设，或调节篇幅、专业度、语气、情绪、表情和结构。
5. 点「生成」预览改写或翻译，点「确认填入」替换选区或在光标处插入。只想输入听写原文时可直接确认。要打拼音或输入密码，可点「切换键盘」返回原输入法。

在「连接设置 → 选择免费模型」可以自动填入地址和模型。选好后填写对应服务商的 Key，再点「保存连接」。同一地址下切换模型可以沿用已保存的 Key。免费服务受账户资格、额度和供应商可用性限制。

- OpenRouter 免费自动选择，或 Gemma 4 31B 免费版。[创建 OpenRouter Key](https://openrouter.ai/keys)
- Groq GPT-OSS 20B。使用 Groq 免费计划时适用账户免费额度。[创建 Groq Key](https://console.groq.com/keys)

**语音和 AI 服务。** 听写依赖手机上支持普通话的 Android 语音识别服务，其联网方式由提供方决定。部分手机只在厂商自带输入法中提供听写，此时可先用常用输入法听写，再选字切换到随言改写。AI 服务由所配置的供应商计费。服务商的模型名如果变更，可以在设置中修改。

**数据。** 点生成时才向指定接口发送当前预览的原文与风格要求。选区和听写结果保存在内存中。密码输入框禁用听写和改写。API Key 由 Android Keystore 中的密钥加密保存，在设置里可以清除。Android 编辑器需要支持标准选区接口才能原地替换文字。

**构建。** 使用 JDK 17、Android SDK Platform 36 和 Build Tools 35。在环境变量 ANDROID_HOME 或本地 local.properties 中设置 SDK 路径，运行 `./gradlew assembleDebug lintDebug`（Windows 使用 `gradlew.bat`）。调试包在 `app/build/outputs/apk/debug/`。发布版采用项目专用签名，更新安装需使用同一签名。

**验证。** 使用 Android 15 模拟器检查发布包安装、输入法启用、选区读取、回填、风格面板和缺少 Key 时的反馈。设备端测试使用模拟响应验证请求格式和返回文字解析。真实模型效果与真机麦克风听写需在接入服务后验证。

连接失败时，可在「连接设置」点「测试已保存的连接」。该功能只发送固定短句。使用 DeepSeek 官方接口时，地址为 https://api.deepseek.com，模型可填 deepseek-flash。
