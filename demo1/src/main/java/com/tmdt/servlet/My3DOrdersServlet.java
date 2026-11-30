package com.tmdt.servlet;

import com.tmdt.model.CustomOrder;
import com.tmdt.model.CustomOrderNotification;
import com.tmdt.model.SessionUser;
import com.tmdt.service.CustomOrderService;
import com.tmdt.util.AuthUtil;
import com.tmdt.util.FlashUtil;
import com.tmdt.util.Views;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Servlet hiển thị danh sách đơn in 3D và chi tiết đơn in 3D cho khách hàng:
 *   GET  /KhachHang/don-hang-3d                 : Danh sách đơn in 3D của tôi
 *   GET  /KhachHang/chi-tiet-don-hang-3d?id=123 : Chi tiết 1 đơn in 3D
 *   POST /KhachHang/don-hang-3d (action=cancel|reject-quote): Hủy đơn / từ chối báo giá
 *
 * Mọi dữ liệu lấy từ custom_orders theo user_id trong session; không có dữ
 * liệu mock hay trạng thái tự đổi ở phía JavaScript.
 */
@WebServlet(name = "My3DOrdersServlet", urlPatterns = {
        "/KhachHang/don-hang-3d",
        "/KhachHang/chi-tiet-don-hang-3d"
})
public class My3DOrdersServlet extends HttpServlet {

    private static final String LIST_VIEW = "/KhachHang/don_hang_cua_toi_3d.jsp";
    private static final String DETAIL_VIEW = "/KhachHang/chi_tiet_don_hang_3d.jsp";

    private final CustomOrderService orderService = new CustomOrderService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        String path = request.getServletPath();
        String currentUrl = path + (request.getQueryString() != null ? "?" + request.getQueryString() : "");

        if (AuthUtil.requireLogin(request, response, currentUrl)) {
            return;
        }

        FlashUtil.moveToRequest(request);
        SessionUser user = AuthUtil.currentUser(request);

        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        response.setHeader("Pragma", "no-cache");

        if (path.endsWith("chi-tiet-don-hang-3d")) {
            handleDetail(request, response, user);
        } else {
            handleList(request, response, user);
        }
    }

    private void handleList(HttpServletRequest request, HttpServletResponse response, SessionUser user)
            throws ServletException, IOException {
        List<CustomOrder> orders = orderService.getCustomerOrders(user.getUserId());
        List<CustomOrderNotification> notifs = orderService.getNotifications(user.getUserId());
        int quotedCount = orderService.countQuotedForCustomer(user.getUserId());

        request.setAttribute("orders", orders);
        request.setAttribute("notifications", notifs);
        request.setAttribute("quotedCount", quotedCount);
        request.setAttribute("totalCount", orders.size());
        request.setAttribute("unreadCount", orderService.countUnreadNotifications(user.getUserId()));

        request.getRequestDispatcher(LIST_VIEW).forward(request, response);
    }

    private void handleDetail(HttpServletRequest request, HttpServletResponse response, SessionUser user)
            throws ServletException, IOException {
        String idParam = request.getParameter("id");
        int orderId;
        try {
            orderId = Integer.parseInt(idParam);
        } catch (Exception e) {
            response.sendRedirect(request.getContextPath() + "/KhachHang/don-hang-3d");
            return;
        }

        Optional<CustomOrder> opt = orderService.getByIdAndUser(orderId, user.getUserId());
        if (opt.isEmpty()) {
            FlashUtil.flashError(request.getSession(true),
                    "Đơn hàng in 3D không tồn tại hoặc không thuộc tài khoản của bạn.");
            response.sendRedirect(request.getContextPath() + "/KhachHang/don-hang-3d");
            return;
        }

        CustomOrder order = opt.get();
        request.setAttribute("order", order);
        request.setAttribute("history", orderService.getHistory(orderId));
        request.setAttribute("unreadCount", orderService.countUnreadNotifications(user.getUserId()));
        request.getRequestDispatcher(DETAIL_VIEW).forward(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        SessionUser user = AuthUtil.currentUser(request);
        if (user == null) {
            response.sendRedirect(request.getContextPath() + Views.LOGIN_URL);
            return;
        }

        String action = request.getParameter("action");
        int orderId;
        try {
            orderId = Integer.parseInt(request.getParameter("orderId"));
        } catch (Exception e) {
            FlashUtil.flashError(request.getSession(true), "Tham số đơn hàng không hợp lệ.");
            response.sendRedirect(request.getContextPath() + "/KhachHang/don-hang-3d");
            return;
        }

        String backTo = request.getContextPath() + "/KhachHang/chi-tiet-don-hang-3d?id=" + orderId;

        if ("cancel".equals(action)) {
            String reason = request.getParameter("reason");
            boolean ok = orderService.cancelByCustomer(orderId, user.getUserId(), reason);
            if (ok) {
                FlashUtil.flashSuccess(request.getSession(true),
                        "Đã hủy đơn đặt in 3D thành công.");
            } else {
                FlashUtil.flashError(request.getSession(true),
                        "Không thể hủy đơn hàng (đơn có thể đã được duyệt hoặc đang sản xuất).");
            }
            response.sendRedirect(backTo);
            return;
        }

        if ("reject-quote".equals(action)) {
            String reason = request.getParameter("reason");
            boolean ok = orderService.rejectQuote(orderId, user.getUserId(), reason);
            if (ok) {
                FlashUtil.flashSuccess(request.getSession(true),
                        "Đã từ chối báo giá. Đơn hàng đã được đóng.");
            } else {
                FlashUtil.flashError(request.getSession(true),
                        "Không thể từ chối báo giá (đơn không còn ở trạng thái chờ xác nhận).");
            }
            response.sendRedirect(backTo);
            return;
        }

        FlashUtil.flashError(request.getSession(true), "Thao tác không hợp lệ.");
        response.sendRedirect(backTo);
    }
}
