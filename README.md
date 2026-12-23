<img src="site/img/icon-180.png" width="96" alt="Icon KryTrans">

# KryTrans

Nhắn tiếng Việt, người kia đọc tiếng Anh. App nhỏ trên thanh menu của Mac, dịch Anh Việt ngay trong ô chat.

**Trang giới thiệu và tải về:** https://tool.dang.pm/krytrans/

App dịch tiếng Anh cho Mac, hợp với ai hay nhắn tin công việc bằng tiếng Anh trên WeChat.

**English:** KryTrans is a free, open source Vietnamese ↔ English translator for macOS. It lives in the menu bar and translates in place: the message you are typing, any selected text, or a whole WeChat conversation in a side panel. It uses your own Claude API key (or a team code from your manager) and never sends messages for you. The interface is in Vietnamese.

| Phím tắt | Việc |
|---|---|
| `⌥C` | Mở khung chat cạnh WeChat: dịch sẵn tin đang hiện, gõ tiếng Việt, câu tiếng Anh vào ô WeChat |
| `⌥E` | Đổi câu đang gõ sang tiếng Anh, trong mọi app |
| `⌥D` | Dịch chữ đang bôi đen, trong mọi app |

Ngoài ra có sổ từ ôn theo lịch giãn cách, góp ý bằng tiếng Việt để lần sau dịch đúng hơn, và file bộ từ chung cho team. App không bao giờ tự gửi tin.

## Cần có

- macOS 15 trở lên. Bản tải về chạy cho cả Apple Silicon và Intel; bản Intel chưa được thử trên máy thật.
- [API key Claude](https://platform.claude.com), bạn trả tiền trực tiếp cho Anthropic theo lượng dùng. Hoặc mã team (`kt-…`) do người quản lý cấp.

## Cài

1. Tải `.dmg` ở [Releases](https://github.com/dangpm/krytrans/releases), kéo KryTrans vào Applications rồi mở.
2. App chưa được Apple xác minh nên lần đầu máy sẽ chặn. Vào Cài đặt hệ thống > Quyền riêng tư & Bảo mật, bấm "Vẫn mở". Nếu ngại, hãy tự build theo phần dưới.
3. Dán API key hoặc mã team, bật quyền Trợ năng.

## Riêng tư

- Câu cần dịch, vài câu gần đó và quy tắc liên quan được gửi thẳng từ máy bạn tới Anthropic. Dùng mã team thì câu đi qua hub của người quản lý trước; hub chỉ ghi số lượt và số tiền, không lưu nội dung.
- Khi khung chat WeChat đang mở, các tin đang hiện được dịch tự động. Tắt được trong cài đặt.
- API key nằm trong Keychain. Bộ nhớ, góp ý và sổ từ nằm ở `~/Library/Application Support/KryTrans`.
- Dùng API key riêng thì không có máy chủ nào đứng giữa. App không thu thập số liệu.
- Địa chỉ hub nằm ở `Claude.hub` trong `Sources/KryTrans/Claude.swift`. Tự dựng hub khác thì đổi dòng đó.

## Tự build

Chỉ cần Command Line Tools (`xcode-select --install`), không cần Xcode.

```bash
./scripts/make-signing-cert.sh   # một lần: chứng chỉ tự ký, để quyền Trợ năng không mất sau mỗi lần build
./scripts/build.sh --install     # build rồi chép vào ~/Applications
./scripts/build.sh --team        # bản chạy cả hai loại chip, đóng thành .dmg
```

Bộ kiểm gọi API thật, tốn một ít tiền: `QT_DATA_DIR=$(mktemp -d) dist/KryTrans.app/Contents/MacOS/KryTrans --selftest`

`scripts/make-icon.py` vẽ icon (cần numpy và Pillow). Trang giới thiệu nằm trong `site/`.

## Tình trạng

Bản 0.2 đang thử nghiệm. Khung chat đọc WeChat cho Mac qua quyền Trợ năng, nên có thể hỏng khi WeChat đổi giao diện. Gặp lỗi thì [báo ở đây](https://github.com/dangpm/krytrans/issues), nhớ xoá nội dung tin nhắn riêng tư trước khi gửi.

Giấy phép [MIT](LICENSE). Font trong `site/fonts` theo SIL Open Font License. Dự án độc lập, không thuộc Anthropic, WeChat hay OpenAI.
