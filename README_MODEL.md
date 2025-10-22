Place your trained model and labels in the Android app assets folder so the app can load them at runtime.

Recommended paths inside this repo:

app/src/main/assets/models/model_unquant.tflite
app/src/main/assets/models/labels.txt

Notes:
- `model_unquant.tflite` is the TFLite model file produced after conversion from your training pipeline.
- `labels.txt` should be a plain text file with one label per line, in the same order as the model's output nodes.

If you want me to copy your existing files into this folder, tell me and I'll move them automatically (I already detected `converted_tflite (1)/model_unquant.tflite` and `labels.txt` in the repo root).
