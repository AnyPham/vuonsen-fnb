package vn.vuonsen.fnb.modules.menu;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import vn.vuonsen.fnb.common.exception.ResourceNotFoundException;
import vn.vuonsen.fnb.modules.assistant.hanhvi.GhiNhanHanhViService;
import vn.vuonsen.fnb.modules.assistant.hanhvi.LuotXem;
import vn.vuonsen.fnb.modules.menu.dto.CategoryResponse;
import vn.vuonsen.fnb.modules.menu.dto.DishDetailResponse;
import vn.vuonsen.fnb.modules.menu.dto.DishResponse;
import vn.vuonsen.fnb.security.AppUserDetails;

import java.util.List;

// API thực đơn: lấy danh mục để dựng tab, lấy món theo từng tab
@RestController
@RequestMapping("/api/v1/menu")
@RequiredArgsConstructor
@Tag(name = "4. Thực đơn")
public class MenuController {

    private final DishRepository dishRepository;
    private final DishCategoryRepository categoryRepository;
    private final GhiNhanHanhViService ghiNhanHanhVi;

    @GetMapping("/categories")
    @Operation(summary = "Danh mục món ăn, dùng để dựng tab")
    public ResponseEntity<List<CategoryResponse>> categories() {
        return ResponseEntity.ok(categoryRepository.findByActiveTrueOrderBySortOrderAsc()
                .stream().map(CategoryResponse::from).toList());
    }

    @GetMapping("/dishes")
    @Transactional(readOnly = true)
    @Operation(summary = "Danh sách món ăn, lọc theo danh mục, từ khóa và món chay")
    public ResponseEntity<List<DishResponse>> dishes(
            @RequestParam(required = false) String category,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) Boolean vegetarian) {
        return ResponseEntity.ok(dishRepository.search(category, keyword, vegetarian)
                .stream().map(DishResponse::from).toList());
    }

    /*
     * Mở trang chi tiết một món là một tín hiệu quan tâm, ghi lại như với không gian để gợi ý
     * món trên trang chủ dùng tới. Slug sai thì ném lỗi trước, khỏi ghi lượt xem cho món không có.
     */
    @GetMapping("/dishes/{slug}")
    @Transactional(readOnly = true)
    @Operation(summary = "Chi tiết một món: nguyên liệu, cách chế biến, lưu ý khi đặt")
    public ResponseEntity<DishDetailResponse> detail(@PathVariable String slug,
                                                     @AuthenticationPrincipal AppUserDetails principal) {
        DishDetailResponse mon = dishRepository.findBySlugForDetail(slug)
                .map(DishDetailResponse::from)
                .orElseThrow(() -> ResourceNotFoundException.of("món ăn", slug));
        ghiNhanHanhVi.ghiLuotXem(principal == null ? null : principal.getUserId(),
                LuotXem.LoaiDoiTuong.MON_AN, mon.id());
        return ResponseEntity.ok(mon);
    }

    @GetMapping("/best-sellers")
    @Transactional(readOnly = true)
    @Operation(summary = "Các món được gọi nhiều nhất")
    public ResponseEntity<List<DishResponse>> bestSellers() {
        return ResponseEntity.ok(dishRepository.findByBestSellerTrueAndAvailableTrueOrderBySortOrderAsc()
                .stream().map(DishResponse::from).toList());
    }
}
