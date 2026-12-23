package pm.dang.krytrans;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class TelexTest {
    @Test public void tuThat() {
        String[] p = ("xin=xin chaof=chào chij=chị ow=ơ oiw=ơi owi=ơi nghir=nghỉ tieengs=tiếng tiengse=tiếng tieesng=tiếng Vieetj=Việt vietej=việt VIEETJ=VIỆT dduwowngf=đường dduongwf=đường duongdwf=đường "
            + "dduowngf=đường ddi=đi DDi=Đi Ddi=Đi thuowr=thuở thuowng=thương thuongw=thương nguwowif=người nguoiwf=người muaw=mưa muwa=mưa mua=mua muas=múa quaanf=quần quas=quá quys=quý quyeenr=quyển "
            + "quoocs=quốc hoaf=hòa hoafn=hoàn hoawcj=hoặc hoaawcj=hoaawcj gif=gì giaf=già giuwax=giữa gieengs=giếng ginf=gìn gieets=giết khuyur=khuỷu khuya=khuya nghieeng=nghiêng ngoaof=ngoào "
            + "huowu=hươu huouw=hươu ruowuj=rượu huuw=hưu nhw=như tw=tư w=ư ww=w cas=cá cass=cas aa=â aaa=aa oo=ô ooo=oo xooong=xoong ddd=dd dd=đ cafs=cá casz=ca tuaanf=tuần tuana=tuân "
            + "ddoo=đô ddoongf=đồng hoas=hóa ddown=đơn hoas=hóa trar=trả tieenf=tiền laf=là ddeens=đến ddeenf=đền khoong=không ddwowcj=được dduwocwj=được dduocwj=được nhes=nhé nhieeuf=nhiều chuyeenr=chuyển "
            + "yeeu=yêu uoongs=uống ows=ớ aws=ắ cuwar=cửa hangf=hàng text=text we=we hello=hello window=window windows=windows friday=friday banana=banana class=class street=street").split(" ");
        List<String> bad = new ArrayList<>();
        for (String x : p) { String[] a = x.split("="); String g = Telex.convert(a[0]); if (!g.equals(a[1])) bad.add(a[0] + " ra " + g + ", cần " + a[1]); }
        assertTrue(bad.toString(), bad.isEmpty());
    }
    /** Mọi âm tiết hợp lệ: gõ theo keys() phải ra lại đúng chữ đó. */
    @Test public void moiAmTiet() {
        List<String> bad = new ArrayList<>(); int n = 0;
        for (String i : " b c ch d đ g gh gi h k kh l m n ng ngh nh p ph qu r s t th tr v x".split(" ", -1)) for (String r : Telex.RHYME) {
            if (i.equals("qu") && "uoôơ".indexOf(r.charAt(0)) >= 0 && r.length() > 1 && "uoôơaăâeêy".indexOf(r.charAt(1)) >= 0 || i.equals("qu") && r.startsWith("u") || i.equals("gi") && r.startsWith("i") || i.equals("g") && r.startsWith("i") || r.startsWith("oo")) continue;
            for (int t = 0; t < 6; t++) { if (!Telex.ok(i + r, t)) continue; String s = Telex.spell(i + r, t, null), g = Telex.convert(Telex.keys(s)); n++; if (!s.equals(g)) bad.add(s + "/" + Telex.keys(s) + "/" + g); }
        }
        assertTrue(n > 10000); assertTrue(bad.size() + " sai: " + bad.subList(0, Math.min(40, bad.size())), bad.isEmpty());
    }
    @Test public void xoaLui() { String s = Telex.convert("tieengs"); s = s.substring(0, s.length() - 1); assertEquals("tiến", s); assertEquals("tiếp", Telex.convert(Telex.keys("tiế") + "p")); assertEquals("tiến", Telex.convert(Telex.keys(s))); }
}
