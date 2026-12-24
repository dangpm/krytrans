"""Lái app thật trên máy ảo: nhập mã, dịch hai chiều, bôi đen, bong bóng, bàn phím, sổ từ. Chụp từng màn."""
import os, re, subprocess, sys, time, xml.etree.ElementTree as ET
os.makedirs("shots", exist_ok=True); P = "pm.dang.krytrans"; bad = []; n = 0
def sh(*a, t=60): return subprocess.run(["adb", "shell", *a], capture_output=True, text=True, timeout=t).stdout
def q(s): return "'" + s.replace("'", "'\\''") + "'"
def shot(name):
    global n; n += 1
    with open(f"shots/{n:02d}-{name}.png", "wb") as f: subprocess.run(["adb", "exec-out", "screencap", "-p"], stdout=f, timeout=60)
def nodes():
    for _ in range(4):
        sh("uiautomator", "dump", "--windows", "/sdcard/u.xml"); x = subprocess.run(["adb", "exec-out", "cat", "/sdcard/u.xml"], capture_output=True).stdout
        try: return list(ET.fromstring(x).iter("node"))
        except ET.ParseError: time.sleep(1)
    return []
def texts(): return [x.get("text") or x.get("content-desc") or "" for x in nodes()]
def find(t, exact=True, cls=None):
    for x in nodes():
        for v in (x.get("text"), x.get("content-desc")):
            if v and (v == t if exact else t in v) and (not cls or x.get("class") == cls): return x
def mid(x): a = list(map(int, re.findall(r"-?\d+", x.get("bounds")))); return (a[0] + a[2]) // 2, (a[1] + a[3]) // 2
def tap(t, exact=True, scroll=0, cls=None):
    for i in range(scroll + 1):
        x = find(t, exact, cls)
        if x is not None: a, b = mid(x); sh("input", "tap", str(a), str(b)); time.sleep(1); return True
        if i < scroll: sh("input", "swipe", "700", "2000", "700", "1200", "300"); time.sleep(.7)
    check(f"thấy '{t}'", False); return False
def wait(f, s=25):
    e = time.time() + s
    while time.time() < e:
        if f(): return True
        time.sleep(1)
    return False
def check(name, ok, info=""):
    print("ĐẠT " if ok else "HỎNG", name, info, flush=True); ok or bad.append(name)
def has(t): return any(t in x for x in texts())
def step(f):
    try: f()
    except Exception as e: check(f.__name__, False, repr(e))
    shot(f.__name__ + "-cuoi")

def nhap_ma():
    sh("am", "start", "-W", "-n", P + "/.MainActivity"); time.sleep(3); shot("chao")
    x = find("Ô nhập mã"); x = x if x is not None else find("Dán mã", False); a, b = mid(x); sh("input", "tap", str(a), str(b)); time.sleep(1)
    sh("input", "text", "kt-sai"); sh("input", "keyevent", "4"); tap("Lưu mã"); check("mã sai bị từ chối", wait(lambda: has("Mã chưa đúng"), 8)); shot("ma-sai")
    a, b = mid(find("Ô nhập mã", False) if find("Ô nhập mã", False) is not None else [y for y in nodes() if y.get("class") == "android.widget.EditText"][0]); sh("input", "tap", str(a), str(b)); sh("input", "keyevent", "123"); sh("input", "keyevent", *["67"] * 12)
    sh("input", "text", os.environ["TEAM_CODE"]); sh("input", "keyevent", "4"); tap("Lưu mã"); check("mã team dùng được", wait(lambda: has("Mã team dùng được"), 20))
def dich():
    tap("Dịch"); time.sleep(1); sh("am", "start", "-W", "-a", "android.intent.action.SEND", "-t", "text/plain", "-n", P + "/.SheetActivity", "--es", "android.intent.extra.TEXT", q("chị ơi hàng về trễ 2 ngày, thứ 6 em gửi nha"))
    check("chia sẻ, Việt sang Anh", wait(lambda: has("Người nhận sẽ hiểu"), 40), str([x for x in texts() if "Friday" in x or "hiểu" in x])); shot("viet-anh")
    tap("Góp ý"); shot("gop-y"); sh("input", "text", "noi%sthan%smat%shon"); sh("input", "keyevent", "4"); tap("Sửa lại"); check("góp ý thành luật", wait(lambda: has("Đã nhớ:") or has("riêng câu này nên"), 45), str([x for x in texts() if "nhớ" in x or "riêng" in x])); shot("sau-gop-y")
    tap("Học từ"); check("từ đáng học", wait(lambda: has("Lưu") or has("không có từ nào"), 30)); shot("tu-dang-hoc")
    if find("Lưu") is not None: tap("Lưu"); check("đã lưu từ", has("Đã lưu"))
    tap("Chép"); time.sleep(2)
