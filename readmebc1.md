# Báo cáo chi tiết dự án: Ứng dụng nhận diện cảm xúc (Mobile AI3)

Phiên bản: 1.0  
Ngày: 23/10/2025

Mục tiêu: mô tả chi tiết cách ứng dụng hoạt động, mô hình sử dụng, tiền xử lý dữ liệu, các màn hình UI chính, các nhãn (labels), quy trình huấn luyện và cách tạo file TFLite để deploy trên Android.

## Mục lục
- Tóm tắt nhanh
- Kiến trúc & luồng chạy chi tiết
- Mô hình (kiến trúc, I/O, labels)
- Giao diện chính (screens) và luồng tương tác
- Tiền xử lý dữ liệu (preprocessing) & augmentation
- Huấn luyện: pipeline, tip và hyperparameters
- Chuyển đổi sang TFLite (chi tiết các bước)
- Tích hợp vào Android (những điểm cần chú ý)
- Cấu trúc file & đường dẫn quan trọng
- Hướng dẫn từng bước để chạy lại (reproduce)
- Kết luận & đề xuất

## 1) Tóm tắt nhanh
Ứng dụng đọc khung hình từ camera, phát hiện khuôn mặt, crop khuôn mặt và đưa vào một TFLite classifier để nhận diện 7 trạng thái cảm xúc. Kết quả được hiển thị ở overlay trên camera và ghi nhận vào lịch sử khi điều kiện cảnh báo thoả.

## 2) Kiến trúc & luồng chạy chi tiết
Luồng chính (frame-by-frame):
1. Camera preview (MainActivity / StudentCaptureActivity) phát khung hình.
2. ProcessFrameAnalyzer nhận bitmap từ preview và gọi Face Detector (ML Kit hoặc MediaPipe).
3. Với mỗi face detected: crop vùng mặt, chuẩn hoá kích thước (224x224), normalize.
4. Gọi `TFLiteClassifier` để chạy inference trên ảnh đã chuẩn hoá.
5. Hiển thị nhãn & xác suất lên `FaceOverlayView`.
6. Lưu sự kiện (ảnh snapshot + metadata) vào `HistoryManager` nếu logic cảnh báo (ví dụ đếm liên tiếp cảm xúc tiêu cực >= threshold).

Các thành phần chính trong codebase:
- `MainActivity`, `StudentsActivity`, `StudentCaptureActivity`: giao diện, điều khiển camera, danh sách học viên.
- `ProcessFrameAnalyzer`: pipeline xử lý khung hình, điều phối detector + classifier.
- `TFLiteClassifier.java`: wrapper do app dùng để tải model TFLite, chuẩn bị ByteBuffer input, post-process output, trả về top K labels.
- `HistoryManager.java`: lưu snapshot (ảnh) và CSV chứa sự kiện (timestamp, label, confidence, path).

## 3) Mô hình
Chi tiết mô hình có sẵn trong repo:
- Đường dẫn: `app/src/main/assets/models/model_unquant.tflite`  
- Input: shape = [1, 224, 224, 3], dtype = float32  
- Output: shape = [1, 7], dtype = float32  
- Labels (theo `labels.txt` trong assets):
  1. surprise
  2. sad
  3. neutral
  4. happy
  5. fear
  6. disgust
  7. angry

Thông tin vận hành:
- Mô hình hiện là float32 (không quantized). Thích hợp chạy trên Android nhưng có thể tối ưu bằng quantization để giảm kích thước và tăng tốc inference.

## 4) Giao diện chính (screens)
- MainActivity: màn hình chính, điều khiển bắt đầu/tạm dừng camera, menu tới danh sách học viên.
- StudentsActivity: hiển thị danh sách học viên/labels đã ghi nhận, truy cập lịch sử.
- StudentCaptureActivity / Camera screen: hiển thị preview camera, overlay kết quả nhận diện cảm xúc theo từng khuôn mặt.
- History / EmotionHistory screen: danh sách các snapshot được lưu kèm nhãn, time-stamp và nút xem chi tiết.

