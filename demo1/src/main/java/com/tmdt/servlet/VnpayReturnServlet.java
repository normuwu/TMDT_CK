package com.tmdt.servlet;

import com.tmdt.service.OrderService;
import com.tmdt.util.FlashUtil;
import com.tmdt.util.Views;
import com.tmdt.util.VnPayConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * GET /KhachHang/vnpay-return
 * Nhận kết quả redirect từ cổng thanh toán VNPay.
 *
 * Chỉ chuyển sang xử lý khi:
 *   - cổng thanh toán đã được cấu hình,
 *   - chữ ký vnp_SecureHash hợp lệ,
 *   - vnp_TxnRef chứa danh sách orderId hợp lệ, không trùng,
 *   - vnp_Amount là số nguyên dương chia hết cho 100.
 * Các kiểm tra nghiệp vụ còn lại (đơn tồn tại, đúng phương thức ONLINE, đúng
 * tổng tiền, đúng trạng thái) nằm trong OrderService.processVnpayReturn.
 */
@WebServlet(name = "VnpayReturnServlet", urlPatterns = Views.VNPAY_RETURN_URL)
public class VnpayReturnServlet extends HttpServlet {

    private static final String SUCCESS_CODE = "00";

    private final OrderService orderService = new OrderService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        HttpSession session = request.getSession(true);

        if (!VnPayConfig.isConfigured()) {
            FlashUtil.flashError(session,
                    "Cổng thanh toán VNPay chưa được cấu hình. Vui lòng liên hệ quản trị viên.");
            response.sendRedirect(request.getContextPath() + Views.ORDER_HISTORY_URL);
            return;
        }

        if (!VnPayConfig.verifyReturn(request)) {
            FlashUtil.flashError(session, "Chữ ký giao dịch VNPay không hợp lệ.");
            response.sendRedirect(request.getContextPath() + Views.ORDER_HISTORY_URL);
            return;
        }

        String txnRef = request.getParameter("vnp_TxnRef");
        String responseCode = request.getParameter("vnp_ResponseCode");
        String transactionStatus = request.getParameter("vnp_TransactionStatus");
        String transactionNo = request.getParameter("vnp_TransactionNo");

        List<Integer> orderIds = parseOrderIds(txnRef);
        if (orderIds == null) {
            FlashUtil.flashError(session,
                    "Mã đơn hàng trong giao dịch VNPay không hợp lệ (trùng hoặc sai định dạng).");
            response.sendRedirect(request.getContextPath() + Views.ORDER_HISTORY_URL);
            return;
        }

        Long amountVnd = parseAmount(request.getParameter("vnp_Amount"));
        if (amountVnd == null) {
            FlashUtil.flashError(session,
                    "Số tiền giao dịch VNPay không hợp lệ. Giao dịch không được ghi nhận.");
            response.sendRedirect(request.getContextPath() + Views.ORDER_HISTORY_URL);
            return;
        }

        boolean isSuccess = SUCCESS_CODE.equals(responseCode)
                && SUCCESS_CODE.equals(transactionStatus)
                && transactionNo != null && !transactionNo.isBlank();
        boolean processed = orderService.processVnpayReturn(
                orderIds, isSuccess, transactionNo, responseCode, amountVnd);
        if (!processed) {
            FlashUtil.flashError(session,
                    "Không đối chiếu được giao dịch VNPay với đơn hàng. Vui lòng liên hệ hỗ trợ.");
            response.sendRedirect(request.getContextPath() + Views.ORDER_HISTORY_URL);
            return;
        }

        if (isSuccess) {
            String idsParam = orderIds.stream()
                    .map(String::valueOf)
                    .collect(Collectors.joining(","));
            FlashUtil.flashSuccess(session, "Thanh toán trực tuyến qua VNPay thành công (Mã GD: "
                    + transactionNo + ").");
            response.sendRedirect(request.getContextPath() + Views.ORDER_SUCCESS_URL + "?ids=" + idsParam);
        } else {
            FlashUtil.flashError(session, "Giao dịch VNPay không thành công hoặc đã bị hủy (Mã: "
                    + responseCode + "). Đơn hàng đã được hủy và hoàn lại tồn kho.");
            response.sendRedirect(request.getContextPath() + Views.ORDER_HISTORY_URL);
        }
    }

    /**
     * vnp_Amount là số tiền VNĐ nhân 100 (VNPay quy định).
     * Trả về null nếu thiếu, sai định dạng, không dương hoặc không chia hết cho 100
     * — không làm tròn/cắt bỏ phần lẻ.
     */
    private static Long parseAmount(String raw) {
        if (raw == null || raw.isBlank()) return null;
        String value = raw.trim();
        if (!value.matches("[0-9]{1,18}")) return null;
        try {
            long multiplied = Long.parseLong(value);
            if (multiplied <= 0 || multiplied % 100L != 0) return null;
            long vnd = multiplied / 100L;
            return vnd > 0 ? vnd : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /**
     * Tách danh sách orderId từ vnp_TxnRef có định dạng: "12-13_1730791234567".
     * Trả về null nếu có phần tử sai định dạng hoặc orderId bị lặp — không bỏ qua
     * phần tử lỗi để tránh đánh dấu thanh toán cho một tập đơn không đầy đủ.
     */
    private static List<Integer> parseOrderIds(String txnRef) {
        if (txnRef == null || txnRef.isBlank()) return null;
        String prefix = txnRef.split("_")[0];
        if (prefix.isBlank()) return null;

        List<Integer> ids = new ArrayList<>();
        Set<Integer> seen = new HashSet<>();
        for (String part : prefix.split("-")) {
            try {
                int id = Integer.parseInt(part.trim());
                if (id <= 0) return null;
                if (!seen.add(id)) return null;
                ids.add(id);
            } catch (NumberFormatException e) {
                return null;
            }
        }
        return ids;
    }
}