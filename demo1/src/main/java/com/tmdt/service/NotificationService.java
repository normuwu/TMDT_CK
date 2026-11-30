package com.tmdt.service;

import com.tmdt.dao.NotificationDAO;
import com.tmdt.util.EmailUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/**
 * Nghiệp vụ thông báo:
 *   - ADMIN soạn/sửa nháp, hẹn giờ, gửi tới đối tượng thật trong bảng users.
 *   - Hộp thư người dùng gộp thông báo admin + custom_order_notifications.
 *   - Email chỉ được coi là đã gửi khi SMTP trả về thành công; chưa cấu hình
 *     SMTP thì đánh dấu SKIPPED và thông báo vẫn nằm trong database.
 *   - Lỗi email không làm thất bại thao tác gửi thông báo/đặt đơn.
 */
public class NotificationService {

    private static final Logger LOG = LoggerFactory.getLogger(NotificationService.class);

    private static final Set<String> AUDIENCES = Set.of("ALL", "CUSTOMER", "SELLER", "ADMIN");
    private static final Set<String> CHANNELS = Set.of("IN_APP", "EMAIL", "IN_APP_EMAIL");
    private static final Set<String> LEVELS = Set.of("INFO", "WARNING", "URGENT");

    private final NotificationDAO dao = new NotificationDAO();

    public record Outcome(boolean ok, String message, int id) {
    }

    // ------------------------------------------------------------------
    // Admin
    // ------------------------------------------------------------------

    public List<NotificationDAO.NotificationRow> list(String keyword, String status) {
        try {
            return dao.listNotifications(keyword, status);
        } catch (SQLException e) {
            LOG.error("Không tải được danh sách thông báo", e);
            return List.of();
        }
    }

    public Optional<NotificationDAO.NotificationRow> find(int id) {
        try {
            return dao.findNotification(id);
        } catch (SQLException e) {
            LOG.error("Không tìm thấy thông báo id={}", id, e);
            return Optional.empty();
        }
    }

    public NotificationDAO.Counts counts() {
        try {
            return dao.counts();
        } catch (SQLException e) {
            return new NotificationDAO.Counts(0, 0, 0);
        }
    }

    public List<NotificationDAO.RoleCount> roleCounts() {
        try {
            return dao.roleCounts();
        } catch (SQLException e) {
            LOG.error("Không đếm được người dùng theo vai trò", e);
            return List.of();
        }
    }

    public List<NotificationDAO.Recipient> recipients(int id) {
        try {
            return dao.recipients(id, 500);
        } catch (SQLException e) {
            return List.of();
        }
    }

    /**
     * Lưu thông báo (tạo mới hoặc cập nhật bản nháp/lịch).
     *
     * @param status DRAFT hoặc SCHEDULED
     */
    public Outcome save(Integer id, String title, String message, String audience,
                        String channel, String level, String status, String scheduledAtRaw,
                        Integer actorId) {
        String cleanTitle = title == null ? "" : title.trim();
        String cleanMessage = message == null ? "" : message.trim();
        if (cleanTitle.isEmpty() || cleanTitle.length() > 200) {
            return new Outcome(false, "Tiêu đề bắt buộc và tối đa 200 ký tự.", -1);
        }
        if (cleanMessage.isEmpty()) {
            return new Outcome(false, "Nội dung thông báo không được để trống.", -1);
        }
        String aud = audience == null ? "ALL" : audience.trim().toUpperCase();
        if (!AUDIENCES.contains(aud)) {
            return new Outcome(false, "Đối tượng nhận không hợp lệ.", -1);
        }
        String ch = channel == null ? "IN_APP" : channel.trim().toUpperCase();
        if (!CHANNELS.contains(ch)) {
            return new Outcome(false, "Kênh gửi không hợp lệ.", -1);
        }
        String lv = level == null ? "INFO" : level.trim().toUpperCase();
        if (!LEVELS.contains(lv)) {
            return new Outcome(false, "Mức độ thông báo không hợp lệ.", -1);
        }
        String st = status == null ? "DRAFT" : status.trim().toUpperCase();
        if (!st.equals("DRAFT") && !st.equals("SCHEDULED")) {
            return new Outcome(false, "Trạng thái lưu không hợp lệ.", -1);
        }

        LocalDateTime scheduledAt = null;
        if (st.equals("SCHEDULED")) {
            scheduledAt = parseDateTime(scheduledAtRaw);
            if (scheduledAt == null) {
                return new Outcome(false, "Vui lòng chọn thời điểm gửi hợp lệ.", -1);
            }
            if (scheduledAt.isBefore(LocalDateTime.now().minusMinutes(1))) {
                return new Outcome(false, "Thời điểm gửi phải ở tương lai.", -1);
            }
        }

        try {
            if (id != null && id > 0) {
                boolean ok = dao.updateNotification(id, cleanTitle, cleanMessage, aud, ch, lv, st, scheduledAt);
                if (!ok) {
                    return new Outcome(false,
                            "Chỉ có thể sửa bản nháp hoặc thông báo chưa gửi.", -1);
                }
                return new Outcome(true, "Đã cập nhật thông báo.", id);
            }
            int newId = dao.insertNotification(cleanTitle, cleanMessage, aud, ch, lv, st,
                    scheduledAt, actorId);
            return newId > 0
                    ? new Outcome(true, st.equals("SCHEDULED")
                    ? "Đã lên lịch gửi thông báo." : "Đã lưu bản nháp.", newId)
                    : new Outcome(false, "Không lưu được thông báo.", -1);
        } catch (SQLException e) {
            LOG.error("Lỗi lưu thông báo", e);
            return new Outcome(false, "Lỗi cơ sở dữ liệu khi lưu thông báo.", -1);
        }
    }

