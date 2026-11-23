# third_party

`maven/com/k2fsa/sherpa/onnx/sherpa-onnx-static-link/2.0.1/` is the official k2-fsa sherpa-onnx release **v2.0.1**
(`sherpa-onnx-static-link-onnxruntime-2.0.1.aar`, Apache-2.0), unmodified, wrapped as a local Maven artifact because the
official artifact is not on Maven Central (P14 part B). Source: https://github.com/k2-fsa/sherpa-onnx/releases/tag/v2.0.1

SHA-256 `07e042d97f3a6bd5b7fe74d4eef0513dc01a714b16c15a903250095aba43a575`. `:core:voice` fails the build if the file differs
(task `verifySherpaAar`). It carries its own ONNX Runtime: this is the ONLY ONNX Runtime in the app (docs/architecture.md).
To upgrade: download the new AAR, check the hash, replace both files, update the hash in `core/voice/build.gradle.kts`.
