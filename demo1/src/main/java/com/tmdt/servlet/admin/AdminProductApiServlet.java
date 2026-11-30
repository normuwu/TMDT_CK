package com.tmdt.servlet.admin;

import com.tmdt.model.Role;
import com.tmdt.model.SessionUser;
import com.tmdt.service.AdminLiveService;
import com.tmdt.util.AuthUtil;
import com.tmdt.util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.sql.SQLException;

/**
 * POST /admin/api/products/status  (productId, status=ACTIVE|HIDDEN)
 * Quản lý trạng thái bán thật trong bảng products. Chỉ ADMIN
 * (AuthFilter chặn /admin/* trước khi vào đây). CsrfFilter kiểm tra token.
 */
@WebServlet(name = "AdminProductApiServlet", urlPatterns = "/admin/api/products/status")
public class AdminProductApiServlet extends HttpServlet {

    private static final Logger LOG = LoggerFactory.getLogger(AdminProductApiServlet.class);

    private final AdminLiveService service = new AdminLiveService();

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        SessionUser actor = AuthUtil.currentUser(request);
        if (actor == null || actor.getRole() != Role.ADMIN) {
            writeError(response, HttpServletResponse.SC_FORBIDDEN,
                    "Bạn không có quyền thực hiện thao tác này.");
            return;
        }
        try {
            service.setProductStatus(request.getParameter("productId"),
                    request.getParameter("status"));
            writeJson(response, HttpServletResponse.SC_OK,
                    new JsonUtil.Obj().putBoolean("success", true).end());
        } catch (IllegalArgumentException e) {
            writeError(response, HttpServletResponse.SC_BAD_REQUEST, e.getMessage());
        } catch (SQLException e) {
            LOG.error("Admin product status update failed", e);
            writeError(response, HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Không cập nhật được trạng thái sản phẩm.");
        }
    }

    private static void writeError(HttpServletResponse response, int status, String message)
            throws IOException {
        writeJson(response, status, new JsonUtil.Obj()
                .putString("error", message == null ? "Đã xảy ra lỗi." : message)
                .end());
    }

    private static void writeJson(HttpServletResponse response, int status, String body)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.getWriter().write(body);
    }
}
