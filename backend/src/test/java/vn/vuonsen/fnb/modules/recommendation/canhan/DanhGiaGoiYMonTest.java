package vn.vuonsen.fnb.modules.recommendation.canhan;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import vn.vuonsen.fnb.config.props.GoiYCaNhanProperties;
import vn.vuonsen.fnb.modules.recommendation.canhan.BoGoiYKhongGian.CauHinh;
import vn.vuonsen.fnb.modules.recommendation.canhan.BoGoiYKhongGian.DoDo;
import vn.vuonsen.fnb.modules.recommendation.canhan.BoGoiYKhongGian.NguoiKhac;
import vn.vuonsen.fnb.modules.recommendation.canhan.SoThichGoiY.TamGia;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

/*
 * Đánh giá ngoại tuyến gợi ý món, cùng phương pháp với DanhGiaGoiYKhongGianTest.
 *
 * Giữ lại đơn cuối (leave-last-out, Herlocker và cộng sự, 2004):
 *   - Mỗi khách có từ 2 đến 5 đơn, mỗi đơn 3 đến 5 món. Giấu đơn cuối, dựng hồ sơ từ các đơn trước.
 *   - Món đã gọi ở các đơn trước không được gợi ý lại, nên "đáp án" là những món ở đơn cuối mà
 *     khách chưa gọi bao giờ. Khách có đơn cuối toàn món cũ thì không tính.
 *   - HR@1: món đứng đầu là một món khách thật sự gọi ở đơn cuối. HR@3: một trong ba món hiện
 *     trên trang chủ trúng. MRR: trung bình của 1 / thứ hạng của món trúng đầu tiên.
 *
 * Dữ liệu sinh trên 126 món thật lấy từ cơ sở dữ liệu (danh mục, chay hay mặn, bậc giá):
 *   Có khẩu vị:     mỗi khách có hai danh mục ưa thích, một tầm giá, 20% khách ăn chay; 80% số
 *                   món gọi theo khẩu vị đó, còn lại gọi ngẫu nhiên.
 *   Không khẩu vị:  mọi món gọi ngẫu nhiên, nhóm đối chứng như bên sảnh.
 * Ở cả hai kiểu, mỗi món có một độ hấp dẫn riêng cố định trong một bộ dữ liệu (món "ruột" được
 * gọi nhiều hơn hẳn), vì thực đơn thật không có chuyện mọi món được gọi đều nhau. Cùng danh mục,
 * cùng bậc giá thì vector món giống hệt nhau, nên chỉ lọc theo nội dung không phân biệt được
 * hai món như vậy; lọc cộng tác thì phân biệt được qua những gì khách giống mình đã gọi.
 *
 * Kết quả ghi ra target/danh-gia-goi-y-mon.md để đưa vào tiểu luận mục 3.3.8.7.
 */
@SpringBootTest
class DanhGiaGoiYMonTest {

    private static final long HAT_GIONG = 20261116L;

    @Autowired
    private GoiYCaNhanService goiYService;
    @Autowired
    private GoiYCaNhanProperties props;

    private record DieuKien(String ten, double doTrungThanh, int soKhach, int soLanChay) {
    }

    private static final List<DieuKien> DIEU_KIEN = List.of(
            new DieuKien("A. Có khẩu vị, 800 khách", 0.8, 800, 5),
            new DieuKien("B. Có khẩu vị, 40 khách", 0.8, 40, 40),
            new DieuKien("C. Không khẩu vị, 800 khách (đối chứng)", 0.0, 800, 5));

    private static final String NOI_BAT = "Món nổi bật (gọi nhiều nhất)";

    private record ChiSo(double hr1, double hr3, double mrr, int soKhach) {
    }

    private record TrungBinh(ChiSo tb, ChiSo dolech) {
    }

