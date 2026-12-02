package com.tmdt.service;

import com.tmdt.dao.OrderDAO;
import com.tmdt.dao.OrderItemDAO;
import com.tmdt.dao.OrderStatusHistoryDAO;
import com.tmdt.dao.ProductDAO;
import com.tmdt.dao.PromotionDAO;
import com.tmdt.model.Order;
import com.tmdt.model.OrderItem;
import com.tmdt.model.OrderStatus;
import com.tmdt.model.OrderStatusHistory;
import com.tmdt.model.PaymentMethod;
import com.tmdt.model.PaymentStatus;
import com.tmdt.model.Role;
import com.tmdt.model.SessionUser;
import com.tmdt.util.DBConnection;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Cập nhật trạng thái đơn hàng.
 *
 * Quy trình (đúng 5 trạng thái đang có trong DB, KHÔNG thêm trạng thái mới):
 *
 *   PENDING (Chờ xác nhận)
 *      ├─> CONFIRMED (Đã xác nhận)
 *      │      ├─> SHIPPING (Đang giao hàng) ─> COMPLETED (Đã giao hàng)
 *      │      └─> CANCELLED (Đã hủy)
 *      └─> CANCELLED
 *
 * Phân quyền (lấy từ SessionUser, KHÔNG nhận role/userId từ trình duyệt):
 *   - ADMIN  : mọi đơn trên hệ thống, theo đúng ma trận chuyển trạng thái.
 *   - SELLER : chỉ đơn thuộc shop mình (shops.user_id = user đang đăng nhập).
 *   - CUSTOMER: chỉ đơn của mình, và chỉ được HỦY khi đơn còn PENDING/CONFIRMED.
 *
 * Mọi thay đổi nằm trong một transaction: UPDATE orders + lịch sử + hoàn kho/sold_count.
 *
 * Đồng bộ với thanh toán:
 *   - Đơn ONLINE chỉ được CONFIRMED/SHIPPING/COMPLETED khi payments = PAID.
 *   - Đơn COD được xử lý theo quy trình COD; khi COMPLETED (đã giao) mới đánh dấu PAID.
 *   - Chỉ ADMIN được hủy đơn ONLINE đã PAID; hệ thống KHÔNG tự đánh dấu REFUNDED,
 *     chỉ ghi lịch sử “cần hoàn tiền thủ công”.
 *   - sold_count chỉ tăng khi đơn COMPLETED (đã bán thực tế).
 */
public class OrderStatusService {

    private static final Logger LOG = LoggerFactory.getLogger(OrderStatusService.class);
    private static final int MAX_NOTE = 300;   // orders.cancel_reason VARCHAR(300)
    private static final int MAX_HISTORY_NOTE = 300;

    private static final Map<OrderStatus, List<OrderStatus>> TRANSITIONS = Map.of(
            OrderStatus.PENDING, List.of(OrderStatus.CONFIRMED, OrderStatus.CANCELLED),
            OrderStatus.CONFIRMED, List.of(OrderStatus.SHIPPING, OrderStatus.CANCELLED),
            OrderStatus.SHIPPING, List.of(OrderStatus.COMPLETED),
            OrderStatus.COMPLETED, List.of(),
            OrderStatus.CANCELLED, List.of());

    private final OrderDAO orderDAO = new OrderDAO();
    private final OrderItemDAO orderItemDAO = new OrderItemDAO();
    private final ProductDAO productDAO = new ProductDAO();
    private final PromotionDAO promotionDAO = new PromotionDAO();
    private final OrderStatusHistoryDAO historyDAO = new OrderStatusHistoryDAO();

    public record Outcome(boolean success, String message) {
        static Outcome ok(String message) { return new Outcome(true, message); }
        static Outcome fail(String message) { return new Outcome(false, message); }
    }

    // ---------------------------------------------------------------------
    // Quy tắc (dùng chung cho hiển thị UI và kiểm tra POST)
    // ---------------------------------------------------------------------

    public static List<OrderStatus> nextStatuses(OrderStatus current) {
        if (current == null) return List.of();
        return TRANSITIONS.getOrDefault(current, List.of());
    }

    public static boolean canTransition(OrderStatus from, OrderStatus to) {
        return from != null && to != null && nextStatuses(from).contains(to);
    }

    public static boolean canManageOrders(SessionUser actor) {
        return actor != null
                && (actor.getRole() == Role.ADMIN || actor.getRole() == Role.SELLER);
    }

    /** Người đang đăng nhập có phạm vi quản lý đơn này không (chưa xét trạng thái). */
    public static boolean canAccessOrder(SessionUser actor, Order order) {
        if (actor == null || order == null) return false;
        return switch (actor.getRole()) {
            case ADMIN -> true;
            case SELLER -> order.getShopOwnerUserId() == actor.getUserId();
            case CUSTOMER -> order.getUserId() == actor.getUserId();
        };
    }

    /** Người đang đăng nhập có được chuyển đơn sang trạng thái target không? */
    public static boolean canUpdate(SessionUser actor, Order order, OrderStatus target) {
        if (target == null || !canAccessOrder(actor, order)) return false;
        if (actor.getRole() == Role.CUSTOMER) {
            return target == OrderStatus.CANCELLED && canTransition(order.getStatus(), target);
        }
        return canTransition(order.getStatus(), target);
    }

