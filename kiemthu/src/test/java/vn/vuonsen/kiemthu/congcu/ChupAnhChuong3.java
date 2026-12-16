package vn.vuonsen.kiemthu.congcu;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openqa.selenium.By;
import org.openqa.selenium.Dimension;
import org.openqa.selenium.JavascriptExecutor;
import org.openqa.selenium.Keys;
import org.openqa.selenium.WebDriver;
import org.openqa.selenium.WebElement;
import org.openqa.selenium.chrome.ChromeDriver;
import org.openqa.selenium.chrome.ChromeOptions;
import org.openqa.selenium.chromium.HasCdp;
import org.openqa.selenium.support.ui.ExpectedConditions;
import org.openqa.selenium.support.ui.Select;
import org.openqa.selenium.support.ui.WebDriverWait;
import vn.vuonsen.kiemthu.coso.CauHinh;
import vn.vuonsen.kiemthu.coso.GoiApi;
import vn.vuonsen.kiemthu.coso.KiemThuCoSo;
import vn.vuonsen.kiemthu.luong.LuongDangNhap;
import vn.vuonsen.kiemthu.thanhphan.HopThoaiTroLy;
import vn.vuonsen.kiemthu.trang.TrangDatMon;
import vn.vuonsen.kiemthu.trang.TrangDatTiec;
import vn.vuonsen.kiemthu.trang.TrangHoSo;
import vn.vuonsen.kiemthu.trang.TrangQuanTriNgayLe;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/*
 * Chụp lại ảnh giao diện chức năng chính cho mục 3.3.5 của tiểu luận, thay các ảnh cũ bị lỗi:
 * thanh menu dính đè lên tiêu đề, trang đang trống, ảnh độ phân giải thấp, ô ngày hiện kiểu Mỹ.
 *
 * Mỗi ảnh chụp khung nhìn 1280x860 (riêng trang thống kê chụp trọn trang), trình duyệt đặt
 * tiếng Việt để ô ngày hiện dd/mm/yyyy. Ảnh cần khách có lịch sử thì tạo một khách qua API kèm
 * ba đơn đặt tiệc, hai đơn chuyển sang đã hoàn thành.
 *
 * Tên lớp cố ý không khớp mẫu của Surefire nên không chạy chung với bộ kiểm thử. Gọi đích danh:
 *   mvn -f kiemthu/pom.xml test "-Dtest=ChupAnhChuong3"
 * Cần bật sẵn MySQL, backend và giao diện. Ảnh lưu vào target/anh-chuong-3.
 */
@DisplayName("Công cụ — Chụp lại ảnh giao diện chương 3")
class ChupAnhChuong3 extends KiemThuCoSo {

    private static final Path THU_MUC = Path.of("target", "anh-chuong-3");

    /*
     * Trình duyệt riêng đặt tiếng Việt ngay từ lúc mở: ô ngày (input type=date) lấy định dạng theo ngôn
     * ngữ giao diện của trình duyệt, đổi locale giữa chừng qua CDP không có tác dụng với ô ngày.
     */
    private WebDriver tv;

    private WebDriver d() {
        return tv != null ? tv : driver();
    }

    private void moTrinhDuyetViet() {
        ChromeOptions tuyChon = new ChromeOptions();
        if (CauHinh.CHAY_AN) {
            tuyChon.addArguments("--headless=new");
        }
        tuyChon.addArguments("--lang=vi", "--window-size=1280,860", "--no-sandbox", "--disable-dev-shm-usage");
        tuyChon.setExperimentalOption("prefs", Map.of(
                "intl.accept_languages", "vi-VN,vi",
                "credentials_enable_service", false,
                "profile.password_manager_enabled", false,
                "profile.password_manager_leak_detection", false));
        tv = new ChromeDriver(tuyChon);
        tv.manage().window().setSize(new Dimension(1280, 860));
    }

    @AfterEach
    void dongTrinhDuyetViet() {
        if (tv != null) {
            tv.quit();
            tv = null;
        }
    }

    @BeforeEach
    void khungNhin() {
        driver().manage().window().setSize(new Dimension(1280, 860));
        // Ô ngày theo kiểu Việt Nam (dd/mm/yyyy) thay cho kiểu Mỹ của trình duyệt mặc định
        ((HasCdp) driver()).executeCdpCommand("Emulation.setLocaleOverride", Map.of("locale", "vi-VN"));
    }

    // ---------------- Công cụ chụp ----------------

    private Object js(String ma, Object... thamSo) {
        return ((JavascriptExecutor) d()).executeScript(ma, thamSo);
    }

    private WebElement cho(By chon) {
        return new WebDriverWait(d(), Duration.ofSeconds(20)).until(ExpectedConditions.visibilityOfElementLocated(chon));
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
        d().get(CauHinh.BASE_URL + duongDan);
        cho(choPhanTu);
        nghi(1200);
    }

