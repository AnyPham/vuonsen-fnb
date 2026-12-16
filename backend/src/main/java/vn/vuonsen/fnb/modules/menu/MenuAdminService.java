package vn.vuonsen.fnb.modules.menu;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import vn.vuonsen.fnb.common.exception.BusinessException;
import vn.vuonsen.fnb.common.exception.ResourceNotFoundException;
import vn.vuonsen.fnb.modules.menu.dto.DishAdminResponse;

import java.text.Normalizer;
import vn.vuonsen.fnb.modules.menu.dto.DishRequest;

import java.util.List;

// Thêm, sửa, ngừng bán món ăn từ trang quản trị
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MenuAdminService {

    private final DishRepository dishRepository;
    private final DishCategoryRepository categoryRepository;

    // Trang quản trị xem cả món đã ngừng bán, khác với thực đơn của khách
    public List<DishAdminResponse> listAll() {
        return dishRepository.findAllWithCategory().stream()
                .map(DishAdminResponse::from)
                .toList();
    }

    @Transactional
    public DishAdminResponse create(DishRequest request) {
        Dish dish = new Dish();
        apply(dish, request);
        return DishAdminResponse.from(dishRepository.save(dish));
    }

    @Transactional
    public DishAdminResponse update(Long id, DishRequest request) {
        Dish dish = getEntity(id);
        apply(dish, request);
        return DishAdminResponse.from(dishRepository.save(dish));
    }

    // Ngừng bán chứ không xóa hẳn, vì các đơn cũ vẫn cần tên món để tra cứu
    @Transactional
    public void deactivate(Long id) {
        Dish dish = getEntity(id);
        dish.setAvailable(false);
        dishRepository.save(dish);
    }

    /*
     * Xóa hẳn khỏi cơ sở dữ liệu, khác với ngừng bán.
     *
     * Dùng cho hai việc: quản trị tạo nhầm một món rồi muốn dọn sạch, và bộ kiểm thử tự
     * động tự dọn những món nó tạo ra. Trước khi có hàm này, mỗi lần chạy kiểm thử lại đẻ
     * thêm vài món tên kiểu "Món thử giá 317610324460300" nằm lẫn trong thực đơn thật,
     * khách vào web cũng đọc thấy.
     *
     * Chặn khi món đã từng nằm trong một đơn: hóa đơn cũ vẫn phải tra ra được tên món,
     * xóa đi thì đơn cũ mất thông tin. Trường hợp đó dùng ngừng bán.
     */
    @Transactional
    public void deletePermanently(Long id) {
        Dish dish = getEntity(id);
        long soLanDat = dishRepository.demLanDuocDat(id);
        if (soLanDat > 0) {
            throw new BusinessException(
                    "Món \"%s\" đã nằm trong %d đơn nên không xóa hẳn được. Hãy dùng chức năng ngừng bán."
                            .formatted(dish.getName(), soLanDat));
        }
        dishRepository.delete(dish);
    }

    private Dish getEntity(Long id) {
        return dishRepository.findById(id)
                .orElseThrow(() -> ResourceNotFoundException.of("món ăn", id));
    }

    private void apply(Dish dish, DishRequest r) {
        // Món tính giá linh hoạt thì để trống giá nhưng phải ghi chú cách tính,
        // nếu không khách sẽ không biết món đó bao nhiêu tiền
        if (r.price() == null && (r.priceNote() == null || r.priceNote().isBlank())) {
            throw new BusinessException("Món chưa có giá thì phải ghi chú cách tính giá");
        }

        DishCategory category = categoryRepository.findById(r.categoryId())
                .orElseThrow(() -> ResourceNotFoundException.of("danh mục món", r.categoryId()));

        dish.setCategory(category);
        dish.setName(r.name());
        dish.setSlug(sinhSlug(r.name(), dish.getId()));
        dish.setDescription(r.description());
        dish.setPrice(r.price());
        dish.setPriceNote(r.priceNote());
        dish.setImageUrl(r.imageUrl());
        dish.setBestSeller(r.bestSeller() != null && r.bestSeller());
        dish.setAvailable(r.available() == null || r.available());
        dish.setSortOrder(r.sortOrder() == null ? 0 : r.sortOrder());
        if (r.vegetarian() != null) {
            dish.setVegetarian(r.vegetarian());
        }
    }

    /*
     * Dựng đường dẫn từ tên món: bỏ dấu tiếng Việt, đổi khoảng trắng thành gạch nối.
     *
     * Trùng tên thì nối thêm mã món phía sau. Không dùng số ngẫu nhiên vì đường dẫn
     * cần ổn định, sửa tên món xong mở lại vẫn phải ra đúng trang đó.
     */
    private String sinhSlug(String ten, Long id) {
        String goc = Normalizer.normalize(ten, Normalizer.Form.NFD)
                .replaceAll("\\p{InCombiningDiacriticalMarks}+", "")
                .replace('đ', 'd').replace('Đ', 'D')
                .toLowerCase()
                .replaceAll("[^a-z0-9]+", "-")
                .replaceAll("^-|-$", "");

        var trung = dishRepository.findBySlugForDetail(goc);
        if (trung.isPresent() && !trung.get().getId().equals(id)) {
            return goc + "-" + (id == null ? System.currentTimeMillis() % 10000 : id);
        }
        return goc;
    }
}
