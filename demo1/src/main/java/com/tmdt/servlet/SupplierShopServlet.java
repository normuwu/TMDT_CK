package com.tmdt.servlet;

import com.tmdt.model.PageResult;
import com.tmdt.model.Product;
import com.tmdt.model.ProductFilter;
import com.tmdt.model.ProductSort;
import com.tmdt.model.SupplierShop;
import com.tmdt.service.ProductService;
import com.tmdt.service.SupplierShopService;
import com.tmdt.util.FlashUtil;
import com.tmdt.util.Views;
import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

/**
 * GET /KhachHang/gian-hang?id=<supplierId>&q=&category=&material=&minPrice=&maxPrice=&sort=&page=
 *
 * Chi tiết gian hàng + sản phẩm của đúng supplier đó. supplierId được lấy từ
 * shop đã xác thực, KHÔNG nhận tham số supplier từ trình duyệt cho danh sách
 * sản phẩm, nên không thể xem sản phẩm ngoài phạm vi gian hàng.
 */
@WebServlet(name = "SupplierShopServlet", urlPatterns = Views.SUPPLIER_SHOP_URL)
public class SupplierShopServlet extends HttpServlet {

    private final SupplierShopService shopService = new SupplierShopService();
    private final ProductService productService = new ProductService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        FlashUtil.moveToRequest(request);

        Integer id = positiveInt(request.getParameter("id"));
        if (id == null) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND, "Không tìm thấy gian hàng.");
            return;
        }

        Optional<SupplierShop> found;
        try {
            found = shopService.find(id);
        } catch (IllegalStateException e) {
            getServletContext().log("Lỗi tải gian hàng " + id, e);
            response.sendError(HttpServletResponse.SC_INTERNAL_SERVER_ERROR,
                    "Hệ thống đang bận, vui lòng thử lại sau.");
            return;
        }
        if (found.isEmpty()) {
            response.sendError(HttpServletResponse.SC_NOT_FOUND,
                    "Gian hàng không tồn tại hoặc đã ngừng hoạt động.");
            return;
        }

        SupplierShop shop = found.get();
        ProductFilter filter = parseFilter(request);
        filter.setSupplierId(shop.getSupplierId());

        PageResult<Product> result;
        try {
            result = productService.search(filter);
            request.setAttribute("categories", productService.categories());
            request.setAttribute("materials", productService.materials());
        } catch (IllegalStateException e) {
            getServletContext().log("Lỗi tải sản phẩm của gian hàng " + id, e);
            request.setAttribute("error", "Không tải được sản phẩm của gian hàng.");
            result = PageResult.empty(filter.getPageSize());
            request.setAttribute("categories", List.of());
            request.setAttribute("materials", List.of());
        }

        request.setAttribute("shop", shop);
        request.setAttribute("result", result);
        request.setAttribute("filter", filter);
        request.setAttribute("sorts", ProductSort.values());
        request.setAttribute("baseQuery", baseQuery(filter));
        request.getRequestDispatcher(Views.SUPPLIER_SHOP).forward(request, response);
    }

    private static ProductFilter parseFilter(HttpServletRequest request) {
        ProductFilter f = new ProductFilter();

        String q = trimTo(request.getParameter("q"), 100);
        if (!q.isEmpty()) f.setKeyword(q);
        f.setCategoryId(positiveInt(request.getParameter("category")));
        f.setMaterialId(positiveInt(request.getParameter("material")));

        Long min = nonNegativeLong(request.getParameter("minPrice"));
        Long max = nonNegativeLong(request.getParameter("maxPrice"));
        if (min != null && max != null && min > max) {
            Long tmp = min;
            min = max;
            max = tmp;
        }
        f.setMinPrice(min);
        f.setMaxPrice(max);
        f.setSort(ProductSort.fromCode(request.getParameter("sort")));
        Integer page = positiveInt(request.getParameter("page"));
        f.setPage(page == null ? 1 : page);
        return f;
    }

    /** Query string không có page/supplier, dùng cho link phân trang và nút quay lại. */
    private static String baseQuery(ProductFilter f) {
        StringBuilder sb = new StringBuilder();
        append(sb, "q", f.getKeyword());
        append(sb, "category", f.getCategoryId());
        append(sb, "material", f.getMaterialId());
        append(sb, "minPrice", f.getMinPrice());
        append(sb, "maxPrice", f.getMaxPrice());
        if (f.getSort() != null) append(sb, "sort", f.getSort().getCode());
        return sb.toString();
    }

    private static void append(StringBuilder sb, String key, Object value) {
        if (value == null) return;
        if (sb.length() > 0) sb.append('&');
        sb.append(key).append('=')
                .append(URLEncoder.encode(String.valueOf(value), StandardCharsets.UTF_8));
    }

    private static String trimTo(String value, int max) {
        if (value == null) return "";
        String trimmed = value.trim();
        return trimmed.length() > max ? trimmed.substring(0, max) : trimmed;
    }

    private static Integer positiveInt(String s) {
        try {
            int v = Integer.parseInt(s == null ? "" : s.trim());
            return v > 0 ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static Long nonNegativeLong(String s) {
        try {
            long v = Long.parseLong(s == null ? "" : s.trim());
            return v >= 0 ? v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }
}