    /** Gửi ngay một thông báo đã có (nháp hoặc đã hẹn giờ). */
    public Outcome send(int id) {
        try {
            NotificationDAO.DispatchResult result = dao.dispatch(id);
            if (!result.ok()) {
                return new Outcome(false, result.message(), id);
            }
            queueEmails(id);
            return new Outcome(true, result.message(), id);
        } catch (SQLException e) {
            LOG.error("Lỗi gửi thông báo id={}", id, e);
            return new Outcome(false, "Lỗi cơ sở dữ liệu khi gửi thông báo.", id);
        }
    }

    public Outcome deleteDraft(int id) {
        try {
            return dao.deleteDraft(id)
                    ? new Outcome(true, "Đã xóa bản nháp.", id)
                    : new Outcome(false, "Chỉ có thể xóa bản nháp.", id);
        } catch (SQLException e) {
            LOG.error("Lỗi xóa bản nháp id={}", id, e);
            return new Outcome(false, "Lỗi cơ sở dữ liệu khi xóa bản nháp.", id);
        }
    }

    /** Gọi bởi NotificationScheduler: gửi các thông báo đã đến giờ. */
    public void dispatchDue() {
        try {
            List<Integer> due = dao.findDueScheduled(20);
            for (int id : due) {
                NotificationDAO.DispatchResult result = dao.dispatch(id);
                if (result.ok()) {
                    LOG.info("Scheduled notification {} sent to {} recipients", id, result.recipientCount());
                    queueEmails(id);
                } else {
                    LOG.warn("Scheduled notification {} not sent: {}", id, result.message());
                }
            }
        } catch (SQLException e) {
            LOG.error("Lỗi khi xử lý thông báo theo lịch", e);
        }
    }

    /**
     * Đưa email vào hàng đợi gửi bất đồng bộ. Trạng thái trong DB được cập nhật
     * theo kết quả SMTP thật (SENT/FAILED/SKIPPED), không báo trước là thành công.
     */
    private void queueEmails(int notificationId) {
        Optional<NotificationDAO.NotificationRow> opt = find(notificationId);
        if (opt.isEmpty() || "IN_APP".equals(opt.get().channel())) {
            return;
        }
        NotificationDAO.NotificationRow row = opt.get();
        List<NotificationDAO.EmailTarget> targets;
        try {
            targets = dao.pendingEmailTargets(notificationId);
        } catch (SQLException e) {
            LOG.error("Không lấy được danh sách email của thông báo {}", notificationId, e);
            return;
        }
        String text = row.message();
        for (NotificationDAO.EmailTarget target : targets) {
            EmailUtil.sendNotificationEmail(target.email(), target.fullName(),
                    row.title(), text, status -> {
                        try {
                            dao.markEmailResult(target.recipientId(), status, null);
                        } catch (SQLException e) {
                            LOG.warn("Không cập nhật được trạng thái email recipient={}",
                                    target.recipientId(), e);
                        }
                    });
        }
    }

    // ------------------------------------------------------------------
    // Người dùng
    // ------------------------------------------------------------------

    public List<NotificationDAO.InboxItem> inbox(int userId) {
        try {
            return dao.inbox(userId, 100);
        } catch (SQLException e) {
            LOG.error("Không tải được hộp thư user={}", userId, e);
            return List.of();
        }
    }

    public int unreadCount(int userId) {
        try {
            return dao.unreadCount(userId);
        } catch (SQLException e) {
            return 0;
        }
    }

    public boolean markRead(int userId, String source, long id) {
        try {
            return dao.markRead(userId, source, id);
        } catch (SQLException e) {
            LOG.error("Không đánh dấu đọc được thông báo {} user={}", id, userId, e);
            return false;
        }
    }

    public void markAllRead(int userId) {
        try {
            dao.markAllRead(userId);
        } catch (SQLException e) {
            LOG.error("Không đánh dấu đọc tất cả được user={}", userId, e);
        }
    }

    private static LocalDateTime parseDateTime(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String value = raw.trim();
        try {
            return LocalDateTime.parse(value);
        } catch (DateTimeParseException ignored) {
        }
        try {
            return LocalDateTime.parse(value.replace(' ', 'T'));
        } catch (DateTimeParseException ignored) {
        }
        return null;
    }
}
