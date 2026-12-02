package com.tmdt.dao;

import com.tmdt.model.Promotion;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.util.Locale;
import java.util.Optional;

import static com.tmdt.util.DBConnection.getConnection;

/**
 * Pure JDBC cho bảng promotions (đã có sẵn trong schema tmdt).
 *
 * Đọc ngoài transaction: tự lấy connection từ pool.
 * Đọc/ghi trong lúc đặt hàng: nhận Connection của OrderService để khóa dòng mã
 * (SELECT ... FOR UPDATE) và tăng lượt dùng cùng một transaction.
 */
public class PromotionDAO {

    private static final String COLUMNS =
            "promotion_id, shop_id, code, promotion_name, discount_type, discount_value, "
                    + "max_discount_amount, min_order_value, usage_limit, used_count, "
                    + "start_date, end_date, is_active";

    /** Mã khuyến mãi theo code (không phân biệt hoa thường — DB dùng collation *_ci). */
    public Optional<Promotion> findByCode(String rawCode) throws SQLException {
        try (Connection conn = getConnection()) {
            return findByCode(conn, rawCode, false);
        }
    }

    /**
     * @param forUpdate true khi gọi trong transaction đặt hàng: khóa dòng mã để
     *                  hai đơn đồng thời không cùng vượt usage_limit.
     */
    public Optional<Promotion> findByCode(Connection conn, String rawCode, boolean forUpdate)
            throws SQLException {
        String code = normalizeCode(rawCode);
        if (code.isEmpty()) return Optional.empty();

        String sql = "SELECT " + COLUMNS + " FROM promotions WHERE code = ?"
                + (forUpdate ? " FOR UPDATE" : "");
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, code);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    /**
     * Tăng used_count đúng 1 lượt, chỉ khi còn lượt.
     * Câu UPDATE có điều kiện nên an toàn khi nhiều đơn đặt cùng lúc.
     *
     * @return true nếu đã tăng được (mã còn lượt), false nếu đã hết lượt
     */
    public boolean incrementUsedCount(Connection conn, int promotionId) throws SQLException {
        final String sql = "UPDATE promotions SET used_count = used_count + 1 "
                + "WHERE promotion_id = ? AND is_active = 1 "
                + "AND (usage_limit IS NULL OR used_count < usage_limit)";
        try (PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, promotionId);
            return ps.executeUpdate() == 1;
        }
    }

    /**
     * Ghi nhận MỘT lượt dùng mã cho toàn bộ lần đặt hàng (có thể tách thành nhiều
     * đơn theo xưởng). Nhờ đó khi hủy đơn chỉ hoàn đúng một lượt, không hoàn theo
     * từng đơn con.
     */
    public int insertUsage(Connection conn, int promotionId, int userId, String checkoutCode,
                           BigDecimal discount) throws SQLException {
        final String sql = "INSERT INTO promotion_usages "
                + "(promotion_id, user_id, checkout_code, discount_amount, status) "
                + "VALUES (?, ?, ?, ?, 'APPLIED')";
        try (PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setInt(1, promotionId);
            ps.setInt(2, userId);
            ps.setString(3, checkoutCode);
            ps.setBigDecimal(4, discount == null ? BigDecimal.ZERO : discount);
            ps.executeUpdate();
            try (ResultSet keys = ps.getGeneratedKeys()) {
                if (keys.next()) return keys.getInt(1);
            }
        }
        throw new SQLException("Không tạo được bản ghi lượt dùng khuyến mãi");
    }

    /**
     * Hoàn lượt dùng khi TẤT CẢ đơn thuộc lần áp dụng mã đã bị hủy.
     * Khóa dòng promotion_usages (FOR UPDATE) và chỉ chuyển APPLIED -> RELEASED
     * đúng một lần, nên callback/thao tác hủy lặp lại không làm giảm used_count lần hai.
     *
     * @return true nếu lần gọi này thực sự hoàn được lượt
     */
    public boolean releaseUsageIfNoActiveOrders(Connection conn, int usageId) throws SQLException {
        int promotionId;
        String status;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT promotion_id, status FROM promotion_usages WHERE usage_id = ? FOR UPDATE")) {
            ps.setInt(1, usageId);
            try (ResultSet rs = ps.executeQuery()) {
                if (!rs.next()) return false;
                promotionId = rs.getInt("promotion_id");
                status = rs.getString("status");
            }
        }
        if (!"APPLIED".equalsIgnoreCase(status)) {
            return false;
        }

        int remaining;
        try (PreparedStatement ps = conn.prepareStatement(
                "SELECT COUNT(*) FROM orders WHERE promotion_usage_id = ? "
                        + "AND order_status <> 'CANCELLED'")) {
            ps.setInt(1, usageId);
            try (ResultSet rs = ps.executeQuery()) {
                remaining = rs.next() ? rs.getInt(1) : 0;
            }
        }
        if (remaining > 0) {
            return false;
        }

        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE promotions SET used_count = GREATEST(used_count - 1, 0) "
                        + "WHERE promotion_id = ?")) {
            ps.setInt(1, promotionId);
            ps.executeUpdate();
        }
        try (PreparedStatement ps = conn.prepareStatement(
                "UPDATE promotion_usages SET status = 'RELEASED', released_at = NOW() "
                        + "WHERE usage_id = ? AND status = 'APPLIED'")) {
            ps.setInt(1, usageId);
            return ps.executeUpdate() == 1;
        }
    }

    /** Chuẩn hóa mã người dùng nhập: bỏ khoảng trắng, viết hoa. */
    public static String normalizeCode(String rawCode) {
        return rawCode == null ? "" : rawCode.trim().toUpperCase(Locale.ROOT);
    }

    private Promotion mapRow(ResultSet rs) throws SQLException {
        Promotion p = new Promotion();
        p.setPromotionId(rs.getInt("promotion_id"));
        int shopId = rs.getInt("shop_id");
        p.setShopId(rs.wasNull() ? null : shopId);
        p.setCode(rs.getString("code"));
        p.setName(rs.getString("promotion_name"));
        p.setDiscountType(rs.getString("discount_type"));
        p.setDiscountValue(rs.getBigDecimal("discount_value"));
        p.setMaxDiscountAmount(rs.getBigDecimal("max_discount_amount"));
        p.setMinOrderValue(rs.getBigDecimal("min_order_value"));
        int usageLimit = rs.getInt("usage_limit");
        p.setUsageLimit(rs.wasNull() ? null : usageLimit);
        p.setUsedCount(rs.getInt("used_count"));
        Timestamp start = rs.getTimestamp("start_date");
        if (start != null) p.setStartDate(start.toLocalDateTime());
        Timestamp end = rs.getTimestamp("end_date");
        if (end != null) p.setEndDate(end.toLocalDateTime());
        p.setActive(rs.getBoolean("is_active"));
        return p;
    }
}