    @Test
    @DisplayName("Đánh giá ngoại tuyến món: có khẩu vị thì gợi ý cá nhân thắng nổi bật, không khẩu vị thì không")
    void danhGia() throws IOException {
        Map<Long, DacTrungMon.Mon> mon = goiYService.duLieuChung().mon();

        StringBuilder bao = new StringBuilder();
        bao.append("# Đánh giá ngoại tuyến gợi ý món\n\n");
        bao.append("Thực đơn: %d món đang bán, %d món chay. ".formatted(mon.size(),
                mon.values().stream().filter(DacTrungMon.Mon::chay).count()));
        bao.append("Mỗi khách 2–5 đơn, mỗi đơn 3–5 món, giữ lại đơn cuối để kiểm. Mỗi ô là trung bình ± độ lệch chuẩn "
                + "qua nhiều lần chạy với hạt giống khác nhau, bắt đầu từ %d.%n".formatted(HAT_GIONG));

        Map<String, Map<String, TrungBinh>> ketQua = new LinkedHashMap<>();
        long batDau = System.nanoTime();
        for (DieuKien dk : DIEU_KIEN) {
            List<Map<String, ChiSo>> cacLan = new ArrayList<>();
            for (int lan = 0; lan < dk.soLanChay(); lan++) {
                cacLan.add(chay(sinhDuLieu(mon, dk.doTrungThanh(), dk.soKhach(), HAT_GIONG + lan), mon, HAT_GIONG + lan));
            }
            Map<String, TrungBinh> tb = trungBinh(cacLan);
            ketQua.put(dk.ten(), tb);

            bao.append("%n## %s, %d lần chạy%n%n".formatted(dk.ten(), dk.soLanChay()));
            bao.append("Trung bình %.0f khách mỗi lần có đơn cuối chứa món mới để kiểm.%n%n"
                    .formatted(tb.values().iterator().next().tb().soKhach() * 1.0));
            bao.append("| Cách gợi ý | HR@1 | HR@3 | MRR |%n|---|---|---|---|%n".formatted());
            tb.forEach((ten, v) -> bao.append(String.format(Locale.ROOT, "| %s | %.3f ± %.3f | %.3f ± %.3f | %.3f ± %.3f |%n",
                    ten, v.tb().hr1(), v.dolech().hr1(), v.tb().hr3(), v.dolech().hr3(), v.tb().mrr(), v.dolech().mrr())));
        }
        bao.append(String.format(Locale.ROOT, "%nThời gian chạy toàn bộ: %.1f giây.%n", (System.nanoTime() - batDau) / 1e9));

        Path ra = Path.of("target", "danh-gia-goi-y-mon.md");
        Files.writeString(ra, bao.toString(), StandardCharsets.UTF_8);
        System.out.println(bao);

        String cauHinh = tenKetHop(props.alphaMon(), props.doDoMon());

        Map<String, TrungBinh> a = ketQua.get(DIEU_KIEN.get(0).ten());
        assertThat(a.get(cauHinh).tb().mrr()).as("có khẩu vị: gợi ý cá nhân phải thắng gợi ý nổi bật")
                .isGreaterThan(a.get(NOI_BAT).tb().mrr() + 0.05);
        assertThat(a.get(cauHinh).tb().hr3()).isGreaterThan(a.get(NOI_BAT).tb().hr3() + 0.05);

        Map<String, TrungBinh> c = ketQua.get(DIEU_KIEN.get(2).ten());
        assertThat(c.get(cauHinh).tb().mrr()).as("không khẩu vị: không có gì để học, không được thắng rõ rệt")
                .isLessThan(c.get(NOI_BAT).tb().mrr() + 0.03);
    }

    private static String tenKetHop(double alpha, DoDo doDo) {
        return String.format(Locale.ROOT, "Kết hợp α = %.1f, %s", alpha, doDo.name().toLowerCase());
    }

