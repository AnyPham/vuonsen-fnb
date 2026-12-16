package vn.vuonsen.fnb.modules.recommendation.canhan;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import vn.vuonsen.fnb.modules.recommendation.canhan.BoGoiYKhongGian.CauHinh;
import vn.vuonsen.fnb.modules.recommendation.canhan.BoGoiYKhongGian.DoDo;
import vn.vuonsen.fnb.modules.recommendation.canhan.BoGoiYKhongGian.NguoiKhac;
import vn.vuonsen.fnb.modules.recommendation.canhan.BoGoiYMon.KetQua;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

/*
 * Ví dụ tính tay cho gợi ý món, cùng cách với sảnh: lọc theo nội dung trộn lọc cộng tác theo
 * người dùng.
 *
 *   Món:   M1 = (1, 0)   M2 = (0, 1)   M3 = (1, 0)   M4 = (1, 1)
 *   Khách đang xem: hồ sơ u = (1, 0), đã gọi {M1}
 *   Khách khác:  U1 = (1, 0) đã gọi {M1, M2}
 *                U2 = (0, 1) đã gọi {M2}
 *                U3 = (1, 1) đã gọi {M3, M4}
 *
 *   Láng giềng (cosine):  sim(u, U1) = 1   sim(u, U2) = 0 (loại)   sim(u, U3) = 1/√2 ≈ 0,7071
 *   Lọc nội dung:   M2 = 0    M3 = 1    M4 ≈ 0,7071
 *   Lọc cộng tác:   M2 = 1 / 1,7071 ≈ 0,5858    M3 = M4 = 0,7071 / 1,7071 ≈ 0,4142
 *   α = 0,5:        M2 ≈ 0,2929   M3 ≈ 0,7071   M4 ≈ 0,5607
 */
class BoGoiYMonTest {

    private static final Map<Long, double[]> MON = new LinkedHashMap<>();

    static {
        MON.put(1L, new double[]{1, 0});
        MON.put(2L, new double[]{0, 1});
        MON.put(3L, new double[]{1, 0});
        MON.put(4L, new double[]{1, 1});
    }

    private static final List<NguoiKhac> KHAC = List.of(
            new NguoiKhac(101L, new double[]{1, 0}, Set.of(1L, 2L)),
            new NguoiKhac(102L, new double[]{0, 1}, Set.of(2L)),
            new NguoiKhac(103L, new double[]{1, 1}, Set.of(3L, 4L)));

    private static KetQua cua(List<KetQua> kq, long mon) {
        return kq.stream().filter(k -> k.monId() == mon).findFirst().orElseThrow();
    }

    @Test
    @DisplayName("Ví dụ tính tay: M3 đứng đầu, M4 thứ hai, M2 nhờ khách giống nhất đã gọi nên vẫn có điểm")
    void viDuTinhTay() {
        List<KetQua> kq = BoGoiYMon.xepHang(new double[]{1, 0}, Set.of(1L), MON, KHAC,
                new CauHinh(0.5, 10, DoDo.COSINE), Map.of());

        double tong = 1 + 1 / Math.sqrt(2);
        assertThat(kq).extracting(KetQua::monId).containsExactly(3L, 4L, 2L);
        assertThat(cua(kq, 2L).diemCongTac()).isCloseTo(1 / tong, within(1e-9));
        assertThat(cua(kq, 3L).diemCongTac()).isCloseTo((1 / Math.sqrt(2)) / tong, within(1e-9));
        assertThat(cua(kq, 3L).diem()).isCloseTo(0.5 + 0.5 * (1 / Math.sqrt(2)) / tong, within(1e-9));
        assertThat(cua(kq, 2L).soLangGiengDaGoi()).isEqualTo(1);
    }

    @Test
    @DisplayName("Jaccard so trên tập món đã gọi: chỉ U1 có gọi chung M1 nên là láng giềng duy nhất")
    void jaccardTrenTapMonDaGoi() {
        List<KetQua> kq = BoGoiYMon.xepHang(new double[]{1, 0}, Set.of(1L), MON, KHAC,
                new CauHinh(0.0, 10, DoDo.JACCARD), Map.of());

        assertThat(cua(kq, 2L).diemCongTac()).isCloseTo(1.0, within(1e-12));
        assertThat(cua(kq, 3L).diemCongTac()).isZero();
        assertThat(cua(kq, 4L).diemCongTac()).isZero();
    }

    @Test
    @DisplayName("Món khách đã gọi không được gợi ý lại")
    void boMonDaGoi() {
        List<KetQua> kq = BoGoiYMon.xepHang(new double[]{1, 0}, Set.of(1L), MON, KHAC,
                new CauHinh(0.5, 10, DoDo.COSINE), Map.of());
        assertThat(kq).extracting(KetQua::monId).doesNotContain(1L);
    }

    @Test
    @DisplayName("Không có láng giềng nào thì xếp riêng theo nội dung")
    void khongLangGiengThiTheoNoiDung() {
        List<KetQua> kq = BoGoiYMon.xepHang(new double[]{1, 0}, Set.of(), MON, List.of(),
                new CauHinh(0.5, 10, DoDo.COSINE), Map.of());
        kq.forEach(k -> assertThat(k.diem()).isCloseTo(k.diemNoiDung(), within(1e-12)));
    }
}
