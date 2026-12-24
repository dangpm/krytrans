# KryTrans cho Android

App nhỏ (Java, không thư viện ngoài), Android 11 trở lên. Dùng chung câu lệnh dịch với bản Mac.

- `Pane` khung dịch dùng chung · `BubbleService` bong bóng nổi · `Ime` bàn phím đầy đủ (đọc tin vừa copy, đổi câu trong ô, giọng, câu mẫu, lịch sử copy, gõ tắt, lưu từ) · `Keys` mặt phím · `Telex` bộ gõ · `SheetActivity` menu bôi đen và chia sẻ
- `Tr` câu lệnh dịch: giữ khớp với `Translator.swift`
- Build: đẩy lên nhánh `android`, GitHub Actions build, ký và thử trên máy ảo (`test/drive.py`). Bài thử cần secret `ANDROID_TEST_CODE`, thiếu thì bỏ qua.
