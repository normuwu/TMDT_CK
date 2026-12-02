package com.tmdt.servlet;

import com.tmdt.model.CustomOrder;
import com.tmdt.model.SessionUser;
import com.tmdt.service.CustomOrderService;
import com.tmdt.util.AuthUtil;
import com.tmdt.util.FlashUtil;
import com.tmdt.util.Views;
import com.tmdt.util.VnPayConfig;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.util.Optional;

/**
 * Servlet xử lý Xác nhận báo giá và Thanh toán cho đơn in 3D:
 *   POST /KhachHang/thanh-toan-don-3d : Xác nhận báo giá (chọn COD hoặc sinh URL chuyển tới VNPay Sandbox)
 *   GET  /KhachHang/vnpay-3d-return  : Nhận kết quả callback từ VNPay Sandbox và cập nhật trạng thái đơn
 */
@WebServlet(name = "CustomOrderPaymentServlet", urlPatterns = {
        "/KhachHang/thanh-toan-don-3d",
        "/KhachHang/vnpay-3d-return"
})
public class CustomOrderPaymentServlet extends HttpServlet {

    private final CustomOrderService orderService = new CustomOrderService();

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        request.setCharacterEncoding("UTF-8");
        SessionUser user = AuthUtil.currentUser(request);
        if (user == null) {
            response.sendRedirect(request.getContextPath() + Views.LOGIN_URL);
            return;
        }

        int orderId;
        try {
            orderId = Integer.parseInt(request.getParameter("orderId"));
        } catch (Exception e) {
            FlashUtil.flashError(request.getSession(true), "Mã đơn hàng không hợp lệ.");
            response.sendRedirect(request.getContextPath() + "/KhachHang/don-hang-3d");
            return;
        }

        Optional<CustomOrder> opt = orderService.getByIdAndUser(orderId, user.getUserId());
        if (opt.isEmpty()) {
            FlashUtil.flashError(request.getSession(true), "Đơn hàng in 3D không tồn tại.");
            response.sendRedirect(request.getContextPath() + "/KhachHang/don-hang-3d");
            return;
        }

        CustomOrder order = opt.get();
        if (!"QUOTED".equals(order.getQuoteStatus()) && !"WAITING_PAYMENT".equals(order.getOrderStatus())) {
            FlashUtil.flashError(request.getSession(true), "Đơn hàng chưa có báo giá hoặc không ở trạng thái chờ thanh toán.");
            response.sendRedirect(request.getContextPath() + "/KhachHang/chi-tiet-don-hang-3d?id=" + orderId);
            return;
        }

        String recipientName = trimOr(request.getParameter("recipientName"), order.getRecipientName());
        String recipientPhone = trimOr(request.getParameter("recipientPhone"), order.getRecipientPhone());
        String shippingAddress = trimOr(request.getParameter("shippingAddress"), order.getShippingAddress());
        String paymentMethod = trimOr(request.getParameter("paymentMethod"), "COD").toUpperCase();

        if (recipientName.isBlank() || recipientPhone.isBlank() || shippingAddress.isBlank()) {
            FlashUtil.flashError(request.getSession(true), "Vui lòng nhập đầy đủ tên, số điện thoại và địa chỉ giao hàng.");
            response.sendRedirect(request.getContextPath() + "/KhachHang/chi-tiet-don-hang-3d?id=" + orderId);
            return;
        }

        long quotePrice = order.getQuotePrice() != null ? order.getQuotePrice() : 0L;
        if (quotePrice <= 0) {
            FlashUtil.flashError(request.getSession(true), "Giá báo không hợp lệ.");
            response.sendRedirect(request.getContextPath() + "/KhachHang/chi-tiet-don-hang-3d?id=" + orderId);
            return;
        }