def boi_den():
    sh("am", "start", "-W", "-a", "android.intent.action.PROCESS_TEXT", "-t", "text/plain", "-n", P + "/.SheetActivity", "--es", "android.intent.extra.PROCESS_TEXT", q("The supplier fell through, so we might have to push the opening to the 14th."))
    check("bôi đen, Anh sang Việt", wait(lambda: has("Trả lời") or has("Thay vào ô"), 30), str([x for x in texts() if "14" in x])); check("ô sửa được thì có nút thay", has("Thay vào ô")); shot("anh-viet"); sh("input", "keyevent", "4")
    r = sh("cmd", "package", "query-activities", "--brief", "-a", "android.intent.action.PROCESS_TEXT", "-t", "text/plain"); check("có trong menu bôi đen", P in r)
def bong_bong():
    sh("appops", "set", P, "SYSTEM_ALERT_WINDOW", "allow"); sh("pm", "grant", P, "android.permission.POST_NOTIFICATIONS"); sh("am", "start", "-W", "-n", P + "/.MainActivity"); time.sleep(1); tap("Cài đặt"); shot("cai-dat"); tap("Bật bong bóng", scroll=2); time.sleep(2)
    check("dịch vụ bong bóng chạy", "BubbleService" in sh("dumpsys", "activity", "services", P))
    # chép một tin tiếng Anh ở app khác rồi chạm bong bóng
    sh("am", "start", "-W", "-a", "android.intent.action.SENDTO", "-d", "sms:5550100", "--es", "sms_body", q("Can we move the meeting to Tuesday morning?")); time.sleep(5); shot("tin-nhan")
    x = next((y for y in nodes() if y.get("class") == "android.widget.EditText" and "Tuesday" in (y.get("text") or "")), None); check("mở được app nhắn tin", x is not None)
    if x is not None: a, b = mid(x); sh("input", "tap", str(a), str(b)); time.sleep(1); sh("input", "keycombination", "113", "29"); time.sleep(.5); sh("input", "keycombination", "113", "31"); time.sleep(1); sh("input", "keyevent", "4"); time.sleep(1)
    shot("co-bong-bong"); tap("Dịch câu vừa chép"); check("bong bóng tự dịch câu vừa chép", wait(lambda: has("Trả lời"), 30), str([x for x in texts() if "thứ" in x.lower()])); shot("bong-bong-mo")
    tap("Trả lời"); check("bấm Trả lời thì bàn phím hiện", wait(lambda: "mInputShown=true" in sh("dumpsys", "input_method"), 6)); shot("tra-loi")
    sh("input", "text", "sang%sthu%sba%sem%sban,%schieu%sduoc%skhong%sanh"); time.sleep(1); tap("Dịch", cls="android.widget.Button"); check("trả lời không dấu vẫn sang Anh", wait(lambda: has("Người nhận sẽ hiểu:"), 35), str([x for x in texts() if "afternoon" in x])); shot("tra-loi-xong")
    tap("Đóng"); check("đóng rồi bong bóng hiện lại", wait(lambda: has("Dịch câu vừa chép"), 5))
def co_hinh(d):
    """Phím chỉ có hình thì giữa phím phải có nét vẽ, không được trơn một màu."""
    import struct
    raw = subprocess.run(["adb", "exec-out", "screencap"], capture_output=True).stdout; w, h = struct.unpack("<II", raw[:8]); px = raw[len(raw) - w * h * 4:]
    x, y = mid(find(d)); r = w // 30; got = [px[(j * w + i) * 4:(j * w + i) * 4 + 3] for j in range(y - r, y + r) for i in range(x - r, x + r)]
    bg = max(set(got), key=got.count); return sum(1 for c in got if max(abs(c[k] - bg[k]) for k in range(3)) > 60) > len(got) * .03
