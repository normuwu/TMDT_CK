package com.tmdt.service;

import com.tmdt.dao.OrderDAO;
import com.tmdt.dao.OrderItemDAO;
import com.tmdt.dao.OrderStatusHistoryDAO;
import com.tmdt.dao.ProductDAO;
import com.tmdt.dao.PromotionDAO;
import com.tmdt.model.Cart;
import com.tmdt.model.CartItem;
import com.tmdt.model.CartProduct;
import com.tmdt.model.Order;
import com.tmdt.model.OrderItem;
import com.tmdt.model.OrderStatus;
import com.tmdt.model.PaymentMethod;
import com.tmdt.model.PaymentStatus;
import com.tmdt.model.ProductMaterial;
import com.tmdt.model.Promotion;
import com.tmdt.model.SessionUser;
import com.tmdt.util.DBConnection;
import com.tmdt.util.ValidationUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Nghiệp vụ đặt hàng (COD + VNPay) & lịch sử mua hàng.
 */
public class OrderService {

    private static final Logger LOG = LoggerFactory.getLogger(OrderService.class);
    private static final DateTimeFormatter CODE_TIME = DateTimeFormatter.ofPattern("yyMMddHHmmssSSS");
    private static final AtomicInteger CODE_SEQ = new AtomicInteger();
    private static final int MAX_NOTE = 500;          // orders.note VARCHAR(500)
    private static final int MAX_ADDRESS = 300;       // orders.shipping_address VARCHAR(300)

    private final OrderDAO orderDAO = new OrderDAO();
    private final OrderItemDAO orderItemDAO = new OrderItemDAO();
    private final ProductDAO productDAO = new ProductDAO();
    private final PromotionDAO promotionDAO = new PromotionDAO();
    private final PromotionService promotionService = new PromotionService();
    private final OrderStatusHistoryDAO historyDAO = new OrderStatusHistoryDAO();

    public enum PlaceStatus {
        SUCCESS, VALIDATION_ERROR, EMPTY_CART, PRODUCT_UNAVAILABLE, OUT_OF_STOCK,
        SHOP_NOT_FOUND, PROMOTION_INVALID, SYSTEM_ERROR
    }

    public record PlaceOutcome(PlaceStatus status, Map<String, String> fieldErrors,
                               String message, List<Order> orders) {
        public boolean success() {
            return status == PlaceStatus.SUCCESS;
        }
    }

    // ---------------------------------------------------------------------
    // Đặt hàng (COD & VNPay)
    // ---------------------------------------------------------------------

    public PlaceOutcome placeCodOrder(int userId, Cart cart, String fullName,
                                      String phone, String address, String note,
                                      String promotionCode) {
        return placeOrder(userId, cart, fullName, phone, address, note,
                promotionCode, PaymentMethod.COD);
    }

