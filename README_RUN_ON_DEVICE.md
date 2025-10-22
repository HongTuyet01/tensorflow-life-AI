README — Chạy ứng dụng AI3 trên thiết bị Android thật
=====================================================

Mục đích
--------
Tệp này hướng dẫn chi tiết (bằng tiếng Việt) các bước để build, cài và chạy ứng dụng `AI3` trên thiết bị Android thật từ workspace hiện tại (Windows + PowerShell).

Yêu cầu trước khi bắt đầu
-------------------------
- Windows với Android SDK đã cài (SDK path được lưu trong `local.properties`, ví dụ: `C:\Users\tuyet.nth\AppData\Local\Android\Sdk`).
- Android Studio (khuyến nghị) hoặc ít nhất `platform-tools` (adb) và `gradlew` wrapper trong project.
- USB debugging đã bật trên điện thoại (Settings -> Developer options -> USB debugging).
- Cáp USB hoạt động, hoặc Wi‑Fi ADB thiết lập.
- (Tùy chọn) JDK tương thích cho build: dùng JBR của Android Studio (OpenJDK 21) hoặc JDK 17. Nếu hệ thống đang dùng JDK rất mới (ví dụ Java 25) có thể gây lỗi với Kotlin/Gradle tooling.

Tổng quan các bước
------------------
1) Chuẩn bị môi trường (PATH / JAVA_HOME) — PowerShell
2) Build APK (Gradle wrapper)
3) Chọn thiết bị đích nếu có nhiều thiết bị
4) Cài APK lên thiết bị
5) Mở app, cấp quyền runtime (Camera, Microphone)
6) Quan sát logcat để debug
7) Test chức năng: preview, chụp, lưu, kiểm tra file
8) Các lệnh tiện ích: uninstall, clear data, adb over Wi‑Fi

Mọi lệnh dưới đây dùng PowerShell (Windows). Nếu bạn dùng cmd.exe, thay `.
` với cách gọi thích hợp (ví dụ `gradlew.bat` vẫn chạy), và dùng dấu ngoặc kép cho đường dẫn có khoảng trắng.

Các lệnh chạy (theo thứ tự) — copy & paste
-----------------------------------------
Dưới đây là danh sách các lệnh PowerShell theo thứ tự bạn có thể copy → paste để build, cài và chạy app trên thiết bị thật. Thay `<SERIAL>` và `<filename>` theo máy bạn.

1) Vào thư mục project

```powershell
cd 'E:\Mobile 202526 class\AI3'
```

2) (Tùy) Thêm adb tạm cho session (nếu chưa trong PATH)

```powershell
$env:Path = 'C:\Users\tuyet.nth\AppData\Local\Android\Sdk\platform-tools;' + $env:Path
adb version
```

