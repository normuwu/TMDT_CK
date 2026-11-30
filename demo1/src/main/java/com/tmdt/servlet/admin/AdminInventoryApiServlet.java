package com.tmdt.servlet.admin;

import com.tmdt.dao.InventoryDAO;
import com.tmdt.model.SessionUser;
import com.tmdt.service.InventoryService;
import com.tmdt.util.AuthUtil;
import com.tmdt.util.InventoryRequestJson;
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
 * API quản lý kho VẬT TƯ (chỉ ADMIN — AuthFilter chặn trước khi vào đây).
 *
 *   GET  /admin/api/inventory/items?q=&warehouse=&state=
 *   GET  /admin/api/inventory/movements?itemId=&limit=
 *   GET  /admin/api/inventory/warehouses
 *   GET  /admin/api/inventory/requests?q=&type=&status=&warehouse=&from=&to=&page=
 *   GET  /admin/api/inventory/requests/detail?id=
 *   POST /admin/api/inventory/requests/approve  (duyệt — cập nhật tồn trong transaction)
 *   POST /admin/api/inventory/requests/reject   (từ chối — tồn kho giữ nguyên)
 *   POST /admin/api/inventory/items            (tạo vật tư)
 *   POST /admin/api/inventory/items/update
 *   POST /admin/api/inventory/items/deactivate
 *   POST /admin/api/inventory/stock-in
 *   POST /admin/api/inventory/stock-out
 *   POST /admin/api/inventory/adjust
 *   POST /admin/api/inventory/stocktake
 *
 * Toàn bộ thay đổi tồn do InventoryDAO thực hiện trong transaction và trả về
 * số tồn thật sau khi commit — giao diện không tự cộng/trừ số lượng.
 */
@WebServlet(name = "AdminInventoryApiServlet", urlPatterns = "/admin/api/inventory/*")
public class AdminInventoryApiServlet extends HttpServlet {

    private static final Logger LOG = LoggerFactory.getLogger(AdminInventoryApiServlet.class);

    private final InventoryService service = new InventoryService();

    @Override
    protected void doGet(HttpServletRequest request, HttpServletResponse response) throws IOException {
        String path = normalize(request.getPathInfo());
        try {
            switch (path) {
                case "/items" -> writeJson(response, 200, itemsJson(request));
                case "/movements" -> writeJson(response, 200, movementsJson(request));
                case "/warehouses" -> writeJson(response, 200, warehousesJson());
                case "/requests" -> writeJson(response, 200, requestsJson(request));
                case "/requests/detail" -> writeJson(response, 200, requestDetailJson(request));
                default -> writeError(response, 404, "Không tìm thấy tài nguyên.");
            }
        } catch (IllegalArgumentException e) {
            writeError(response, 400, e.getMessage());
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
            InventoryService.Outcome outcome = switch (path) {
                case "/items" -> service.createItem(
                        request.getParameter("code"),
                        request.getParameter("name"),
                        request.getParameter("category"),
                        request.getParameter("unit"),
                        intParam(request.getParameter("warehouseId")),
                        intParam(request.getParameter("minStock")),
                        intParam(request.getParameter("maxStock")),
                        request.getParameter("note"),
                        intParam(request.getParameter("initialQuantity")),
                        actor.getUserId());
                case "/items/update" -> service.updateItem(
                        intParamOrZero(request.getParameter("itemId")),
                        request.getParameter("code"),
                        request.getParameter("name"),
                        request.getParameter("category"),
                        request.getParameter("unit"),
                        intParam(request.getParameter("warehouseId")),
                        intParam(request.getParameter("minStock")),
                        intParam(request.getParameter("maxStock")),
                        request.getParameter("note"));
                case "/items/deactivate" -> service.deactivateItem(
                        intParamOrZero(request.getParameter("itemId")));
                case "/stock-in" -> service.recordMovement(
                        intParamOrZero(request.getParameter("itemId")), "IN",
                        intParam(request.getParameter("quantity")),
                        longParam(request.getParameter("unitCost")),
                        trimOrNull(request.getParameter("reason")),
                        request.getParameter("note"),
                        request.getParameter("referenceCode"),
                        actor.getUserId());
                case "/stock-out" -> service.recordMovement(
                        intParamOrZero(request.getParameter("itemId")), "OUT",
                        intParam(request.getParameter("quantity")), null,
                        trimOrNull(request.getParameter("reason")),
                        request.getParameter("note"),
                        request.getParameter("referenceCode"),
                        actor.getUserId());
                case "/requests/approve" -> service.approveRequest(
                        longParamOrZero(request.getParameter("requestId")), actor.getUserId());
                case "/requests/reject" -> service.rejectRequest(
                        longParamOrZero(request.getParameter("requestId")), actor.getUserId(),
                        request.getParameter("reason"));
                case "/adjust", "/stocktake" -> service.recordMovement(
                        intParamOrZero(request.getParameter("itemId")),
                        path.equals("/adjust") ? "ADJUST" : "STOCKTAKE",
                        intParam(request.getParameter("quantity")), null,
                        request.getParameter("reason"),
                        request.getParameter("note"),
                        request.getParameter("referenceCode"),
                        actor.getUserId());
                default -> null;
            };

            if (outcome == null) {
                writeError(response, 404, "Không tìm thấy tài nguyên.");
                return;
            }
            if (!outcome.ok()) {
                writeError(response, 400, outcome.message());
                return;
            }
            writeJson(response, 200, new JsonUtil.Obj()
                    .putBoolean("success", true)
                    .putString("message", outcome.message())
                    .end());
        } catch (Exception e) {
            LOG.error("Admin inventory action failed: " + path, e);
            writeError(response, 500, "Hệ thống bận, vui lòng thử lại sau.");
        }
    }