    /** Khách chỉ được tự hủy đơn của mình khi chưa giao. */
    public static boolean canCustomerCancel(SessionUser actor, Order order) {
        return actor != null && order != null
                && actor.getRole() == Role.CUSTOMER
                && order.getUserId() == actor.getUserId()
                && (order.getStatus() == OrderStatus.PENDING
                || order.getStatus() == OrderStatus.CONFIRMED);
    }

    /** Các trạng thái mà actor hiện tại được phép chọn cho đơn này (cho <select>). */
    public List<OrderStatus> allowedNextStatuses(SessionUser actor, Order order) {
        List<OrderStatus> allowed = new ArrayList<>();
        for (OrderStatus status : nextStatuses(order.getStatus())) {
            if (canUpdate(actor, order, status)) allowed.add(status);
        }
        return allowed;
    }

    // ---------------------------------------------------------------------
    // Danh sách cho Admin / Seller
    // ---------------------------------------------------------------------

    public record OrderPage(List<Order> orders, int total, int page, int size, int pages) {
    }

    public record OrderCounts(int total, int pending, int processing, int completed,
                             int cancelled) {
    }

    /**
     * Một trang đơn cho Admin/Seller kèm bộ lọc trạng thái + khoảng ngày tạo.
     * Quyền được xác định từ SessionUser; Seller chỉ nhận đơn thuộc xưởng của mình.
     */
    public OrderPage pageForManagement(SessionUser actor, OrderStatus statusFilter,
                                       LocalDate from, LocalDate to, int page, int size) {
        if (!canManageOrders(actor)) {
            throw new SecurityException("Không có quyền quản lý đơn hàng");
        }
        int safeSize = size < 1 || size > 100 ? 10 : size;
        try {
            Integer shopOwner = actor.getRole() == Role.SELLER ? actor.getUserId() : null;
            int total = orderDAO.countForManagement(shopOwner, statusFilter, from, to);
            int pages = total == 0 ? 0 : (total + safeSize - 1) / safeSize;
            int safePage = Math.max(1, pages == 0 ? 1 : Math.min(page, pages));
            List<Order> orders = orderDAO.findForManagement(shopOwner, statusFilter, from, to,
                    (safePage - 1) * safeSize, safeSize);
            return new OrderPage(orders, total, safePage, safeSize, pages);
        } catch (SQLException e) {
            throw new IllegalStateException("Không tải được danh sách đơn hàng", e);
        }
    }

    /** Số đơn theo trạng thái của toàn bộ đơn mà actor được quản lý. */
    public OrderCounts countsForManagement(SessionUser actor) {
        if (!canManageOrders(actor)) {
            throw new SecurityException("Không có quyền quản lý đơn hàng");
        }
        try {
            Integer shopOwner = actor.getRole() == Role.SELLER ? actor.getUserId() : null;
            OrderDAO.StatusCounts counts = orderDAO.statusCounts(shopOwner);
            return new OrderCounts(counts.total(), counts.pending(), counts.processing(),
                    counts.completed(), counts.cancelled());
        } catch (SQLException e) {
            throw new IllegalStateException("Không đếm được đơn hàng", e);
        }
    }

    // ---------------------------------------------------------------------
    // Cập nhật trạng thái
    // ---------------------------------------------------------------------