    /* Sinh các đơn món của soKhach khách; mỗi đơn là tập món, theo thứ tự thời gian. */
    private List<List<Set<Long>>> sinhDuLieu(Map<Long, DacTrungMon.Mon> mon, double doTrungThanh,
                                             int soKhach, long hatGiong) {
        Random r = new Random(hatGiong * 31 + (long) (doTrungThanh * 1000) + soKhach);
        List<Long> tatCa = new ArrayList<>(mon.keySet());

        // Độ hấp dẫn riêng của từng món, phân phối log-chuẩn: đa số món bình thường, vài món rất được ưa
        Map<Long, Double> hapDan = new HashMap<>();
        for (Long id : tatCa) {
            hapDan.put(id, Math.exp(r.nextGaussian()));
        }

        List<List<Set<Long>>> kq = new ArrayList<>();
        for (int k = 0; k < soKhach; k++) {
            List<String> danhMuc = new ArrayList<>(DacTrungMon.CAC_DANH_MUC);
            Collections.shuffle(danhMuc, r);
            Set<String> uaThich = Set.of(danhMuc.get(0), danhMuc.get(1));
            boolean anChay = r.nextDouble() < 0.2;
            TamGia tamGia = TamGia.values()[r.nextInt(TamGia.values().length)];

            List<Long> hop = tatCa.stream().filter(id -> {
                DacTrungMon.Mon m = mon.get(id);
                return uaThich.contains(m.maDanhMuc()) && (!anChay || m.chay())
                        && (m.tamGia() == null || m.tamGia() == tamGia);
            }).toList();
            if (hop.size() < 6) {
                // Khẩu vị quá hẹp so với thực đơn thì bỏ điều kiện tầm giá
                hop = tatCa.stream().filter(id -> uaThich.contains(mon.get(id).maDanhMuc())
                        && (!anChay || mon.get(id).chay())).toList();
            }

            int soDon = 2 + r.nextInt(4);
            List<Set<Long>> ds = new ArrayList<>();
            for (int j = 0; j < soDon; j++) {
                int soMon = 3 + r.nextInt(3);
                Set<Long> don = new LinkedHashSet<>();
                for (int thu = 0; don.size() < soMon && thu < 100; thu++) {
                    List<Long> nguon = !hop.isEmpty() && r.nextDouble() < doTrungThanh ? hop : tatCa;
                    don.add(chonTheoHapDan(nguon, hapDan, r));
                }
                ds.add(don);
            }
            kq.add(ds);
        }
        return kq;
    }

    private static Long chonTheoHapDan(List<Long> nguon, Map<Long, Double> hapDan, Random r) {
        double tong = 0;
        for (Long id : nguon) {
            tong += hapDan.get(id);
        }
        double x = r.nextDouble() * tong;
        for (Long id : nguon) {
            x -= hapDan.get(id);
            if (x <= 0) {
                return id;
            }
        }
        return nguon.get(nguon.size() - 1);
    }

