import { useEffect, useRef, useState } from 'react';
import { useDispatch, useSelector } from 'react-redux';
import { Link, useLocation, useSearchParams } from 'react-router-dom';
import {
  fetchOptions,
  fetchQuote,
  goToStep,
  resetBooking,
  selectBooking,
  submitBooking,
  updateForm, doiSoPhanMon, xoaBaoGia,
} from '@/features/booking/bookingSlice';
import { fetchPackages, fetchSpaces, selectPackages, selectSpaces } from '@/features/catalog/catalogSlice';
import { selectUser } from '@/features/auth/authSlice';
import useTuDienThongTinKhach from '@/features/auth/useTuDienThongTinKhach';
import CanDangNhap from '@/components/common/CanDangNhap';
import { bookingApi } from '@/api/endpoints';
import ChonMonTuChon from '@/components/booking/ChonMonTuChon';
import { useI18n } from '@/i18n';
import { useDinhDang } from '@/i18n/dinhDang';
import { ErrorBlock } from '@/components/common/StateBlock';
import SuggestionBox from '@/components/common/SuggestionBox';

const STEP_KEYS = ['booking.step1', 'booking.step2', 'booking.step3'];

// Số ngày phải báo trước, lấy quy định từ backend chứ không tự đặt ra ở đây
function leadTimeDays(rules, guestCount) {
  if (!rules) return 1;
  const tables = Math.ceil((Number(guestCount) || 0) / (rules.guestsPerTable || 10));
  return tables >= rules.largePartyTables ? rules.largePartyMinDays : rules.minDaysAhead;
}

function earliestDate(days) {
  const d = new Date();
  d.setDate(d.getDate() + days);
  return d.toISOString().split('T')[0];
}

// Gói tiệc dài hơn thời lượng buổi thì không phục vụ được. Gói thuê trọn ngày là ngoại lệ.
function packageFitsSlot(pkg, slotHours, fullDayHours) {
  if (!pkg.hoursIncluded || !slotHours) return true;
  if (fullDayHours && pkg.hoursIncluded >= fullDayHours) return true;
  return pkg.hoursIncluded <= slotHours;
}

/*
 * Kiểm tra từng bước ngay trên trình duyệt để báo lỗi sớm.
 *
 * Nhận hàm dịch t qua tham số chứ không gọi useI18n bên trong: đây là hàm thường, không
 * phải component, gọi hook ở đây thì React báo lỗi lúc chạy.
 */
function validateStep(step, form, rules, t) {
  const errors = {};
  if (step === 1) {
    if (!form.eventType) errors.eventType = t('booking.errEventType');
    if (!form.eventDate) {
      errors.eventDate = t('booking.errEventDate');
    } else {
      const days = leadTimeDays(rules, form.guestCount);
      if (form.eventDate < earliestDate(days)) {
        errors.eventDate = `Tiệc quy mô này cần đặt trước ít nhất ${days} ngày`;
      }
    }
    const guests = Number(form.guestCount);
    const min = rules?.minGuests ?? 10;
    const max = rules?.maxGuests ?? 800;
    if (!guests || guests < min || guests > max) {
      errors.guestCount = `Số khách từ ${min} đến ${max}`;
    }
  }
  if (step === 2) {
    if (!form.spaceId) errors.spaceId = t('booking.errSpace');
    // Gói tiệc không bắt buộc, nhưng phải chọn rõ: một gói, hoặc chỉ thuê không gian
    if (form.tuChonMon && (form.monTuChon || []).length === 0) {
      errors.packageId = t('booking.errChuaChonMon');
    } else if (!form.packageId && !form.noPackage) {
      errors.packageId = t('booking.errPackage');
    }
  }
  if (step === 3) {
    if (!form.customerName || form.customerName.trim().length < 2)
      errors.customerName = t('booking.errName');
    if (!/^[0-9\s.+()-]{9,15}$/.test(form.customerPhone || ''))
      errors.customerPhone = t('booking.errPhone');
  }
  return errors;
}

