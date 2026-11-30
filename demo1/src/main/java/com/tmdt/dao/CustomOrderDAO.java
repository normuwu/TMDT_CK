package com.tmdt.dao;

import com.tmdt.model.CustomOrder;
import com.tmdt.model.CustomOrderNotification;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.tmdt.util.DBConnection.getConnection;

/**
 * Data Access Object cho đơn đặt in 3D (custom_orders) và thông báo (custom_order_notifications).
 */
public class CustomOrderDAO {

    public record SimpleShop(int shopId, String shopName) {}

    private static final String SELECT_BASE =
            "SELECT co.order_id, co.order_code, co.user_id, u.full_name AS customer_name, "
                    + "u.email AS customer_email, u.phone AS customer_phone, "
                    + "co.shop_id, sh.shop_name, "
                    + "co.file_name, co.file_path, co.file_size, co.file_ext, "
                    + "co.dim_x, co.dim_y, co.dim_z, co.volume_cm3, co.scale_percent, "
                    + "co.quantity, co.technology, co.material, co.color_name, co.color_hex, "
                    + "co.layer_height, co.surface_finish, co.tolerance, co.infill_percent, "
                    + "co.customer_notes, co.recipient_name, co.recipient_phone, co.shipping_address, "
                    + "co.quote_price, co.quote_note, co.quote_status, co.quoted_at, co.final_price, "
                    + "co.order_status, co.payment_method, co.payment_status, co.paid_at, "
                    + "co.created_at, co.updated_at "
                    + "FROM custom_orders co "
                    + "JOIN users u ON u.user_id = co.user_id "
                    + "LEFT JOIN shops sh ON sh.shop_id = co.shop_id ";

