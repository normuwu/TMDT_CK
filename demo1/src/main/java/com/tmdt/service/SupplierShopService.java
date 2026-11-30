package com.tmdt.service;

import com.tmdt.dao.SupplierShopDAO;
import com.tmdt.model.PageResult;
import com.tmdt.model.SupplierShop;

import java.sql.SQLException;
import java.util.Optional;

/** Nghiệp vụ danh sách / chi tiết gian hàng. Lỗi DB -> IllegalStateException. */
public class SupplierShopService {

    public static final int PAGE_SIZE = 9;

    private final SupplierShopDAO shopDAO = new SupplierShopDAO();

    public PageResult<SupplierShop> search(String keyword, Integer materialId, int page) {
        try {
            return shopDAO.search(keyword, materialId, page, PAGE_SIZE);
        } catch (SQLException e) {
            throw new IllegalStateException("Không tải được danh sách nhà cung cấp", e);
        }
    }

    public Optional<SupplierShop> find(int supplierId) {
        try {
            return shopDAO.findById(supplierId);
        } catch (SQLException e) {
            throw new IllegalStateException("Không tải được gian hàng", e);
        }
    }
}