export default function BookingPage() {
  const dispatch = useDispatch();
  const { step, form, options, quote, quoteStatus, submitStatus, result, error, quoteError, fieldErrors } =
    useSelector(selectBooking);
  const nguoiDung = useSelector(selectUser);
  const spaces = useSelector(selectSpaces);
  const [thamSo] = useSearchParams();
  const { key: lanDieuHuong, state: trangThaiDieuHuong } = useLocation();
  const { t } = useI18n();

  /*
   * Buổi đã kín của từng không gian trong ngày khách chọn.
   *
   * Chỉ hỏi khi đã có ngày. Gọi hỏng thì để rỗng và coi như chưa biết: bước gửi đơn phía
   * máy chủ vẫn kiểm tra lại, nên mất khối này cũng không cho đặt trùng được.
   */
  const [tinhTrangTrong, setTinhTrangTrong] = useState({});
  const packages = useSelector(selectPackages);

  useEffect(() => {
    dispatch(fetchOptions());
    dispatch(fetchSpaces());
    dispatch(fetchPackages());
  }, [dispatch]);

  /*
   * Vào từ một nút có kèm lựa chọn thì điền sẵn lựa chọn đó và đưa về bước 1:
   *   ?khong-gian=<slug>  nút "Đặt giữ chỗ" ở trang chi tiết không gian
   *   ?khongGian=<id>     nút "Đặt lại" của trợ lý
   *   ?ngay=yyyy-MM-dd    nút "Đặt tiệc dịp này" ở trang ưu đãi
   *
   * Mỗi địa chỉ chỉ áp một lần. Form giữ dữ liệu khi khách chuyển trang, nên không thể chỉ
   * điền khi ô còn trống: khách đã thử báo giá rồi mới bấm nút sẽ không thấy ngày hay sảnh
   * vừa chọn. Áp một lần cũng giữ được thao tác của khách sau đó, kể cả khi danh sách
   * không gian tải xong muộn.
   */
  const thamSoDaAp = useRef('');
  useEffect(() => {
    /* Mỗi lần bấm nút sinh một lần điều hướng mới (khóa riêng), kể cả khi trùng địa chỉ cũ. */
    const khoa = `${lanDieuHuong}|${thamSo.toString()}`;
    if (!thamSo.toString() || thamSoDaAp.current === khoa) return;
    /* Vừa đăng nhập xong quay về chỗ đang dở thì giữ nguyên bước và các ô khách đã chọn. */
    if (trangThaiDieuHuong?.quayLai) {
      thamSoDaAp.current = khoa;
      return;
    }
    const slug = thamSo.get('khong-gian');
    const maSo = thamSo.get('khongGian');
    const ngay = thamSo.get('ngay');
    const danhSach = spaces.items || [];
    if ((slug || maSo) && danhSach.length === 0) return; // chờ danh sách không gian
    const patch = {};
    if (ngay && /^\d{4}-\d{2}-\d{2}$/.test(ngay)) patch.eventDate = ngay;
    if (slug || maSo) {
      const khongGian = danhSach.find((kg) => (slug ? kg.slug === slug : String(kg.id) === maSo));
      /* Chọn sảnh từ nút bên ngoài là bắt đầu một tiệc mới: bỏ gói và món tự chọn của lần thử trước. */
      if (khongGian) {
        Object.assign(patch, { spaceId: khongGian.id, packageId: null, noPackage: false, tuChonMon: false, monTuChon: [] });
      }
    }
    thamSoDaAp.current = khoa;
    if (Object.keys(patch).length > 0) {
      dispatch(updateForm(patch));
      dispatch(goToStep(1));
    }
  }, [dispatch, thamSo, lanDieuHuong, trangThaiDieuHuong, spaces.items]);

  // Đổi số khách, không gian, gói tiệc hay ngày thì hỏi lại giá từ server
  useEffect(() => {
    const { spaceId, packageId, noPackage, guestCount, eventDate, tuChonMon, monTuChon } = form;
    if (!spaceId || !guestCount || (!packageId && !noPackage)) {
      dispatch(xoaBaoGia());
      return undefined;
    }
    /* Đã bật tự chọn món mà chưa chọn gì thì chưa có gì để báo giá. */
    if (tuChonMon && (monTuChon || []).length === 0) {
      dispatch(xoaBaoGia());
      return undefined;
    }
    const timer = setTimeout(() => {
      dispatch(fetchQuote({
        spaceId,
        packageId: packageId || null,
        monTuChon: tuChonMon ? monTuChon : null,
        guestCount: Number(guestCount),
        eventDate: eventDate || null,
      }));
    }, 350); // đợi người dùng gõ xong rồi mới gọi API
    return () => clearTimeout(timer);
    /*
     * Phải theo dõi cả món tự chọn, không thì khách thêm bớt món mà bảng tạm tính đứng yên.
     * Dùng chuỗi JSON để so, vì mảng dựng lại mỗi lần vẽ nên so theo tham chiếu luôn khác.
     */
  }, [dispatch, form.spaceId, form.packageId, form.noPackage, form.guestCount, form.eventDate,
    form.tuChonMon, JSON.stringify(form.monTuChon || [])]);

  const rules = options.rules;
  const slotHours = options.timeSlots?.find((s) => s.value === form.timeSlot)?.durationHours;
  const clientErrors = validateStep(step, form, rules, t);
  useEffect(() => {
    if (!form.eventDate) {
      setTinhTrangTrong({});
      return undefined;
    }
    let conHieuLuc = true;
    bookingApi
      .availability(form.eventDate)
      .then((kq) => {
        if (!conHieuLuc) return;
        const theoKhongGian = {};
        kq.khongGian.forEach((k) => { theoKhongGian[k.spaceId] = k; });
        setTinhTrangTrong(theoKhongGian);
      })
      .catch(() => { if (conHieuLuc) setTinhTrangTrong({}); });
    return () => { conHieuLuc = false; };
  }, [form.eventDate]);

  const set = (patch) => {
    /*
     * Số khách vượt mức tự chọn món thì bỏ luôn lựa chọn tự chọn: ô đó đã bị ẩn, giữ lại thì
     * bảng tạm tính gọi báo giá theo món tự chọn và nhận về lỗi quá số khách.
     */
    if (patch.guestCount !== undefined && form.tuChonMon && Number(patch.guestCount) > KHACH_TOI_DA_TU_CHON) {
      dispatch(updateForm({ ...patch, tuChonMon: false, monTuChon: [], noPackage: false }));
      return;
    }
    dispatch(updateForm(patch));
  };

  // Khách đã đăng nhập thì khỏi gõ lại tên, số điện thoại và email
  useTuDienThongTinKhach(form, set);

  // Chỉ báo lỗi sau khi khách bấm Tiếp tục, tránh vừa mở form đã thấy chữ đỏ
  const [showErrors, setShowErrors] = useState(false);
  const errors = showErrors ? clientErrors : {};

  const next = () => {
    if (Object.keys(clientErrors).length === 0) {
      setShowErrors(false);
      dispatch(goToStep(step + 1));
    } else {
      setShowErrors(true);
    }
  };

  const handleSubmit = (event) => {
    event.preventDefault();
    if (Object.keys(clientErrors).length > 0) {
      setShowErrors(true);
      return;
    }
    // noPackage chỉ là cờ của giao diện, backend nhận biết qua packageId để trống
    const { noPackage, ...duLieu } = form;
    dispatch(
      submitBooking({
        ...duLieu,
        packageId: noPackage ? null : duLieu.packageId,
        monTuChon: duLieu.tuChonMon ? duLieu.monTuChon : null,
        guestCount: Number(form.guestCount),
        customerEmail: form.customerEmail || null,
        note: form.note || null,
      }),
    );
  };

  if (submitStatus === 'succeeded' && result) {
    return <SuccessPanel result={result} onReset={() => dispatch(resetBooking())} />;
  }

  return (
    <section className="section">
      <div className="wrap">
        <div className="section-head center">
          <div className="eyebrow center">{t('booking.eyebrow')}</div>
          <h2>{t('booking.title')}</h2>
          <p className="muted">
            {t('booking.desc')}
          </p>
        </div>

        <div className="grid grid-2" style={{ alignItems: 'start' }}>
          <div className="card">
            <div className="card-body">
              <div className="steps">
                {STEP_KEYS.map((khoa, index) => (
                  <div
                    key={khoa}
                    className={`step ${step === index + 1 ? 'on' : ''} ${step > index + 1 ? 'done' : ''}`}
                  >
                    {t(khoa)}
                  </div>
                ))}
              </div>

              {(error || quoteError) && <ErrorBlock message={error || quoteError} />}

              <form onSubmit={handleSubmit} noValidate>
                {step === 1 && (
                  <StepEvent form={form} set={set} options={options} errors={errors} rules={rules} />
                )}
                {step === 2 && (
                  <StepChoices
                    form={form}
                    set={set}
                    spaces={spaces.items}
                    packages={packages.items}
                    errors={errors}
                    slotHours={slotHours}
                    fullDayHours={rules?.fullDayPackageHours}
                    tinhTrangTrong={tinhTrangTrong}
                  />
                )}
                {step === 3 && (
                  <StepContact form={form} set={set} errors={{ ...errors, ...fieldErrors }} />
                )}

                <div className="fnav">
                  {step > 1 ? (
                    <button type="button" className="btn btn-ghost" onClick={() => dispatch(goToStep(step - 1))} data-test="prev-step">
                      {t('booking.back')}
                    </button>
                  ) : (
                    <span />
                  )}

                  {/*
                    Hai nút phải mang key khác nhau, không phải cho đẹp.
                    Thiếu key thì React thấy cùng một thẻ button ở cùng chỗ nên giữ nguyên
                    thẻ cũ, chỉ đổi type từ button sang submit. Khách bấm Tiếp tục ở bước 2:
                    React chuyển sang bước 3 và đổi nút xong trước khi trình duyệt thực hiện
                    hành vi mặc định của cú bấm, lúc đó nút đã là submit nên form bị gửi
                    luôn. Khách đã đăng nhập thì bước 3 được điền sẵn hợp lệ, thế là đơn đi
                    mà khách chưa kịp xem lại thông tin liên hệ. Key khác nhau buộc React bỏ
                    thẻ cũ và dựng thẻ mới, nên cú bấm Tiếp tục không bao giờ rơi vào nút gửi.
                  */}
                  {step < 3 ? (
                    <button key="tiep-tuc" type="button" className="btn btn-dark" onClick={next} data-test="next-step">
                      {t('booking.next')}
                    </button>
                  ) : nguoiDung ? (
                    <button key="gui-don" type="submit" className="btn btn-gold" disabled={submitStatus === 'loading'} data-test="submit-booking">
                      {submitStatus === 'loading' ? t('booking.sending') : t('booking.submit')}
                    </button>
                  ) : null}
                </div>

                {/*
                  Chặn ở bước ba, không chặn ngay từ bước một.
                  Khách vẫn được chọn không gian, gói tiệc và xem bảng tạm tính rồi mới
                  phải đăng nhập — đó là lúc họ đã thấy giá và có lý do để lập tài khoản.
                */}
                {step === 3 && !nguoiDung && <CanDangNhap />}
              </form>
            </div>
          </div>

          <EstimatePanel quote={quote} loading={quoteStatus === 'loading'} />
        </div>
      </div>
    </section>
  );
}

