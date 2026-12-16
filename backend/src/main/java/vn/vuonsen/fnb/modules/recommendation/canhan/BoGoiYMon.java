package vn.vuonsen.fnb.modules.recommendation.canhan;

import vn.vuonsen.fnb.modules.recommendation.canhan.BoGoiYKhongGian.CauHinh;
import vn.vuonsen.fnb.modules.recommendation.canhan.BoGoiYKhongGian.LangGieng;
import vn.vuonsen.fnb.modules.recommendation.canhan.BoGoiYKhongGian.NguoiKhac;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/*
 * Bộ xếp hạng món cho một khách, cùng cách làm với sảnh (BoGoiYKhongGian).
 *
 * 1. Lọc theo nội dung: diemNoiDung(d) = cos(hồ sơ khẩu vị, vector món d).
 *
 * 2. Lọc cộng tác theo người dùng: tìm k khách có hồ sơ khẩu vị giống khách này nhất, rồi
 *      diemCongTac(d) = Σ sim(u, v) · [v đã gọi d]  /  Σ sim(u, v),   v chạy trên k láng giềng
 *    Độ giống của hai khách đo trên vector hồ sơ (cosine hoặc Pearson) hoặc trên tập món đã
 *    gọi (Jaccard), chọn trong application.yml. Bước tìm láng giềng dùng chung với sảnh.
 *
 * 3. Kết hợp: diem = α · diemNoiDung + (1 − α) · diemCongTac. Không tìm được láng giềng nào
 *    thì dùng riêng diemNoiDung.
 *
 * Món khách đã gọi bị loại khỏi danh sách: thực đơn đủ rộng để gợi ý món mới, còn món đã gọi
 * thì khách đã biết. Khác với sảnh, nơi khách đặt lại chỗ cũ là chuyện thường.
 */
public final class BoGoiYMon {

    public record KetQua(Long monId, double diem, double diemNoiDung, double diemCongTac,
                         int soLangGiengDaGoi) {
    }

    private BoGoiYMon() {
    }

    public static List<KetQua> xepHang(double[] hoSo, Set<Long> daGoi,
                                       Map<Long, double[]> vectorMon,
                                       List<NguoiKhac> nguoiKhac,
                                       CauHinh cauHinh,
                                       Map<Long, Long> phoBien) {

        List<LangGieng> langGieng = BoGoiYKhongGian.timLangGieng(hoSo, daGoi, nguoiKhac, cauHinh);
        double tongDoTuongDong = langGieng.stream().mapToDouble(LangGieng::doTuongDong).sum();

        List<KetQua> kq = new ArrayList<>();
        for (Map.Entry<Long, double[]> e : vectorMon.entrySet()) {
            Long monId = e.getKey();
            if (daGoi.contains(monId)) {
                continue;
            }

            double noiDung = DoTuongDong.cosine(hoSo, e.getValue());

            double congTac = 0;
            int soDaGoi = 0;
            for (LangGieng v : langGieng) {
                if (v.daDat().contains(monId)) {
                    congTac += v.doTuongDong();
                    soDaGoi++;
                }
            }
            if (tongDoTuongDong > 0) {
                congTac /= tongDoTuongDong;
            }

            double diem = langGieng.isEmpty()
                    ? noiDung
                    : cauHinh.alpha() * noiDung + (1 - cauHinh.alpha()) * congTac;
            kq.add(new KetQua(monId, diem, noiDung, congTac, soDaGoi));
        }

        kq.sort(Comparator.comparingDouble(KetQua::diem).reversed()
                .thenComparing(k -> -phoBien.getOrDefault(k.monId(), 0L))
                .thenComparing(KetQua::monId));
        return kq;
    }
}
