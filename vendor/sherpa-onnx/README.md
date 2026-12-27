# Sherpa Android 绑定

本目录的 jar 是 [k2-fsa/sherpa-onnx 官方 Android CI](https://github.com/k2-fsa/sherpa-onnx/actions/runs/51964494581)
提交 372085d359e260744843084ba9f5849a62ff96cb 的 AAR 中未修改的 classes.jar（Apache 2.0，见 LICENSE）。
CI 产物 17946724182 内的 AAR 和正式版同名，但 JNI 依赖的是 ONNX Runtime 1.32.0。
不能用 JitPack 同名标签替代。构建 APP 只用这个 jar，不依赖会过期的 CI 下载地址。

- AAR SHA-256 为 5f52167e965994ce6f2ee5e1c5c252e116b6d77b8d5295c0b7033507c5d11211
- classes.jar SHA-256 为 a8207b5c6633c70aff5ba0cc075c58b39ffb75bdbcc97a94ec64cb2fd3417a70

发布新引擎时，用同一 AAR 执行 `.\scripts\package-native-engine-packs.ps1 -SherpaAar <文件路径>`。
只提取 arm64 的 libsherpa-onnx-jni.so。升级时同时更新 jar、校验值和资源清单中的版本。