// Bước 1: chọn loại sự kiện, ngày và số khách
function StepEvent({ form, set, options, errors, rules }) {
  const { t, lang } = useI18n();
  const nhanTuyChon = (o) => (lang === 'en' && o.labelEn ? o.labelEn : o.label);

  return (
    <>
      <div className="fgroup">
        <label htmlFor="eventType">{t('booking.eventType')}</label>
        <select
          id="eventType"
          data-test="event-type"
          value={form.eventType}
          onChange={(e) => set({ eventType: e.target.value })}
        >
          <option value="">{t('booking.chooseType')}</option>
          {options.eventTypes.map((type) => (
            <option key={type.value} value={type.value}>
              {nhanTuyChon(type)}
            </option>
          ))}
        </select>
        {errors.eventType && <div className="err" data-test="error-event-type">{errors.eventType}</div>}
      </div>

      <div className="form-row">
        <div className="fgroup">
          <label htmlFor="eventDate">{t('booking.eventDate')}</label>
          <input
            id="eventDate"
            data-test="event-date"
            type="date"
            min={earliestDate(leadTimeDays(rules, form.guestCount))}
            value={form.eventDate}
            onChange={(e) => set({ eventDate: e.target.value })}
          />
          {errors.eventDate && <div className="err" data-test="error-event-date">{errors.eventDate}</div>}
        </div>

        <div className="fgroup">
          <label htmlFor="timeSlot">{t('booking.timeSlot')}</label>
          <select id="timeSlot" data-test="time-slot" value={form.timeSlot} onChange={(e) => set({ timeSlot: e.target.value })}>
            {options.timeSlots.map((slot) => (
              <option key={slot.value} value={slot.value}>
                {nhanTuyChon(slot)}
              </option>
            ))}
          </select>
        </div>

        <div className="fgroup">
          <label htmlFor="guestCount">{t('booking.guestCount')}</label>
          <input
            id="guestCount"
            data-test="guest-count"
            type="number"
            min="10"
            max="800"
            placeholder={t('booking.guestPlaceholder')}
            value={form.guestCount}
            onChange={(e) => set({ guestCount: e.target.value })}
          />
          {errors.guestCount && <div className="err" data-test="error-guest-count">{errors.guestCount}</div>}
        </div>
      </div>
    </>
  );
}