## 5) Tiền xử lý dữ liệu (preprocessing)
Pipeline preprocessing (đã triển khai trong notebook `archive/tienxulydl.ipynb`):
1. Face detection: ưu tiên MediaPipe; fallback MTCNN nếu MediaPipe không khả dụng. Nếu không phát hiện face, fallback center-crop.
2. Crop face theo bounding box trả về từ detector.
3. Resize crop → 224x224 (INTER_LINEAR).
4. Convert BGR->RGB (nếu dùng OpenCV), và chuyển dtype sang float32.
5. Normalize: cho MobileNetV2 thường dùng scale từ [0,1] → [-1,1] (img = (img - 0.5) * 2.0).
6. (Training) Augmentations: random horizontal flip, random brightness, random contrast, small random rotation (sử dụng tensorflow_addons nếu có), random zoom/crop.

Lưu ý: nếu bạn muốn dùng đầy đủ preprocessing giống app runtime, thực hiện crop bằng MediaPipe trong pipeline trước khi convert sang tf.data; cái này giúp khớp domain giữa train và inference.

## 6) Huấn luyện: pipeline & mẹo
- Dữ liệu: tổ chức thư mục theo chuẩn:
  - archive/train/{class}/*.jpg
  - archive/val/{class}/*.jpg
  - archive/test/{class}/*.jpg

- Notebook `archive/tienxulydl.ipynb` đã bổ sung:
  - hàm build_df_from_folders(base_dir) để tạo DataFrame gồm (split, class, path).
  - tf.data pipeline: đọc path -> decode -> resize -> augment -> batch -> prefetch.

- Kiến nghị huấn luyện:
  1. Transfer-learning: dùng MobileNetV2 (weights='imagenet', include_top=False) hoặc EfficientNet-Lite nếu cần hiệu năng tốt hơn.
  2. Thêm Head: GlobalAveragePooling2D -> Dropout(0.2-0.4) -> Dense(num_classes, softmax).
  3. Quy trình: train head vài epoch (base frozen), sau đó unfreeze n lớp cuối cùng và fine-tune với lr nhỏ (1e-5..1e-4).
  4. Batch size: 16-32 (tùy GPU/CPU). Epochs: 10-50 (dùng EarlyStopping).
  5. Class imbalance: compute_class_weight hoặc oversample minority classes. Theo dõi recall cho từng lớp.
  6. Callbacks: ModelCheckpoint (save best), EarlyStopping (patience 5-8), ReduceLROnPlateau.

## 7) Chuyển đổi sang TFLite (chi tiết)
Quy trình tổng quát để tạo file `.tflite` deployable:
1. Sau khi đã train và lưu Keras model (`best_model.h5`) hoặc `saved_model/`:
  - saved_model: model.save('saved_model')
2. Dynamic-range quantization (đơn giản, an toàn):
  - converter = tf.lite.TFLiteConverter.from_saved_model('saved_model')
  - converter.optimizations = [tf.lite.Optimize.DEFAULT]
  - tflite_model = converter.convert()
  - viết `model_dynamic.tflite`
  - Lưu ý: vẫn sử dụng float inputs/outputs nhưng weights được quantize, giảm kích thước.
3. Full-int (post-training quantization to int8): cần representative dataset:
  - converter.representative_dataset = representative_gen  # generator trả batches float32 với scale chính xác [-1,1]
  - converter.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS_INT8]
  - converter.inference_input_type = tf.uint8  # hoặc tf.int8
  - converter.inference_output_type = tf.uint8
  - tflite_quant = converter.convert()
  - Ghi `model_fullint.tflite`.
  - Lưu ý: khi dùng int8, bạn phải biết scale/zero-point và điều chỉnh pre/post-processing trong Android (TFLiteClassifier).

4. Kiểm thử mô hình TFLite:
  - Trước khi đưa vào app, chạy một script Python sử dụng `tf.lite.Interpreter` để real-run inference và xác nhận I/O shapes, dtype và accuracy trên một vài sample.

## 8) Tích hợp vào Android (những điểm cần chú ý)
- `TFLiteClassifier` hiện tại trong repo chuẩn bị input float32 với shape [1,224,224,3] và có normalization phù hợp (MobileNet preprocess => [-1,1]).
- Nếu dùng model_dynamic.tflite (dynamic quant): hầu hết các code float32 vẫn hoạt động.
- Nếu dùng model_fullint.tflite (int8): cần thay đổi cách prepare input (cast to uint8/int8) và áp dụng quantization parameters (scale, zero_point) nếu TFLite Interpreter không tự map.
- Kiểm thử trên thiết bị: copy file tflite vào `app/src/main/assets/models/` hoặc load từ external storage và chạy trên emulator/device thật để đo latency.

## 9) Cấu trúc file & đường dẫn quan trọng
- App assets model: `app/src/main/assets/models/model_unquant.tflite`
- Labels: `app/src/main/assets/models/labels.txt` (7 labels)
- Notebook: `archive/tienxulydl.ipynb`
- Image data (expected): `archive/train`, `archive/val`, `archive/test`

## 10) Hướng dẫn từng bước (reproduce) — tóm tắt lệnh
1) Chuẩn bị môi trường Python (tốt nhất dùng venv):
  - python -m venv .venv
  - source .venv/Scripts/activate  # trên bash của Windows
  - pip install -U pip
  - pip install tensorflow opencv-python mediapipe mtcnn pandas scikit-learn matplotlib tensorflow-addons

2) Chạy notebook: mở `archive/tienxulydl.ipynb` và chạy các cell theo thứ tự:
  - Cell Setup: cài import, seed
  - Cell: liệt kê dữ liệu -> đảm bảo `df` được build
  - Cell: preprocessing utilities (detect_and_crop_face)
  - Cell: tf.data builder -> tạo `train_ds`, `val_ds`
  - Cell: model builder -> train head → save best_model.h5
  - Cell: export -> convert sang `model_dynamic.tflite` (và `model_fullint.tflite` nếu representative dataset có sẵn)

3) Kiểm tra TFLite bằng script Python: xác nhận input/output shapes và chạy inference trên vài ảnh mẫu.

## 11) Gợi ý tối ưu & bước tiếp theo
- Nếu mục tiêu accuracy >= 60% chưa đạt: thử tăng augmentation, balance dữ liệu, thử backbone EfficientNet-Lite hoặc tăng kích thước ảnh nếu dataset có độ phân giải đủ.
- Đo latency & memory trên thiết bị thật; cân nhắc dùng GPU delegate hoặc NNAPI nếu cần tốc độ.
- Lưu models versioned (ví dụ models/model_v1_dynamic.tflite) và thêm README nhỏ hướng dẫn đổi model trong app.

## 12) Phụ lục — Labels

- surprise
- sad
- neutral
- happy
- fear
- disgust
- angry

Nếu bạn muốn, tôi có thể:

- Thêm kết quả training (biểu đồ, bảng metrics) vào file này khi bạn có kết quả.
- Tạo bản tiếng Anh.
- Commit `readmebc1.md` vào git với commit message hợp lý.

## Phần mở rộng: bước triển khai chi tiết (tiền xử lý → huấn luyện → UI → hoàn thiện ứng dụng)
Phần này cung cấp hướng dẫn hành động, lệnh và ví dụ mã để thực thi các bước chính.

### A. Tiền xử lý — tạo dữ liệu sạch (clean dataset)
1) Chuẩn hoá cấu trúc thư mục:
   - `archive/train/{label}/*.jpg`
   - `archive/val/{label}/*.jpg`
   - `archive/test/{label}/*.jpg`

2) Loại bỏ file hỏng / không phải ảnh (script nhanh):
```python
from PIL import Image
import os
bad = []
for root,_,files in os.walk('archive'):
    for f in files:
        if f.lower().endswith(('.jpg','.jpeg','.png')):
            p = os.path.join(root,f)
            try:
                Image.open(p).verify()
            except Exception:
                bad.append(p)
                os.remove(p)
print('Removed bad images:', len(bad))
```

3) Crop mặt và lưu bộ ảnh chuẩn hoá (recommend):
   - Chạy detector (MediaPipe/MTCNN) trên toàn dataset và lưu crop vào `archive_cropped/{split}/{label}/`.
   - Nếu không detect được face, ghi log để xử lý thủ công.

4) Loại trùng lặp: dùng perceptual hashing (package `imagehash`) để phát hiện gần trùng lặp và loại bớt.

5) Kiểm tra phân phối lớp: nếu một số lớp quá ít ảnh, cân nhắc thu thập thêm hoặc dùng augmentation/oversampling.

6) Nếu có metadata `student_id`, làm split phân lớp theo `student_id` (không leak giữa train/val).

### B. Xây tf.data pipeline reproducible
1) Viết `preprocess(path)` trả về tensor float32 shape (224,224,3) và normalized theo MobileNetV2:
```python
def preprocess_image(path):
    img = tf.io.read_file(path)
    img = tf.image.decode_jpeg(img, channels=3)
    img = tf.image.resize(img, [224,224])
    img = tf.image.convert_image_dtype(img, tf.float32)
    img = (img - 0.5) * 2.0
    return img
```

2) Dataset builder:
```python
ds = tf.data.Dataset.from_tensor_slices((paths, labels))
ds = ds.shuffle(buffer_size=len(paths))
ds = ds.map(lambda p,l: (preprocess_image(p), l), num_parallel_calls=AUTOTUNE)
ds = ds.batch(batch_size).prefetch(AUTOTUNE)
```

### C. Huấn luyện model — từ sạch tới deploy
1) Quick sanity run:
```python
model, base = build_mobilenetv2_head(NUM_CLASSES)
model.compile('adam', loss='sparse_categorical_crossentropy', metrics=['accuracy'])
model.fit(train_ds.take(200), epochs=2)
```

2) Full training pipeline:
   - Train head: epochs=10-20, lr=1e-3.
   - Fine-tune: unfreeze last N layers, lr=1e-5, epochs=10.
   - Callbacks: ModelCheckpoint('best_model.h5'), EarlyStopping(patience=6), ReduceLROnPlateau.

3) Evaluate on `val_ds`, lưu confusion matrix và classification report.

4) Lưu artifacts: `best_model.h5`, `saved_model/` (tf.saved_model), `model_dynamic.tflite`, `model_fullint.tflite`.

### D. Tạo file TFLite (chi tiết thao tác)
1) Save Keras -> SavedModel:
```python
model.save('saved_model', include_optimizer=False)
```
2) Dynamic quant:
```python
converter = tf.lite.TFLiteConverter.from_saved_model('saved_model')
converter.optimizations = [tf.lite.Optimize.DEFAULT]
tflite_model = converter.convert()
open('model_dynamic.tflite','wb').write(tflite_model)
```
3) Full-int (int8) với representative dataset:
```python
def representative_gen():
    for p in sample_paths:
        img = preprocess_image(p)
        img = tf.expand_dims(img,0)
        yield [img]

converter = tf.lite.TFLiteConverter.from_saved_model('saved_model')
converter.optimizations = [tf.lite.Optimize.DEFAULT]
converter.representative_dataset = representative_gen
converter.target_spec.supported_ops = [tf.lite.OpsSet.TFLITE_BUILTINS_INT8]
converter.inference_input_type = tf.uint8
converter.inference_output_type = tf.uint8
tflite_quant = converter.convert()
open('model_fullint.tflite','wb').write(tflite_quant)
```

4) Test with `tf.lite.Interpreter` locally to ensure inference correctness.

### E. Thiết kế giao diện (chi tiết chức năng)
- Camera Screen:
  - Preview (CameraX)
  - Overlay vẽ bounding box, label, confidence
  - Controls: Start/Stop, Switch camera, Capture
- Students List:
  - Hiển thị danh sách, filter theo label, xem history
- History Screen:
  - Bảng event (timestamp, label, confidence), xem chi tiết và export CSV/ZIP
- Settings:
  - Threshold alert, chọn model, enable/disable augment fallback

### F. Luồng runtime production-ready
1) Load model trên background thread; warm-up inference.
2) Throttle detector (ví dụ 1 detect/3 frame). Detector trả bounding box.
3) Classifier inference cho mỗi crop; lưu rolling window kết quả cho mỗi face-id.
4) Nếu threshold trigger → save snapshot + CSV + notify UI.

### G. Chức năng nâng cao để hoàn thiện
- Multi-face tracking & per-face rolling statistics
- Face-to-student matching (improve StudentsRepository với embeddings)
- Export / Share, background service, logging & crash reporting

### H. Kiểm thử & CI
- Unit tests cho preprocessing (Python). Instrumentation tests cho Android UI behaviors.
- Thêm simple CI job (Github Actions) để lint/format và chạy smoke tests cho notebook (optional).

---
Tôi đã thêm phần hướng dẫn chi tiết trên `readmebc1.md`. Bạn muốn tôi tiếp tục với bước nào: commit các thay đổi này vào git, tạo branch & PR, hay chạy 1 experiment training thử trên máy/Colab và cập nhật báo cáo với kết quả?
