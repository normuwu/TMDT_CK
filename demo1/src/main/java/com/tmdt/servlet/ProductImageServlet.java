package com.tmdt.servlet;

import jakarta.servlet.ServletContext;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.regex.Pattern;

/**
 * GET /images/products/&lt;ten-file&gt;
 *
 * Dữ liệu cũ trong DB (products.thumbnail_url, product_images.image_url) trỏ tới
 * /images/products/..., trong khi thư mục tĩnh của dự án là /assets/img/products/.
 * Servlet này ánh xạ URL cũ sang thư mục chuẩn nên KHÔNG phải sửa dữ liệu:
 *  - file có trong /assets/img/products/  -> trả file thật
 *  - file chưa có                         -> trả ảnh placeholder (200, không 404)
 *
 * Chỉ nhận GET (tài nguyên tĩnh), tên file được lọc để không thoát khỏi thư mục.
 * Khi toàn bộ dữ liệu đã đổi sang /assets/img/products/... thì có thể xoá servlet này.
 */
@WebServlet(name = "ProductImageServlet", urlPatterns = "/images/products/*")
public class ProductImageServlet extends HttpServlet {

    private static final String IMAGE_DIR = "/assets/img/products/";
    private static final String PLACEHOLDER = IMAGE_DIR + "placeholder.svg";
    /** Tên file hợp lệ: chữ, số, dấu chấm, gạch dưới, gạch ngang. */
    private static final Pattern SAFE_NAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]*");

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String pathInfo = request.getPathInfo();
        // Chỉ lấy đoạn cuối của path: chặn kiểu "../../WEB-INF/web.xml".
        String name = pathInfo == null ? "" : pathInfo.substring(pathInfo.lastIndexOf('/') + 1);

        ServletContext context = getServletContext();
        String served = SAFE_NAME.matcher(name).matches() ? IMAGE_DIR + name : null;
        InputStream in = served == null ? null : context.getResourceAsStream(served);
        if (in == null) {
            served = PLACEHOLDER;
            in = context.getResourceAsStream(served);
        }
        if (in == null) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND);
            return;
        }

        String mime = context.getMimeType(served);
        response.setContentType(mime == null ? "application/octet-stream" : mime);
        response.setHeader("Cache-Control", "public, max-age=86400");
        try (InputStream stream = in; OutputStream out = response.getOutputStream()) {
            stream.transferTo(out);
        }
    }
}
