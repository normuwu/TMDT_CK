package com.tmdt.service;

import com.tmdt.dao.CustomOrderDAO;
import com.tmdt.model.CustomOrder;
import com.tmdt.model.CustomOrderNotification;
import com.tmdt.model.SessionUser;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Service xử lý nghiệp vụ cho Đơn đặt in 3D theo yêu cầu (Custom 3D Orders).
 *
 * Quy ước: mọi thay đổi trạng thái phải ghi vào database trước, sau đó mới ghi
 * lịch sử + thông báo. Lỗi ở bước thông báo/lịch sử KHÔNG được biến một thao
 * tác đã commit thành "thất bại" (tránh giao diện báo lỗi trong khi DB đã đổi).
 */
public class CustomOrderService {

    private static final Logger LOG = LoggerFactory.getLogger(CustomOrderService.class);
    private static final DateTimeFormatter DATE_CODE_FMT = DateTimeFormatter.ofPattern("yyMMdd");

    private final CustomOrderDAO dao = new CustomOrderDAO();

    public record CreateOutcome(boolean success, String message, CustomOrder order) {
    }

    /**
     * Sinh mã đơn hàng dạng: 3DP-YYMMDD-XXXXXX
     */
    public static String generateOrderCode() {
        String date = LocalDate.now().format(DATE_CODE_FMT);
        String rand = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase();
        return "3DP-" + date + "-" + rand;
    }

    /**
     * Lưu file upload lên thư mục máy chủ và tạo đơn in 3D trong Database.
     * Nếu xảy ra lỗi DB sau khi ghi file, file sẽ lập tức bị xóa để chống rác ổ đĩa.
     */
    public CreateOutcome createOrder(CustomOrder order, InputStream fileContent,
                                     String originalFilename, String uploadDirRealPath) {
        if (order == null || fileContent == null || originalFilename == null) {
            return new CreateOutcome(false, "Thông tin mô hình hoặc file không hợp lệ.", null);
        }

        String ext = getFileExtension(originalFilename).toLowerCase();
        if (!ext.equals("stl") && !ext.equals("obj")) {
            return new CreateOutcome(false, "Chỉ hỗ trợ file mô hình định dạng .stl hoặc .obj", null);
        }

        File dir = new File(uploadDirRealPath);
        if (!dir.exists() && !dir.mkdirs()) {
            LOG.error("Không thể tạo thư mục lưu trữ file 3D: {}", uploadDirRealPath);
            return new CreateOutcome(false, "Lỗi máy chủ: không tạo được thư mục lưu trữ.", null);
        }

        String cleanName = originalFilename.replaceAll("[^a-zA-Z0-9._-]", "_");
        String safeFileName = "3d_" + UUID.randomUUID().toString().replace("-", "").substring(0, 12) + "_" + cleanName;
        Path targetPath = Paths.get(uploadDirRealPath, safeFileName);

        try {
            Files.copy(fileContent, targetPath, StandardCopyOption.REPLACE_EXISTING);
            long bytes = Files.size(targetPath);

            order.setFileName(originalFilename);
            order.setFilePath(safeFileName);
            order.setFileSize(bytes);
            order.setFileExt(ext);
            order.setOrderCode(generateOrderCode());

            int id = dao.insert(order);
            if (id <= 0) {
                deleteFileSilently(targetPath);
                return new CreateOutcome(false, "Không thể lưu đơn hàng vào hệ thống.", null);
            }

            order.setOrderId(id);

            String initialStatus = order.getOrderStatus() != null ? order.getOrderStatus() : "PENDING_QUOTE";
            safeHistory(id, null, initialStatus, "Khách hàng tạo đơn in 3D", order.getUserId());
            safeNotify(order.getUserId(), id, "Đã gửi yêu cầu in 3D #" + order.getOrderCode(),
                    "Yêu cầu in mô hình " + originalFilename
                            + " đã được gửi tới xưởng. Bạn sẽ nhận được báo giá trong thời gian sớm nhất.");

            return new CreateOutcome(true, "Đã gửi yêu cầu in 3D thành công!", order);

        } catch (IOException e) {
            LOG.error("Lỗi khi ghi file 3D: {}", originalFilename, e);
            deleteFileSilently(targetPath);
            return new CreateOutcome(false, "Lỗi khi lưu trữ file mô hình 3D lên máy chủ.", null);
        } catch (SQLException e) {
            LOG.error("Lỗi SQL khi lưu đơn in 3D", e);
            deleteFileSilently(targetPath);
            return new CreateOutcome(false, "Lỗi cơ sở dữ liệu khi tạo đơn hàng.", null);
        }
    }