    /**
     * Tạo đơn đặt in 3D mới.
     */
    public int insert(CustomOrder order) throws SQLException {
        final String sql = "INSERT INTO custom_orders ("
                + "order_code, user_id, shop_id, file_name, file_path, file_size, file_ext, "
                + "dim_x, dim_y, dim_z, volume_cm3, scale_percent, quantity, technology, "
                + "material, color_name, color_hex, layer_height, surface_finish, tolerance, "
                + "infill_percent, customer_notes, recipient_name, recipient_phone, shipping_address, "
                + "quote_status, order_status, payment_method, payment_status"
                + ") VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {

            ps.setString(1, order.getOrderCode());
            ps.setInt(2, order.getUserId());
            if (order.getShopId() != null && order.getShopId() > 0) {
                ps.setInt(3, order.getShopId());
            } else {
                ps.setNull(3, Types.INTEGER);
            }
            ps.setString(4, order.getFileName());
            ps.setString(5, order.getFilePath());
            ps.setLong(6, order.getFileSize());
            ps.setString(7, order.getFileExt());

            setNullableDouble(ps, 8, order.getDimX());
            setNullableDouble(ps, 9, order.getDimY());
            setNullableDouble(ps, 10, order.getDimZ());
            setNullableDouble(ps, 11, order.getVolumeCm3());
            ps.setInt(12, order.getScalePercent());
            ps.setInt(13, order.getQuantity());
            ps.setString(14, order.getTechnology());
            ps.setString(15, order.getMaterial());
            ps.setString(16, order.getColorName());
            ps.setString(17, order.getColorHex());
            ps.setString(18, order.getLayerHeight());
            ps.setString(19, order.getSurfaceFinish());
            ps.setString(20, order.getTolerance());
            if (order.getInfillPercent() != null) {
                ps.setInt(21, order.getInfillPercent());
            } else {
                ps.setNull(21, Types.INTEGER);
            }
            ps.setString(22, order.getCustomerNotes());
            ps.setString(23, order.getRecipientName());
            ps.setString(24, order.getRecipientPhone());
            ps.setString(25, order.getShippingAddress());
            ps.setString(26, order.getQuoteStatus() != null ? order.getQuoteStatus() : "PENDING_QUOTE");
            ps.setString(27, order.getOrderStatus() != null ? order.getOrderStatus() : "PENDING_QUOTE");
            ps.setString(28, order.getPaymentMethod() != null ? order.getPaymentMethod() : "COD");
            ps.setString(29, order.getPaymentStatus() != null ? order.getPaymentStatus() : "UNPAID");

            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (rs.next()) {
                    int id = rs.getInt(1);
                    order.setOrderId(id);
                    return id;
                }
            }
        }
        return 0;
    }

    /**
     * Tìm đơn in 3D theo ID.
     */
    public Optional<CustomOrder> findById(int orderId) throws SQLException {
        final String sql = SELECT_BASE + "WHERE co.order_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    /**
     * Tìm đơn in 3D theo mã đơn hàng (order_code).
     */
    public Optional<CustomOrder> findByCode(String orderCode) throws SQLException {
        final String sql = SELECT_BASE + "WHERE co.order_code = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, orderCode);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    /**
     * Tìm đơn in 3D theo ID và đúng khách hàng sở hữu (kiểm tra quyền xem).
     */
    public Optional<CustomOrder> findByIdAndUser(int orderId, int userId) throws SQLException {
        final String sql = SELECT_BASE + "WHERE co.order_id = ? AND co.user_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRow(rs)) : Optional.empty();
            }
        }
    }

    /**
     * Danh sách đơn in 3D của một khách hàng (mới nhất xếp trước).
     */
    public List<CustomOrder> findByUserId(int userId) throws SQLException {
        final String sql = SELECT_BASE + "WHERE co.user_id = ? ORDER BY co.created_at DESC, co.order_id DESC";
        List<CustomOrder> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    /**
     * Danh sách đơn in 3D dành cho Người bán (Xưởng in).
     * Xem đơn gán cho shop mình HOẶC đơn chưa gán shop nào (đơn mở chờ nhận).
     */
    public List<CustomOrder> findForShop(int shopId, String statusFilter) throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT_BASE)
                .append("WHERE (co.shop_id = ? OR co.shop_id IS NULL) ");
        if (statusFilter != null && !statusFilter.isBlank() && !"ALL".equalsIgnoreCase(statusFilter)) {
            sql.append("AND co.order_status = ? ");
        }
        sql.append("ORDER BY co.created_at DESC, co.order_id DESC");

        List<CustomOrder> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            ps.setInt(1, shopId);
            if (statusFilter != null && !statusFilter.isBlank() && !"ALL".equalsIgnoreCase(statusFilter)) {
                ps.setString(2, statusFilter.trim());
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapRow(rs));
                }
            }
        }
        return list;
    }

    /**
     * Xưởng nhập báo giá cho khách hàng.
     */
    public boolean submitQuote(int orderId, int shopId, long quotePrice, String quoteNote) throws SQLException {
        final String sql = "UPDATE custom_orders SET "
                + "quote_price = ?, quote_note = ?, quote_status = 'QUOTED', order_status = 'QUOTED', "
                + "quoted_at = NOW(), shop_id = COALESCE(shop_id, ?) "
                + "WHERE order_id = ? AND (shop_id = ? OR shop_id IS NULL)";

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, quotePrice);
            ps.setString(2, quoteNote);
            ps.setInt(3, shopId);
            ps.setInt(4, orderId);
            ps.setInt(5, shopId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Khách hàng xác nhận báo giá và chọn thanh toán COD (hoặc bước xác nhận).
     */
    public boolean acceptQuoteAndOrder(int orderId, int userId, String recipientName,
                                      String recipientPhone, String shippingAddress,
                                      String paymentMethod, String paymentStatus,
                                      String orderStatus) throws SQLException {
        final String sql = "UPDATE custom_orders SET "
                + "quote_status = 'ACCEPTED', final_price = quote_price, "
                + "recipient_name = ?, recipient_phone = ?, shipping_address = ?, "
                + "payment_method = ?, payment_status = ?, order_status = ? "
                + "WHERE order_id = ? AND user_id = ? AND quote_status = 'QUOTED'";

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, recipientName);
            ps.setString(2, recipientPhone);
            ps.setString(3, shippingAddress);
            ps.setString(4, paymentMethod);
            ps.setString(5, paymentStatus);
            ps.setString(6, orderStatus);
            ps.setInt(7, orderId);
            ps.setInt(8, userId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Cập nhật lại thông tin giao hàng / phương thức thanh toán khi khách thử
     * thanh toán lại (đơn đã ở WAITING_PAYMENT, báo giá đã ACCEPTED).
     */
    public boolean updatePaymentIntent(int orderId, int userId, String recipientName,
                                       String recipientPhone, String shippingAddress,
                                       String paymentMethod) throws SQLException {
        final String sql = "UPDATE custom_orders SET "
                + "recipient_name = ?, recipient_phone = ?, shipping_address = ?, "
                + "payment_method = ?, payment_status = 'UNPAID' "
                + "WHERE order_id = ? AND user_id = ? AND order_status = 'WAITING_PAYMENT' "
                + "AND quote_status = 'ACCEPTED'";

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, recipientName);
            ps.setString(2, recipientPhone);
            ps.setString(3, shippingAddress);
            ps.setString(4, paymentMethod);
            ps.setInt(5, orderId);
            ps.setInt(6, userId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Cập nhật thanh toán thành công (VNPay trực tuyến hoặc đã nhận tiền).
     */
    public boolean markPaid(int orderId) throws SQLException {
        final String sql = "UPDATE custom_orders SET "
                + "payment_status = 'PAID', order_status = 'PRODUCING', paid_at = NOW() "
                + "WHERE order_id = ?";

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Cập nhật trạng thái tiến độ đơn hàng (Xưởng cập nhật).
     */
    public boolean updateStatus(int orderId, int shopId, String targetStatus) throws SQLException {
        final String sql = "UPDATE custom_orders SET order_status = ? "
                + "WHERE order_id = ? AND shop_id = ?";

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, targetStatus);
            ps.setInt(2, orderId);
            ps.setInt(3, shopId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Khách hàng hủy đơn hàng (chỉ khi chưa sản xuất/chưa thanh toán).
     */
    public boolean cancelByCustomer(int orderId, int userId, String reason) throws SQLException {
        final String sql = "UPDATE custom_orders SET "
                + "order_status = 'CANCELLED', quote_status = 'REJECTED', "
                + "customer_notes = CONCAT(COALESCE(customer_notes, ''), ' [Khách hủy: ', ?, ']') "
                + "WHERE order_id = ? AND user_id = ? "
                + "AND order_status IN ('PENDING_QUOTE', 'QUOTED', 'WAITING_PAYMENT')";

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, reason == null || reason.isBlank() ? "Không có lý do" : reason.trim());
            ps.setInt(2, orderId);
            ps.setInt(3, userId);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Đếm số đơn có báo giá mới chưa xử lý dành cho Khách hàng.
     */
    public int countQuotedForCustomer(int userId) throws SQLException {
        final String sql = "SELECT COUNT(*) FROM custom_orders "
                + "WHERE user_id = ? AND order_status = 'QUOTED'";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /**
     * Đếm số đơn chờ báo giá dành cho Xưởng.
     */
    public int countPendingQuoteForShop(int shopId) throws SQLException {
        final String sql = "SELECT COUNT(*) FROM custom_orders "
                + "WHERE (shop_id = ? OR shop_id IS NULL) AND order_status = 'PENDING_QUOTE'";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, shopId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /**
     * Khách hàng từ chối báo giá: chỉ áp dụng khi đơn đang chờ khách xác nhận
     * (quote_status = 'QUOTED'). Đơn chuyển sang CANCELLED trong database.
     */
    public boolean rejectQuote(int orderId, int userId, String reason) throws SQLException {
        final String sql = "UPDATE custom_orders SET "
                + "quote_status = 'REJECTED', order_status = 'CANCELLED', "
                + "quote_note = CONCAT(COALESCE(quote_note, ''), ' [Khách từ chối: ', ?, ']') "
                + "WHERE order_id = ? AND user_id = ? AND quote_status = 'QUOTED'";

        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, reason == null || reason.isBlank() ? "Không có lý do" : reason.trim());
            ps.setInt(2, orderId);
            ps.setInt(3, userId);
            return ps.executeUpdate() > 0;
        }
    }

    // ---------------------------------------------------------------------
    // LỊCH SỬ TRẠNG THÁI (chỉ ghi thêm, không sửa custom_orders)
    // ---------------------------------------------------------------------

    public void addStatusHistory(int orderId, String fromStatus, String toStatus,
                                 String note, Integer actorUserId) throws SQLException {
        if (toStatus == null) return; // cột NOT NULL: bỏ qua thay vì ghi rác
        final String sql = "INSERT INTO custom_order_status_history "
                + "(order_id, from_status, to_status, note, actor_user_id) VALUES (?, ?, ?, ?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            if (fromStatus == null) ps.setNull(2, Types.VARCHAR);
            else ps.setString(2, fromStatus);
            ps.setString(3, toStatus);
            ps.setString(4, note);
            if (actorUserId == null) ps.setNull(5, Types.INTEGER);
            else ps.setInt(5, actorUserId);
            ps.executeUpdate();
        }
    }

    public record StatusEvent(String fromStatus, String toStatus, String note,
                              String actorName, String createdAt) {
    }

    public List<StatusEvent> findStatusHistory(int orderId) throws SQLException {
        final String sql = "SELECT h.from_status, h.to_status, h.note, u.full_name AS actor_name, "
                + "h.created_at FROM custom_order_status_history h "
                + "LEFT JOIN users u ON u.user_id = h.actor_user_id "
                + "WHERE h.order_id = ? ORDER BY h.created_at, h.history_id";
        List<StatusEvent> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, orderId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    Timestamp ts = rs.getTimestamp("created_at");
                    list.add(new StatusEvent(rs.getString("from_status"),
                            rs.getString("to_status"), rs.getString("note"),
                            rs.getString("actor_name"),
                            ts == null ? "" : ts.toLocalDateTime().toString()
                                    .replace('T', ' ').substring(0, 16)));
                }
            }
        }
        return list;
    }

    // ---------------------------------------------------------------------
    // THÔNG BÁO (Notifications)
    // ---------------------------------------------------------------------

    public void addNotification(int userId, int orderId, String title, String message) throws SQLException {
        final String sql = "INSERT INTO custom_order_notifications (user_id, order_id, title, message) VALUES (?, ?, ?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, orderId);
            ps.setString(3, title);
            ps.setString(4, message);
            ps.executeUpdate();
        }
    }

    public List<CustomOrderNotification> getNotifications(int userId) throws SQLException {
        final String sql = "SELECT notification_id, user_id, order_id, title, message, is_read, created_at "
                + "FROM custom_order_notifications WHERE user_id = ? ORDER BY created_at DESC LIMIT 20";
        List<CustomOrderNotification> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    CustomOrderNotification n = new CustomOrderNotification();
                    n.setNotificationId(rs.getInt("notification_id"));
                    n.setUserId(rs.getInt("user_id"));
                    n.setOrderId(rs.getInt("order_id"));
                    n.setTitle(rs.getString("title"));
                    n.setMessage(rs.getString("message"));
                    n.setRead(rs.getBoolean("is_read"));
                    Timestamp ts = rs.getTimestamp("created_at");
                    if (ts != null) n.setCreatedAt(ts.toLocalDateTime());
                    list.add(n);
                }
            }
        }
        return list;
    }

    public void markAllNotificationsRead(int userId) throws SQLException {
        final String sql = "UPDATE custom_order_notifications SET is_read = 1 WHERE user_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.executeUpdate();
        }
    }

    public boolean markNotificationRead(int userId, int notificationId) throws SQLException {
        final String sql = "UPDATE custom_order_notifications SET is_read = 1 "
                + "WHERE notification_id = ? AND user_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, notificationId);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public int countUnreadNotifications(int userId) throws SQLException {
        final String sql = "SELECT COUNT(*) FROM custom_order_notifications "
                + "WHERE user_id = ? AND is_read = 0";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    /**
     * Lấy danh sách các xưởng in đang hoạt động để hiển thị chọn xưởng.
     */
    public List<SimpleShop> findActiveShops() throws SQLException {
        final String sql = "SELECT shop_id, shop_name FROM shops WHERE status = 'ACTIVE' ORDER BY shop_name";
        List<SimpleShop> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new SimpleShop(rs.getInt("shop_id"), rs.getString("shop_name")));
            }
        }
        return list;
    }

    // ---------------------------------------------------------------------
    // Mapping Helpers
    // ---------------------------------------------------------------------

    private static CustomOrder mapRow(ResultSet rs) throws SQLException {
        CustomOrder o = new CustomOrder();
        o.setOrderId(rs.getInt("order_id"));
        o.setOrderCode(rs.getString("order_code"));
        o.setUserId(rs.getInt("user_id"));
        o.setCustomerName(rs.getString("customer_name"));
        o.setCustomerEmail(rs.getString("customer_email"));
        o.setCustomerPhone(rs.getString("customer_phone"));

        int shopId = rs.getInt("shop_id");
        if (!rs.wasNull()) {
            o.setShopId(shopId);
            o.setShopName(rs.getString("shop_name"));
        }

        o.setFileName(rs.getString("file_name"));
        o.setFilePath(rs.getString("file_path"));
        o.setFileSize(rs.getLong("file_size"));
        o.setFileExt(rs.getString("file_ext"));

        o.setDimX(getNullableDouble(rs, "dim_x"));
        o.setDimY(getNullableDouble(rs, "dim_y"));
        o.setDimZ(getNullableDouble(rs, "dim_z"));
        o.setVolumeCm3(getNullableDouble(rs, "volume_cm3"));
        o.setScalePercent(rs.getInt("scale_percent"));
        o.setQuantity(rs.getInt("quantity"));
        o.setTechnology(rs.getString("technology"));
        o.setMaterial(rs.getString("material"));
        o.setColorName(rs.getString("color_name"));
        o.setColorHex(rs.getString("color_hex"));
        o.setLayerHeight(rs.getString("layer_height"));
        o.setSurfaceFinish(rs.getString("surface_finish"));
        o.setTolerance(rs.getString("tolerance"));

        int infill = rs.getInt("infill_percent");
        if (!rs.wasNull()) o.setInfillPercent(infill);

        o.setCustomerNotes(rs.getString("customer_notes"));
        o.setRecipientName(rs.getString("recipient_name"));
        o.setRecipientPhone(rs.getString("recipient_phone"));
        o.setShippingAddress(rs.getString("shipping_address"));

        long qPrice = rs.getLong("quote_price");
        if (!rs.wasNull()) o.setQuotePrice(qPrice);

        o.setQuoteNote(rs.getString("quote_note"));
        o.setQuoteStatus(rs.getString("quote_status"));

        Timestamp quotedAt = rs.getTimestamp("quoted_at");
        if (quotedAt != null) o.setQuotedAt(quotedAt.toLocalDateTime());

        long fPrice = rs.getLong("final_price");
        if (!rs.wasNull()) o.setFinalPrice(fPrice);

        o.setOrderStatus(rs.getString("order_status"));
        o.setPaymentMethod(rs.getString("payment_method"));
        o.setPaymentStatus(rs.getString("payment_status"));

        Timestamp paidAt = rs.getTimestamp("paid_at");
        if (paidAt != null) o.setPaidAt(paidAt.toLocalDateTime());

        Timestamp createdAt = rs.getTimestamp("created_at");
        if (createdAt != null) o.setCreatedAt(createdAt.toLocalDateTime());

        Timestamp updatedAt = rs.getTimestamp("updated_at");
        if (updatedAt != null) o.setUpdatedAt(updatedAt.toLocalDateTime());

        return o;
    }

    private static void setNullableDouble(PreparedStatement ps, int idx, Double val) throws SQLException {
        if (val != null) ps.setDouble(idx, val);
        else ps.setNull(idx, Types.DECIMAL);
    }

    private static Double getNullableDouble(ResultSet rs, String col) throws SQLException {
        double v = rs.getDouble(col);
        return rs.wasNull() ? null : v;
    }
}
