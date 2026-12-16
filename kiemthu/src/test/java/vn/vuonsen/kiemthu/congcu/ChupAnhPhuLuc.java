package vn.vuonsen.kiemthu.congcu;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chromium.HasCdp;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.WebDriverWait;
import vn.vuonsen.kiemthu.coso.CauHinh;
import vn.vuonsen.kiemthu.coso.GoiApi;
import vn.vuonsen.kiemthu.coso.KiemThuCoSo;
import vn.vuonsen.kiemthu.luong.LuongDangNhap;
import vn.vuonsen.kiemthu.thanhphan.HopThoaiTroLy;
import vn.vuonsen.kiemthu.trang.TrangDanhGia;
import vn.vuonsen.kiemthu.trang.TrangDatMon;
import vn.vuonsen.kiemthu.trang.TrangHoSo;
import vn.vuonsen.kiemthu.trang.TrangKhongGian;
import vn.vuonsen.kiemthu.trang.TrangQuanTriNgayLe;
import vn.vuonsen.kiemthu.trang.TrangThucDon;
import vn.vuonsen.kiemthu.trang.TrangTraCuuTiec;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Map;

/*
 * Chụp ảnh từng bước thao tác cho Phụ lục hướng dẫn người dùng của tiểu luận.
 *
 * Khác ChupAnhBaoCao (chụp trọn trang theo danh sách đường dẫn): ở đây mỗi ảnh là đúng một bước
 * người dùng làm, chụp ở khung nhìn 1280x800 để chữ trong ảnh đủ lớn khi đưa vào trang A4.
 * Không bấm gửi ở các biểu mẫu tạo dữ liệu (thêm món, thêm dịp lễ, đặt món): chỉ điền rồi chụp,
 * để không để lại dữ liệu thử trong cơ sở dữ liệu.
 *
 * Tên lớp cố ý không khớp mẫu của Surefire nên không chạy chung với bộ kiểm thử. Gọi đích danh:
 *   mvn -f kiemthu/pom.xml test "-Dtest=ChupAnhPhuLuc"
 * Cần bật sẵn MySQL, backend và giao diện. Ảnh lưu vào target/anh-phu-luc.
 */
@DisplayName("Công cụ — Chụp ảnh từng bước cho phụ lục hướng dẫn")
class ChupAnhPhuLuc extends KiemThuCoSo {

    private static final Path THU_MUC = Path.of("target", "anh-phu-luc");
    private static final String MA_DON_MAU = "VS-20260109-9001";

    @BeforeEach
    void khungNhin() {
        driver().manage().window().setSize(new Dimension(1280, 860));
    }

    // ---------------- Công cụ chụp ----------------

    private Object js(String ma, Object... thamSo) {
        return ((JavascriptExecutor) driver()).executeScript(ma, thamSo);
    }

    private WebElement cho(By chon) {
        return new WebDriverWait(driver(), Duration.ofSeconds(15)).until(ExpectedConditions.visibilityOfElementLocated(chon));
    }

    private static By dt(String ma) {
        return By.cssSelector("[data-test='" + ma + "']");
    }