    /**
     * Xưởng nhập báo giá cho đơn hàng.
     */
    public boolean submitQuote(SessionUser sellerUser, int shopId, String shopName,
                               int orderId, long quotePrice, String quoteNote) {
        if (quotePrice <= 0) {
            return false;
        }
        try {
            boolean ok = dao.submitQuote(orderId, shopId, quotePrice, quoteNote);
            if (ok) {
                Optional<CustomOrder> opt = dao.findById(orderId);
                if (opt.isPresent()) {
                    CustomOrder o = opt.get();
                    String moneyStr = String.format("%,d", quotePrice).replace(',', '.') + "đ";
                    safeHistory(orderId, "PENDING_QUOTE", "QUOTED",
                            "Xưởng báo giá " + moneyStr, sellerUser != null ? sellerUser.getUserId() : null);
                    safeNotify(o.getUserId(), orderId,
                            "🔔 Báo giá mới cho đơn in 3D #" + o.getOrderCode(),
                            "Xưởng " + (shopName != null ? shopName : "in đối tác")
                                    + " đã gửi báo giá: " + moneyStr
                                    + ". Vui lòng kiểm tra và xác nhận để tiến hành sản xuất.");
                }
            }
            return ok;
        } catch (SQLException e) {
            LOG.error("Lỗi khi cập nhật báo giá cho orderId={}", orderId, e);
            return false;
        }
    }

    /**
     * Khách hàng chấp nhận báo giá và chọn thanh toán COD.
     */
    public boolean acceptQuoteWithCod(int orderId, int userId, String recipientName,
                                      String phone, String address) {
        try {
            boolean ok = dao.acceptQuoteAndOrder(orderId, userId, recipientName, phone, address,
                    "COD", "UNPAID", "PRODUCING");
            if (ok) {
                notifyQuoteAccepted(orderId, userId, "COD");
            }
            return ok;
        } catch (SQLException e) {
            LOG.error("Lỗi khi khách hàng xác nhận báo giá COD orderId={}", orderId, e);
            return false;
        }
    }

    /**
     * Khách hàng chấp nhận báo giá và chuyển sang thanh toán VNPay (trạng thái WAITING_PAYMENT).
     */
    public boolean prepareVnPayPayment(int orderId, int userId, String recipientName,
                                       String phone, String address) {
        try {
            boolean firstConfirm = dao.acceptQuoteAndOrder(orderId, userId, recipientName, phone, address,
                    "VNPAY", "UNPAID", "WAITING_PAYMENT");
            if (firstConfirm) {
                notifyQuoteAccepted(orderId, userId, "VNPAY");
                return true;
            }
            // Đã xác nhận báo giá trước đó nhưng thanh toán chưa xong: cho thử lại.
            boolean retried = dao.updatePaymentIntent(orderId, userId, recipientName, phone,
                    address, "VNPAY");
            if (retried) {
                safeHistory(orderId, "WAITING_PAYMENT", "WAITING_PAYMENT",
                        "Khách thử thanh toán VNPay lại", userId);
            }
            return retried;
        } catch (SQLException e) {
            LOG.error("Lỗi khi khách hàng xác nhận thanh toán VNPay orderId={}", orderId, e);
            return false;
        }
    }

    private void notifyQuoteAccepted(int orderId, int userId, String method) {
        Optional<CustomOrder> opt = getById(orderId);
        String code = opt.map(CustomOrder::getOrderCode).orElse(String.valueOf(orderId));
        safeHistory(orderId, "QUOTED", "VNPAY".equals(method) ? "WAITING_PAYMENT" : "PRODUCING",
                "Khách xác nhận báo giá, thanh toán " + method, userId);
        safeNotify(userId, orderId, "Đã xác nhận báo giá đơn #" + code,
                "VNPAY".equals(method)
                        ? "Bạn đã xác nhận báo giá. Vui lòng hoàn tất thanh toán để xưởng bắt đầu sản xuất."
                        : "Bạn đã xác nhận báo giá và chọn thanh toán khi nhận hàng. Xưởng bắt đầu sản xuất.");
    }

