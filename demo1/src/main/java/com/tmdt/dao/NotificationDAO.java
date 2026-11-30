package com.tmdt.dao;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.tmdt.util.DBConnection.getConnection;

/**
 * DAO cho hệ thống thông báo.
 *
 * - notifications / notification_recipients: thông báo do ADMIN soạn, gửi theo
 *   đối tượng thật trong bảng users.
 * - custom_order_notifications (đã có từ trước): thông báo phát sinh từ đơn in
 *   3D. Bảng này KHÔNG bị thay thế; hộp thư người dùng đọc gộp cả hai nguồn.
 */
public class NotificationDAO {

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    public record NotificationRow(int id, String title, String message, String audience,
                                  String channel, String level, String status,
                                  String scheduledAt, String sentAt, int recipients,
                                  int readCount, int emailSent, int emailFailed,
                                  String createdBy, String createdAt) {
    }

    public record Recipient(String fullName, String email, String role, boolean read,
                            String emailStatus) {
    }

    public record EmailTarget(long recipientId, String email, String fullName) {
    }

    /**
     * Một dòng trong hộp thư. Dùng class + getter (không dùng record) để JSP EL
     * đọc được thuộc tính trên mọi phiên bản EL của servlet container.
     */
    public static final class InboxItem {
        private final long id;
        private final String source;
        private final String title;
        private final String message;
        private final String level;
        private final boolean read;
        private final String createdAt;
        private final Integer orderId;

        public InboxItem(long id, String source, String title, String message, String level,
                         boolean read, String createdAt, Integer orderId) {
            this.id = id;
            this.source = source;
            this.title = title;
            this.message = message;
            this.level = level;
            this.read = read;
            this.createdAt = createdAt;
            this.orderId = orderId;
        }

        public long getId() { return id; }

        public String getSource() { return source; }

        public String getTitle() { return title; }

        public String getMessage() { return message; }

        public String getLevel() { return level; }

        public boolean isRead() { return read; }

        public String getCreatedAt() { return createdAt; }

        public Integer getOrderId() { return orderId; }
    }

    public record Counts(int sent, int scheduled, int draft) {
    }

    public record RoleCount(String role, int count) {
    }

    public record DispatchResult(boolean ok, String message, int recipientCount) {
    }

    // ------------------------------------------------------------------
    // Thông báo do admin soạn
    // ------------------------------------------------------------------

    private static final String SELECT_NOTIFICATION =
            "SELECT n.notification_id, n.title, n.message, n.audience, n.channel, n.level, "
                    + "n.status, n.scheduled_at, n.sent_at, n.recipient_count, "
                    + "u.full_name AS created_by_name, n.created_at, "
                    + "(SELECT COUNT(*) FROM notification_recipients r "
                    + " WHERE r.notification_id = n.notification_id) AS recipients, "
                    + "(SELECT COUNT(*) FROM notification_recipients r "
                    + " WHERE r.notification_id = n.notification_id AND r.is_read = 1) AS read_count, "
                    + "(SELECT COUNT(*) FROM notification_recipients r "
                    + " WHERE r.notification_id = n.notification_id AND r.email_status = 'SENT') AS email_sent, "
                    + "(SELECT COUNT(*) FROM notification_recipients r "
                    + " WHERE r.notification_id = n.notification_id AND r.email_status = 'FAILED') AS email_failed "
                    + "FROM notifications n LEFT JOIN users u ON u.user_id = n.created_by ";

    public List<NotificationRow> listNotifications(String keyword, String status) throws SQLException {
        StringBuilder sql = new StringBuilder(SELECT_NOTIFICATION).append("WHERE 1 = 1 ");
        List<Object> params = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            sql.append("AND n.title LIKE ? ");
            params.add("%" + keyword.trim() + "%");
        }
        if (status != null && !status.isBlank() && !"ALL".equalsIgnoreCase(status)) {
            sql.append("AND n.status = ? ");
            params.add(status.trim().toUpperCase());
        }
        sql.append("ORDER BY n.created_at DESC, n.notification_id DESC LIMIT 100");