/*
 * Số khách tối đa còn được tự chọn món. Phải khớp với SO_KHACH_TOI_DA_TU_CHON ở máy chủ:
 * đây chỉ là lớp báo trước cho khách, máy chủ vẫn kiểm lại lúc gửi đơn.
 */
const KHACH_TOI_DA_TU_CHON = 40;

// Bước 2: chọn không gian và gói tiệc
function StepChoices({ form, set, spaces, packages, errors, slotHours, fullDayHours, tinhTrangTrong }) {
  /* Bước này là thành phần riêng nên phải tự lấy dispatch, không dùng được của trang cha. */
  const dispatch = useDispatch();
  const guests = Number(form.guestCount) || 0;
  const { t, tDb } = useI18n();
  const dd = useDinhDang();

  return (
    <>
      <SuggestionBox
        guestCount={form.guestCount}
        eventType={form.eventType}
        eventDate={form.eventDate}
        onPick={(spaceId, packageId) => set({ spaceId, packageId, noPackage: false })}
      />

      <div className="fgroup">
        <label>{t('booking.chooseSpace')}</label>
        <div className="picks">
          {spaces.map((space) => {
            // Chỉ chặn khi vượt sức chứa. Khách ít hơn mức tối thiểu vẫn đặt được,
            // mức tính tiền do backend quyết định và ghi rõ trong bảng tạm tính.
            const fits = guests === 0 || guests <= space.capacityMax;
            const belowMinimum = guests > 0 && guests < space.capacityMin;

            /*
             * Buổi khách đang chọn đã có tiệc, hoặc cả ngày đã cho thuê trọn.
             *
             * Chỉ báo chứ không khóa nút. Đây là ảnh chụp tình trạng lúc mở trang, mà trong
             * lúc khách điền form có thể có đơn vừa bị hủy làm buổi đó trống trở lại. Khóa
             * theo ảnh chụp cũ thì chặn oan khách. Máy chủ vẫn kiểm tra lại lúc gửi đơn nên
             * không có cách nào đặt trùng lọt qua được.
             */
            const trong = tinhTrangTrong[space.id];
            const kinBuoiNay = !!trong && (trong.kinCaNgay
              || (!!form.timeSlot && trong.buoiDaKin.includes(form.timeSlot)));
            return (
              <button
                key={space.id}
                type="button"
                className={`pick ${form.spaceId === space.id ? 'sel' : ''}`}
                onClick={() => set({ spaceId: space.id })}
                data-test="space-pick"
                disabled={!fits}
                title={fits
                  ? (kinBuoiNay ? t('booking.spaceBusyTitle') : '')
                  : t('booking.spaceTooSmall', { max: space.capacityMax })}
                style={fits ? undefined : { opacity: 0.45, cursor: 'not-allowed' }}
              >
                <span className="t">{tDb(space, 'name')}</span>
                <span className="s">
                  {t('spaceDetail.guestRange', { min: space.capacityMin, max: space.capacityMax })}
                  {' · '}{dd.tien(space.rentalFee)}
                  {belowMinimum && t('booking.belowMinimum')}
                </span>
                {kinBuoiNay && (
                  <span className="s" style={{ color: 'var(--danger)' }} data-test="space-busy">
                    {trong.kinCaNgay ? t('booking.bookedAllDay') : t('booking.bookedThisSlot')}
                  </span>
                )}
              </button>
            );
          })}
        </div>
        {errors.spaceId && <div className="err" data-test="error-space">{errors.spaceId}</div>}
      </div>

      <div className="fgroup">
        <label>{t('booking.choosePackage')}</label>
        <div className="picks">
          {packages.map((pkg) => {
            const fits = packageFitsSlot(pkg, slotHours, fullDayHours);
            return (
              <button
                key={pkg.id}
                type="button"
                className={`pick ${form.packageId === pkg.id ? 'sel' : ''}`}
                onClick={() => set({ packageId: pkg.id, noPackage: false, tuChonMon: false, monTuChon: [] })}
                data-test="package-pick"
                disabled={!fits}
                title={fits ? '' : t('booking.packageTooLong', { gio: pkg.hoursIncluded })}
                style={fits ? undefined : { opacity: 0.45, cursor: 'not-allowed' }}
              >
                <span className="t">{tDb(pkg, 'name')}</span>
                <span className="s">{dd.tien(pkg.pricePerTable)} / {t('packages.perTable')}</span>
              </button>
            );
          })}
          {/* Khách chỉ cần mặt bằng: tự lo ăn uống, hoặc sự kiện không có tiệc */}
          <button
            type="button"
            className={`pick ${form.noPackage && !form.packageId && !form.tuChonMon ? 'sel' : ''}`}
            onClick={() => set({ packageId: null, noPackage: true, tuChonMon: false, monTuChon: [] })}
            data-test="no-package-pick"
          >
            <span className="t">{t('booking.noPackage')}</span>
            <span className="s">{t('booking.noPackageDesc')}</span>
          </button>

          {/* Tiệc nhỏ: không lấy gói cố định mà tự chọn từng món, trả tiền theo đúng phần đã gọi */}
          {guests > 0 && guests <= KHACH_TOI_DA_TU_CHON && (
            <button
              type="button"
              className={`pick ${form.tuChonMon ? 'sel' : ''}`}
              onClick={() => set({ packageId: null, noPackage: true, tuChonMon: true })}
              data-test="custom-menu-pick"
            >
              <span className="t">{t('booking.tuChonMon')}</span>
              <span className="s">{t('booking.tuChonMonDesc')}</span>
            </button>
          )}
        </div>

        {form.tuChonMon && (
          <ChonMonTuChon
            soKhach={guests}
            gioiHanKhach={KHACH_TOI_DA_TU_CHON}
            daChon={form.monTuChon || []}
            onDoiSo={(dishId, buoc) => dispatch(doiSoPhanMon({ dishId, buoc }))}
          />
        )}
        {errors.packageId && <div className="err" data-test="error-package">{errors.packageId}</div>}
      </div>
    </>
  );
}

