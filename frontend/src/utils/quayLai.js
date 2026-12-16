/*
 * Địa chỉ quay lại sau khi đăng nhập hoặc đăng ký.
 *
 * Khối "Bạn cần đăng nhập để gửi đơn" gửi kèm ?quay-lai=<đường dẫn đang dở>. Chỉ nhận đường
 * dẫn nội bộ bắt đầu bằng một dấu "/", để không ai lợi dụng tham số này đẩy khách sang trang
 * ngoài sau khi đăng nhập.
 */
export function diaChiQuayLai(chuoiTimKiem) {
  const dich = new URLSearchParams(chuoiTimKiem).get('quay-lai');
  if (!dich || !dich.startsWith('/') || dich.startsWith('//') || dich.startsWith('/\\')) return null;
  return dich;
}