    // ------------------------------------------------------------------

    private String itemsJson(HttpServletRequest request) {
        Integer warehouseId = intParam(request.getParameter("warehouse"));
        String state = request.getParameter("state");
        List<InventoryDAO.Item> items = service.items(request.getParameter("q"), warehouseId, state);

        JsonUtil.Arr arr = new JsonUtil.Arr();
        for (InventoryDAO.Item item : items) {
            arr.add(new JsonUtil.Obj()
                    .putNumber("itemId", item.itemId())
                    .putString("code", item.code())
                    .putString("name", item.name())
                    .putString("category", item.category())
                    .putString("unit", item.unit())
                    .putNumber("warehouseId", item.warehouseId())
                    .putString("warehouse", item.warehouseName())
                    .putNumber("onHand", item.onHand())
                    .putNumber("reserved", item.reserved())
                    .putNumber("available", item.available())
                    .putNumber("minStock", item.minStock())
                    .putNumber("maxStock", item.maxStock() == null ? 0 : item.maxStock())
                    .putString("note", item.note())
                    .putString("status", item.status())
                    .putString("state", item.getState())
                    .putString("updatedAt", item.updatedAt())
                    .end());
        }

        InventoryDAO.Stats stats = service.stats();
        return new JsonUtil.Obj()
                .put("items", arr.end())
                .put("stats", new JsonUtil.Obj()
                        .putNumber("skuCount", stats.skuCount())
                        .putNumber("lowCount", stats.lowCount())
                        .putNumber("availableTotal", stats.availableTotal())
                        .end())
                .put("warehouses", warehousesJson())
                .end();
    }

    private String movementsJson(HttpServletRequest request) {
        Integer itemId = intParam(request.getParameter("itemId"));
        Integer limit = intParam(request.getParameter("limit"));
        List<InventoryDAO.Movement> rows = service.movements(itemId, limit == null ? 30 : limit);
        JsonUtil.Arr arr = new JsonUtil.Arr();
        for (InventoryDAO.Movement m : rows) {
            arr.add(new JsonUtil.Obj()
                    .putNumber("id", m.id())
                    .putNumber("itemId", m.itemId())
                    .putString("code", m.itemCode())
                    .putString("name", m.itemName())
                    .putString("type", m.type())
                    .putNumber("quantity", m.quantity())
                    .putNumber("before", m.before())
                    .putNumber("after", m.after())
                    .putString("reason", m.reason())
                    .putString("note", m.note())
                    .putString("referenceCode", m.referenceCode())
                    .putString("performedBy", m.performedBy())
                    .putString("createdAt", m.createdAt())
                    .end());
        }
        return new JsonUtil.Obj().put("items", arr.end()).end();
    }

    private String requestsJson(HttpServletRequest request) {
        int page = pageParam(request.getParameter("page"));
        int pageSize = 10;
        InventoryDAO.RequestFilter filter = new InventoryDAO.RequestFilter(
                request.getParameter("q"),
                upperOrNull(request.getParameter("type")),
                upperOrNull(request.getParameter("status")),
                intParam(request.getParameter("warehouse")),
                null,
                request.getParameter("from"),
                request.getParameter("to"),
                page, pageSize);
        List<InventoryDAO.MovementRequest> rows = service.requests(filter);
        return new JsonUtil.Obj()
                .put("requests", InventoryRequestJson.list(rows))
                .put("stats", InventoryRequestJson.stats(service.requestStats(null)))
                .putNumber("total", service.requestCount(filter))
                .putNumber("page", page)
                .putNumber("pageSize", pageSize)
                .end();
    }

    private String requestDetailJson(HttpServletRequest request) {
        long id = longParamOrZero(request.getParameter("id"));
        if (id <= 0) {
            return new JsonUtil.Obj().put("request", "null").end();
        }
        return service.request(id)
                .map(row -> new JsonUtil.Obj()
                        .put("request", InventoryRequestJson.one(row)).end())
                .orElse(new JsonUtil.Obj().put("request", "null").end());
    }

    private String warehousesJson() {
        JsonUtil.Arr arr = new JsonUtil.Arr();
        for (InventoryDAO.Warehouse w : service.warehouses()) {
            arr.add(new JsonUtil.Obj()
                    .putNumber("id", w.id())
                    .putString("code", w.code())
                    .putString("name", w.name())
                    .putString("address", w.address())
                    .putString("status", w.status())
                    .end());
        }
        return arr.end();
    }

    // ------------------------------------------------------------------

    private static String normalize(String pathInfo) {
        if (pathInfo == null || pathInfo.isBlank() || "/".equals(pathInfo)) return "/items";
        return pathInfo.endsWith("/") ? pathInfo.substring(0, pathInfo.length() - 1) : pathInfo;
    }

    private static Integer intParam(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Integer.parseInt(raw.trim());
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static int intParamOrZero(String raw) {
        Integer v = intParam(raw);
        return v == null ? 0 : v;
    }

    private static int pageParam(String raw) {
        Integer v = intParam(raw);
        return v == null || v < 1 ? 1 : v;
    }

    private static String upperOrNull(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim().toUpperCase();
    }

    private static long longParamOrZero(String raw) {
        if (raw == null || raw.isBlank()) return 0L;
        try {
            return Long.parseLong(raw.trim().replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return 0L;
        }
    }

    private static Long longParam(String raw) {
        if (raw == null || raw.isBlank()) return null;
        try {
            return Long.parseLong(raw.replaceAll("[^0-9]", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private static String trimOrNull(String raw) {
        return raw == null || raw.isBlank() ? null : raw.trim();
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
