package com.tmdt.servlet;

import com.tmdt.dao.CustomOrderDAO;
import com.tmdt.dao.UserDAO;
import com.tmdt.model.CustomOrder;
import com.tmdt.model.SessionUser;
import com.tmdt.model.User;
import com.tmdt.service.CustomOrderService;
import com.tmdt.util.AuthUtil;
import com.tmdt.util.JsonUtil;
import com.tmdt.util.Views;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.MultipartConfig;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.Part;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.util.List;
import java.util.Optional;

/**
 * Servlet tiếp nhận yêu cầu đặt in 3D:
 *   GET  /KhachHang/dat-in-3d : mở trang đặt in 3D (kèm nạp danh sách xưởng đối tác)
 *   POST /KhachHang/dat-in-3d : upload file mô hình 3D (.stl / .obj) và lưu đơn vào MySQL
 */
@WebServlet(name = "CustomOrderServlet", urlPatterns = {"/KhachHang/dat-in-3d", "/dat-in-3d"})
@MultipartConfig(
        fileSizeThreshold = 1024 * 1024,        // 1 MB đệm ram
        maxFileSize = 60 * 1024 * 1024,         // 60 MB tối đa cho 1 file
        maxRequestSize = 70 * 1024 * 1024       // 70 MB tổng request
)
public class CustomOrderServlet extends HttpServlet {

    private static final Logger LOG = LoggerFactory.getLogger(CustomOrderServlet.class);
    private static final String VIEW = "/KhachHang/dat_in_3d.jsp";

    private final CustomOrderService orderService = new CustomOrderService();
    private final UserDAO userDAO = new UserDAO();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        // Nạp danh sách xưởng in đang hoạt động để khách hàng chọn
        List<CustomOrderDAO.SimpleShop> activeShops = orderService.getActiveShops();
        request.setAttribute("activeShops", activeShops);

        SessionUser user = AuthUtil.currentUser(request);
        if (user != null) {
            try {
                Optional<User> uOpt = userDAO.findById(user.getUserId());
                uOpt.ifPresent(u -> {
                    request.setAttribute("defaultRecipientName", u.getFullName());
                    request.setAttribute("defaultPhone", u.getPhone());
                    request.setAttribute("defaultAddress", u.getDefaultAddress());
                });
            } catch (Exception ignored) {
            }
        }
        

        request.getRequestDispatcher(VIEW).forward(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {

        response.setContentType("application/json; charset=UTF-8");

        SessionUser currentUser = AuthUtil.currentUser(request);
        if (currentUser == null) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.getWriter().write(new JsonUtil.Obj()
                    .putBoolean("success", false)
                    .putString("message", "Vui lòng đăng nhập tài khoản trước khi gửi yêu cầu đặt in 3D.")
                    .putString("loginUrl", request.getContextPath() + Views.LOGIN_URL + "?redirect="
                            + java.net.URLEncoder.encode("/KhachHang/dat-in-3d", java.nio.charset.StandardCharsets.UTF_8))
                    .end());
            return;
        }

        Part filePart;
        try {
            filePart = request.getPart("file");
        } catch (Exception e) {
            LOG.warn("Không đọc được part file từ multipart request", e);
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.getWriter().write(new JsonUtil.Obj()
                    .putBoolean("success", false)
                    .putString("message", "Dung lượng file vượt quá giới hạn 60MB hoặc định dạng không hợp lệ.")
                    .end());
            return;
        }

        if (filePart == null || filePart.getSize() <= 0) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.getWriter().write(new JsonUtil.Obj()
                    .putBoolean("success", false)
                    .putString("message", "Vui lòng chọn file mô hình 3D (.stl hoặc .obj).")
                    .end());
            return;
        }

        String submittedFileName = filePart.getSubmittedFileName();
        if (submittedFileName == null || submittedFileName.isBlank()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.getWriter().write(new JsonUtil.Obj()
                    .putBoolean("success", false)
                    .putString("message", "Tên file không hợp lệ.")
                    .end());
            return;
        }

        String ext = (submittedFileName.lastIndexOf('.') >= 0)
                ? submittedFileName.substring(submittedFileName.lastIndexOf('.') + 1).toLowerCase()
                : "";

