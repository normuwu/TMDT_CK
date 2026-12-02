package com.tmdt.servlet;

import com.tmdt.model.Order;
import com.tmdt.model.OrderStatus;
import com.tmdt.model.Role;
import com.tmdt.model.SessionUser;
import com.tmdt.service.OrderStatusService;
import com.tmdt.util.AuthUtil;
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
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * GET  /Admin/quan-ly-don-hang            : danh sách đơn + trạng thái hiện tại
 * GET  /Admin/quan-ly-don-hang?status=... : lọc theo trạng thái
 * POST /Admin/quan-ly-don-hang            : action=update, orderId, status, note
 *
 * Chỉ ADMIN và SELLER được vào (kiểm tra ở server, không dựa vào việc ẩn nút):
 *   - ADMIN  thấy toàn bộ đơn.
 *   - SELLER chỉ thấy đơn của shop mình (shops.user_id = session user).
 * Sau khi cập nhật, PRG về lại danh sách và đọc trạng thái mới từ DB.
 */
@WebServlet(name = "OrderManagementServlet", urlPatterns = Views.ADMIN_ORDER_LIST_URL)
public class OrderManagementServlet extends HttpServlet {

    private static final int PAGE_SIZE = 10;

    private final OrderStatusService statusService = new OrderStatusService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response)
            throws ServletException, IOException {
        if (AuthUtil.requireRole(request, response, Views.ADMIN_ORDER_LIST_URL,
                Role.ADMIN, Role.SELLER)) {
            return;
        }
        FlashUtil.moveToRequest(request);

        // Không để trình duyệt dùng lại trang cũ sau khi cập nhật trạng thái.
        response.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
        response.setHeader("Pragma", "no-cache");

        SessionUser user = AuthUtil.currentUser(request);
        OrderStatus filter = parseStatus(request.getParameter("status"));
        LocalDate from = parseDate(request.getParameter("from"));
        LocalDate to = parseDate(request.getParameter("to"));
        if (from != null && to != null && from.isAfter(to)) {
            LocalDate tmp = from;
            from = to;
            to = tmp;
        }
        int page = parsePage(request.getParameter("page"));

        OrderStatusService.OrderPage result =
                new OrderStatusService.OrderPage(List.of(), 0, 1, PAGE_SIZE, 0);
        OrderStatusService.OrderCounts counts =
                new OrderStatusService.OrderCounts(0, 0, 0, 0, 0);
        try {
            result = statusService.pageForManagement(user, filter, from, to, page, PAGE_SIZE);
            counts = statusService.countsForManagement(user);
        } catch (IllegalStateException e) {
            getServletContext().log("Lỗi tải danh sách đơn hàng", e);
            request.setAttribute("error", "Hệ thống đang bận, không tải được danh sách đơn hàng.");
        }

        List<Order> orders = result.orders();
        int activeCount = Math.max(0, counts.processing() - counts.pending());

        Map<Integer, List<OrderStatus>> nextStatusMap = new LinkedHashMap<>();
        for (Order order : orders) {
            nextStatusMap.put(order.getOrderId(), statusService.allowedNextStatuses(user, order));
        }

        request.setAttribute("orders", orders);
        request.setAttribute("totalCount", counts.total());
        request.setAttribute("pendingCount", counts.pending());
        request.setAttribute("activeCount", activeCount);
        request.setAttribute("nextStatusMap", nextStatusMap);
        request.setAttribute("statuses", OrderStatus.values());
        request.setAttribute("selectedStatus", filter == null ? "" : filter.getCode());
        request.setAttribute("filterFrom", from == null ? "" : from.toString());
        request.setAttribute("filterTo", to == null ? "" : to.toString());
        request.setAttribute("currentPage", result.page());
        request.setAttribute("totalPages", result.pages());
        request.setAttribute("pageSize", result.size());
        String query = baseQuery(filter, from, to);
        request.setAttribute("baseQuery", query);
        request.setAttribute("paginationBase", Views.ADMIN_ORDER_LIST_URL + "?"
                + (query.isEmpty() ? "" : query + "&"));
        request.setAttribute("isAdmin", user.getRole() == Role.ADMIN);
        request.getRequestDispatcher(Views.ADMIN_ORDER_LIST).forward(request, response);
    }

    @Override
    protected void doPost(HttpServletRequest request, HttpServletResponse response)
            throws IOException {
        if (AuthUtil.requireRole(request, response, Views.ADMIN_ORDER_LIST_URL,
                Role.ADMIN, Role.SELLER)) {
            return;
        }

        SessionUser user = AuthUtil.currentUser(request);
        Integer orderId = positiveInt(request.getParameter("orderId"));
        OrderStatus target = parseStatus(request.getParameter("status"));
        String note = request.getParameter("note");
        String backFilter = request.getParameter("filter");
        String backFrom = request.getParameter("from");
        String backTo = request.getParameter("to");
        String backPage = request.getParameter("page");

        if (!"update".equals(request.getParameter("action")) || orderId == null || target == null) {
            FlashUtil.flashError(request.getSession(true), "Yêu cầu cập nhật không hợp lệ.");
            response.sendRedirect(request.getContextPath()
                    + listUrl(backFilter, backFrom, backTo, backPage));
            return;
        }

        OrderStatusService.Outcome outcome =
                statusService.updateStatus(user, orderId, target, note);
        if (outcome.success()) {
            FlashUtil.flashSuccess(request.getSession(true), outcome.message());
        } else {
            FlashUtil.flashError(request.getSession(true), outcome.message());
        }
        response.sendRedirect(request.getContextPath()
                + listUrl(backFilter, backFrom, backTo, backPage));
    }

    /** Giữ nguyên trạng thái + khoảng ngày + trang khi quay lại sau khi cập nhật. */
    private static String listUrl(String filter, String from, String to, String page) {
        String query = baseQuery(parseStatus(filter), parseDate(from), parseDate(to));
        int parsedPage = parsePage(page);
        StringBuilder url = new StringBuilder(Views.ADMIN_ORDER_LIST_URL);
        if (!query.isEmpty()) {
            url.append('?').append(query);
            if (parsedPage > 1) url.append("&page=").append(parsedPage);
        } else if (parsedPage > 1) {
            url.append("?page=").append(parsedPage);
        }
        return url.toString();
    }

    /** Query string của bộ lọc (không gồm page), đã URL-encode. */
    private static String baseQuery(OrderStatus status, LocalDate from, LocalDate to) {
        StringBuilder query = new StringBuilder();
        if (status != null) {
            query.append("status=").append(URLEncoder.encode(
                    status.getCode(), StandardCharsets.UTF_8));
        }
        if (from != null) {
            if (query.length() > 0) query.append('&');
            query.append("from=").append(URLEncoder.encode(from.toString(), StandardCharsets.UTF_8));
        }
        if (to != null) {
            if (query.length() > 0) query.append('&');
            query.append("to=").append(URLEncoder.encode(to.toString(), StandardCharsets.UTF_8));
        }
        return query.toString();
    }

    private static LocalDate parseDate(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return LocalDate.parse(raw.trim());
        } catch (DateTimeParseException e) {
            return null;
        }
    }

    private static int parsePage(String raw) {
        try {
            int value = Integer.parseInt(raw == null ? "" : raw.trim());
            return value > 0 ? value : 1;
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    private static OrderStatus parseStatus(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return OrderStatus.valueOf(raw.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return null;
        }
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
