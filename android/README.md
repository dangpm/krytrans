# KryTrans cho Android

App nhỏ (Java, không thư viện ngoài), Android 11 trở lên. Dùng chung câu lệnh dịch với bản Mac.

- `Pane` khung dịch dùng chung · `BubbleService` bong bóng nổi · `Ime` đổi câu ngay trong ô · `SheetActivity` menu bôi đen và chia sẻ
- `Tr` câu lệnh dịch: giữ khớp với `Translator.swift`
- Build: đẩy lên nhánh `android`, GitHub Actions build, ký và thử trên máy ảo (`test/drive.py`). Bài thử cần secret `ANDROID_TEST_CODE`, thiếu thì bỏ qua.
