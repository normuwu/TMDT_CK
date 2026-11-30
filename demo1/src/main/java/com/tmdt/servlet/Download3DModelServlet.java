package com.tmdt.servlet;

import com.tmdt.dao.SellerDashboardDAO;
import com.tmdt.model.CustomOrder;
import com.tmdt.model.Role;
import com.tmdt.model.SessionUser;
import com.tmdt.service.CustomOrderService;
import com.tmdt.util.AuthUtil;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Optional;

/**
 * Servlet tải xuống và hiển thị file mô hình 3D (.stl / .obj) an toàn.
 *   GET /download-3d-model?id=123[&inline=true]
 *
 * Kiểm tra chặt chẽ quyền truy cập (Authorization):
 *   - Khách hàng sở hữu đơn hàng
 *   - Xưởng in phụ trách đơn hàng (hoặc xưởng xem đơn mở)
 *   - Quản trị viên (ADMIN)
 * Người dùng trái phép sẽ nhận mã lỗi 403 Forbidden.
 */
@WebServlet(name = "Download3DModelServlet", urlPatterns = "/download-3d-model")
public class Download3DModelServlet extends HttpServlet {

    private static final Logger LOG = LoggerFactory.getLogger(Download3DModelServlet.class);

    private final CustomOrderService orderService = new CustomOrderService();
    private final SellerDashboardDAO sellerDAO = new SellerDashboardDAO();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        SessionUser currentUser = AuthUtil.currentUser(request);
        if (currentUser == null) {
            response.sendError(HttpServletResponse.SC_UNAUTHORIZED, "Vui lòng đăng nhập để truy cập file.");
            return;
        }

        int orderId;
        try {
            orderId = Integer.parseInt(request.getParameter("id"));
        } catch (Exception e) {
            response.sendError(HttpServletResponse.SC_BAD_REQUEST, "Mã đơn hàng không hợp lệ.");
            return;
        }

        Optional<CustomOrder> opt = orderService.getById(orderId);
        if (opt.isEmpty()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "Không tìm thấy đơn hàng in 3D.");
            return;
        }

        CustomOrder order = opt.get();

        // Kiểm tra phân quyền truy cập
        boolean isOwner = (order.getUserId() == currentUser.getUserId());
        boolean isAdmin = (currentUser.getRole() == Role.ADMIN);
        boolean isSeller = false;

        if (currentUser.getRole() == Role.SELLER) {
            try {
                Optional<SellerDashboardDAO.Shop> shopOpt = sellerDAO.findShop(currentUser.getUserId());
                if (shopOpt.isPresent()) {
                    int myShopId = shopOpt.get().shopId();
                    // Xưởng được xem nếu đơn gán cho xưởng mình hoặc đơn chưa gán xưởng nào
                    if (order.getShopId() == null || order.getShopId() == myShopId) {
                        isSeller = true;
                    }
                }
            } catch (Exception e) {
                LOG.error("Lỗi khi kiểm tra quyền xưởng của user {}", currentUser.getUserId(), e);
            }
        }

        if (!isOwner && !isAdmin && !isSeller) {
            response.sendError(HttpServletResponse.SC_FORBIDDEN, "Bạn không có quyền tải file mô hình của đơn hàng này.");
            return;
        }

        // Tìm file trên máy chủ — PHẢI dùng cùng quy tắc với CustomOrderServlet:
        // ưu tiên system property printkraft.upload.dir, sau đó user.home/printkraft_uploads/models.
        String uploadDir = System.getProperty("printkraft.upload.dir",
                System.getProperty("user.home") + File.separator + "printkraft_uploads"
                        + File.separator + "models");

        Path filePath = Paths.get(uploadDir, order.getFilePath());
        File file = filePath.toFile();
        if (!file.exists() || !file.isFile()) {
            // Fallback cho môi trường deploy cũ đã lưu file trong webapp.
            String legacyDir = getServletContext().getRealPath("/uploads/models/");
            if (legacyDir != null) {
                File legacy = Paths.get(legacyDir, order.getFilePath()).toFile();
                if (legacy.exists() && legacy.isFile()) {
                    filePath = legacy.toPath();
                    file = legacy;
                }
            }
        }
        if (!file.exists() || !file.isFile()) {
            LOG.warn("File 3D không tồn tại trên ổ đĩa: {}", filePath);
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "File mô hình 3D không tồn tại trên hệ thống.");
            return;
        }

        boolean inline = "true".equalsIgnoreCase(request.getParameter("inline"));
        String originalName = (order.getFileName() != null && !order.getFileName().isBlank())
                ? order.getFileName()
                : "model." + order.getFileExt();

        String mimeType = getServletContext().getMimeType(originalName);
        if (mimeType == null) {
            mimeType = "application/octet-stream";
        }

        response.setContentType(mimeType);
        response.setContentLengthLong(file.length());

        String encodedName = URLEncoder.encode(originalName, StandardCharsets.UTF_8).replace("+", "%20");
        String dispositionType = inline ? "inline" : "attachment";
        response.setHeader("Content-Disposition", dispositionType + "; filename=\"" + encodedName + "\"; filename*=UTF-8''" + encodedName);
        response.setHeader("Cache-Control", "private, max-age=3600");

        try (FileInputStream in = new FileInputStream(file);
             OutputStream out = response.getOutputStream()) {
            in.transferTo(out);
        }
    }
}