// Bước 3: nhập thông tin liên hệ
function StepContact({ form, set, errors }) {
  const { t } = useI18n();

  return (
    <>
      <div className="form-row">
        <div className="fgroup">
          <label htmlFor="customerName">{t('booking.customerName')}</label>
          <input
            id="customerName"
            data-test="customer-name"
            value={form.customerName}
            placeholder={t('booking.namePlaceholder')}
            onChange={(e) => set({ customerName: e.target.value })}
          />
          {errors.customerName && <div className="err" data-test="error-customer-name">{errors.customerName}</div>}
        </div>

        <div className="fgroup">
          <label htmlFor="customerPhone">{t('booking.customerPhone')}</label>
          <input
            id="customerPhone"
            data-test="customer-phone"
            type="tel"
            value={form.customerPhone}
            placeholder="09xx xxx xxx"
            onChange={(e) => set({ customerPhone: e.target.value })}
          />
          {errors.customerPhone && <div className="err" data-test="error-customer-phone">{errors.customerPhone}</div>}
        </div>
      </div>

      <div className="fgroup">
        <label htmlFor="customerEmail">Email</label>
        <input
          id="customerEmail"
          data-test="customer-email"
          type="email"
          value={form.customerEmail}
          placeholder="ban@email.com"
          onChange={(e) => set({ customerEmail: e.target.value })}
        />
        {errors.customerEmail && <div className="err">{errors.customerEmail}</div>}
      </div>

      <div className="fgroup">
        <label htmlFor="note">{t('booking.note')}</label>
        <textarea
          id="note"
          value={form.note}
          placeholder={t('booking.notePlaceholder')}
          onChange={(e) => set({ note: e.target.value })}
        />
      </div>
    </>
  );
}