    public PlaceOutcome placeOrder(int userId, Cart cart, String fullName,
                                   String phone, String address, String note,
                                   String promotionCode, PaymentMethod paymentMethod) {
        PaymentMethod method = (paymentMethod == null) ? PaymentMethod.COD : paymentMethod;

        Map<String, String> errors = validateRecipient(fullName, phone, address, note);
        if (!errors.isEmpty()) {
            return new PlaceOutcome(PlaceStatus.VALIDATION_ERROR, errors,
                    "Vui lòng kiểm tra lại thông tin nhận hàng.", List.of());
        }
        if (cart == null || cart.isEmpty()) {
            return new PlaceOutcome(PlaceStatus.EMPTY_CART, Map.of(),
                    "Giỏ hàng đang trống, chưa thể đặt hàng.", List.of());
        }

        String name = fullName.trim();
        String normPhone = ValidationUtil.normalizePhone(phone);
        String shipAddress = address.trim();
        String noteValue = note == null ? "" : note.trim();

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                Map<Integer, CartProduct> locked = lockCartProducts(conn, cart);

                // Gom các dòng theo xưởng — mỗi xưởng sẽ thành một đơn riêng.
                LinkedHashMap<Integer, List<OrderLine>> bySupplier = new LinkedHashMap<>();
                for (CartItem cartItem : cart.getItems()) {
                    CartProduct product = locked.get(cartItem.getProductId());
                    if (product == null) {
                        return rollback(conn, new PlaceOutcome(PlaceStatus.PRODUCT_UNAVAILABLE, Map.of(),
                                "Sản phẩm \"" + cartItem.getName() + "\" không còn bán. Vui lòng xóa khỏi giỏ.",
                                List.of()));
                    }
                    if (cartItem.getQuantity() > product.getStockQuantity()) {
                        return rollback(conn, new PlaceOutcome(PlaceStatus.OUT_OF_STOCK, Map.of(),
                                "Sản phẩm \"" + product.getName() + "\" chỉ còn "
                                        + product.getStockQuantity() + " sản phẩm.",
                                List.of()));
                    }

                    BigDecimal unitPrice = BigDecimal.valueOf(product.getPrice())
                            .setScale(2, RoundingMode.HALF_UP);
                    String lineName = product.getName();

                    if (cartItem.getMaterialId() != null) {
                        Optional<ProductMaterial> material = productDAO.findMaterial(
                                conn, product.getProductId(), cartItem.getMaterialId(), true);
                        if (material.isEmpty()) {
                            return rollback(conn, new PlaceOutcome(PlaceStatus.PRODUCT_UNAVAILABLE, Map.of(),
                                    "Vật liệu của sản phẩm \"" + product.getName()
                                            + "\" không còn khả dụng. Vui lòng chọn lại.",
                                    List.of()));
                        }
                        unitPrice = BigDecimal.valueOf(material.get().getPrice())
                                .setScale(2, RoundingMode.HALF_UP);
                        lineName = lineName + " (" + material.get().getName() + ")";
                    }

                    bySupplier.computeIfAbsent(product.getSupplierId(), k -> new ArrayList<>())
                            .add(new OrderLine(product, cartItem.getQuantity(), unitPrice, lineName));
                }

                List<Order> created = new ArrayList<>();
                LocalDateTime now = LocalDateTime.now();

                // Mỗi xưởng một đơn: chốt shop_id và tạm tính của từng đơn trước.
                Map<Integer, Integer> shopIdBySupplier = new LinkedHashMap<>();
                Map<Integer, BigDecimal> subtotalBySupplier = new LinkedHashMap<>();
                BigDecimal cartSubtotal = BigDecimal.ZERO.setScale(2);

                for (Map.Entry<Integer, List<OrderLine>> entry : bySupplier.entrySet()) {
                    Optional<Integer> shopId = orderDAO.findShopIdBySupplier(conn, entry.getKey());
                    if (shopId.isEmpty()) {
                        LOG.warn("Supplier {} chưa có shop trong bảng shops", entry.getKey());
                        return rollback(conn, new PlaceOutcome(PlaceStatus.SHOP_NOT_FOUND, Map.of(),
                                "Xưởng in của sản phẩm trong giỏ chưa mở cửa hàng. Vui lòng chọn sản phẩm khác.",
                                List.of()));
                    }
                    shopIdBySupplier.put(entry.getKey(), shopId.get());

                    BigDecimal subtotal = BigDecimal.ZERO;
                    for (OrderLine line : entry.getValue()) {
                        subtotal = subtotal.add(line.unitPrice()
                                .multiply(BigDecimal.valueOf(line.quantity())));
                    }
                    subtotal = subtotal.setScale(2, RoundingMode.HALF_UP);
                    subtotalBySupplier.put(entry.getKey(), subtotal);
                    cartSubtotal = cartSubtotal.add(subtotal);
                }

                // Kiểm tra lại mã khuyến mãi NGAY TRONG transaction, trên dòng promotions đã khóa.
                Promotion promotion = null;
                Integer promotionUsageId = null;
                BigDecimal totalDiscount = BigDecimal.ZERO.setScale(2);
                if (promotionCode != null && !promotionCode.isBlank()) {
                    PromotionService.Preview preview =
                            promotionService.validateForOrder(conn, promotionCode, cartSubtotal);
                    if (!preview.valid()) {
                        return rollback(conn, new PlaceOutcome(PlaceStatus.PROMOTION_INVALID, Map.of(),
                                preview.message(), List.of()));
                    }
                    promotion = preview.promotion();
                    if (promotion.getShopId() != null) {
                        for (Integer orderShopId : shopIdBySupplier.values()) {
                            if (orderShopId.intValue() != promotion.getShopId().intValue()) {
                                return rollback(conn, new PlaceOutcome(PlaceStatus.PROMOTION_INVALID, Map.of(),
                                        "Mã khuyến mãi này chỉ áp dụng cho đơn hàng của một xưởng. "
                                                + "Vui lòng tách đơn hoặc bỏ mã.",
                                        List.of()));
                            }
                        }
                    }
                    totalDiscount = preview.discount();

                    // Tăng lượt dùng đúng 1 lần cho cả lần đặt hàng; hết lượt -> rollback toàn bộ.
                    if (!promotionDAO.incrementUsedCount(conn, promotion.getPromotionId())) {
                        return rollback(conn, new PlaceOutcome(PlaceStatus.PROMOTION_INVALID, Map.of(),
                                "Mã khuyến mãi đã hết lượt sử dụng.", List.of()));
                    }

                    // Một bản ghi lượt dùng cho toàn bộ lần đặt hàng (có thể tách nhiều đơn
                    // theo xưởng), để khi hủy chỉ hoàn đúng một lượt.
                    promotionUsageId = promotionDAO.insertUsage(conn,
                            promotion.getPromotionId(), userId, nextCode(), totalDiscount);
                }

                BigDecimal allocatedDiscount = BigDecimal.ZERO.setScale(2);
                int groupIndex = 0;

                for (Map.Entry<Integer, List<OrderLine>> entry : bySupplier.entrySet()) {
                    List<OrderLine> lines = entry.getValue();
                    BigDecimal subtotal = subtotalBySupplier.get(entry.getKey());

                    BigDecimal discount;
                    groupIndex++;
                    if (promotion == null) {
                        discount = BigDecimal.ZERO.setScale(2);
                    } else if (groupIndex == bySupplier.size()) {
                        discount = totalDiscount.subtract(allocatedDiscount);
                        if (discount.signum() < 0) discount = BigDecimal.ZERO.setScale(2);
                        if (discount.compareTo(subtotal) > 0) discount = subtotal;
                    } else {
                        discount = PromotionService.shareOf(totalDiscount, subtotal, cartSubtotal);
                    }
                    allocatedDiscount = allocatedDiscount.add(discount);

                    Order order = new Order();
                    order.setOrderCode(nextCode());
                    order.setUserId(userId);
                    order.setShopId(shopIdBySupplier.get(entry.getKey()));
                    order.setShopName(lines.get(0).product().getSupplierName());
                    order.setPromotionId(promotion == null ? null : promotion.getPromotionId());
                    order.setPromotionUsageId(promotionUsageId);
                    order.setRecipientName(name);
                    order.setRecipientPhone(normPhone);
                    order.setShippingAddress(shipAddress);
                    order.setNote(noteValue.isEmpty() ? null : noteValue);
                    order.setSubtotalAmount(subtotal);
                    order.setShippingFee(BigDecimal.ZERO.setScale(2));
                    order.setDiscountAmount(discount);
                    order.setTotalAmount(subtotal.subtract(discount));
                    order.setStatus(OrderStatus.PENDING);
                    order.setPaymentMethod(method);
                    order.setPaymentStatus(PaymentStatus.PENDING);
                    order.setCreatedAt(now);

                    orderDAO.insert(conn, order);

                    List<OrderItem> savedItems = new ArrayList<>();
                    for (OrderLine line : lines) {
                        OrderItem item = new OrderItem();
                        item.setProductId(line.product().getProductId());
                        item.setProductName(line.name());
                        item.setUnitPrice(line.unitPrice());
                        item.setQuantity(line.quantity());
                        item.setLineTotal(line.unitPrice()
                                .multiply(BigDecimal.valueOf(line.quantity()))
                                .setScale(2, RoundingMode.HALF_UP));
                        orderItemDAO.insert(conn, order.getOrderId(), item);
                        savedItems.add(item);

                        if (!productDAO.decreaseStock(conn, line.product().getProductId(), line.quantity())) {
                            throw new SQLException("Không đủ tồn kho khi cập nhật sản phẩm "
                                    + line.product().getProductId());
                        }
                    }
                    order.setItems(savedItems);

                    orderDAO.insertPayment(conn, order.getOrderId(), method,
                            order.getTotalAmount(), PaymentStatus.PENDING);

                    String initNote = (method == PaymentMethod.ONLINE)
                            ? "Đơn hàng được tạo (Chờ thanh toán qua VNPay)"
                            : "Đơn hàng được tạo";
                    historyDAO.insert(conn, order.getOrderId(), null, OrderStatus.PENDING,
                            userId, initNote);

                    created.add(order);
                }

                conn.commit();
                LOG.info("Đã tạo {} đơn ({}) cho userId={}", created.size(), method, userId);
                return new PlaceOutcome(PlaceStatus.SUCCESS, Map.of(),
                        "Đặt hàng thành công.", created);
            } catch (SQLException e) {
                conn.rollback();
                LOG.error("Đặt hàng thất bại, đã rollback (userId={})", userId, e);
                return new PlaceOutcome(PlaceStatus.SYSTEM_ERROR, Map.of(),
                        "Không lưu được đơn hàng, vui lòng thử lại sau.", List.of());
            } catch (RuntimeException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            LOG.error("Không kết nối được DB để đặt hàng (userId={})", userId, e);
            return new PlaceOutcome(PlaceStatus.SYSTEM_ERROR, Map.of(),
                    "Không kết nối được cơ sở dữ liệu, vui lòng thử lại sau.", List.of());
        }
    }

    // ---------------------------------------------------------------------
    // Xử lý kết quả trả về từ cổng thanh toán VNPay
    // ---------------------------------------------------------------------

    /**
     * Cập nhật kết quả thanh toán VNPay cho các đơn vừa đặt.
     *
     * Chỉ đánh dấu PAID khi: chữ ký đã được VnpayReturnServlet xác thực, mọi orderId
     * đều tồn tại, không trùng, đều là đơn ONLINE đang chờ thanh toán, tổng tiền trả
     * về khớp chính xác tổng total_amount trong DB và không có đơn nào đã bị hủy.
     * Callback lặp lại được xử lý idempotent (không trừ kho/cộng lượt lần hai).
     */
    public boolean processVnpayReturn(List<Integer> orderIds, boolean paymentSuccess,
                                      String transactionNo, String responseCode,
                                      long amountVnd) {
        if (orderIds == null || orderIds.isEmpty() || amountVnd <= 0) {
            return false;
        }
        if (paymentSuccess && (transactionNo == null || transactionNo.isBlank())) {
            return false;
        }
        Set<Integer> uniqueIds = new LinkedHashSet<>(orderIds);
        if (uniqueIds.size() != orderIds.size()) {
            LOG.warn("VNPay callback chứa orderId trùng: {}", orderIds);
            return false;
        }

        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                List<Integer> sortedIds = new ArrayList<>(uniqueIds);
                Collections.sort(sortedIds);

                List<Order> orders = new ArrayList<>();
                BigDecimal expected = BigDecimal.ZERO.setScale(2);
                int alreadyPaid = 0;
                int alreadyCancelled = 0;

                for (Integer orderId : sortedIds) {
                    if (orderId == null || orderId <= 0) {
                        conn.rollback();
                        return false;
                    }
                    Optional<Order> found = orderDAO.findById(conn, orderId, true);
                    if (found.isEmpty()) {
                        LOG.warn("VNPay callback tham chiếu đơn không tồn tại: {}", orderId);
                        conn.rollback();
                        return false;
                    }
                    Order order = found.get();
                    if (order.getPaymentMethod() != PaymentMethod.ONLINE) {
                        LOG.warn("Đơn {} không phải thanh toán ONLINE, bỏ qua callback VNPay", orderId);
                        conn.rollback();
                        return false;
                    }
                    if (order.getTotalAmount() == null || order.getTotalAmount().signum() <= 0) {
                        conn.rollback();
                        return false;
                    }
                    if (order.getStatus() == OrderStatus.CANCELLED) {
                        // Đơn đã hủy không được chuyển PAID; callback thất bại lặp lại thì
                        // coi như đã xử lý trước đó.
                        if (paymentSuccess || order.getPaymentStatus() == PaymentStatus.PAID) {
                            conn.rollback();
                            return false;
                        }
                        alreadyCancelled++;
                    }
                    if (order.getPaymentStatus() == PaymentStatus.PAID) {
                        alreadyPaid++;
                    }
                    orders.add(order);
                    expected = expected.add(order.getTotalAmount());
                }

                if (expected.signum() <= 0
                        || expected.compareTo(BigDecimal.valueOf(amountVnd)) != 0) {
                    LOG.warn("VNPay amount mismatch: expected={} received={} orders={}",
                            expected, amountVnd, orderIds);
                    conn.rollback();
                    return false;
                }

                if (paymentSuccess) {
                    // Callback lặp lại sau khi đã ghi nhận PAID: không cập nhật lần hai.
                    if (alreadyPaid == orders.size()) {
                        conn.rollback();
                        return true;
                    }
                    if (alreadyPaid > 0 || alreadyCancelled > 0) {
                        conn.rollback();
                        return false;
                    }
                    for (Order order : orders) {
                        orderDAO.updatePaymentAfterVnpay(conn, order.getOrderId(),
                                PaymentStatus.PAID, transactionNo, true);
                        historyDAO.insert(conn, order.getOrderId(), order.getStatus(),
                                order.getStatus(), order.getUserId(),
                                "Đã thanh toán trực tuyến qua VNPay (Mã GD: "
                                        + (transactionNo == null ? "N/A" : transactionNo) + ")");
                    }
                } else {
                    if (alreadyPaid > 0) {
                        // Không hạ một đơn đã PAID xuống FAILED bằng callback thất bại.
                        conn.rollback();
                        return false;
                    }
                    for (Order order : orders) {
                        int orderId = order.getOrderId();
                        orderDAO.updatePaymentAfterVnpay(conn, orderId, PaymentStatus.FAILED,
                                transactionNo, false);
                        if (order.getStatus() != OrderStatus.PENDING) {
                            continue;
                        }
                        String reason = "Thanh toán VNPay không thành công hoặc bị hủy (Mã: "
                                + (responseCode == null ? "N/A" : responseCode) + ")";
                        if (orderDAO.updateStatus(conn, orderId, OrderStatus.PENDING,
                                OrderStatus.CANCELLED, reason)) {
                            for (OrderItem item : orderItemDAO.findByOrderId(conn, orderId)) {
                                productDAO.restoreStock(conn, item.getProductId(), item.getQuantity());
                            }
                            historyDAO.insert(conn, orderId, OrderStatus.PENDING,
                                    OrderStatus.CANCELLED, order.getUserId(), reason);
                            releasePromotionUsage(conn, order);
                        }
                    }
                }
                conn.commit();
                return true;
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            LOG.error("Lỗi cập nhật kết quả VNPay cho orders={}", orderIds, e);
            return false;
        }
    }

    /**
     * Hủy các đơn ONLINE còn PENDING thanh toán quá hạn (mặc định 15 phút, khớp
     * vnp_ExpireDate) và hoàn tồn kho trong cùng transaction. Chạy bởi
     * OrderExpiryScheduler — không tạo thread ngoài vòng đời servlet.
     *
     * @return số đơn đã hủy
     */
    public int expireUnpaidOnlineOrders(int minutes) {
        int expireMinutes = minutes <= 0 ? 15 : minutes;
        int expired = 0;
        try (Connection conn = DBConnection.getConnection()) {
            conn.setAutoCommit(false);
            try {
                List<Integer> ids = orderDAO.findExpiredUnpaidOnlineIds(conn, expireMinutes, 200);
                for (Integer orderId : ids) {
                    Optional<Order> found = orderDAO.findById(conn, orderId, true);
                    if (found.isEmpty()) continue;
                    Order order = found.get();
                    if (order.getStatus() != OrderStatus.PENDING
                            || order.getPaymentMethod() != PaymentMethod.ONLINE
                            || order.getPaymentStatus() != PaymentStatus.PENDING) {
                        continue;
                    }
                    String reason = "Hết hạn thanh toán trực tuyến sau " + expireMinutes + " phút";
                    if (!orderDAO.updateStatus(conn, orderId, OrderStatus.PENDING,
                            OrderStatus.CANCELLED, reason)) {
                        continue;
                    }
                    orderDAO.updatePaymentAfterVnpay(conn, orderId, PaymentStatus.FAILED, null, false);
                    for (OrderItem item : orderItemDAO.findByOrderId(conn, orderId)) {
                        productDAO.restoreStock(conn, item.getProductId(), item.getQuantity());
                    }
                    historyDAO.insert(conn, orderId, OrderStatus.PENDING, OrderStatus.CANCELLED,
                            null, reason);
                    releasePromotionUsage(conn, order);
                    expired++;
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            }
        } catch (SQLException e) {
            LOG.error("Lỗi hủy đơn ONLINE quá hạn thanh toán", e);
        }
        if (expired > 0) {
            LOG.info("Đã hủy {} đơn ONLINE quá hạn thanh toán và hoàn kho", expired);
        }
        return expired;
    }

    /** Hoàn lượt khuyến mãi khi mọi đơn của lần áp dụng mã đều đã hủy (idempotent). */
    private void releasePromotionUsage(Connection conn, Order order) throws SQLException {
        if (order.getPromotionUsageId() == null) return;
        promotionDAO.releaseUsageIfNoActiveOrders(conn, order.getPromotionUsageId());
    }

    // ---------------------------------------------------------------------
    // Lịch sử / chi tiết
    // ---------------------------------------------------------------------

    public List<Order> history(int userId) {
        try {
            return orderDAO.findByUserId(userId);
        } catch (SQLException e) {
            throw new IllegalStateException("Không tải được lịch sử mua hàng", e);
        }
    }

    /** Chi tiết đơn kèm kiểm tra chủ sở hữu (userId lấy từ session). */
    public Optional<Order> detail(int userId, int orderId) {
        try {
            Optional<Order> order = orderDAO.findByIdAndUser(orderId, userId);
            if (order.isPresent()) {
                order.get().setItems(orderItemDAO.findByOrderId(orderId));
            }
            return order;
        } catch (SQLException e) {
            throw new IllegalStateException("Không tải được chi tiết đơn hàng", e);
        }
    }

    /**
     * Chi tiết đơn cho ADMIN/SELLER (trang quản lý đơn).
     */
    public Optional<Order> detailForManagement(SessionUser actor, int orderId) {
        try (Connection conn = DBConnection.getConnection()) {
            Optional<Order> order = orderDAO.findById(conn, orderId, false);
            if (order.isEmpty() || !OrderStatusService.canAccessOrder(actor, order.get())) {
                return Optional.empty();
            }
            order.get().setItems(orderItemDAO.findByOrderId(conn, orderId));
            return order;
        } catch (SQLException e) {
            throw new IllegalStateException("Không tải được chi tiết đơn hàng", e);
        }
    }

    /**
     * Các đơn vừa tạo cho trang "đặt hàng thành công".
     */
    public List<Order> successOrders(int userId, List<Integer> orderIds) {
        List<Order> result = new ArrayList<>();
        for (Integer id : orderIds) {
            if (id == null) continue;
            detail(userId, id).ifPresent(result::add);
        }
        return result;
    }

    // ---------------------------------------------------------------------
    // Helpers
    // ---------------------------------------------------------------------

    private Map<String, String> validateRecipient(String fullName, String phone,
                                                  String address, String note) {
        Map<String, String> errors = new LinkedHashMap<>();
        String name = fullName == null ? "" : fullName.trim();
        String normPhone = ValidationUtil.normalizePhone(phone);
        String addr = address == null ? "" : address.trim();
        String noteValue = note == null ? "" : note.trim();

        if (!ValidationUtil.isValidFullName(name)) {
            errors.put("fullName", "Vui lòng nhập họ và tên người nhận (tối đa 100 ký tự).");
        }
        if (!ValidationUtil.isValidVnPhone(normPhone)) {
            errors.put("phone", "Số điện thoại chưa hợp lệ (10 số, bắt đầu bằng 0).");
        }
        if (addr.isEmpty() || addr.length() > MAX_ADDRESS) {
            errors.put("address", "Vui lòng nhập địa chỉ nhận hàng (tối đa " + MAX_ADDRESS + " ký tự).");
        }
        if (noteValue.length() > MAX_NOTE) {
            errors.put("note", "Ghi chú tối đa " + MAX_NOTE + " ký tự.");
        }
        return errors;
    }

    private Map<Integer, CartProduct> lockCartProducts(Connection conn, Cart cart) throws SQLException {
        List<Integer> ids = new ArrayList<>();
        for (CartItem item : cart.getItems()) {
            ids.add(item.getProductId());
        }
        Map<Integer, CartProduct> byId = new HashMap<>();
        for (CartProduct p : productDAO.findCartProductsForUpdate(conn, ids)) {
            byId.put(p.getProductId(), p);
        }
        return byId;
    }

    private static PlaceOutcome rollback(Connection conn, PlaceOutcome outcome) throws SQLException {
        conn.rollback();
        return outcome;
    }

    private static String nextCode() {
        return "PK" + LocalDateTime.now().format(CODE_TIME)
                + String.format("%02d", Math.floorMod(CODE_SEQ.incrementAndGet(), 100));
    }

    private record OrderLine(CartProduct product, int quantity,
                             BigDecimal unitPrice, String name) {
    }
}