    /**
     * Đánh dấu đã thanh toán thành công (VNPay callback hoặc thanh toán trước).
     */
    public boolean markPaid(int orderId) {
        try {
            boolean ok = dao.markPaid(orderId);
            if (ok) {
                Optional<CustomOrder> opt = dao.findById(orderId);
                if (opt.isPresent()) {
                    CustomOrder o = opt.get();
                    safeHistory(orderId, "WAITING_PAYMENT", "PRODUCING",
                            "Thanh toán VNPay thành công", null);
                    safeNotify(o.getUserId(), orderId,
                            "Thanh toán thành công đơn #" + o.getOrderCode(),
                            "Đơn hàng in 3D của bạn đã được thanh toán thành công. "
                                    + "Xưởng đang bắt đầu tiến hành sản xuất.");
                }
            }
            return ok;
        } catch (SQLException e) {
            LOG.error("Lỗi khi cập nhật thanh toán đơn in 3D orderId={}", orderId, e);
            return false;
        }
    }

    /**
     * Ghi nhận thanh toán thất bại (VNPay callback). Không đổi trạng thái đơn,
     * chỉ lưu lịch sử + thông báo để khách thử lại.
     */
    public void notePaymentFailed(int orderId, String reason) {
        Optional<CustomOrder> opt = getById(orderId);
        if (opt.isEmpty()) return;
        CustomOrder o = opt.get();
        safeHistory(orderId, o.getOrderStatus(), o.getOrderStatus(),
                "Thanh toán thất bại: " + reason, null);
        safeNotify(o.getUserId(), orderId, "Thanh toán chưa thành công — đơn #" + o.getOrderCode(),
                "Giao dịch thanh toán không thành công. Bạn có thể thử lại hoặc chọn COD. Chi tiết: " + reason);
    }

    /**
     * Cập nhật trạng thái đơn (Xưởng cập nhật tiến độ: PRODUCING -> SHIPPING -> COMPLETED).
     */
    public boolean updateStatus(int orderId, int shopId, String targetStatus) {
        try {
            Optional<CustomOrder> before = dao.findById(orderId);
            String fromStatus = before.map(CustomOrder::getOrderStatus).orElse(null);
            boolean ok = dao.updateStatus(orderId, shopId, targetStatus);
            if (ok) {
                safeHistory(orderId, fromStatus, targetStatus, "Xưởng cập nhật tiến độ", null);
                if (before.isPresent()) {
                    CustomOrder o = before.get();
                    String label = statusLabel(targetStatus);
                    safeNotify(o.getUserId(), orderId,
                            "Cập nhật tiến độ đơn #" + o.getOrderCode(),
                            "Đơn hàng in 3D của bạn đã chuyển sang trạng thái: " + label);
                }
            }
            return ok;
        } catch (SQLException e) {
            LOG.error("Lỗi khi cập nhật trạng thái đơn in 3D orderId={}", orderId, e);
            return false;
        }
    }

    /**
     * Khách hàng hủy đơn hàng.
     */
    public boolean cancelByCustomer(int orderId, int userId, String reason) {
        try {
            Optional<CustomOrder> before = getByIdAndUser(orderId, userId);
            String fromStatus = before.map(CustomOrder::getOrderStatus).orElse(null);
            boolean ok = dao.cancelByCustomer(orderId, userId, reason);
            if (ok) {
                safeHistory(orderId, fromStatus, "CANCELLED",
                        "Khách hủy đơn: " + (reason == null || reason.isBlank() ? "Không có lý do" : reason),
                        userId);
                String code = before.map(CustomOrder::getOrderCode).orElse(String.valueOf(orderId));
                safeNotify(userId, orderId, "Đã hủy đơn in 3D #" + code,
                        "Đơn hàng đã được hủy theo yêu cầu của bạn.");
            }
            return ok;
        } catch (SQLException e) {
            LOG.error("Lỗi khi hủy đơn in 3D orderId={}", orderId, e);
            return false;
        }
    }

    /**
     * Khách hàng từ chối báo giá của xưởng.
     */
    public boolean rejectQuote(int orderId, int userId, String reason) {
        try {
            boolean ok = dao.rejectQuote(orderId, userId, reason);
            if (ok) {
                safeHistory(orderId, "QUOTED", "CANCELLED",
                        "Khách từ chối báo giá: "
                                + (reason == null || reason.isBlank() ? "Không có lý do" : reason), userId);
                String code = getByIdAndUser(orderId, userId)
                        .map(CustomOrder::getOrderCode).orElse(String.valueOf(orderId));
                safeNotify(userId, orderId, "Đã từ chối báo giá đơn #" + code,
                        "Bạn đã từ chối báo giá và đơn hàng đã được đóng. "
                                + "Nếu cần hỗ trợ thêm, hãy liên hệ bộ phận chăm sóc khách hàng.");
            }
            return ok;
        } catch (SQLException e) {
            LOG.error("Lỗi khi từ chối báo giá orderId={}", orderId, e);
            return false;
        }
    }