    /* Cuộn để phần tử nằm dưới thanh menu dính một khoảng. */
    private void cuonToi(By chon, int chua) {
        js("const r = arguments[0].getBoundingClientRect(); window.scrollTo(0, window.scrollY + r.top - arguments[1]);", cho(chon), chua);
        nghi(800);
    }

    @SuppressWarnings("unchecked")
    private void luu(String ten, Map<String, Object> thamSo) {
        Map<String, Object> kq = ((HasCdp) d()).executeCdpCommand("Page.captureScreenshot", thamSo);
        try {
            Files.createDirectories(THU_MUC);
            Path tep = THU_MUC.resolve(ten + ".jpg");
            Files.write(tep, Base64.getDecoder().decode((String) kq.get("data")));
            System.out.println("[anh-chuong-3] " + tep.toAbsolutePath());
        } catch (Exception loi) {
            throw new IllegalStateException("Không lưu được ảnh " + ten, loi);
        }
    }

    /* Chụp đúng khung nhìn hiện tại, JPEG để tệp Word không quá nặng. */
    private void chup(String ten) {
        luu(ten, Map.of("format", "jpeg", "quality", 88));
    }

    /* Chụp trọn trang từ đầu trang: thanh menu dính nằm đúng chỗ của nó ở trên cùng. */
    @SuppressWarnings("unchecked")
    private void chupTronTrang(String ten) {
        js("window.scrollTo(0, 0);");
        nghi(600);
        Map<String, Object> doDac = ((HasCdp) d()).executeCdpCommand("Page.getLayoutMetrics", Map.of());
        Map<String, Object> noiDung = (Map<String, Object>) doDac.get("cssContentSize");
        double cao = ((Number) noiDung.get("height")).doubleValue();
        // Kéo khung nhìn cao bằng cả trang rồi chờ: biểu đồ vẽ lại theo khổ mới và chạy xong hiệu ứng
        // dựng cột. Chụp vượt khung nhìn ngay thì biểu đồ đang vẽ dở, cột chưa hiện.
        HasCdp cdp = (HasCdp) d();
        cdp.executeCdpCommand("Emulation.setDeviceMetricsOverride",
                Map.of("width", 1280, "height", (int) Math.ceil(cao), "deviceScaleFactor", 1, "mobile", false));
        nghi(4000);
        luu(ten, Map.of("format", "jpeg", "quality", 88));
        cdp.executeCdpCommand("Emulation.clearDeviceMetricsOverride", Map.of());
    }

    /* Chụp một vùng của trang: từ đầu khối đến đáy phần tử cuối cùng khớp bộ chọn, không cần cuộn. */
    private void chupVung(String ten, By khoi, By cuoi) {
        cho(khoi);
        nghi(800);
        Number dinh = (Number) js("return arguments[0].getBoundingClientRect().top + window.scrollY - 24;", cho(khoi));
        Number day = (Number) js("let m = 0; for (const e of document.querySelectorAll(arguments[0]))"
                + " m = Math.max(m, e.getBoundingClientRect().bottom + window.scrollY); return m + 28;",
                cuoi.toString().replace("By.cssSelector: ", ""));
        luu(ten, Map.of("format", "jpeg", "quality", 88, "captureBeyondViewport", true,
                "clip", Map.of("x", 0, "y", dinh.doubleValue(), "width", 1280,
                        "height", day.doubleValue() - dinh.doubleValue(), "scale", 1)));
    }

    /* Chờ bản đồ ở chân trang tải xong, để ô "Vị trí" không trống khi chụp. */
    private void choBanDo() {
        // Bản đồ chỉ tải khi chân trang lọt vào khung nhìn: cuộn xuống cuối, chờ khung bản đồ có mặt rồi chờ thêm
        js("window.scrollTo(0, document.body.scrollHeight);");
        try {
            new WebDriverWait(d(), Duration.ofSeconds(15))
                    .until(ExpectedConditions.presenceOfElementLocated(By.cssSelector("footer iframe")));
        } catch (Exception boQua) {
            // không có khung bản đồ: vẫn chụp
        }
        nghi(4000);
    }

    // ---------------- Khách hàng ----------------

    @Test
    @DisplayName("Hình 30: danh sách không gian, lọc 200 khách tiệc cưới, có khối gợi ý")
    void khongGian() {
        mo("/khong-gian", dt("filter-guests"));
        cho(dt("filter-guests")).sendKeys("200");
        new Select(cho(By.id("f-event"))).selectByValue("WEDDING");
        nghi(1800);
        js("window.scrollTo(0, 0);");
        nghi(500);
        chup("h30-khong-gian");
    }

