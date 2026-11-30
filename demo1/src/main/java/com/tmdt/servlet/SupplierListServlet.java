package com.tmdt.servlet;

import com.tmdt.model.PageResult;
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
import java.util.List;

/**
 * GET /KhachHang/nha-cung-cap?q=&material=&page=
 * Danh sách nhà cung cấp đang hoạt động, đọc từ database (supplier_profiles).
 */
@WebServlet(name = "SupplierListServlet", urlPatterns = Views.SUPPLIER_LIST_URL)
public class SupplierListServlet extends HttpServlet {

    private final SupplierShopService shopService = new SupplierShopService();
    private final ProductService productService = new ProductService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        FlashUtil.moveToRequest(request);

        String keyword = trimTo(request.getParameter("q"), 100);
        Integer materialId = positiveInt(request.getParameter("material"));
        Integer page = positiveInt(request.getParameter("page"));

        try {
            PageResult<SupplierShop> result = shopService.search(
                    keyword, materialId, page == null ? 1 : page);
            request.setAttribute("result", result);
            request.setAttribute("materials", productService.materials());
        } catch (IllegalStateException e) {
            getServletContext().log("Lỗi tải danh sách nhà cung cấp", e);
            request.setAttribute("error", "Hệ thống đang bận, vui lòng thử lại sau.");
            request.setAttribute("result", PageResult.<SupplierShop>empty(SupplierShopService.PAGE_SIZE));
            request.setAttribute("materials", List.of());
        }

        request.setAttribute("keyword", keyword);
        request.setAttribute("materialId", materialId);
        request.getRequestDispatcher(Views.SUPPLIER_LIST).forward(request, response);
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
}