// Khối tạm tính hiện bên phải form
function EstimatePanel({ quote, loading }) {
  const { t, lang } = useI18n();
  const dd = useDinhDang();
  const quyTac = (lang === 'en' && quote?.appliedRulesEn?.length ? quote.appliedRulesEn : quote?.appliedRules) || [];

  return (
    <aside className="estimate">
      <h3 style={{ color: 'var(--gold-light)', marginBottom: 16 }}>{t('booking.estimateTitle')}</h3>

      {!quote && !loading && (
        <p style={{ opacity: 0.75, fontSize: '0.9rem' }}>
          {t('booking.estimateHint')}
        </p>
      )}

      {loading && <p style={{ opacity: 0.75 }}>{t('booking.calculating')}</p>}

      {quote && (
        <>
          {/*
            * Số mâm và đơn giá mâm chỉ có nghĩa với gói tiệc. Đơn chỉ thuê không gian
            * không có hai dòng này, mà thực đơn tự chọn cũng không: khách trả theo phần
            * đã gọi chứ không theo mâm.
            */}
          {Number(quote.tableCount) > 0 && (
            <>
              <div className="est-row">
                <span>{t('booking.tableCount')}</span>
                <span data-test="table-count">{t('booking.tables', { n: quote.tableCount })}</span>
              </div>
              <div className="est-row">
                <span>{t('booking.unitPrice')}</span>
                <span data-test="unit-price">{dd.tien(quote.unitPrice)}</span>
              </div>
            </>
          )}
          {/*
            * Tiền ăn hiện bất cứ khi nào có, kể cả khi không theo mâm. Trước đây dòng này
            * nằm chung khối với số mâm nên thực đơn tự chọn có tiền ăn mà khách không thấy,
            * chỉ thấy tổng cuối cùng.
            */}
          {Number(quote.foodAmount) > 0 && (
            <div className="est-row">
              <span>{t('booking.foodAmount')}</span>
              <span data-test="food-total">{dd.tien(quote.foodAmount)}</span>
            </div>
          )}
          <div className="est-row">
            <span>{t('booking.spaceFee')}</span>
            <span data-test="rental-fee">{Number(quote.spaceFee) === 0 ? t('track.free') : dd.tien(quote.spaceFee)}</span>
          </div>
          {Number(quote.discountAmount) > 0 && (
            <div className="est-row">
              <span>{t('booking.discount')}</span>
              <span data-test="discount">− {dd.tien(quote.discountAmount)}</span>
            </div>
          )}
          <div className="est-row">
            <span>{t('booking.vat', { ti: Number(quote.vatRate) * 100 })}</span>
            <span data-test="vat">{dd.tien(quote.vatAmount)}</span>
          </div>

          <div className="est-total">
            <span>{t('booking.subtotal')}</span>
            <span className="val" data-test="grand-total">{dd.tien(quote.totalAmount)}</span>
          </div>

          <div className="est-row" style={{ borderBottom: 'none' }}>
            <span>{t('booking.deposit')}</span>
            <span data-test="deposit">{dd.tien(quote.depositAmount)}</span>
          </div>

          {quyTac.length > 0 && (
            <ul className="est-rules" data-test="price-rules">
              {quyTac.map((rule) => (
                <li key={rule}>{rule}</li>
              ))}
            </ul>
          )}
        </>
      )}
    </aside>
  );
}