    @Test
    @DisplayName("Hình 31: thực đơn chia theo danh mục")
    void thucDon() {
        mo("/thuc-don", dt("category-tab-all"));
        cuonToi(dt("dish-search"), 115);
        chup("h31-thuc-don");
    }

    @Test
    @DisplayName("Hình 32: biểu mẫu đặt tiệc ở bước 2 và bảng tạm tính")
    void datTiec() {
        TrangDatTiec trang = new TrangDatTiec(d()).mo();
        trang.dienBuoc1("WEDDING", GoiApi.ngayChuaDung(), "EVENING", 200).tiepTuc();
        nghi(1200);
        trang.chonKhongGian("Sảnh Sen Vàng").chonGoi("Gói Sen Vàng");
        nghi(1500);
        js("window.scrollTo(0, 0);");
        nghi(500);
        chup("h32-dat-tiec");
    }

    @Test
    @DisplayName("Hình 33: trang đặt món lẻ có món trong giỏ")
    void datMon() {
        TrangDatMon trang = new TrangDatMon(d()).moVoiGio(List.of(
                GoiApi.dongGioMon("Gỏi củ hũ dừa tôm thịt", 1),
                GoiApi.dongGioMon("Lẩu mắm miền Tây", 1),
                GoiApi.dongGioMon("Chả giò rế hải sản", 2)));
        trang.chonGiaoTanNha();
        trang.dienThongTinGiao("Lê Hoàng Nam", "0908123456", "45 Đinh Bộ Lĩnh, Bình Thạnh, TP.HCM",
                LocalDateTime.now().plusDays(2).withHour(18).withMinute(0));
        nghi(1000);
        js("window.scrollTo(0, 0);");
        nghi(500);
        chup("h33-dat-mon");
    }

    @Test
    @DisplayName("Hình 48, 49: trợ lý tư vấn trả lời hai câu hỏi")
    void troLy() {
        mo("/", By.tagName("header"));
        HopThoaiTroLy troLy = new HopThoaiTroLy(d()).mo();
        troLy.hoi("Sảnh nào chứa được 300 khách?");
        nghi(2500);
        chup("h48-tro-ly-1");
        troLy.hoi("Đặt cọc bao nhiêu?");
        nghi(2500);
        chup("h49-tro-ly-2");
    }

    @Test
    @DisplayName("Hình 51: khách chưa đăng nhập thấy sảnh nổi bật")
    void sanhNoiBat() {
        mo("/", dt("goi-y-trang-chu"));
        cuonToi(dt("goi-y-trang-chu"), 90);
        chup("h51-sanh-noi-bat");
    }

    /* Khách có lịch sử: tạo qua API ba đơn, hai đơn đã tổ chức xong. */
    private String khachCoLichSu() {
        String email = "thuha." + (System.currentTimeMillis() % 1_000_000) + "@vuonsen.vn";
        String token = GoiApi.dangKyKhach("Trần Thu Hà", email, LuongDangNhap.MAT_KHAU_KHACH);
        Object[][] don = {
                {"FAMILY", "nha-ruong-go", "Gói Đồng Quê", 40, true},
                {"BIRTHDAY", "vuon-cau", "Gói Họp Mặt", 70, true},
                {"FAMILY", "cum-choi-sen", "Gói Đồng Quê", 30, false},
        };
        for (Object[] d : don) {
            Map<String, Object> than = new HashMap<>();
            than.put("eventType", d[0]);
            than.put("eventDate", GoiApi.ngayChuaDung().toString());
            than.put("timeSlot", "EVENING");
            than.put("guestCount", d[3]);
            than.put("spaceId", GoiApi.idKhongGian((String) d[1]));
            than.put("packageId", GoiApi.idGoi((String) d[2]));
            than.put("customerName", "Trần Thu Hà");
            than.put("customerPhone", "0912345678");
            GoiApi.KetQua kq = GoiApi.goiThu("POST", "/api/v1/bookings", than, token);
            if (kq.ma() >= 300) {
                throw new IllegalStateException("Không tạo được đơn: " + kq.than());
            }
            if ((Boolean) d[4]) {
                String ma = kq.than().replaceAll("(?s).*\"code\"\\s*:\\s*\"([^\"]+)\".*", "$1");
                long id = GoiApi.idDonTiecTheoMa(ma);
                GoiApi.doiTrangThaiDonTiec(id, "CONFIRMED");
                GoiApi.doiTrangThaiDonTiec(id, "COMPLETED");
            }
        }
        return email;
    }