def ban_phim():
    I = P + "/.Ime"; sh("ime", "enable", I); check("bàn phím bật được", I in sh("ime", "list", "-s"))
    def box(): return next((y.get("text") or "" for y in nodes() if y.get("class") == "android.widget.EditText"), "")
    def go(s):
        pos = {}
        for y in nodes():
            d = (y.get("content-desc") or "").lower()
            d = {"dấu phẩy": ",", "dấu chấm": "."}.get(d, d)
            if len(d) == 1 or d in ("dấu cách", "xoá"): pos[d] = mid(y)
        pos[" "] = pos["dấu cách"]; pos["<"] = pos["xoá"]
        sh(";".join("input tap %d %d" % pos[c] for c in s), t=120); time.sleep(1)
    def mo(body=""):
        sh("am", "force-stop", "com.google.android.apps.messaging"); a = ["am", "start", "-W", "-a", "android.intent.action.SENDTO", "-d", "sms:5550100"] + (["--es", "sms_body", q(body)] if body else []); sh(*a); time.sleep(5)
        a, b = mid(next(y for y in nodes() if y.get("class") == "android.widget.EditText")); sh("input", "tap", str(a), str(b)); time.sleep(2)
    sh("ime", "set", I); time.sleep(1)
    # copy tin tiếng Anh, rồi mở ô chat: bàn phím phải tự hiện tiếng Việt
    mo("Are you free to join a quick call this afternoon?"); sh("input", "keycombination", "113", "29"); time.sleep(.5); sh("input", "keycombination", "113", "31")
    check("copy là bàn phím tự đọc tin", wait(lambda: has("Tin vừa copy:"), 25), str([x for x in texts() if "chiều" in x])); check("bàn phím mở thì bong bóng ẩn", find("Dịch câu vừa chép") is None); shot("ban-phim-doc-tin")
    sh("input", "keyevent", "67"); time.sleep(1); check("ô đã trống", "free" not in box(), box())
    for d in ("Chữ hoa", "Xoá", "Đổi bàn phím khác", "Xuống dòng hoặc gửi"): check("phím có hình: " + d, co_hinh(d))
    go("chieefu nay em banaj"); check("gõ Telex", box() == "chiều nay em bận", box()); go("<n roofi"); check("xoá lùi rồi gõ tiếp", box() == "chiều nay em bận rồi", box()); go(",mai ddwowcj khoong anh  "); check("gõ cả câu", box().startswith("chiều nay em bận rồi,mai được không anh."), box()); shot("ban-phim-go")
    tap("Dịch sang Anh"); check("câu trong ô đổi sang Anh", wait(lambda: "tomorrow" in box().lower(), 30), box()); wait(lambda: has("Người nhận sẽ hiểu"), 20); shot("ban-phim-xong")
    old = box(); check("dịch xong hiện các giọng", has("Lịch sự") and has("Ngắn gọn")); tap("Lịch sự"); check("đổi giọng", wait(lambda: box() not in ("", old), 30), box()); wait(lambda: has("Người nhận sẽ hiểu"), 20); shot("ban-phim-giong")
    tap("Hoàn tác"); check("hoàn tác", wait(lambda: "bận" in box(), 5), box())
    go("15"); check("hàng số trên trang chữ", box().rstrip().endswith("15"), box()); tap("Số và ký hiệu"); shot("ban-phim-so"); tap("Biểu tượng"); shot("ban-phim-bieu-tuong"); tap("Số và ký hiệu"); tap("Chữ cái")
    tap("Đang gõ tiếng Việt"); go(" text"); check("chế độ tiếng Anh", box().endswith("text") , box()); tap("Đang gõ tiếng Anh")
    b0 = box(); go(" ko "); check("gõ tắt", box().rstrip().endswith("text không"), box()); go("<"); check("xoá để lấy lại chữ tắt", box().endswith("text ko"), box()); go(" 50k "); check("50k không bị đổi", box().rstrip().endswith("50k"), box())
    tap("Chữ hoa"); go("a"); go(" b"); check("Shift chỉ hoa một chữ", box().endswith("A b"), box())
    mo("Could you double check the invoice before lunch?"); sh("input", "keycombination", "113", "29"); time.sleep(.5); sh("input", "keycombination", "113", "31"); wait(lambda: has("Tin vừa copy:"), 25); sh("input", "keyevent", "67"); time.sleep(1)
    tap("Đã copy"); check("lịch sử copy", len([x for x in texts() if x.startswith(("Could you double", "Are you free"))]) >= 2, str(texts()[-14:])); tap("Ghim"); check("ghim được", has("Bỏ ghim")); shot("ban-phim-copy"); tap("Are you free", False); check("dán từ lịch sử", "Are you free" in box(), box()); sh("input", "keycombination", "113", "29"); sh("input", "keyevent", "67"); time.sleep(1)
    tap("Học từ"); shot("ban-phim-hoc"); tap("invoice"); check("tra từ trên bàn phím", wait(lambda: find("Lưu") is not None, 25), str([x for x in texts() if "đơn" in x])); tap("Lưu"); check("lưu từ trên bàn phím", find("Đã lưu") is not None); shot("ban-phim-luu-tu"); tap("Bàn phím")
    go("tooi ddeens rooif"); tap("Câu mẫu"); tap("Lưu câu trong ô"); check("lưu câu mẫu", has("tôi đến rồi")); shot("ban-phim-cau-mau"); tap("Bàn phím"); sh("input", "keycombination", "113", "29"); sh("input", "keyevent", "67"); time.sleep(1)
    tap("Câu mẫu"); tap("Tiếng Anh"); check("câu mẫu tự dịch", wait(lambda: has("Đã dịch và lưu"), 30)); tap("Tiếng Anh"); check("đưa câu mẫu vào ô", wait(lambda: "here" in box().lower() or "arrived" in box().lower(), 6), box())
    sh("cmd", "uimode", "night", "yes"); time.sleep(3); mo("chào chị"); shot("ban-phim-toi"); sh("input", "keyevent", "4"); check("đóng bàn phím thì bong bóng hiện", wait(lambda: find("Dịch câu vừa chép") is not None, 6)); sh("cmd", "uimode", "night", "no"); time.sleep(2)
    for k in ("yes", "no", "yes", "no"):   # bàn phím được dựng lại, hàng cuối vẫn phải đủ
        sh("cmd", "uimode", "night", k); time.sleep(2); mo("x"); check("đủ hàng phím cuối, nền " + ("tối" if k == "yes" else "sáng"), find("Dấu cách") is not None and find("Đổi bàn phím khác") is not None); sh("input", "keyevent", "4"); time.sleep(1)
    # ô mật khẩu: không có nút dịch
    sh("am", "start", "-W", "-n", P + "/.MainActivity"); time.sleep(2); tap("Cài đặt"); a, b = mid(find("Ô nhập mã") if find("Ô nhập mã") is not None else next(y for y in nodes() if y.get("class") == "android.widget.EditText")); sh("input", "tap", str(a), str(b)); time.sleep(2); check("ô mật khẩu không có nút dịch", find("Dịch sang Anh") is None and find("Đọc tin") is None and find("Dấu cách") is not None); shot("ban-phim-mat-khau"); sh("input", "keyevent", "4")
