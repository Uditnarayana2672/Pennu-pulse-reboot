# Rule model file (`pp-rule-model 1`), P13 part I

A stand-in "model file" so the local-model path (load, 20-sentence self-test and speed check, understand on the phone, fall back) can be
tried on a phone before a trained model and its runtime library exist (Phase 0 answer b). It is read by `RuleModelRuntime` in
`:core:ailocal`; it answers Laya's decision questions (LLD 21 §5.3) with fixed rules. It is not a product feature.

Plain text, UTF-8, one key per line after the header:

```
pp-rule-model 1
id rules-0.1
delay_ms 0
```

| Key | Meaning |
|---|---|
| `id` | Model id shown in the trace ("local model · rules-0.1") and in Settings → Internal testing. Required. |
| `delay_ms` | Extra time per pass. Use about `1500` to see MARGINAL from the speed check, `2500` to see the 2 s limit and the fallback. |

To try it (debug or internal build): copy `rule-model-sample.txt` to the phone, Settings → Internal testing → Load model from file.
The local model is used only when the gate allows `slm_logging` (a pack, a plan or a tester grant). Any other file is refused with
`runtime_not_included` until a real runtime (LiteRT or ONNX Runtime) is approved and added behind `ModelRuntime`.
