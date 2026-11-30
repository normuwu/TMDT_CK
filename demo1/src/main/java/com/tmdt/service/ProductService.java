package com.tmdt.service;

import com.tmdt.dao.CatalogDAO;
import com.tmdt.dao.ProductDAO;
import com.tmdt.model.FilterOption;
import com.tmdt.model.PageResult;
import com.tmdt.model.Product;
import com.tmdt.model.ProductFilter;

import java.sql.SQLException;
import java.util.List;

public class ProductService {

    private final ProductDAO productDAO = new ProductDAO();
    private final CatalogDAO catalogDAO = new CatalogDAO();

    public PageResult<Product> search(ProductFilter filter) {
        try {
            return productDAO.search(filter);
        } catch (SQLException e) {
            throw new IllegalStateException("Không tải được danh sách sản phẩm", e);
        }
    }

    // San pham moi nhat (trang chu)
    public List<Product> newest(int limit) {
        try {
            return productDAO.findNewest(limit);
        } catch (SQLException e) {
            throw new IllegalStateException("Không tải được sản phẩm mới nhất", e);
        }
    }

    // San pham ban chay (trang chu)
    public List<Product> bestSelling(int limit) {
        try {
            return productDAO.findBestSelling(limit);
        } catch (SQLException e) {
            throw new IllegalStateException("Không tải được sản phẩm bán chạy", e);
        }
    }

    public List<FilterOption> categories() {
        try {
            return catalogDAO.findActiveCategories();
        } catch (SQLException e) {
            throw new IllegalStateException("Không tải được danh mục", e);
        }
    }

    public List<FilterOption> materials() {
        try {
            return catalogDAO.findActiveMaterials();
        } catch (SQLException e) {
            throw new IllegalStateException("Không tải được vật liệu", e);
        }
    }

    public List<FilterOption> suppliers() {
        try {
            return catalogDAO.findActiveSuppliers();
        } catch (SQLException e) {
            throw new IllegalStateException("Không tải được nhà cung cấp", e);
        }
    }

    /** Sản phẩm liên quan: gợi ý theo hành vi nếu đã đăng nhập, ngược lại là bán chạy. */
    public List<Product> recommendationsFor(Integer userId, Integer excludeProductId) {
        try {
            if (userId != null) {
                return productDAO.findRecommendedForUser(userId, excludeProductId, 8);
            }
            return productDAO.findBestsellers(8);
        } catch (SQLException e) {
            throw new IllegalStateException("Không tải được sản phẩm liên quan", e);
        }
    }
}