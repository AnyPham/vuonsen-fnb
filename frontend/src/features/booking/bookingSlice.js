import { createAsyncThunk, createSlice } from '@reduxjs/toolkit';
import { bookingApi } from '@/api/endpoints';

// State của form đặt tiệc 3 bước.
// Tiền tạm tính luôn lấy từ API, không tự tính ở đây để tránh lệch số.

export const fetchOptions = createAsyncThunk('booking/options', async () => bookingApi.options());

export const fetchQuote = createAsyncThunk(
  'booking/quote',
  async (payload, { rejectWithValue }) => {
    try {
      return await bookingApi.quote(payload);
    } catch (error) {
      return rejectWithValue(error.message);
    }
  },
);

export const submitBooking = createAsyncThunk(
  'booking/submit',
  async (payload, { rejectWithValue }) => {
    try {
      return await bookingApi.create(payload);
    } catch (error) {
      return rejectWithValue({ message: error.message, fieldErrors: error.fieldErrors });
    }
  },
);

const emptyForm = {
  eventType: '',
  eventDate: '',
  timeSlot: 'EVENING',
  guestCount: '',
  spaceId: null,
  packageId: null,
  noPackage: false, // true khi khách chọn chỉ thuê không gian, không kèm gói tiệc
  customerName: '',
  customerPhone: '',
  customerEmail: '',
  note: '',
};

const bookingSlice = createSlice({
  name: 'booking',
  initialState: {
    step: 1,
    form: { ...emptyForm },
    options: { eventTypes: [], timeSlots: [] },
    quote: null,
    quoteStatus: 'idle',
    submitStatus: 'idle',
    result: null,
    error: null,
    /*
     * Lỗi lấy báo giá tách khỏi lỗi gửi đơn. Trước đây dùng chung error: phản hồi báo giá về
     * muộn (gọi sau 350 ms kể từ lúc chọn sảnh, gói) đặt error = null và xóa mất thông báo
     * máy chủ vừa từ chối đơn, ví dụ "đã có tiệc vào buổi bạn chọn". Khách bị từ chối mà
     * không thấy lý do. Bộ Selenium bắt được lỗi này ở ca TC-BOOKV-08 khi chạy trên CI.
     */
    quoteError: null,
    fieldErrors: null,
  },
  reducers: {
    updateForm: (state, action) => {
      state.form = { ...state.form, ...action.payload };
      // Khách đã sửa lại thông tin sau lần gửi bị từ chối thì thông báo cũ không còn đúng
      if (state.submitStatus === 'failed') {
        state.error = null;
        state.submitStatus = 'idle';
      }
    },
    /*
     * Đổi số phần của một món tự chọn.
     *
     * Phép cộng trừ nằm trong reducer chứ không ở thành phần giao diện. Lý do: khách bấm
     * dấu cộng ba lần liên tiếp thì cả ba lần cùng đọc một bản danh sách cũ trong closure
     * của lần vẽ lại trước, kết quả chỉ cộng được một phần. Reducer thì luôn chạy trên
     * trạng thái mới nhất nên không mất lần bấm nào.
     */
    doiSoPhanMon: (state, action) => {
      const { dishId, buoc } = action.payload;
      const ds = state.form.monTuChon || [];
      const cu = ds.find((d) => d.dishId === dishId);
      const moi = Math.max(0, Math.min(200, (cu ? cu.soLuong : 0) + buoc));
      const con = ds.filter((d) => d.dishId !== dishId);
      state.form.monTuChon = moi === 0 ? con : [...con, { dishId, soLuong: moi }];
    },
    /* Lựa chọn hiện tại chưa đủ để báo giá thì bỏ bảng cũ, tránh hiện con số của lựa chọn trước. */
    xoaBaoGia: (state) => {
      state.quote = null;
      state.quoteStatus = 'idle';
      state.quoteError = null;
    },
    goToStep: (state, action) => {
      state.step = Math.min(3, Math.max(1, action.payload));
    },
    resetBooking: (state) => {
      state.step = 1;
      state.form = { ...emptyForm };
      state.quote = null;
      state.quoteStatus = 'idle';
      state.submitStatus = 'idle';
      state.result = null;
      state.error = null;
      state.quoteError = null;
      state.fieldErrors = null;
    },
  },
  extraReducers: (builder) => {
    builder
      .addCase(fetchOptions.fulfilled, (state, action) => {
        state.options = action.payload;
      })
      .addCase(fetchQuote.pending, (state) => {
        state.quoteStatus = 'loading';
      })
      .addCase(fetchQuote.fulfilled, (state, action) => {
        state.quoteStatus = 'succeeded';
        state.quote = action.payload;
        state.quoteError = null;
      })
      .addCase(fetchQuote.rejected, (state, action) => {
        state.quoteStatus = 'failed';
        state.quote = null;
        state.quoteError = action.payload;
      })
      .addCase(submitBooking.pending, (state) => {
        state.submitStatus = 'loading';
        state.error = null;
        state.fieldErrors = null;
      })
      .addCase(submitBooking.fulfilled, (state, action) => {
        state.submitStatus = 'succeeded';
        state.result = action.payload;
      })
      .addCase(submitBooking.rejected, (state, action) => {
        state.submitStatus = 'failed';
        state.error = action.payload?.message;
        state.fieldErrors = action.payload?.fieldErrors;
      });
  },
});

export const { updateForm, doiSoPhanMon, goToStep, resetBooking, xoaBaoGia } = bookingSlice.actions;

export const selectBooking = (state) => state.booking;

export default bookingSlice.reducer;