    private static void nghi(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private void mo(String duongDan, By choPhanTu) {
        driver().get(CauHinh.BASE_URL + duongDan);
        cho(choPhanTu);
        nghi(900);
    }

    /* Cuộn để phần tử nằm sát dưới thanh menu dính. */
    private void cuonToi(By chon) {
        js("const r = arguments[0].getBoundingClientRect(); window.scrollTo(0, window.scrollY + r.top - 96);", cho(chon));
        nghi(600);
    }

    /* Chụp đúng khung nhìn hiện tại, JPEG để tệp Word không quá nặng. */
    @SuppressWarnings("unchecked")
    private void chup(String ten) {
        Map<String, Object> kq = ((HasCdp) driver()).executeCdpCommand("Page.captureScreenshot",
                Map.of("format", "jpeg", "quality", 86));
        try {
            Files.createDirectories(THU_MUC);
            Path tep = THU_MUC.resolve(ten + ".jpg");
            Files.write(tep, Base64.getDecoder().decode((String) kq.get("data")));
            System.out.println("[anh-phu-luc] " + tep.toAbsolutePath());
        } catch (Exception loi) {
            throw new IllegalStateException("Không lưu được ảnh " + ten, loi);
        }
    }

    // ---------------- A. Khách hàng ----------------

    @Test
    @DisplayName("A.1 Trang chủ và thanh điều hướng")
    void a1TrangChu() {
        mo("/", By.tagName("header"));
        chup("a1-trang-chu");
    }

    @Test
    @DisplayName("A.1 Chọn ngôn ngữ")
    void a1NgonNgu() {
        mo("/", dt("lang-switch"));
        cho(dt("lang-switch")).click();
        nghi(500);
        chup("a1-ngon-ngu");
    }

    @Test
    @DisplayName("A.1 Khai sở thích trong trang hồ sơ")
    void a1SoThich() {
        LuongDangNhap.khachMoiDaDangNhap(driver());
        new TrangHoSo(driver()).mo();
        cuonToi(dt("so-thich"));
        chup("a1-so-thich");
    }

    @Test
    @DisplayName("A.2 Lọc không gian theo số khách và loại không gian")
    void a2LocKhongGian() {
        new TrangKhongGian(driver()).mo().locSoKhach("120");
        nghi(1200);
        chup("a2-loc-khong-gian");
    }

    @Test
    @DisplayName("A.2 Chi tiết một không gian")
    void a2ChiTiet() {
        mo("/khong-gian/sanh-sen-vang", dt("space-name"));
        chup("a2-chi-tiet-khong-gian");
    }

    @Test
    @DisplayName("A.3 Thực đơn chỉ hiện món chay")
    void a3MonChay() {
        TrangThucDon trang = new TrangThucDon(driver()).mo();
        trang.batTatLocChay();
        nghi(900);
        cuonToi(dt("dish-card-link"));
        js("window.scrollBy(0, -260);");
        nghi(400);
        chup("a3-mon-chay");
    }

    @Test
    @DisplayName("A.3 Chi tiết một món")
    void a3ChiTietMon() {
        mo("/thuc-don/lau-nam-chay", dt("dish-name"));
        chup("a3-chi-tiet-mon");
    }

    @Test
    @DisplayName("A.5 Giỏ món và thông tin giao hàng")
    void a5DatMon() {
        TrangDatMon trang = new TrangDatMon(driver()).moVoiGio(List.of(
                GoiApi.dongGioMon("Cơm cháy chà bông kho quẹt", 2),
                GoiApi.dongGioMon("Chè bưởi Cần Thơ", 2)));
        trang.chonGiaoTanNha();
        trang.dienThongTinGiao("Nguyễn Văn An", "0901234567", "12 Nguyễn Văn Bảo, Gò Vấp, TP.HCM",
                LocalDateTime.now().plusDays(2).withHour(18).withMinute(0));
        nghi(900);
        js("window.scrollTo(0, 0);");
        nghi(400);
        chup("a5-dat-mon");
    }

    @Test
    @DisplayName("A.6 Tra cứu đơn đặt tiệc")
    void a6TraCuu() {
        new TrangTraCuuTiec(driver()).mo().traCuu(MA_DON_MAU);
        nghi(1200);
        chup("a6-tra-cuu");
    }

    @Test
    @DisplayName("A.6 Trang thanh toán theo mã đơn")
    void a6ThanhToan() {
        mo("/thanh-toan?ma=" + MA_DON_MAU, By.cssSelector(".wrap"));
        nghi(1200);
        chup("a6-thanh-toan");
    }

    @Test
    @DisplayName("A.6 Hỏi trợ lý tư vấn")
    void a6TroLy() {
        mo("/", By.tagName("header"));
        HopThoaiTroLy troLy = new HopThoaiTroLy(driver()).mo();
        troLy.hoi("Sảnh nào chứa được 200 khách?");
        nghi(1200);
        chup("a6-tro-ly");
    }

    @Test
    @DisplayName("A.6 Biểu mẫu gửi đánh giá")
    void a6DanhGia() {
        TrangDanhGia trang = new TrangDanhGia(driver()).mo();
        trang.chonSoSao(5);
        nghi(500);
        chup("a6-danh-gia");
    }

    // ---------------- B, C. Nhân viên và quản trị ----------------

    private void quanTri(String duongDan, By choPhanTu, String ten) {
        LuongDangNhap.quanTri(driver());
        mo(duongDan, choPhanTu);
        nghi(800);
        chup(ten);
    }

    @Test
    @DisplayName("B Danh sách đơn đặt tiệc")
    void bDonDatTiec() {
        quanTri("/quan-tri/don-dat-tiec", By.cssSelector(".wrap table, .wrap"), "b-don-dat-tiec");
    }

    @Test
    @DisplayName("B Danh sách đơn đặt món")
    void bDonDatMon() {
        quanTri("/quan-tri/don-dat-mon", By.cssSelector(".wrap table, .wrap"), "b-don-dat-mon");
    }

    @Test
    @DisplayName("B Xác nhận thanh toán")
    void bThanhToan() {
        quanTri("/quan-tri/thanh-toan", By.cssSelector(".wrap table, .wrap"), "b-thanh-toan");
    }

    @Test
    @DisplayName("B Duyệt đánh giá")
    void bDanhGia() {
        quanTri("/quan-tri/danh-gia", By.cssSelector(".wrap"), "b-danh-gia");
    }

    @Test
    @DisplayName("C Thêm món mới (chỉ điền, không lưu)")
    void cThemMon() {
        LuongDangNhap.quanTri(driver());
        mo("/quan-tri/thuc-don", dt("dish-new"));
        cho(dt("dish-new")).click();
        cho(dt("dish-name")).sendKeys("Gỏi ngó sen tôm thịt");
        cho(dt("dish-price")).sendKeys("145000");
        nghi(500);
        cuonToi(dt("dish-name"));
        js("window.scrollBy(0, -180);");
        nghi(400);
        chup("c-them-mon");
    }

    @Test
    @DisplayName("C Thêm dịp lễ giảm giá (chỉ điền, không lưu)")
    void cNgayLe() {
        LuongDangNhap.quanTri(driver());
        TrangQuanTriNgayLe trang = new TrangQuanTriNgayLe(driver()).mo().moFormThem();
        LocalDate dau = LocalDate.now().plusMonths(1).withDayOfMonth(20);
        trang.dienForm("Giáng sinh", dau, dau.plusDays(6), "15");
        nghi(500);
        chup("c-ngay-le");
    }

    @Test
    @DisplayName("C Quản lý tài khoản")
    void cTaiKhoan() {
        // Lọc theo tên miền của nhà hàng để ảnh chỉ có tài khoản quản trị và tài khoản thử, không lộ email thật
        LuongDangNhap.quanTri(driver());
        mo("/quan-tri/tai-khoan", dt("user-filter-keyword"));
        cho(dt("user-filter-keyword")).sendKeys("@vuonsen.vn" + org.openqa.selenium.Keys.ENTER);
        nghi(1500);
        chup("c-tai-khoan");
    }

    @Test
    @DisplayName("C Thống kê")
    void cThongKe() {
        LuongDangNhap.quanTri(driver());
        mo("/quan-tri/thong-ke", By.cssSelector(".wrap"));
        nghi(2000);
        chup("c-thong-ke");
    }
}
