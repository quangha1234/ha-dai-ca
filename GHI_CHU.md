# Bé Học Tiếng Anh – ghi chú để làm tiếp

## Yêu cầu
App APK cho bé: chữ + giọng nói, hình ảnh kèm tên Anh/Việt (vd banana), câu thoại để bé nói theo, bé hỏi – app nghe và trả lời.

## Đã làm
- app/src/main/assets/index.html: toàn bộ giao diện và dữ liệu (từ vựng, chữ cái, nói theo, đố vui, bé hỏi)
- app/src/main/java/com/behoc/english/MainActivity.java: giọng đọc và nhận dạng giọng nói Android
- .github/workflows/build-apk.yml: GitHub Actions đóng gói APK

- Bản 1.1: giọng nữ mặc định, mục chọn giọng, nút đọc chậm.

- Bản 1.2: nút cập nhật trong app (đọc update.json trên nhánh này). Cần secret BEHOC_KEY để ký. Mỗi lần ra bản mới phải tăng versionCode trong app/build.gradle.

## Lấy APK
1. Đưa toàn bộ thư mục này (gồm cả .github) lên một repo GitHub.
2. Tab Actions > Build APK > chờ chạy xong > tải BeHocTiengAnh-APK (file zip chứa app-debug.apk).

## Chưa làm / cần kiểm tra
- APK chưa được build và chạy thử trên máy thật.
- "Bé hỏi" chỉ trả lời trong dữ liệu có sẵn (không phải AI).
