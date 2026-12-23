// Minh hoạ ở đầu trang: gõ tiếng Việt, bấm ⌥E, câu đổi thành tiếng Anh. Không gọi mạng. Tắt JS thì vẫn thấy câu kết quả.
(() => {
  const line = document.getElementById('line'), note = document.getElementById('note'), keys = [document.getElementById('k1'), document.getElementById('k2')];
  if (matchMedia('(prefers-reduced-motion: reduce)').matches) return;
  const talks = [
    ['Được, 2 giờ mình có mặt. Bạn gửi mình mã vận đơn nhé?', "Sure, I'll be there at 2. Could you send me the tracking number?"],
    ['để em hỏi bên nhà hàng rồi báo lại chị chiều nay nha', 'Let me check with the restaurant and get back to you this afternoon.'],
    ['chị ơi cái bảng hiệu chưa xong, cho em thêm 2 ngày nữa nha, thứ 6 em gửi', "Hey, the sign isn't finished yet. Can I have 2 more days? I'll send it on Friday."],
  ];
  let seen = false;
  new IntersectionObserver(e => { seen = e[0].isIntersecting; }).observe(document.getElementById('demo'));
  const wait = ms => new Promise(r => setTimeout(r, ms));
  const ready = async () => { while (!seen || document.hidden) await wait(400); };
  (async () => {
    await wait(2600);
    for (let i = 1; ; i = (i + 1) % talks.length) {
      await ready();
      const [vi, en] = talks[i];
      line.lang = 'vi'; line.className = 'vn type'; line.textContent = ''; note.textContent = 'Gõ tiếng Việt như thường ngày.';
      for (const c of vi) { line.textContent += c; await wait(34); }
      note.textContent = 'Bấm Option + E.'; await wait(700);
      keys.forEach(k => k.classList.add('down')); await wait(260); keys.forEach(k => k.classList.remove('down'));
      await wait(420);
      line.lang = 'en'; line.className = ''; line.textContent = en; note.textContent = 'Câu đã đổi. Đọc lại rồi tự bấm gửi.';
      await wait(4200);
    }
  })();
})();
