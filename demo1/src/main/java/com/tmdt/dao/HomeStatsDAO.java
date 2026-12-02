package com.tmdt.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;

import static com.tmdt.util.DBConnection.getConnection;

/**
 * Số liệu tổng hợp cho trang chủ, đọc trực tiếp từ database:
 *   - số xưởng in đang hoạt động (supplier_profiles ACTIVE + có shop ACTIVE),
 *   - điểm đánh giá trung bình và số đánh giá sản phẩm đang hiển thị.
 *
 * Trang chủ chỉ hiển thị các con số này khi thực sự có dữ liệu; không có số liệu giả.
 */
public class HomeStatsDAO {

    public record HomeStats(int activeSuppliers, double avgRating, int reviewCount) {
    }

    public HomeStats load() throws SQLException {
        final String sql = "SELECT "
                + "(SELECT COUNT(*) FROM supplier_profiles sp "
                + " WHERE sp.status = 'ACTIVE' AND EXISTS ("
                + "   SELECT 1 FROM shops sh WHERE sh.user_id = sp.user_id"
                + "   AND sh.status = 'ACTIVE')) AS suppliers, "
                + "(SELECT COUNT(*) FROM product_reviews r "
                + " WHERE r.status = 'VISIBLE') AS review_count, "
                + "(SELECT COALESCE(AVG(r.rating), 0) FROM product_reviews r "
                + " WHERE r.status = 'VISIBLE') AS avg_rating";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (!rs.next()) {
                return new HomeStats(0, 0, 0);
            }
            return new HomeStats(rs.getInt("suppliers"),
                    rs.getDouble("avg_rating"),
                    rs.getInt("review_count"));
        }
    }
}
