Project: Emotion Recognition App (Preschool)

This repository contains a minimal, runnable Android app skeleton that:
- Uses CameraX to preview the camera feed.
- Uses ML Kit Face Detection to detect multiple faces and track them.
- Uses a TensorFlow Lite model (placed in app/src/main/assets/models/) to classify facial emotions.
- Draws face boxes + labels on an overlay.
- Stores events and snapshot images under the app internal files directory (files/emotion_history/).

Files added/modified (high-level)
- app/src/main/assets/models/model_unquant.tflite  (your model)
- app/src/main/assets/models/labels.txt             (your labels)
- app/src/main/java/com/example/ai3/TFLiteClassifier.java
- app/src/main/java/com/example/ai3/ProcessFrameAnalyzer.java
- app/src/main/java/com/example/ai3/FaceOverlayView.java
- app/src/main/java/com/example/ai3/HistoryManager.java
- app/src/main/java/com/example/ai3/MainActivity.java (updated to use CameraX + analyzer)
- app/src/main/res/layout/activity_main.xml         (PreviewView + overlay + controls)
- app/src/main/AndroidManifest.xml                 (CAMERA permission)
- app/build.gradle.kts                              (added TFLite/CameraX/ML Kit deps)

Build & Run (on your machine)
1) Open the project in Android Studio.
   - This is recommended so Android Studio can download Gradle dependencies and sync.
2) Alternatively, from cmd.exe (project root: E:\Mobile 202526 class\AI3):

   cd "E:\Mobile 202526 class\AI3"
   gradlew.bat assembleDebug
   gradlew.bat installDebug

   Note: `installDebug` requires a connected device or running emulator.

What to check after install
- When the app launches, a Toast "Model loaded" should briefly appear if the model was loaded successfully.
- Tap the Start button to begin camera + detection. The Status text will change to "Status: running".
- The app will draw boxes around detected faces and show the predicted emotion label + confidence.
- If a face is detected with a negative emotion (sad, fear, disgust, angry) in successive frames (configured threshold = 5), the app will:
  - Save a snapshot PNG in the files/emotion_history/ folder within the app's internal storage.
  - Append a row to files/emotion_history/events.csv with timestamp, faceId, label, confidence, and image file name.
  - Show a Toast alert with the face ID and emotion.

Where events are stored (for debugging)
- In Android Studio: Device File Explorer → Data → data → com.example.ai3 → files → emotion_history
- You will find saved PNG snapshots and events.csv

Model & labels
- Model file path used by the app: `app/src/main/assets/models/model_unquant.tflite`
- Labels file path used by the app: `app/src/main/assets/models/labels.txt`
- If your files have different names, update the `MainActivity` TFLiteClassifier constructor call with the proper names.
- `labels.txt` must be plain text, one label per line, in the same order as your model's output.

Privacy & deployment notes
- This app stores images locally by default. Do NOT enable remote upload unless you have explicit parental consent.
- Consider encrypting saved images and CSV files when deploying in a production setting.
- Inform parents and obtain consent before recording.

Next improvements I can implement for you (pick any):
- Continuous/background recording with scheduled snapshots (e.g., every N minutes) and motion-triggered capture.
- Mapping tracked face IDs to a roster (teacher-provided student list) via an enrollment flow.
- A report/export feature that summarizes emotions over time per student (CSV/PDF).
- UI polish: show a timeline graph, thumbnails, or export to shareable report.

Status of automated checks I ran here
- I ran a project error check on the modified files and the tool reported: `No errors found` for the modified Java/Kotlin/XML files.
- I attempted to run `gradlew assembleDebug` inside the environment but the session could not create a terminal window; please run the Gradle build locally or open the project in Android Studio and run.

If you want me to continue
- Tell me which next feature you'd like (background capture, roster mapping, report generation, UI polish, or encryption), or
- Ask me to implement an automatic periodic snapshot + motion detection workflow now.