    public List<CustomOrderDAO.StatusEvent> getHistory(int orderId) {
        try {
            return dao.findStatusHistory(orderId);
        } catch (SQLException e) {
            LOG.error("Lỗi khi tải lịch sử trạng thái orderId={}", orderId, e);
            return List.of();
        }
    }

    public Optional<CustomOrder> getById(int orderId) {
        try {
            return dao.findById(orderId);
        } catch (SQLException e) {
            LOG.error("Lỗi khi tìm đơn in 3D id={}", orderId, e);
            return Optional.empty();
        }
    }

    public Optional<CustomOrder> getByIdAndUser(int orderId, int userId) {
        try {
            return dao.findByIdAndUser(orderId, userId);
        } catch (SQLException e) {
            LOG.error("Lỗi khi tìm đơn in 3D id={} userId={}", orderId, userId, e);
            return Optional.empty();
        }
    }

    public List<CustomOrder> getCustomerOrders(int userId) {
        try {
            return dao.findByUserId(userId);
        } catch (SQLException e) {
            LOG.error("Lỗi khi tải danh sách đơn in 3D của user={}", userId, e);
            return List.of();
        }
    }

    public List<CustomOrder> getShopOrders(int shopId, String statusFilter) {
        try {
            return dao.findForShop(shopId, statusFilter);
        } catch (SQLException e) {
            LOG.error("Lỗi khi tải danh sách đơn in 3D của shop={}", shopId, e);
            return List.of();
        }
    }

    public List<CustomOrderDAO.SimpleShop> getActiveShops() {
        try {
            return dao.findActiveShops();
        } catch (SQLException e) {
            LOG.error("Lỗi khi lấy danh sách shop", e);
            return List.of();
        }
    }

    public List<CustomOrderNotification> getNotifications(int userId) {
        try {
            return dao.getNotifications(userId);
        } catch (SQLException e) {
            LOG.error("Lỗi khi lấy thông báo user={}", userId, e);
            return List.of();
        }
    }

    public int countQuotedForCustomer(int userId) {
        try {
            return dao.countQuotedForCustomer(userId);
        } catch (SQLException e) {
            return 0;
        }
    }

    public int countUnreadNotifications(int userId) {
        try {
            return dao.countUnreadNotifications(userId);
        } catch (SQLException e) {
            return 0;
        }
    }

    public int countPendingQuoteForShop(int shopId) {
        try {
            return dao.countPendingQuoteForShop(shopId);
        } catch (SQLException e) {
            return 0;
        }
    }

    // ------------------------------------------------------------------
    // Helpers: lịch sử / thông báo không được làm hỏng nghiệp vụ chính
    // ------------------------------------------------------------------

    private void safeNotify(int userId, int orderId, String title, String message) {
        try {
            dao.addNotification(userId, orderId, title, message);
        } catch (SQLException e) {
            LOG.warn("Không tạo được thông báo cho đơn {} — nghiệp vụ chính vẫn thành công",
                    orderId, e);
        }
    }

    private void safeHistory(int orderId, String from, String to, String note, Integer actorId) {
        try {
            dao.addStatusHistory(orderId, from, to, note, actorId);
        } catch (SQLException e) {
            LOG.warn("Không ghi được lịch sử trạng thái đơn {} (bảng migration đã chạy chưa?)",
                    orderId, e);
        }
    }

    private static String statusLabel(String status) {
        if (status == null) return "Không xác định";
        return switch (status) {
            case "PENDING_QUOTE" -> "Chờ xưởng báo giá";
            case "QUOTED" -> "Đã có báo giá";
            case "WAITING_PAYMENT" -> "Chờ thanh toán";
            case "PAID" -> "Đã thanh toán";
            case "PRODUCING" -> "Đang in / gia công";
            case "SHIPPING" -> "Đang giao hàng";
            case "COMPLETED" -> "Hoàn thành";
            case "CANCELLED" -> "Đã hủy";
            default -> status;
        };
    }

    private static String getFileExtension(String name) {
        int dot = name.lastIndexOf('.');
        return dot >= 0 ? name.substring(dot + 1) : "";
    }

    private static void deleteFileSilently(Path path) {
        try {
            if (path != null) Files.deleteIfExists(path);
        } catch (Exception ignored) {
        }
    }
}
