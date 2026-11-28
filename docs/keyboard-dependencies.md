# 日常键盘依赖

- Rime 本地拼音采用 [librime](https://github.com/ximeiorg/librime/tree/1141816890b0d675dc1223f79cb0bd328d7b3fdd) 的 Android 版本。原生依赖版本跟随上游子模块，CMake 构建布局参考 [CyIME 048cc73](https://github.com/Cyletix/CyIME/tree/048cc73b2054feed439e49a539cea65e7bbe5fad)。Android NDK 为 29.0.14206865，CMake 为 3.22.1。
- 拼音词典为 [朙月拼音](https://github.com/rime/rime-luna-pinyin/tree/84685a7e7793e43278ca29368977b79d74d37a03)，词频来自 [八股文](https://github.com/rime/rime-essay/tree/d95eeae056df429ecf993038c325a216f0b28c5b)。两者仓库均附 LGPLv3 文本。
- 手写使用 [ochwpro](https://www.modelscope.cn/models/bikeand/ochwpro) 的原版权重和字符索引，使用 [ONNX Runtime](https://mvnrepository.com/artifact/com.microsoft.onnxruntime/onnxruntime-android/1.23.2) 在本机推理。预处理参考 CyIME 的 `HandwritingInference.kt`。原版模型与字符索引 SHA-256 分别为 `eb04d62a314c7d7bac4e34d6ce0c24137474d30ff94b929115a621385420ce13` 与 `171cf2ac23731428ac9dd28f64be82dece5f66a0ca3d674ffb3b567b51532176`。

源码中的 `app/src/main/cpp/rime_bridge.cc` 是 Android 调用层。发布包只包含 ARM64 和 x86_64 原生库。普通拼音和手写在手机上离线处理；点底部麦克风时调用 Android 识别服务。点 AI 改写里的「生成」才将原文发送到已配置服务商。

重建原生库时，从上面的 CyIME 提交获取 `app/src/main/jni`，仅初始化其 `librime`（递归）和 `snappy` 子模块。建立一个构建目录，放入 `tools/rime/CMakeLists.txt` 与 `app/src/main/cpp/rime_bridge.cc`，并把 CyIME 对应的 `cmake`、`librime`、`snappy` 目录链接到旁边。将 Boost 1.89.0 的 CMake 源码解压为 `boost` 目录，归档的 SHA-256 是 `67acec02d0d118b5de9eb441f5fb707b3a1cdd884be00ca24b9a73c995511f74`。用 NDK 的 `build/cmake/android.toolchain.cmake` 分别配置 `-DANDROID_ABI=arm64-v8a`、`-DANDROID_ABI=x86_64`，同时指定 `-DANDROID_PLATFORM=android-26 -DCMAKE_BUILD_TYPE=Release`。构建 `suiyan_rime` 目标，用 NDK 的 `llvm-strip --strip-unneeded` 处理产物，放入 `app/src/main/jniLibs/<ABI>/`。