3) (Tùy) Nếu cần đổi JDK cho session (nếu gặp lỗi Java)

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:Path = "$env:JAVA_HOME\bin;" + ($env:Path -split ';' | Where-Object { $_ -and ($_ -notmatch 'Common Files\\Oracle\\Java\\javapath') } -join ';')
java -version
```

4) Dừng Gradle daemon (an toàn)

```powershell
.\gradlew.bat --stop
```

5) Build debug APK

```powershell
.\gradlew.bat assembleDebug
```

6) Kiểm tra thiết bị và (nếu cần) đặt serial

```powershell
adb devices
# nếu có nhiều device, chọn 1 serial, ví dụ:
$env:ANDROID_SERIAL = '10HBCG03NF001XS'
```

7) Cài APK lên thiết bị

```powershell
# nếu cấu hình serial bằng biến môi trường hoặc chỉ 1 device
adb install -r 'app\build\outputs\apk\debug\app-debug.apk'
# hoặc chỉ định serial:
adb -s <SERIAL> install -r 'app\build\outputs\apk\debug\app-debug.apk'
```

8) Cấp permission (debug convenience)

```powershell
adb shell pm grant com.example.ai3 android.permission.CAMERA
adb shell pm grant com.example.ai3 android.permission.RECORD_AUDIO
```

9) Mở app

```powershell
adb shell am start -n com.example.ai3/.MainActivity
# hoặc fallback:
adb shell monkey -p com.example.ai3 -c android.intent.category.LAUNCHER 1
```

10) Tail logcat (mở 1 cửa sổ khác để theo dõi realtime)

```powershell
adb logcat | Select-String com.example.ai3
```

11) Kiểm tra và kéo ảnh đã lưu (ví dụ)

```powershell
adb shell ls -l /sdcard/Android/data/com.example.ai3/files
adb pull /sdcard/Android/data/com.example.ai3/files/<filename> .
```

Chi tiết từng bước (copy & paste)
----------------------------------

Bước 0 — Mở terminal và vào thư mục project

```powershell
cd 'E:\Mobile 202526 class\AI3'
```

Bước 1 — (Tùy chọn) Thêm `platform-tools` tạm cho session hiện tại (để dùng `adb` trực tiếp)

```powershell
$env:Path = 'C:\Users\tuyet.nth\AppData\Local\Android\Sdk\platform-tools;' + $env:Path
adb version
```

Nếu `adb` chưa có trong PATH bạn có thể gọi bằng đường dẫn đầy đủ:

```powershell
& 'C:\Users\tuyet.nth\AppData\Local\Android\Sdk\platform-tools\adb.exe' devices
```

Bước 2 — (Nếu cần) Đặt tạm `JAVA_HOME` cho session (tránh dùng JDK quá mới như Java 25)

- Khuyến nghị: dùng JBR của Android Studio hoặc JDK 17. Ví dụ dùng JBR (nếu Android Studio cài ở đường dẫn mặc định):

```powershell
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:Path = "$env:JAVA_HOME\bin;" + ($env:Path -split ';' | Where-Object { $_ -and ($_ -notmatch 'Common Files\\Oracle\\Java\\javapath') } -join ';')
java -version
```

Kết quả mong đợi: `java -version` báo OpenJDK 21.x (JBR) hoặc 17.x nếu bạn dùng JDK 17.

Bước 3 — Dừng daemon Gradle cũ (an toàn)

```powershell
.\gradlew.bat --stop
```

Bước 4 — Build APK debug

```powershell
.\gradlew.bat assembleDebug
```

- APK sau khi build thành công nằm ở: `app\build\outputs\apk\debug\app-debug.apk`.
- Nếu gặp lỗi liên quan Java/Kotlin (vd: `IllegalArgumentException: 25`), đảm bảo bạn đang dùng JBR/JDK 17 rồi dừng daemon (`--stop`) và build lại.

Bước 5 — Kiểm tra thiết bị kết nối và chọn thiết bị đích

```powershell
adb devices
```

- Nếu chỉ 1 thiết bị, bạn có thể dùng `adb` trực tiếp.
- Nếu có nhiều thiết bị/emulator, lấy `serial` (ví dụ `10HBCG03NF001XS`) và dùng `-s <serial>` hoặc đặt biến môi trường:

```powershell
$env:ANDROID_SERIAL = '10HBCG03NF001XS'
```

Bước 6 — Cài APK lên thiết bị

- Cài đơn giản (nếu chỉ 1 thiết bị):

```powershell
adb install -r 'app\build\outputs\apk\debug\app-debug.apk'
```

- Hoặc chỉ định thiết bị cụ thể:

```powershell
adb -s 10HBCG03NF001XS install -r 'app\build\outputs\apk\debug\app-debug.apk'
```

Bước 7 — Mở app trên thiết bị

```powershell
adb shell monkey -p com.example.ai3 -c android.intent.category.LAUNCHER 1
# Hoặc (nếu biết Activity chính):
adb shell am start -n com.example.ai3/.MainActivity
```

Bước 8 — Cấp permission runtime (debugging)

```powershell
adb shell pm grant com.example.ai3 android.permission.CAMERA
adb shell pm grant com.example.ai3 android.permission.RECORD_AUDIO
```

Ghi chú: app debug thường có thể grant permission qua adb; nếu dialog xuất hiện, cũng có thể chấp nhận trực tiếp trên điện thoại.

Bước 9 — Theo dõi logcat để debug (mở 1 terminal khác để log chạy liên tục)

```powershell
# Lọc theo package name (PowerShell)
adb logcat | Select-String com.example.ai3

