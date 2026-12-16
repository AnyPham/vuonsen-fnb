package vn.vuonsen.fnb.modules.menu.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

// Dữ liệu thêm hoặc sửa một món ăn từ trang quản trị
public record DishRequest(
        @NotNull Long categoryId,
        @NotBlank @Size(max = 160) String name,
        @Size(max = 500) String description,
        @DecimalMin("0") BigDecimal price,
        @Size(max = 60) String priceNote,
        @Size(max = 500) String imageUrl,
        Boolean bestSeller,
        Boolean available,
        Integer sortOrder,
        // Dấu món chay do quản trị tích tay; bỏ trống khi sửa thì giữ nguyên giá trị cũ
        Boolean vegetarian
) {
    public DishRequest(Long categoryId, String name, String description, BigDecimal price,
                       String priceNote, String imageUrl, Boolean bestSeller, Boolean available,
                       Integer sortOrder) {
        this(categoryId, name, description, price, priceNote, imageUrl, bestSeller, available,
                sortOrder, null);
    }
}