    @Test
    @DisplayName("Hình 38, 50, 52: đơn của tôi, gợi ý theo hồ sơ, khai sở thích")
    void khachCoHoSo() {
        String email = khachCoLichSu();
        LuongDangNhap.dangNhap(d(), email, LuongDangNhap.MAT_KHAU_KHACH);
        mo("/don-cua-toi", dt("my-booking-row"));
        chup("h38-don-cua-toi");

        // Gợi ý tính lại theo chu kỳ làm mới dữ liệu chung, chờ qua một chu kỳ
        nghi(62_000);
        mo("/", dt("goi-y-trang-chu"));
        chupVung("h50-goi-y-ho-so", dt("goi-y-trang-chu"), dt("goi-y-sanh"));

        new TrangHoSo(d()).mo();
        cuonToi(dt("so-thich"), 110);
        chup("h52-so-thich");
    }

    /* Chụp lại Hình 50 bằng khách có lịch sử đã tạo trước đó, không tạo thêm đơn. */
    @Test
    @DisplayName("Hình 50: gợi ý theo hồ sơ, chụp trọn khối, dùng lại khách đã có")
    void goiYHoSoLai() {
        GoiApi.KetQua kq = GoiApi.goiThu("GET", "/api/v1/admin/users?keyword=thuha.&size=5", null, GoiApi.tokenQuanTri());
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("\"(thuha\\.[0-9]+@vuonsen\\.vn)\"").matcher(kq.than());
        if (!m.find()) {
            throw new IllegalStateException("Chưa có khách thuha.*: chạy khachCoHoSo trước");
        }
        LuongDangNhap.dangNhap(d(), m.group(1), LuongDangNhap.MAT_KHAU_KHACH);
        mo("/", dt("goi-y-trang-chu"));
        chupVung("h50-goi-y-ho-so", dt("goi-y-trang-chu"), dt("goi-y-sanh"));
    }

    // ---------------- Quản trị ----------------

    @Test
    @DisplayName("Hình 39: thống kê kinh doanh, chụp trọn trang")
    void thongKe() {
        moTrinhDuyetViet();
        LuongDangNhap.quanTri(d());
        mo("/quan-tri/thong-ke", By.cssSelector(".wrap"));
        nghi(2500);
        choBanDo();
        chupTronTrang("h39-thong-ke");
    }

    @Test
    @DisplayName("Hình 42: quản lý thực đơn")
    void quanTriThucDon() {
        LuongDangNhap.quanTri(d());
        mo("/quan-tri/thuc-don", dt("dish-new"));
        chup("h42-quan-tri-thuc-don");
    }

    @Test
    @DisplayName("Hình 44: sổ thanh toán, lọc tất cả trạng thái")
    void thanhToan() {
        LuongDangNhap.quanTri(d());
        mo("/quan-tri/thanh-toan", dt("payment-filter-status"));
        new Select(cho(dt("payment-filter-status"))).selectByIndex(0);
        nghi(1800);
        chup("h44-thanh-toan");
    }

    // ---------------- Ảnh phụ lục chụp lại cho ô ngày kiểu Việt Nam ----------------

    @Test
    @DisplayName("Hình 67: bước 1 của trang đặt tiệc")
    void datTiecBuoc1() {
        moTrinhDuyetViet();
        TrangDatTiec trang = new TrangDatTiec(d()).mo();
        trang.dienBuoc1("WEDDING", LocalDate.now().plusMonths(10).withDayOfMonth(21), "EVENING", 200);
        nghi(800);
        chup("h67-dat-tiec-buoc-1");
    }

    @Test
    @DisplayName("Hình 81: danh sách tài khoản, lọc theo tài khoản mẫu")
    void taiKhoan() {
        LuongDangNhap.quanTri(d());
        mo("/quan-tri/tai-khoan", dt("user-filter-keyword"));
        cho(dt("user-filter-keyword")).sendKeys("example.com" + Keys.ENTER);
        nghi(1500);
        chup("h81-tai-khoan");
    }

    @Test
    @DisplayName("Hình 82: thêm dịp lễ (chỉ điền, không lưu)")
    void ngayLe() {
        moTrinhDuyetViet();
        LuongDangNhap.quanTri(d());
        TrangQuanTriNgayLe trang = new TrangQuanTriNgayLe(d()).mo().moFormThem();
        LocalDate dau = LocalDate.now().plusMonths(1).withDayOfMonth(20);
        trang.dienForm("Giáng sinh", dau, dau.plusDays(6), "15");
        nghi(600);
        chup("h82-ngay-le");
    }

    @Test
    @DisplayName("Hình 83: trang thống kê, khung nhìn")
    void thongKeKhungNhin() {
        moTrinhDuyetViet();
        LuongDangNhap.quanTri(d());
        mo("/quan-tri/thong-ke", By.cssSelector(".wrap"));
        nghi(2500);
        chup("h83-thong-ke");
    }
}