def so_tu():
    sh("am", "start", "-W", "-n", P + "/.MainActivity"); time.sleep(1); tap("Học từ"); shot("so-tu"); tap("Xem nghĩa"); shot("nghia"); tap("Nhớ"); check("bong bóng không che app", not has("Dịch câu vừa chép")); check("ôn xong một từ", wait(lambda: has("ôn xong") or has("Xem nghĩa"), 5))
def toi_va_chu_to():
    sh("cmd", "uimode", "night", "yes"); sh("settings", "put", "system", "font_scale", "1.3"); time.sleep(2); sh("am", "start", "-W", "-n", P + "/.MainActivity"); time.sleep(2); tap("Cài đặt"); shot("toi-cai-dat"); tap("Dịch"); shot("toi-dich")
    sh("svc", "wifi", "disable"); sh("svc", "data", "disable"); time.sleep(3); sh("am", "start", "-W", "-a", "android.intent.action.SEND", "-t", "text/plain", "-n", P + "/.SheetActivity", "--es", "android.intent.extra.TEXT", q("chào chị")); check("mất mạng thì báo", wait(lambda: has("Không kết nối được mạng"), 25))

if not os.environ.get("TEAM_CODE"): print("BỎ QUA: chưa có secret ANDROID_TEST_CODE (mã team để thử)"); sys.exit(0)
print(subprocess.run(["adb", "install", sys.argv[1]], capture_output=True, text=True).stdout); sh("logcat", "-c")
# Máy ảo mới bật hay báo app hệ thống treo, hộp đó che mất màn cần thử. Treo của chính KryTrans được kiểm riêng ở cuối.
sh("settings", "put", "global", "hide_error_dialogs", "1"); time.sleep(15); sh("input", "keyevent", "3"); time.sleep(3)
step(nhap_ma)
if bad: print("DỪNG: chưa nhập được mã, thử tiếp vô nghĩa"); sys.exit(1)
for f in (dich, boi_den, bong_bong, ban_phim, so_tu, toi_va_chu_to): step(f)
crash = sh("logcat", "-d", "-b", "crash"); check("không văng app", P not in crash, crash[-2500:] if P in crash else "")
anr = sh("logcat", "-d", "-s", "ActivityManager:E"); check("KryTrans không bị treo", f"ANR in {P}" not in anr)
print("KẾT QUẢ:", "TẤT CẢ ĐẠT" if not bad else f"{len(bad)} HỎNG: {bad}"); sys.exit(bool(bad))