        if (!ext.equals("stl") && !ext.equals("obj")) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.getWriter().write(new JsonUtil.Obj()
                    .putBoolean("success", false)
                    .putString("message", "Hệ thống chỉ hỗ trợ định dạng file 3D .stl và .obj.")
                    .end());
            return;
        }

        CustomOrder order = new CustomOrder();
        order.setUserId(currentUser.getUserId());

        // Parse thông số kỹ thuật
        order.setTechnology(trimOr(request.getParameter("tech"), "FDM"));
        order.setMaterial(trimOr(request.getParameter("material"), "PLA"));
        order.setColorName(trimOr(request.getParameter("colorName"), "Đen"));
        order.setColorHex(trimOr(request.getParameter("colorHex"), "#1A1A1A"));
        order.setLayerHeight(trimOr(request.getParameter("quality"), "0.20 mm"));
        order.setSurfaceFinish(trimOr(request.getParameter("post"), "Không xử lý"));
        order.setTolerance(trimOr(request.getParameter("tolerance"), "±0.3 mm"));
        order.setCustomerNotes(trimOr(request.getParameter("notes"), ""));

        order.setQuantity(Math.min(10000, Math.max(1, parseIntOr(request.getParameter("qty"), 1))));
        order.setScalePercent(Math.min(1000, Math.max(1, parseIntOr(request.getParameter("scale"), 100))));

        order.setDimX(parseDoubleOr(request.getParameter("dimX"), null));
        order.setDimY(parseDoubleOr(request.getParameter("dimY"), null));
        order.setDimZ(parseDoubleOr(request.getParameter("dimZ"), null));
        order.setVolumeCm3(parseDoubleOr(request.getParameter("volume"), null));

        Integer infill = parseIntegerOrNull(request.getParameter("infill"));
        if (infill != null && (infill < 0 || infill > 100)) infill = null;
        order.setInfillPercent(infill);

        // Xưởng in khách hàng chọn trên form (để trống = hệ thống tự điều phối)
        Integer shopId = parseIntegerOrNull(request.getParameter("shopId"));
        if (shopId != null && shopId > 0) {
            order.setShopId(shopId);
        }

        // Thông tin người nhận
        String recName = trimOr(request.getParameter("recipientName"), currentUser.getFullName());
        String recPhone = trimOr(request.getParameter("recipientPhone"), "");
        String recAddress = trimOr(request.getParameter("shippingAddress"), "");
        order.setRecipientName(recName);
        order.setRecipientPhone(recPhone);
        order.setShippingAddress(recAddress);

        if (recPhone.isBlank() || recAddress.isBlank()) {
            response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
            response.getWriter().write(new JsonUtil.Obj()
                    .putBoolean("success", false)
                    .putString("message", "Vui lòng nhập số điện thoại và địa chỉ nhận hàng.")
                    .end());
            return;
        }

        // Xác định đường dẫn thư mục lưu trữ an toàn trên server
        String uploadDir = System.getProperty("printkraft.upload.dir",
                System.getProperty("user.home") + File.separator + "printkraft_uploads"
                        + File.separator + "models");

        try (InputStream in = filePart.getInputStream()) {
            CustomOrderService.CreateOutcome outcome =
                    orderService.createOrder(order, in, submittedFileName, uploadDir);

            if (outcome.success()) {
                CustomOrder created = outcome.order();
                String redirectUrl = request.getContextPath() + "/KhachHang/don-hang-3d";
                response.setStatus(HttpServletResponse.SC_OK);
                response.getWriter().write(new JsonUtil.Obj()
                        .putBoolean("success", true)
                        .putString("message", outcome.message())
                        .putString("orderCode", created.getOrderCode())
                        .putNumber("orderId", created.getOrderId())
                        .putString("redirectUrl", redirectUrl)
                        .end());
            } else {
                response.setStatus(HttpServletResponse.SC_INTERNAL_SERVER_ERROR);
                response.getWriter().write(new JsonUtil.Obj()
                        .putBoolean("success", false)
                        .putString("message", outcome.message())
                        .end());
            }
        }
    }

    private static String trimOr(String s, String def) {
        return (s == null || s.isBlank()) ? def : s.trim();
    }

    private static int parseIntOr(String s, int def) {
        try {
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return def;
        }
    }

    private static Integer parseIntegerOrNull(String s) {
        try {
            if (s == null || s.isBlank()) return null;
            return Integer.parseInt(s.trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static Double parseDoubleOr(String s, Double def) {
        try {
            if (s == null || s.isBlank()) return def;
            return Double.parseDouble(s.trim());
        } catch (Exception e) {
            return def;
        }
    }
}