    /**
     * Cập nhật trạng thái đơn. Trả về Outcome lỗi (không ném exception) cho các
     * trường hợp nghiệp vụ; lỗi DB -> SYSTEM message + rollback.
     */
    public Outcome updateStatus(SessionUser actor, int orderId, OrderStatus target, String note) {
        if (actor == null) return Outcome.fail("Vui lòng đăng nhập.");
        if (orderId <= 0 || target == null) return Outcome.fail("Yêu cầu cập nhật không hợp lệ.");

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Optional<Order> found = orderDAO.findById(conn, orderId, true);
                if (found.isEmpty()) {
                    conn.rollback();
                    return Outcome.fail("Đơn hàng không tồn tại.");
                }
                Order order = found.get();

                if (!canAccessOrder(actor, order)) {
                    conn.rollback();
                    return Outcome.fail(denyMessage(actor, order));
                }
                if (actor.getRole() == Role.CUSTOMER && target != OrderStatus.CANCELLED) {
                    conn.rollback();
                    return Outcome.fail("Bạn không có quyền tự cập nhật trạng thái giao hàng của đơn.");
                }
                if (!canTransition(order.getStatus(), target)) {
                    conn.rollback();
                    if (actor.getRole() == Role.CUSTOMER && target == OrderStatus.CANCELLED) {
                        return Outcome.fail("Đơn hàng đang ở trạng thái \""
                                + order.getStatus().getLabel() + "\" nên không thể hủy.");
                    }
                    return Outcome.fail("Không thể chuyển đơn từ \"" + order.getStatus().getLabel()
                            + "\" sang \"" + target.getLabel() + "\".");
                }

                // ----- Kiểm tra trạng thái thanh toán trước khi đổi trạng thái đơn -----
                boolean online = order.getPaymentMethod() == PaymentMethod.ONLINE;
                boolean paid = order.getPaymentStatus() == PaymentStatus.PAID;

                if (online && !paid && target != OrderStatus.CANCELLED) {
                    conn.rollback();
                    return Outcome.fail("Đơn thanh toán trực tuyến chưa được xác nhận thanh toán. "
                            + "Chỉ xử lý khi VNPay đã báo thanh toán thành công.");
                }
                if (online && paid && target == OrderStatus.CANCELLED
                        && actor.getRole() != Role.ADMIN) {
                    conn.rollback();
                    return Outcome.fail("Đơn đã thanh toán trực tuyến, cần hoàn tiền trước khi hủy. "
                            + "Vui lòng liên hệ quản trị viên.");
                }

                String cancelReason = null;
                String historyNote = trimTo(note, MAX_HISTORY_NOTE);
                if (target == OrderStatus.CANCELLED) {
                    cancelReason = trimTo(note, MAX_NOTE);
                    if (cancelReason == null || cancelReason.isBlank()) {
                        cancelReason = "Hủy bởi " + actor.getFullName();
                    }
                    historyNote = cancelReason;
                }

                boolean updated = orderDAO.updateStatus(conn, orderId, order.getStatus(), target,
                        cancelReason);
                if (!updated) {
                    conn.rollback();
                    return Outcome.fail("Trạng thái đơn vừa được thay đổi bởi người khác. "
                            + "Vui lòng tải lại trang.");
                }

                if (target == OrderStatus.CANCELLED) {
                    // Hủy đơn -> hoàn lại tồn kho đã trừ lúc đặt hàng.
                    for (OrderItem item : orderItemDAO.findByOrderId(conn, orderId)) {
                        productDAO.restoreStock(conn, item.getProductId(), item.getQuantity());
                    }
                    // Đơn ONLINE đã PAID: giữ nguyên payment_status = PAID (sự thật kế toán),
                    // KHÔNG tự đánh dấu REFUNDED khi chưa hoàn tiền thực tế.
                    if (online && paid) {
                        String refundNote = "Đã hủy đơn đã thanh toán — CẦN HOÀN TIỀN thủ công qua VNPay";
                        historyNote = historyNote == null || historyNote.isBlank()
                                ? refundNote
                                : refundNote + ". Lý do: " + historyNote;
                    }
                    // Hoàn lượt khuyến mãi nếu mọi đơn của lần áp dụng mã đều đã hủy.
                    if (order.getPromotionUsageId() != null) {
                        promotionDAO.releaseUsageIfNoActiveOrders(conn, order.getPromotionUsageId());
                    }
                } else if (target == OrderStatus.COMPLETED) {
                    // Đơn đã giao thành công mới được tính vào số lượng bán.
                    for (OrderItem item : orderItemDAO.findByOrderId(conn, orderId)) {
                        productDAO.increaseSoldCount(conn, item.getProductId(), item.getQuantity());
                    }
                    // COD: chỉ đánh dấu PAID khi đã giao hàng và thu được tiền.
                    if (!online && !paid) {
                        orderDAO.updatePaymentStatus(conn, orderId, PaymentStatus.PAID, true);
                        historyDAO.insert(conn, orderId, target, target, actor.getUserId(),
                                "Đã thu tiền COD khi giao hàng");
                    }
                }

                historyDAO.insert(conn, orderId, order.getStatus(), target, actor.getUserId(),
                        historyNote);

                conn.commit();
                LOG.info("Order {} đổi trạng thái {} -> {} bởi userId={}",
                        orderId, order.getStatus(), target, actor.getUserId());
                return Outcome.ok("Đã cập nhật đơn #" + order.getOrderCode()
                        + " sang \"" + target.getLabel() + "\".");
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            LOG.error("Lỗi cập nhật trạng thái đơn {} (userId={})", orderId, actor.getUserId(), e);
            return Outcome.fail("Không cập nhật được trạng thái đơn, vui lòng thử lại sau.");
        }
    }

    /** Khách tự hủy đơn (đi qua cùng logic cập nhật + phân quyền). */
    public Outcome cancelByCustomer(SessionUser actor, int orderId, String reason) {
        return updateStatus(actor, orderId, OrderStatus.CANCELLED, reason);
    }

    public List<OrderStatusHistory> history(int orderId) {
        try {
            return historyDAO.findByOrderId(orderId);
        } catch (SQLException e) {
            LOG.error("Không đọc được lịch sử trạng thái đơn {}", orderId, e);
            return List.of();
        }
    }

    private static String denyMessage(SessionUser actor, Order order) {
        return switch (actor.getRole()) {
            case CUSTOMER -> "Bạn không có quyền cập nhật đơn hàng của tài khoản khác.";
            case SELLER -> "Đơn hàng này không thuộc cửa hàng của bạn.";
            case ADMIN -> "Bạn không có quyền cập nhật đơn hàng này.";
        };
    }

    private static String trimTo(String value, int max) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }
}