        List<NotificationRow> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapNotification(rs));
                }
            }
        }
        return list;
    }

    public Optional<NotificationRow> findNotification(int id) throws SQLException {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     SELECT_NOTIFICATION + "WHERE n.notification_id = ?")) {
            ps.setInt(1, id);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapNotification(rs)) : Optional.empty();
            }
        }
    }

    public Counts counts() throws SQLException {
        final String sql = "SELECT "
                + "COALESCE(SUM(status = 'SENT'), 0) AS sent, "
                + "COALESCE(SUM(status = 'SCHEDULED'), 0) AS scheduled, "
                + "COALESCE(SUM(status = 'DRAFT'), 0) AS draft "
                + "FROM notifications";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return new Counts(rs.getInt("sent"), rs.getInt("scheduled"), rs.getInt("draft"));
            }
        }
        return new Counts(0, 0, 0);
    }

    public List<RoleCount> roleCounts() throws SQLException {
        final String sql = "SELECT role, COUNT(*) AS total FROM users "
                + "WHERE status = 'ACTIVE' GROUP BY role";
        List<RoleCount> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new RoleCount(rs.getString("role"), rs.getInt("total")));
            }
        }
        return list;
    }

    public int insertNotification(String title, String message, String audience, String channel,
                                  String level, String status, LocalDateTime scheduledAt,
                                  Integer createdBy) throws SQLException {
        final String sql = "INSERT INTO notifications "
                + "(title, message, audience, channel, level, status, scheduled_at, created_by) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?)";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, title);
            ps.setString(2, message);
            ps.setString(3, audience);
            ps.setString(4, channel);
            ps.setString(5, level);
            ps.setString(6, status);
            if (scheduledAt != null) ps.setTimestamp(7, Timestamp.valueOf(scheduledAt));
            else ps.setNull(7, Types.TIMESTAMP);
            if (createdBy != null) ps.setInt(8, createdBy);
            else ps.setNull(8, Types.INTEGER);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public boolean updateNotification(int id, String title, String message, String audience,
                                      String channel, String level, String status,
                                      LocalDateTime scheduledAt) throws SQLException {
        final String sql = "UPDATE notifications SET title = ?, message = ?, audience = ?, "
                + "channel = ?, level = ?, status = ?, scheduled_at = ? "
                + "WHERE notification_id = ? AND status IN ('DRAFT','SCHEDULED')";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, title);
            ps.setString(2, message);
            ps.setString(3, audience);
            ps.setString(4, channel);
            ps.setString(5, level);
            ps.setString(6, status);
            if (scheduledAt != null) ps.setTimestamp(7, Timestamp.valueOf(scheduledAt));
            else ps.setNull(7, Types.TIMESTAMP);
            ps.setInt(8, id);
            return ps.executeUpdate() > 0;
        }
    }

    public boolean deleteDraft(int id) throws SQLException {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "DELETE FROM notifications WHERE notification_id = ? AND status = 'DRAFT'")) {
            ps.setInt(1, id);
            return ps.executeUpdate() > 0;
        }
    }

    /**
     * Gửi thông báo: khóa bản ghi, tạo danh sách người nhận thật từ bảng users
     * và chuyển trạng thái trong CÙNG một transaction.
     */
    public DispatchResult dispatch(int notificationId) throws SQLException {
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                String status;
                String audience;
                String channel;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT status, audience, channel FROM notifications "
                                + "WHERE notification_id = ? FOR UPDATE")) {
                    ps.setInt(1, notificationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            return new DispatchResult(false, "Không tìm thấy thông báo.", 0);
                        }
                        status = rs.getString("status");
                        audience = rs.getString("audience");
                        channel = rs.getString("channel");
                    }
                }
                if ("SENT".equals(status)) {
                    conn.rollback();
                    return new DispatchResult(false, "Thông báo đã được gửi trước đó.", 0);
                }

                String emailStatus = "IN_APP".equals(channel) ? "NONE" : "QUEUED";
                StringBuilder insert = new StringBuilder(
                        "INSERT IGNORE INTO notification_recipients "
                                + "(notification_id, user_id, email_status) "
                                + "SELECT ?, user_id, ? FROM users WHERE status = 'ACTIVE' ");
                boolean filterRole = !"ALL".equalsIgnoreCase(audience);
                if (filterRole) {
                    insert.append("AND role = ? ");
                }
                int inserted;
                try (PreparedStatement ps = conn.prepareStatement(insert.toString())) {
                    ps.setInt(1, notificationId);
                    ps.setString(2, emailStatus);
                    if (filterRole) ps.setString(3, audience);
                    inserted = ps.executeUpdate();
                }

                int totalRecipients;
                try (PreparedStatement ps = conn.prepareStatement(
                        "SELECT COUNT(*) FROM notification_recipients WHERE notification_id = ?")) {
                    ps.setInt(1, notificationId);
                    try (ResultSet rs = ps.executeQuery()) {
                        totalRecipients = rs.next() ? rs.getInt(1) : 0;
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(
                        "UPDATE notifications SET status = 'SENT', sent_at = NOW(), "
                                + "recipient_count = ? WHERE notification_id = ?")) {
                    ps.setInt(1, totalRecipients);
                    ps.setInt(2, notificationId);
                    ps.executeUpdate();
                }
                conn.commit();

                if (totalRecipients == 0) {
                    return new DispatchResult(true,
                            "Đã gửi nhưng không có tài khoản ACTIVE nào thuộc đối tượng đã chọn.", 0);
                }
                return new DispatchResult(true,
                        "Đã gửi thông báo tới " + totalRecipients + " người nhận.",
                        totalRecipients);
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public List<Integer> findDueScheduled(int limit) throws SQLException {
        final String sql = "SELECT notification_id FROM notifications "
                + "WHERE status = 'SCHEDULED' AND scheduled_at IS NOT NULL AND scheduled_at <= NOW() "
                + "ORDER BY scheduled_at LIMIT ?";
        List<Integer> ids = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, Math.max(1, Math.min(limit, 50)));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    ids.add(rs.getInt(1));
                }
            }
        }
        return ids;
    }

    public List<Recipient> recipients(int notificationId, int limit) throws SQLException {
        final String sql = "SELECT u.full_name, u.email, u.role, r.is_read, r.email_status "
                + "FROM notification_recipients r JOIN users u ON u.user_id = r.user_id "
                + "WHERE r.notification_id = ? ORDER BY r.is_read, u.full_name LIMIT ?";
        List<Recipient> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, notificationId);
            ps.setInt(2, Math.max(1, Math.min(limit, 500)));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new Recipient(rs.getString("full_name"), rs.getString("email"),
                            rs.getString("role"), rs.getBoolean("is_read"),
                            rs.getString("email_status")));
                }
            }
        }
        return list;
    }

    public List<EmailTarget> pendingEmailTargets(int notificationId) throws SQLException {
        final String sql = "SELECT r.recipient_id, u.email, u.full_name "
                + "FROM notification_recipients r JOIN users u ON u.user_id = r.user_id "
                + "WHERE r.notification_id = ? AND r.email_status = 'QUEUED'";
        List<EmailTarget> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, notificationId);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(new EmailTarget(rs.getLong("recipient_id"),
                            rs.getString("email"), rs.getString("full_name")));
                }
            }
        }
        return list;
    }

    public void markEmailResult(long recipientId, String status, String error) throws SQLException {
        final String sql = "UPDATE notification_recipients SET email_status = ?, email_error = ? "
                + "WHERE recipient_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, status);
            ps.setString(2, error == null ? null : error.substring(0, Math.min(error.length(), 255)));
            ps.setLong(3, recipientId);
            ps.executeUpdate();
        }
    }

    // ------------------------------------------------------------------
    // Hộp thư người dùng (gộp thông báo admin + thông báo đơn in 3D)
    // ------------------------------------------------------------------

    public List<InboxItem> inbox(int userId, int limit) throws SQLException {
        final String sql = "SELECT * FROM ("
                + "  SELECT 'CAMPAIGN' AS source, r.recipient_id AS id, n.title, n.message, "
                + "         n.level, r.is_read, r.created_at, NULL AS order_id "
                + "  FROM notification_recipients r JOIN notifications n "
                + "       ON n.notification_id = r.notification_id "
                + "  WHERE r.user_id = ? AND n.status = 'SENT' "
                + "        AND n.channel IN ('IN_APP','IN_APP_EMAIL') "
                + "  UNION ALL "
                + "  SELECT 'ORDER' AS source, c.notification_id AS id, c.title, c.message, "
                + "         'INFO' AS level, c.is_read, c.created_at, c.order_id "
                + "  FROM custom_order_notifications c WHERE c.user_id = ? "
                + ") inbox ORDER BY created_at DESC, id DESC LIMIT ?";
        List<InboxItem> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, userId);
            ps.setInt(3, Math.max(1, Math.min(limit, 200)));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long rowId = rs.getLong("id");
                    String source = rs.getString("source");
                    String title = rs.getString("title");
                    String message = rs.getString("message");
                    String level = rs.getString("level");
                    boolean read = rs.getBoolean("is_read");
                    Timestamp ts = rs.getTimestamp("created_at");
                    int rawOrderId = rs.getInt("order_id");
                    Integer orderId = rs.wasNull() ? null : rawOrderId;
                    list.add(new InboxItem(rowId, source, title, message, level, read,
                            ts == null ? "" : DATE_TIME.format(ts.toLocalDateTime()), orderId));
                }
            }
        }
        return list;
    }

    public int unreadCount(int userId) throws SQLException {
        final String sql = "SELECT "
                + "(SELECT COUNT(*) FROM notification_recipients r "
                + " JOIN notifications n ON n.notification_id = r.notification_id "
                + " WHERE r.user_id = ? AND r.is_read = 0 AND n.status = 'SENT' "
                + " AND n.channel IN ('IN_APP','IN_APP_EMAIL')) + "
                + "(SELECT COUNT(*) FROM custom_order_notifications "
                + " WHERE user_id = ? AND is_read = 0) AS total";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, userId);
            ps.setInt(2, userId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt("total") : 0;
            }
        }
    }

    public boolean markRead(int userId, String source, long id) throws SQLException {
        if ("ORDER".equalsIgnoreCase(source)) {
            try (Connection conn = getConnection();
                 PreparedStatement ps = conn.prepareStatement(
                         "UPDATE custom_order_notifications SET is_read = 1 "
                                 + "WHERE notification_id = ? AND user_id = ?")) {
                ps.setLong(1, id);
                ps.setInt(2, userId);
                return ps.executeUpdate() > 0;
            }
        }
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     "UPDATE notification_recipients SET is_read = 1, read_at = NOW() "
                             + "WHERE recipient_id = ? AND user_id = ?")) {
            ps.setLong(1, id);
            ps.setInt(2, userId);
            return ps.executeUpdate() > 0;
        }
    }

    public void markAllRead(int userId) throws SQLException {
        final String sql = "UPDATE notification_recipients SET is_read = 1, read_at = NOW() "
                + "WHERE user_id = ? AND is_read = 0";
        final String orderSql = "UPDATE custom_order_notifications SET is_read = 1 "
                + "WHERE user_id = ? AND is_read = 0";
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try (PreparedStatement ps = conn.prepareStatement(sql);
                 PreparedStatement ps2 = conn.prepareStatement(orderSql)) {
                ps.setInt(1, userId);
                ps.executeUpdate();
                ps2.setInt(1, userId);
                ps2.executeUpdate();
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    // ------------------------------------------------------------------

    private static NotificationRow mapNotification(ResultSet rs) throws SQLException {
        return new NotificationRow(
                rs.getInt("notification_id"),
                rs.getString("title"),
                rs.getString("message"),
                rs.getString("audience"),
                rs.getString("channel"),
                rs.getString("level"),
                rs.getString("status"),
                text(rs.getTimestamp("scheduled_at")),
                text(rs.getTimestamp("sent_at")),
                rs.getInt("recipients"),
                rs.getInt("read_count"),
                rs.getInt("email_sent"),
                rs.getInt("email_failed"),
                rs.getString("created_by_name"),
                text(rs.getTimestamp("created_at")));
    }

    private static String text(Timestamp ts) {
        return ts == null ? "" : DATE_TIME.format(ts.toLocalDateTime());
    }
}