    private Map<String, ChiSo> chay(List<List<Set<Long>>> duLieu, Map<Long, DacTrungMon.Mon> mon, long hatGiong) {
        double[] trongSo = props.trongSoNhomMon();
        Map<Long, double[]> vectorMon = new LinkedHashMap<>();
        mon.forEach((id, m) -> vectorMon.put(id, DacTrungMon.vector(m, trongSo)));

        // Tập huấn luyện: mọi đơn trừ đơn cuối của mỗi khách
        List<double[]> hoSo = new ArrayList<>();
        List<Set<Long>> daGoi = new ArrayList<>();
        Map<Long, Long> phoBien = new HashMap<>();
        Map<Long, Set<Long>> khachTheoMon = new HashMap<>();
        for (int i = 0; i < duLieu.size(); i++) {
            List<Set<Long>> ds = duLieu.get(i);
            Map<Long, Integer> lan = new HashMap<>();
            for (Set<Long> don : ds.subList(0, ds.size() - 1)) {
                for (Long m : don) {
                    lan.merge(m, 1, Integer::sum);
                    phoBien.merge(m, 1L, Long::sum);
                    khachTheoMon.computeIfAbsent(m, x -> new HashSet<>()).add((long) i);
                }
            }
            DacTrungMon.HoSo hs = new DacTrungMon.HoSo();
            lan.forEach((m, n) -> hs.themMon(mon.get(m), n));
            hoSo.add(hs.vector(trongSo));
            daGoi.add(lan.keySet());
        }
        List<NguoiKhac> tatCa = new ArrayList<>();
        for (int i = 0; i < duLieu.size(); i++) {
            tatCa.add(new NguoiKhac((long) i, hoSo.get(i), daGoi.get(i)));
        }

        Map<String, ChiSo> kq = new LinkedHashMap<>();
        kq.put("Ngẫu nhiên", danhGia(duLieu, daGoi, i -> {
            List<Long> ds = new ArrayList<>(conLai(vectorMon.keySet(), daGoi.get(i)));
            Collections.shuffle(ds, new Random(hatGiong * 7919 + i));
            return ds;
        }));
        kq.put(NOI_BAT, danhGia(duLieu, daGoi, i -> theoPhoBien(conLai(vectorMon.keySet(), daGoi.get(i)), phoBien)));

        // Cách cũ của đề tài: so món với món qua tập khách đã gọi, giữ lại làm mốc so sánh
        Map<Long, Map<Long, Double>> simMon = new HashMap<>();
        kq.put("Lọc cộng tác theo món, cách cũ (α = 0)", danhGia(duLieu, daGoi,
                i -> theoMon(hoSo.get(i), daGoi.get(i), vectorMon, khachTheoMon, simMon, 0.0, phoBien)));
        kq.put("Kết hợp theo món, cách cũ (α = 0.5)", danhGia(duLieu, daGoi,
                i -> theoMon(hoSo.get(i), daGoi.get(i), vectorMon, khachTheoMon, simMon, 0.5, phoBien)));

        record PhuongAn(String ten, double alpha, DoDo doDo) {
        }
        List<PhuongAn> phuongAn = new ArrayList<>(List.of(
                new PhuongAn("Chỉ lọc theo nội dung (α = 1)", 1.0, DoDo.COSINE),
                new PhuongAn("Chỉ lọc cộng tác theo người, cosine (α = 0)", 0.0, DoDo.COSINE),
                new PhuongAn("Chỉ lọc cộng tác theo người, pearson (α = 0)", 0.0, DoDo.PEARSON),
                new PhuongAn("Chỉ lọc cộng tác theo người, jaccard (α = 0)", 0.0, DoDo.JACCARD)));
        for (double alpha : List.of(0.2, 0.4, 0.5, 0.6, 0.8)) {
            phuongAn.add(new PhuongAn(tenKetHop(alpha, DoDo.COSINE), alpha, DoDo.COSINE));
        }
        String cauHinh = tenKetHop(props.alphaMon(), props.doDoMon());
        if (phuongAn.stream().noneMatch(p -> p.ten().equals(cauHinh))) {
            phuongAn.add(new PhuongAn(cauHinh, props.alphaMon(), props.doDoMon()));
        }

        for (PhuongAn pa : phuongAn) {
            CauHinh ch = new CauHinh(pa.alpha(), props.soLangGiengMon(), pa.doDo());
            kq.put(pa.ten(), danhGia(duLieu, daGoi, i -> {
                List<NguoiKhac> khac = new ArrayList<>(tatCa);
                khac.remove(i);
                return BoGoiYMon.xepHang(hoSo.get(i), daGoi.get(i), vectorMon, khac, ch, phoBien)
                        .stream().map(BoGoiYMon.KetQua::monId).toList();
            }));
        }
        return kq;
    }

    private interface XepHang {
        List<Long> cho(int khach);
    }

    /* Đáp án của một khách là các món ở đơn cuối mà khách chưa gọi ở các đơn trước. */
    private static ChiSo danhGia(List<List<Set<Long>>> duLieu, List<Set<Long>> daGoi, XepHang xepHang) {
        double hr1 = 0;
        double hr3 = 0;
        double mrr = 0;
        int n = 0;
        for (int i = 0; i < duLieu.size(); i++) {
            List<Set<Long>> ds = duLieu.get(i);
            Set<Long> dapAn = new HashSet<>(ds.get(ds.size() - 1));
            dapAn.removeAll(daGoi.get(i));
            if (dapAn.isEmpty()) {
                continue;
            }
            n++;
            List<Long> thuTu = xepHang.cho(i);
            int hang = 0;
            for (int j = 0; j < thuTu.size(); j++) {
                if (dapAn.contains(thuTu.get(j))) {
                    hang = j + 1;
                    break;
                }
            }
            if (hang == 1) {
                hr1++;
            }
            if (hang >= 1 && hang <= 3) {
                hr3++;
            }
            if (hang >= 1) {
                mrr += 1.0 / hang;
            }
        }
        return new ChiSo(hr1 / n, hr3 / n, mrr / n, n);
    }

