package vn.vuonsen.fnb.modules.booking.dto;

import vn.vuonsen.fnb.modules.booking.BookingStatusHistory;

import java.time.LocalDateTime;

/*
 * Một lần đổi trạng thái của đơn, dùng cho trang tra cứu công khai.
 *
 * Không trả người thao tác (email nhân viên). Ghi chú tự hủy do trùng lịch có mã đơn của
 * khách khác nên được thay bằng câu chung trước khi trả ra.
 */
public record LichSuTrangThaiResponse(
        String tuTrangThai,
        String denTrangThai,
        String nhan,
        String nhanEn,
        String ghiChu,
        LocalDateTime thoiDiem
) {
    public static LichSuTrangThaiResponse from(BookingStatusHistory h) {
        String ghiChu = h.getNote();
        if (ghiChu != null && ghiChu.startsWith("Buổi này đã nhận đơn")) {
            ghiChu = "Buổi này đã nhận đơn của khách khác";
        }
        return new LichSuTrangThaiResponse(
                h.getFromStatus() == null ? null : h.getFromStatus().name(),
                h.getToStatus().name(),
                h.getToStatus().getLabel(),
                h.getToStatus().getLabelEn(),
                ghiChu,
                h.getCreatedAt());
    }
}
