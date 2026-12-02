package com.tmdt.dao;

import com.tmdt.model.PageResult;
import com.tmdt.model.SupplierShop;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static com.tmdt.util.DBConnection.getConnection;

/**
 * Đọc danh sách / chi tiết gian hàng cho khách hàng.
 *
 * Nguồn dữ liệu chính là supplier_profiles (hồ sơ xưởng, có avg_rating,
 * review_count, address, logo_url) và products (đếm sản phẩm đang bán).
 * shops.shop_id được lấy qua user_id — KHÔNG giả định supplier_id = shop_id.
 * Chỉ trả về xưởng có status = 'ACTIVE'.
 */
public class SupplierShopDAO {

    private static final String COLUMNS =
            "SELECT sp.supplier_id, sp.shop_name, sp.description, sp.address, sp.logo_url, "
                    + "COALESCE(sp.avg_rating, 0) AS avg_rating, "
                    + "COALESCE(sp.review_count, 0) AS review_count, "
                    + "(SELECT MIN(sh.shop_id) FROM shops sh "
                    + " WHERE sh.user_id = sp.user_id AND sh.status = 'ACTIVE') AS shop_id, "
                    + "(SELECT COUNT(*) FROM products p "
                    + " WHERE p.supplier_id = sp.supplier_id AND p.status = 'ACTIVE') AS product_count "
                    + "FROM supplier_profiles sp ";

    public PageResult<SupplierShop> search(String keyword, Integer materialId,
                                           int page, int pageSize) throws SQLException {
        String kw = keyword == null ? "" : keyword.trim();
        int size = pageSize < 1 ? 9 : Math.min(pageSize, 48);

        List<Object> params = new ArrayList<>();
        String where = where(kw, materialId, params);

        try (Connection conn = getConnection()) {
            long total;
            try (PreparedStatement ps = conn.prepareStatement(
                    "SELECT COUNT(*) FROM supplier_profiles sp " + where)) {
                bind(ps, params);
                try (ResultSet rs = ps.executeQuery()) {
                    total = rs.next() ? rs.getLong(1) : 0L;
                }
            }

            int totalPages = total == 0 ? 1 : (int) ((total + size - 1) / size);
            int safePage = Math.min(Math.max(1, page), totalPages);

            String sql = COLUMNS + where
                    + " ORDER BY COALESCE(sp.avg_rating, 0) DESC, sp.review_count DESC, "
                    + "sp.shop_name ASC LIMIT ? OFFSET ?";
            List<SupplierShop> shops = new ArrayList<>();
            List<Object> listParams = new ArrayList<>(params);
            listParams.add(size);
            listParams.add((safePage - 1) * size);

            try (PreparedStatement ps = conn.prepareStatement(sql)) {
                bind(ps, listParams);
                try (ResultSet rs = ps.executeQuery()) {
                    while (rs.next()) {
                        shops.add(mapRow(rs));
                    }
                }
            }
            loadMaterialNames(conn, shops);
            return new PageResult<>(shops, safePage, size, total);
        }
    }

    /** Chi tiết một gian hàng đang hoạt động. */
    public Optional<SupplierShop> findById(int supplierId) throws SQLException {
        if (supplierId <= 0) return Optional.empty();
        String sql = COLUMNS + " WHERE sp.supplier_id = ? AND sp.status = 'ACTIVE'"
                + " AND EXISTS (SELECT 1 FROM shops sh WHERE sh.user_id = sp.user_id"
                + " AND sh.status = 'ACTIVE')";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, supplierId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return Optional.empty();
                SupplierShop shop = mapRow(rs);
                List<SupplierShop> one = List.of(shop);
                loadMaterialNames(conn, one);
                return Optional.of(shop);
            }
        }
    }

    // ------------------------------------------------------------------

    private static String where(String keyword, Integer materialId, List<Object> params) {
        // Chỉ hiện hồ sơ có shop ACTIVE thật sự: cùng điều kiện OrderService dùng khi
        // tạo đơn (shops.user_id = supplier_profiles.user_id), tránh khách thấy xưởng
        // nhưng không đặt được hàng.
        StringBuilder where = new StringBuilder(" WHERE sp.status = 'ACTIVE'")
                .append(" AND EXISTS (SELECT 1 FROM shops sh WHERE sh.user_id = sp.user_id")
                .append(" AND sh.status = 'ACTIVE')");
        if (!keyword.isEmpty()) {
            where.append(" AND (sp.shop_name LIKE ? OR sp.address LIKE ?)");
            String like = "%" + keyword + "%";
            params.add(like);
            params.add(like);
        }
        if (materialId != null && materialId > 0) {
            where.append(" AND EXISTS (SELECT 1 FROM products p "
                    + "JOIN product_materials pm ON pm.product_id = p.product_id "
                    + "WHERE p.supplier_id = sp.supplier_id AND p.status = 'ACTIVE' "
                    + "AND pm.material_id = ?)");
            params.add(materialId);
        }
        return where.toString();
    }

    private static SupplierShop mapRow(ResultSet rs) throws SQLException {
        SupplierShop shop = new SupplierShop();
        shop.setSupplierId(rs.getInt("supplier_id"));
        shop.setShopName(rs.getString("shop_name"));
        shop.setDescription(rs.getString("description"));
        shop.setAddress(rs.getString("address"));
        shop.setLogoUrl(rs.getString("logo_url"));
        shop.setAvgRating(rs.getBigDecimal("avg_rating") == null
                ? 0 : rs.getBigDecimal("avg_rating").doubleValue());
        shop.setReviewCount(rs.getInt("review_count"));
        shop.setShopId(rs.getInt("shop_id"));
        shop.setProductCount(rs.getLong("product_count"));
        return shop;
    }

    /** Nạp tên vật liệu đang bán của từng xưởng bằng một truy vấn. */
    private static void loadMaterialNames(Connection conn, List<SupplierShop> shops)
            throws SQLException {
        if (shops.isEmpty()) return;

        Map<Integer, SupplierShop> byId = new LinkedHashMap<>();
        for (SupplierShop shop : shops) byId.put(shop.getSupplierId(), shop);

        String placeholders = String.join(",", java.util.Collections.nCopies(byId.size(), "?"));
        String sql = "SELECT DISTINCT p.supplier_id, m.name "
                + "FROM products p "
                + "JOIN product_materials pm ON pm.product_id = p.product_id "
                + "JOIN materials m ON m.material_id = pm.material_id "
                + "WHERE p.status = 'ACTIVE' AND m.is_active = TRUE "
                + "AND p.supplier_id IN (" + placeholders + ") "
                + "ORDER BY m.name";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            int i = 1;
            for (Integer id : byId.keySet()) ps.setInt(i++, id);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    SupplierShop shop = byId.get(rs.getInt("supplier_id"));
                    if (shop == null) continue;
                    if (shop.getMaterialNames() == null) {
                        shop.setMaterialNames(new ArrayList<>());
                    }
                    shop.getMaterialNames().add(rs.getString("name"));
                }
            }
        }
        for (SupplierShop shop : shops) {
            if (shop.getMaterialNames() == null) shop.setMaterialNames(List.of());
        }
    }

    private static void bind(PreparedStatement ps, List<Object> params) throws SQLException {
        for (int i = 0; i < params.size(); i++) {
            ps.setObject(i + 1, params.get(i));
        }
    }
}