        if ("COD".equals(paymentMethod)) {
            // Xác nhận và thanh toán khi nhận hàng
            boolean ok = orderService.acceptQuoteWithCod(orderId, user.getUserId(),
                    recipientName, recipientPhone, shippingAddress);
            if (ok) {
                FlashUtil.flashSuccess(request.getSession(true),
                        "Đã xác nhận báo giá và chọn thanh toán COD. Xưởng đang tiến hành sản xuất sản phẩm của bạn!");
            } else {
                FlashUtil.flashError(request.getSession(true), "Lỗi khi cập nhật trạng thái đơn hàng.");
            }
            response.sendRedirect(request.getContextPath() + "/KhachHang/chi-tiet-don-hang-3d?id=" + orderId);

        } else if ("VNPAY".equals(paymentMethod)) {
            // Chuẩn bị thanh toán VNPay
            boolean ok = orderService.prepareVnPayPayment(orderId, user.getUserId(),
                    recipientName, recipientPhone, shippingAddress);
            if (!ok) {
                FlashUtil.flashError(request.getSession(true), "Lỗi khi cập nhật thông tin đơn hàng trước khi thanh toán.");
                response.sendRedirect(request.getContextPath() + "/KhachHang/chi-tiet-don-hang-3d?id=" + orderId);
                return;
            }

            // Tạo mã giao dịch VNPay: 3D_<orderId>_<timestamp>
            String txnRef = "3D_" + orderId + "_" + System.currentTimeMillis();
            String orderInfo = "Thanh toan don in 3D " + order.getOrderCode();

            // URL trả về riêng của đơn in 3D — phải nằm trong chuỗi ký, không sửa
            // tham số sau khi đã tạo chữ ký (nếu sửa, VNPay sẽ báo sai chữ ký).
            String customReturnUrl = request.getScheme() + "://" + request.getServerName()
                    + ((request.getServerPort() == 80 || request.getServerPort() == 443) ? "" : ":" + request.getServerPort())
                    + request.getContextPath() + "/KhachHang/vnpay-3d-return";

            try {
                String paymentUrl = VnPayConfig.buildPaymentUrl(
                        request, txnRef, quotePrice, orderInfo, customReturnUrl);
                response.sendRedirect(paymentUrl);
            } catch (IllegalStateException | IllegalArgumentException e) {
                FlashUtil.flashError(request.getSession(true), e.getMessage()
                        + " Vui lòng chọn COD hoặc thử lại sau.");
                response.sendRedirect(request.getContextPath()
                        + "/KhachHang/chi-tiet-don-hang-3d?id=" + orderId);
            }

        } else {
            FlashUtil.flashError(request.getSession(true), "Phương thức thanh toán không được hỗ trợ.");
            response.sendRedirect(request.getContextPath() + "/KhachHang/chi-tiet-don-hang-3d?id=" + orderId);
        }
    }

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        // Nhận kết quả redirect từ cổng VNPay Sandbox
        HttpSession session = request.getSession(true);

        if (!VnPayConfig.isConfigured()) {
            FlashUtil.flashError(session,
                    "Cổng thanh toán VNPay chưa được cấu hình. Vui lòng liên hệ quản trị viên.");
            response.sendRedirect(request.getContextPath() + "/KhachHang/don-hang-3d");
            return;
        }

        if (!VnPayConfig.verifyReturn(request)) {
            FlashUtil.flashError(session, "Chữ ký giao dịch VNPay không hợp lệ.");
            response.sendRedirect(request.getContextPath() + "/KhachHang/don-hang-3d");
            return;
        }

        String txnRef = request.getParameter("vnp_TxnRef");
        String responseCode = request.getParameter("vnp_ResponseCode");
        String transactionStatus = request.getParameter("vnp_TransactionStatus");
        String transactionNo = request.getParameter("vnp_TransactionNo");

        int orderId = parseOrderIdFromTxn(txnRef);
        if (orderId <= 0) {
            FlashUtil.flashError(session, "Không xác định được mã đơn hàng in 3D từ giao dịch VNPay.");
            response.sendRedirect(request.getContextPath() + "/KhachHang/don-hang-3d");
            return;
        }

        boolean isSuccess = "00".equals(responseCode)
                && "00".equals(transactionStatus)
                && transactionNo != null && !transactionNo.isBlank();

        if (isSuccess) {
            orderService.markPaid(orderId);
            FlashUtil.flashSuccess(session, "Thanh toán trực tuyến VNPay thành công (Mã GD: "
                    + (transactionNo != null ? transactionNo : "") + "). Xưởng đã nhận được thanh toán và đang tiến hành in!");
        } else {
            // Lưu lịch sử + thông báo thất bại; không đổi trạng thái đơn trong DB.
            orderService.notePaymentFailed(orderId, "Mã lỗi VNPay: " + responseCode);
            FlashUtil.flashError(session, "Giao dịch thanh toán VNPay không thành công hoặc bị hủy (Mã lỗi: "
                    + responseCode + "). Bạn có thể thử lại hoặc chọn hình thức COD.");
        }

        response.sendRedirect(request.getContextPath() + "/KhachHang/chi-tiet-don-hang-3d?id=" + orderId);
    }

    private static int parseOrderIdFromTxn(String txnRef) {
        if (txnRef == null || txnRef.isBlank()) return 0;
        try {
            // Định dạng: "3D_<orderId>_<timestamp>"
            String[] parts = txnRef.split("_");
            if (parts.length >= 2) {
                return Integer.parseInt(parts[1].trim());
            }
        } catch (Exception ignored) {
        }
        return 0;
    }

    private static String trimOr(String s, String def) {
        return (s == null || s.isBlank()) ? (def != null ? def : "") : s.trim();
    }
}