# Hoặc lọc theo tag (nếu code log dùng tag MainActivity)
adb logcat | Select-String MainActivity
```

Trong log, chú ý: "Model loaded", "Model not found", lỗi camera, hoặc `FATAL EXCEPTION` (nếu crash).

Bước 10 — Thử chức năng: preview camera, chụp, lưu

- Trên điện thoại:
  1. Mở app.
  2. Cho phép quyền Camera/Microphone khi được hỏi (hoặc đã grant qua adb ở Bước 8).
  3. Quan sát preview camera (PreviewView) có hiển thị không.
  4. Nhấn nút "Chụp" để lưu ảnh.
  5. Quan sát UI (tvSavedFile / tvSavedCount / tvDebug) hoặc logcat để biết file đã lưu.

Bước 11 — Tìm và kéo file ảnh đã lưu về PC

- Nếu app lưu vào external app folder (thường): `/sdcard/Android/data/com.example.ai3/files`:

```powershell
adb shell ls -l /sdcard/Android/data/com.example.ai3/files
adb pull /sdcard/Android/data/com.example.ai3/files/<filename> .
```

- Nếu app lưu vào internal app data (debuggable), dùng `run-as`:

```powershell
adb shell run-as com.example.ai3 ls -l /data/data/com.example.ai3/files
adb exec-out run-as com.example.ai3 cat /data/data/com.example.ai3/files/<filename> > <filename>
```

Bước 12 — Gỡ, xóa data, cài lại (nếu cần)

```powershell
adb uninstall com.example.ai3
adb shell pm clear com.example.ai3
adb install -r 'app\build\outputs\apk\debug\app-debug.apk'
```

Bước 13 — ADB over Wi‑Fi (tùy chọn)

```powershell
# Cắm USB 1 lần để thiết lập, sau đó
adb tcpip 5555
adb connect 192.168.1.45:5555   # thay bằng IP của điện thoại
adb devices
```

Các lỗi phổ biến & cách khắc phục nhanh
---------------------------------------
- "adb: more than one device/emulator": dùng `adb -s <serial>` hoặc set `$env:ANDROID_SERIAL`.
- "attribute android:cardUseCompatPadding not found": đã sửa layout và thêm dependency `androidx.cardview:cardview:1.0.0` trong `app/build.gradle.kts`.
- Gradle build fail liên quan Java (ví dụ `IllegalArgumentException: 25`): đặt `JAVA_HOME` sang JBR của Android Studio hoặc JDK 17, dừng daemon (`.\gradlew.bat --stop`) và build lại.
- Model not found: project này có `app/src/main/assets/models/model_unquant.tflite` và `labels.txt` — nếu app vẫn báo lỗi, kiểm tra logcat và nội dung APK (pull APK và unzip để kiểm tra `assets/models/`).

Ghi chú về `gradle.properties`
------------------------------
Trong dự án đã thêm dòng sau để cho phép native access (giúp tránh cảnh báo khi dùng JDK mới):

```
org.gradle.jvmargs=-Xmx2048m -Dfile.encoding=UTF-8 --enable-native-access=ALL-UNNAMED
```

Nếu bạn muốn dùng cấu hình JVM này hay không, bạn có thể để nguyên (an toàn cho build ở hầu hết hệ thống) hoặc xóa tùy ý.

Nơi cần xem trong repository
----------------------------
- `app/src/main/AndroidManifest.xml` — kiểm tra `package` / `activities` (nếu bạn cần tên Activity chính xác để `am start`).
- `app/src/main/assets/models` — chứa `model_unquant.tflite` và `labels.txt`.
- `app/build.gradle.kts` — dependency, đã thêm `androidx.cardview:cardview:1.0.0` nếu cần.

Cần hỗ trợ thêm?
-----------------
- Muốn tôi tạo 1 file script PowerShell tự động hóa (build → install → run → logcat filter)? Tôi có thể tạo `scripts/install_and_run.ps1` và thêm hướng dẫn chạy. 
- Nếu bạn gặp lỗi cụ thể khi test (preview đen, crash, model not found), paste logcat phần lỗi (FATAL EXCEPTION / stacktrace) vào đây và tôi sẽ phân tích chi tiết.

Chúc bạn chạy thành công — báo lại kết quả (ví dụ: "preview OK", "chụp và lưu OK", hoặc dán log nếu lỗi) để tôi giúp tiếp nếu cần.

Script tự động (tùy chọn)
------------------------
Dự án có kèm một script PowerShell tiện lợi để tự động hóa các bước build → install → grant permissions → launch → tail logcat.
- File: `scripts/install_and_run.ps1`

Cách chạy (PowerShell)

1) Mở PowerShell và vào thư mục project (hoặc chạy từ project root):

```powershell
cd 'E:\Mobile 202526 class\AI3'
```

2) Nếu PowerShell chặn script, cho phép tạm thời trong session này:

```powershell
Set-ExecutionPolicy -Scope Process -ExecutionPolicy Bypass
```

3) Chạy script (ví dụ):

```powershell
# Sử dụng device mặc định (hoặc đã đặt $env:ANDROID_SERIAL)
.\scripts\install_and_run.ps1

# Chỉ định device theo serial
.\scripts\install_and_run.ps1 -Serial 10HBCG03NF001XS

# Buộc script tạm dùng Android Studio JBR (giúp tránh lỗi do JDK quá mới)
.\scripts\install_and_run.ps1 -UseJbr

# Kết hợp
.\scripts\install_and_run.ps1 -Serial 10HBCG03NF001XS -UseJbr
```

Tham số
- `-Serial <serial>`: chỉ định thiết bị mục tiêu (tương đương `adb -s <serial>`).
- `-UseJbr`: tạm đặt `JAVA_HOME` cho session sang Android Studio JBR trước khi build (khuyến nghị nếu bạn gặp lỗi Java/Kotlin).

Ghi chú quan trọng
- Script cố gắng đọc `sdk.dir` từ `local.properties` để tìm `adb`. Nếu không tìm được, cần có `adb` trong `PATH` hoặc bạn có thể truyền đường dẫn đầy đủ.
- Script thay đổi môi trường chỉ trong session PowerShell hiện tại, không ghi vào hệ thống.
- Nếu package name của app không phải `com.example.ai3`, chỉnh biến `$package` trong script hoặc sửa lại package trong README khi chạy `am start`.
- Nếu gặp lỗi build, bạn vẫn nên chạy thủ công `.\gradlew.bat assembleDebug --stacktrace --info` để lấy log chi tiết.


Đường dẫn (absolute và relative từ project root)
README_RUN_ON_DEVICE.md
Absolute: E:\Mobile 202526 class\AI3\README_RUN_ON_DEVICE.md
Relative: ./README_RUN_ON_DEVICE.md
install_and_run.ps1
Absolute: E:\Mobile 202526 class\AI3\scripts\install_and_run.ps1
Relative: ./scripts/install_and_run.ps1



chạy ứng dụng = lệnh : .\scripts\install_and_run.ps1 -Serial 10HBCG03NF001XS -UseJbr