    /*
     * Cách cũ: diem = α · cos(hồ sơ, món) + (1 − α) · trung bình sim(d, j) trên các món j khách đã
     * gọi, với sim(d, j) = |K(d) ∩ K(j)| / √(|K(d)| · |K(j)|) (Sarwar và cộng sự, 2001).
     */
    private static List<Long> theoMon(double[] hoSo, Set<Long> daGoi, Map<Long, double[]> vectorMon,
                                      Map<Long, Set<Long>> khachTheoMon, Map<Long, Map<Long, Double>> simMon,
                                      double alpha, Map<Long, Long> phoBien) {
        Map<Long, Double> diem = new HashMap<>();
        for (Map.Entry<Long, double[]> e : vectorMon.entrySet()) {
            Long d = e.getKey();
            if (daGoi.contains(d)) {
                continue;
            }
            double congTac = 0;
            for (Long j : daGoi) {
                congTac += simMon.computeIfAbsent(d, x -> new HashMap<>()).computeIfAbsent(j, x ->
                        DoTuongDong.cosineTapHop(khachTheoMon.getOrDefault(d, Set.of()),
                                khachTheoMon.getOrDefault(j, Set.of())));
            }
            congTac /= daGoi.size();
            diem.put(d, alpha * DoTuongDong.cosine(hoSo, e.getValue()) + (1 - alpha) * congTac);
        }
        List<Long> ds = new ArrayList<>(diem.keySet());
        ds.sort(Comparator.comparingDouble((Long d) -> -diem.get(d))
                .thenComparing(d -> -phoBien.getOrDefault(d, 0L))
                .thenComparing(d -> d));
        return ds;
    }

    private static List<Long> conLai(Set<Long> tatCa, Set<Long> daGoi) {
        List<Long> ds = new ArrayList<>();
        for (Long id : tatCa) {
            if (!daGoi.contains(id)) {
                ds.add(id);
            }
        }
        return ds;
    }

    private static List<Long> theoPhoBien(List<Long> ds, Map<Long, Long> phoBien) {
        List<Long> kq = new ArrayList<>(ds);
        kq.sort(Comparator.comparingLong((Long m) -> -phoBien.getOrDefault(m, 0L)).thenComparing(m -> m));
        return kq;
    }

    private static Map<String, TrungBinh> trungBinh(List<Map<String, ChiSo>> cacLan) {
        Map<String, TrungBinh> kq = new LinkedHashMap<>();
        for (String ten : cacLan.get(0).keySet()) {
            double[][] gt = new double[4][cacLan.size()];
            for (int i = 0; i < cacLan.size(); i++) {
                ChiSo c = cacLan.get(i).get(ten);
                gt[0][i] = c.hr1();
                gt[1][i] = c.hr3();
                gt[2][i] = c.mrr();
                gt[3][i] = c.soKhach();
            }
            kq.put(ten, new TrungBinh(new ChiSo(tb(gt[0]), tb(gt[1]), tb(gt[2]), (int) Math.round(tb(gt[3]))),
                    new ChiSo(dl(gt[0]), dl(gt[1]), dl(gt[2]), 0)));
        }
        return kq;
    }

    private static double tb(double[] x) {
        double s = 0;
        for (double v : x) {
            s += v;
        }
        return s / x.length;
    }

    /* Độ lệch chuẩn mẫu, chia n − 1. */
    private static double dl(double[] x) {
        double m = tb(x);
        double s = 0;
        for (double v : x) {
            s += (v - m) * (v - m);
        }
        return x.length < 2 ? 0 : Math.sqrt(s / (x.length - 1));
    }
}
