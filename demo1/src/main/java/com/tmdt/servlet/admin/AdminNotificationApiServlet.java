package com.tmdt.servlet.admin;

import com.tmdt.dao.NotificationDAO;
import com.tmdt.model.SessionUser;
import com.tmdt.service.NotificationService;
import com.tmdt.util.AuthUtil;
import com.tmdt.util.JsonUtil;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.util.List;

/**
 * API thông báo dành cho ADMIN (AuthFilter chặn /admin/* trước khi vào đây).
 *
 *   GET  /admin/api/notifications?q=&status=
 *   GET  /admin/api/notifications/detail?id=
 *   POST /admin/api/notifications/save     (id tùy chọn, status=DRAFT|SCHEDULED)
 *   POST /admin/api/notifications/send     (id, hoặc tạo mới + gửi ngay)
 *   POST /admin/api/notifications/delete   (chỉ bản nháp)
 *
 * Trạng thái gửi email trong phản hồi là trạng thái THẬT trong DB
 * (QUEUED/SENT/FAILED/SKIPPED), không phải dự đoán của giao diện.
 */
@WebServlet(name = "AdminNotificationApiServlet", urlPatterns = "/admin/api/notifications/*")
public class AdminNotificationApiServlet extends HttpServlet {

    private static final Logger LOG = LoggerFactory.getLogger(AdminNotificationApiServlet.class);

    private final NotificationService service = new NotificationService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String path = normalize(request.getPathInfo());
        try {
            if ("/detail".equals(path)) {
                int id = intParam(request.getParameter("id"), 0);
                var opt = service.find(id);
                if (opt.isEmpty()) {
                    writeError(response, 404, "Không tìm thấy thông báo.");
                    return;
                }
                writeJson(response, 200, detailJson(opt.get()));
                return;
            }
            if (!"/".equals(path) && !"/list".equals(path)) {
                writeError(response, 404, "Không tìm thấy tài nguyên.");
                return;
            }
            writeJson(response, 200, listJson(request));
        } catch (Exception e) {
            LOG.error("Admin notification query failed", e);
            writeError(response, 500, "Không tải được dữ liệu thông báo.");
        }
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response) throws IOException {
        SessionUser actor = AuthUtil.currentUser(request);
        if (actor == null) {
            writeError(response, 401, "Bạn cần đăng nhập để tiếp tục.");
            return;
        }
        String path = normalize(request.getPathInfo());
        try {
            switch (path) {
                case "/save" -> {
                    Integer id = intParam(request.getParameter("id"), -1);
                    NotificationService.Outcome outcome = service.save(
                            id > 0 ? id : null,
                            request.getParameter("title"),
                            request.getParameter("message"),
                            request.getParameter("audience"),
                            request.getParameter("channel"),
                            request.getParameter("level"),
                            request.getParameter("status"),
                            request.getParameter("scheduledAt"),
                            actor.getUserId());
                    respond(response, outcome);
                }
                case "/send" -> {
                    Integer id = intParam(request.getParameter("id"), -1);
                    if (id <= 0) {
                        // Tạo mới rồi gửi ngay trong cùng thao tác.
                        NotificationService.Outcome created = service.save(null,
                                request.getParameter("title"),
                                request.getParameter("message"),
                                request.getParameter("audience"),
                                request.getParameter("channel"),
                                request.getParameter("level"),
                                "DRAFT", null, actor.getUserId());
                        if (!created.ok()) {
                            respond(response, created);
                            return;
                        }
                        id = created.id();
                    }
                    respond(response, service.send(id));
                }
                case "/delete" -> respond(response,
                        service.deleteDraft(intParam(request.getParameter("id"), -1)));
                default -> writeError(response, 404, "Không tìm thấy tài nguyên.");
            }
        } catch (Exception e) {
            LOG.error("Admin notification action failed: " + path, e);
            writeError(response, 500, "Hệ thống bận, vui lòng thử lại sau.");
        }
    }

    // ------------------------------------------------------------------

    private String listJson(HttpServletRequest request) throws Exception {
        List<NotificationDAO.NotificationRow> rows = service.list(
                request.getParameter("q"), request.getParameter("status"));
        JsonUtil.Arr arr = new JsonUtil.Arr();
        for (NotificationDAO.NotificationRow row : rows) {
            arr.add(rowJson(row));
        }
        NotificationDAO.Counts counts = service.counts();
        JsonUtil.Arr audiences = new JsonUtil.Arr();
        for (NotificationDAO.RoleCount rc : service.roleCounts()) {
            audiences.add(new JsonUtil.Obj()
                    .putString("role", rc.role())
                    .putNumber("count", rc.count())
                    .end());
        }
        return new JsonUtil.Obj()
                .put("items", arr.end())
                .put("counts", new JsonUtil.Obj()
                        .putNumber("sent", counts.sent())
                        .putNumber("scheduled", counts.scheduled())
                        .putNumber("draft", counts.draft())
                        .end())
                .put("audiences", audiences.end())
                .end();
    }

    private String detailJson(NotificationDAO.NotificationRow row) {
        JsonUtil.Arr recipients = new JsonUtil.Arr();
        for (NotificationDAO.Recipient r : service.recipients(row.id())) {
            recipients.add(new JsonUtil.Obj()
                    .putString("name", r.fullName())
                    .putString("email", r.email())
                    .putString("role", r.role())
                    .putBoolean("read", r.read())
                    .putString("emailStatus", r.emailStatus())
                    .end());
        }
        return new JsonUtil.Obj()
                .put("notification", rowJson(row))
                .put("recipients", recipients.end())
                .end();
    }

    private static String rowJson(NotificationDAO.NotificationRow row) {
        return new JsonUtil.Obj()
                .putNumber("id", row.id())
                .putString("title", row.title())
                .putString("message", row.message())
                .putString("audience", row.audience())
                .putString("channel", row.channel())
                .putString("level", row.level())
                .putString("status", row.status())
                .putString("scheduledAt", row.scheduledAt())
                .putString("sentAt", row.sentAt())
                .putNumber("recipients", row.recipients())
                .putNumber("readCount", row.readCount())
                .putNumber("emailSent", row.emailSent())
                .putNumber("emailFailed", row.emailFailed())
                .putString("createdBy", row.createdBy())
                .putString("createdAt", row.createdAt())
                .end();
    }

    private static void respond(HttpServletResponse response, NotificationService.Outcome outcome)
            throws IOException {
        if (!outcome.ok()) {
            writeError(response, 400, outcome.message());
            return;
        }
        writeJson(response, 200, new JsonUtil.Obj()
                .putBoolean("success", true)
                .putString("message", outcome.message())
                .putNumber("id", outcome.id())
                .end());
    }

    private static String normalize(String pathInfo) {
        if (pathInfo == null || pathInfo.isBlank()) return "/";
        return pathInfo.endsWith("/") ? pathInfo.substring(0, pathInfo.length() - 1) : pathInfo;
    }

    private static int intParam(String raw, int fallback) {
        if (raw == null || raw.isBlank()) return fallback;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    private static void writeError(HttpServletResponse response, int status, String message)
            throws IOException {
        writeJson(response, status, new JsonUtil.Obj()
                .putString("error", message == null ? "Đã xảy ra lỗi." : message).end());
    }

    private static void writeJson(HttpServletResponse response, int status, String body)
            throws IOException {
        response.setStatus(status);
        response.setContentType("application/json;charset=UTF-8");
        response.setCharacterEncoding("UTF-8");
        response.setHeader("Cache-Control", "no-store");
        response.getWriter().write(body);
    }
}