// Màn hình báo gửi yêu cầu thành công
function SuccessPanel({ result, onReset }) {
  const { t, tDb, lang } = useI18n();
  const dd = useDinhDang();
  const nhan = (viet, anh) => (lang === 'en' && anh ? anh : viet);

  return (
    <section className="section">
      <div className="wrap" style={{ maxWidth: 720 }}>
        <div className="card">
          <div className="card-body center">
            <div style={{ fontSize: '3rem' }}>✅</div>
            <h2>{t('booking.doneTitle')}</h2>
            <p className="muted" style={{ marginBottom: 24 }}>
              {t('booking.donePrefix')} <strong data-test="booking-code">{result.code}</strong>{t('booking.doneSuffix')}
            </p>

            <table>
              <tbody>
                <tr>
                  <th>{t('track.eventType')}</th>
                  <td>{nhan(result.eventTypeLabel, result.eventTypeLabelEn)}</td>
                </tr>
                <tr>
                  <th>{t('track.dateSlot')}</th>
                  <td>
                    {dd.ngay(result.eventDate)} · {nhan(result.timeSlotLabel, result.timeSlotLabelEn)}
                  </td>
                </tr>
                <tr>
                  <th>{t('track.guests')}</th>
                  <td>
                    {result.tableCount > 0
                      ? t('track.guestsWithTables', { khach: result.guestCount, mam: result.tableCount })
                      : t('common.guests', { n: result.guestCount })}
                  </td>
                </tr>
                <tr>
                  <th>{t('track.space')}</th>
                  <td>{tDb(result, 'spaceName')}</td>
                </tr>
                <tr>
                  <th>{t('track.package')}</th>
                  <td>{tDb(result, 'packageName')}</td>
                </tr>
                <tr>
                  <th>{t('booking.subtotal')}</th>
                  <td>
                    <strong>{dd.tien(result.totalAmount)}</strong>
                  </td>
                </tr>
              </tbody>
            </table>

            <div style={{ display: 'flex', gap: 12, justifyContent: 'center', marginTop: 24 }}>
              <button type="button" className="btn btn-outline" onClick={onReset}>
                {t('booking.sendAnother')}
              </button>
              <Link to={`/tra-cuu?code=${result.code}`} className="btn btn-outline">
                {t('booking.lookup')}
              </Link>
              {/* Đóng cọc là việc tiếp theo khách phải làm, để nút đó nổi nhất */}
              <Link to={`/thanh-toan?ma=${result.code}`} className="btn btn-gold" data-test="go-pay">
                {t('booking.payDeposit')}
              </Link>
            </div>
          </div>
        </div>
      </div>
    </section>
  );
}
