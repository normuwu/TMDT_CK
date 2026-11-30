package com.tmdt.servlet;

import com.tmdt.model.SessionUser;
import com.tmdt.service.NotificationService;
import com.tmdt.util.AuthUtil;
import com.tmdt.util.FlashUtil;
import com.tmdt.util.Views;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;

/**
 * Hộp thư thông báo của người dùng:
 *   GET  /KhachHang/thong-bao            : danh sách thông báo (admin + đơn 3D)
 *   POST /KhachHang/thong-bao            : action=read | read-all, mark-read
 *
 * Dữ liệu đọc từ notification_recipients và custom_order_notifications, lọc
 * theo user_id trong session — không nhận userId từ tham số.
 */
@WebServlet(name = "MyNotificationsServlet", urlPatterns = "/KhachHang/thong-bao")
public class MyNotificationsServlet extends HttpServlet {

    private static final String VIEW = "/WEB-INF/views/notification/inbox.jsp";

    private final NotificationService service = new NotificationService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (AuthUtil.requireLogin(request, response, "/KhachHang/thong-bao")) {
            return;
        }
        FlashUtil.moveToRequest(request);
        SessionUser user = AuthUtil.currentUser(request);

        request.setAttribute("notifications", service.inbox(user.getUserId()));
        request.setAttribute("unreadCount", service.unreadCount(user.getUserId()));
        request.getRequestDispatcher(VIEW).forward(request, response);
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
        if ("read-all".equals(action)) {
            service.markAllRead(user.getUserId());
            FlashUtil.flashSuccess(request.getSession(true), "Đã đánh dấu tất cả thông báo là đã đọc.");
        } else if ("read".equals(action)) {
            try {
                long id = Long.parseLong(request.getParameter("id"));
                String source = request.getParameter("source");
                if (service.markRead(user.getUserId(), source, id)) {
                    FlashUtil.flashSuccess(request.getSession(true), "Đã đánh dấu thông báo là đã đọc.");
                }
            } catch (NumberFormatException e) {
                FlashUtil.flashError(request.getSession(true), "Thông báo không hợp lệ.");
            }
        }
        response.sendRedirect(request.getContextPath() + "/KhachHang/thong-bao");
    }
}
