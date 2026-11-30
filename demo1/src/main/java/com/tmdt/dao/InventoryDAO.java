package com.tmdt.dao;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.sql.Types;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static com.tmdt.util.DBConnection.getConnection;

/**
 * DAO cho nghiệp vụ kho VẬT TƯ (inventory_items / inventory_transactions).
 *
 * Không liên quan tới products.stock_quantity (tồn thành phẩm) — hai nguồn
 * tồn kho phục vụ hai nghiệp vụ khác nhau và không ghi chéo vào nhau.
 *
 * Mọi thao tác thay đổi tồn đều chạy trong transaction, khóa dòng
 * (SELECT ... FOR UPDATE) để tránh sai lệch khi có nhiều người thao tác.
 */
public class InventoryDAO {

    public record Warehouse(int id, String code, String name, String address, String status) {
    }

    public record Item(int itemId, String code, String name, String category, String unit,
                       int warehouseId, String warehouseName, int onHand, int reserved,
                       int available, int minStock, Integer maxStock, String note,
                       String status, String updatedAt) {
        public String getState() {
            if (available <= 0) return "OUT";
            if (available <= minStock) return "LOW";
            return "OK";
        }
    }

    public record Movement(long id, int itemId, String itemCode, String itemName, String type,
                           int quantity, int before, int after, Long unitCost,
                           String reason, String note, String referenceCode,
                           String performedBy, String createdAt) {
    }

    public record Stats(int skuCount, int lowCount, int availableTotal) {
    }

    public record Outcome(boolean ok, String message) {
    }

    /** Một phiếu kho (nhập/xuất/điều chỉnh/kiểm kê) kèm tồn hiện tại của vật tư. */
    public record MovementRequest(long id, String code, String type, int itemId, String itemCode,
                                  String itemName, String unit, Integer warehouseId,
                                  String warehouseName, int quantity, Long unitCost, String reason,
                                  String note, String referenceCode, String status, int createdBy,
                                  String createdByName, Integer reviewedBy, String reviewedByName,
                                  String reviewedAt, String rejectReason, Integer resultingQty,
                                  String createdAt, int onHand, int reserved, int available,
                                  String itemStatus) {
    }

    public record RequestStats(int pending, int pendingIn, int pendingOut, int approved,
                               int rejected) {
    }

    /** Bộ lọc danh sách phiếu; createdBy = null nghĩa là xem toàn bộ (ADMIN). */
    public record RequestFilter(String keyword, String type, String status, Integer warehouseId,
                                Integer createdBy, String from, String to, int page, int pageSize) {
    }

    // ------------------------------------------------------------------
    // Danh mục kho
    // ------------------------------------------------------------------

    public List<Warehouse> listWarehouses() throws SQLException {
        final String sql = "SELECT warehouse_id, code, name, address, status FROM warehouses "
                + "ORDER BY status, name";
        List<Warehouse> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            while (rs.next()) {
                list.add(new Warehouse(rs.getInt("warehouse_id"), rs.getString("code"),
                        rs.getString("name"), rs.getString("address"), rs.getString("status")));
            }
        }
        return list;
    }

    public boolean warehouseExists(int warehouseId) throws SQLException {
        final String sql = "SELECT 1 FROM warehouses WHERE warehouse_id = ? AND status = 'ACTIVE'";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, warehouseId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next();
            }
        }
    }

    // ------------------------------------------------------------------
    // Vật tư
    // ------------------------------------------------------------------

    private static final String ITEM_SELECT =
            "SELECT i.item_id, i.item_code, i.name, i.category, i.unit, i.warehouse_id, "
                    + "w.name AS warehouse_name, i.quantity_on_hand, i.quantity_reserved, "
                    + "(i.quantity_on_hand - i.quantity_reserved) AS available, "
                    + "i.min_stock, i.max_stock, i.note, i.status, i.updated_at "
                    + "FROM inventory_items i JOIN warehouses w ON w.warehouse_id = i.warehouse_id ";

    public List<Item> listItems(String keyword, Integer warehouseId, String state) throws SQLException {
        StringBuilder sql = new StringBuilder(ITEM_SELECT).append("WHERE 1 = 1 ");
        List<Object> params = new ArrayList<>();
        if (keyword != null && !keyword.isBlank()) {
            sql.append("AND (i.item_code LIKE ? OR i.name LIKE ?) ");
            String like = "%" + keyword.trim() + "%";
            params.add(like);
            params.add(like);
        }
        if (warehouseId != null && warehouseId > 0) {
            sql.append("AND i.warehouse_id = ? ");
            params.add(warehouseId);
        }
        if ("OUT".equals(state)) {
            sql.append("AND (i.quantity_on_hand - i.quantity_reserved) <= 0 ");
        } else if ("LOW".equals(state)) {
            sql.append("AND (i.quantity_on_hand - i.quantity_reserved) > 0 ")
                    .append("AND (i.quantity_on_hand - i.quantity_reserved) <= i.min_stock ");
        } else if ("OK".equals(state)) {
            sql.append("AND (i.quantity_on_hand - i.quantity_reserved) > i.min_stock ");
        } else if ("INACTIVE".equals(state)) {
            sql.append("AND i.status = 'INACTIVE' ");
        } else {
            sql.append("AND i.status = 'ACTIVE' ");
        }
        sql.append("ORDER BY i.item_code");

        List<Item> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    list.add(mapItem(rs));
                }
            }
        }
        return list;
    }

    public Optional<Item> findItem(int itemId) throws SQLException {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(ITEM_SELECT + "WHERE i.item_id = ?")) {
            ps.setInt(1, itemId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapItem(rs)) : Optional.empty();
            }
        }
    }

    public Stats stats() throws SQLException {
        final String sql = "SELECT COUNT(*) AS sku, "
                + "COALESCE(SUM(CASE WHEN (quantity_on_hand - quantity_reserved) <= min_stock "
                + "THEN 1 ELSE 0 END), 0) AS low, "
                + "COALESCE(SUM(GREATEST(quantity_on_hand - quantity_reserved, 0)), 0) AS available "
                + "FROM inventory_items WHERE status = 'ACTIVE'";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            if (rs.next()) {
                return new Stats(rs.getInt("sku"), rs.getInt("low"), rs.getInt("available"));
            }
        }
        return new Stats(0, 0, 0);
    }

    public void createItem(String code, String name, String category, String unit,
                           int warehouseId, int minStock, Integer maxStock, String note,
                           int initialQuantity, int actorId, String reason) throws SQLException {
        final String insertSql = "INSERT INTO inventory_items "
                + "(item_code, name, category, unit, warehouse_id, quantity_on_hand, "
                + "quantity_reserved, min_stock, max_stock, note, status) "
                + "VALUES (?, ?, ?, ?, ?, 0, 0, ?, ?, ?, 'ACTIVE')";
        final String updateSql = "UPDATE inventory_items SET quantity_on_hand = ? "
                + "WHERE item_id = ?";
        final String txSql = "INSERT INTO inventory_transactions "
                + "(item_id, type, quantity, quantity_before, quantity_after, reason, note, performed_by) "
                + "VALUES (?, 'IN', ?, 0, ?, ?, ?, ?)";

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                int itemId;
                try (PreparedStatement ps = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    ps.setString(1, code);
                    ps.setString(2, name);
                    ps.setString(3, emptyToNull(category));
                    ps.setString(4, unit == null || unit.isBlank() ? "cái" : unit.trim());
                    ps.setInt(5, warehouseId);
                    ps.setInt(6, minStock);
                    if (maxStock != null) ps.setInt(7, maxStock);
                    else ps.setNull(7, Types.INTEGER);
                    ps.setString(8, emptyToNull(note));
                    ps.executeUpdate();
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        if (!rs.next()) throw new SQLException("Không lấy được item_id");
                        itemId = rs.getInt(1);
                    }
                }
                if (initialQuantity > 0) {
                    try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                        ps.setInt(1, initialQuantity);
                        ps.setInt(2, itemId);
                        ps.executeUpdate();
                    }
                    try (PreparedStatement ps = conn.prepareStatement(txSql)) {
                        ps.setInt(1, itemId);
                        ps.setInt(2, initialQuantity);
                        ps.setInt(3, initialQuantity);
                        ps.setString(4, reason == null || reason.isBlank() ? "Tồn đầu kỳ" : reason.trim());
                        ps.setString(5, emptyToNull(note));
                        ps.setInt(6, actorId);
                        ps.executeUpdate();
                    }
                }
                conn.commit();
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public boolean updateItem(int itemId, String name, String category, String unit,
                              int warehouseId, int minStock, Integer maxStock, String note)
            throws SQLException {
        final String sql = "UPDATE inventory_items SET name = ?, category = ?, unit = ?, "
                + "warehouse_id = ?, min_stock = ?, max_stock = ?, note = ? "
                + "WHERE item_id = ? AND status = 'ACTIVE'";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setString(1, name);
            ps.setString(2, emptyToNull(category));
            ps.setString(3, unit);
            ps.setInt(4, warehouseId);
            ps.setInt(5, minStock);
            if (maxStock != null) ps.setInt(6, maxStock);
            else ps.setNull(6, Types.INTEGER);
            ps.setString(7, emptyToNull(note));
            ps.setInt(8, itemId);
            return ps.executeUpdate() > 0;
        }
    }

    public Outcome deactivateItem(int itemId) throws SQLException {
        final String sql = "UPDATE inventory_items SET status = 'INACTIVE' "
                + "WHERE item_id = ? AND status = 'ACTIVE' AND quantity_reserved = 0";
        final String checkSql = "SELECT quantity_reserved FROM inventory_items WHERE item_id = ?";
        try (Connection conn = getConnection();
             PreparedStatement check = conn.prepareStatement(checkSql)) {
            check.setInt(1, itemId);
            try (ResultSet rs = check.executeQuery()) {
                if (!rs.next()) {
                    return new Outcome(false, "Không tìm thấy vật tư.");
                }
                if (rs.getInt(1) > 0) {
                    return new Outcome(false, "Vật tư đang được giữ cho đơn hàng, không thể ngừng sử dụng.");
                }
            }
        }
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setInt(1, itemId);
            return ps.executeUpdate() > 0
                    ? new Outcome(true, "Đã ngừng sử dụng vật tư.")
                    : new Outcome(false, "Vật tư đã ở trạng thái ngừng sử dụng.");
        }
    }

    // ------------------------------------------------------------------
    // Nhập / xuất / điều chỉnh / kiểm kê
    // ------------------------------------------------------------------

    /**
     * Ghi nhận một giao dịch kho trong transaction, khóa dòng vật tư.
     *
     * @param type     IN | OUT | ADJUST | STOCKTAKE
     * @param quantity IN/OUT: số lượng thay đổi (>0); ADJUST/STOCKTAKE: số tồn
     *                 thực tế sau điều chỉnh (>= 0).
     */
    public Outcome recordMovement(int itemId, String type, int quantity, Long unitCost,
                                  String reason, String note, String referenceCode, int actorId)
            throws SQLException {
        final String selectSql = "SELECT quantity_on_hand, quantity_reserved, status "
                + "FROM inventory_items WHERE item_id = ? FOR UPDATE";
        final String updateSql = "UPDATE inventory_items SET quantity_on_hand = ? WHERE item_id = ?";
        final String txSql = "INSERT INTO inventory_transactions "
                + "(item_id, type, quantity, quantity_before, quantity_after, unit_cost, "
                + "reason, note, reference_code, performed_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                int before;
                int reserved;
                try (PreparedStatement ps = conn.prepareStatement(selectSql)) {
                    ps.setInt(1, itemId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            return new Outcome(false, "Không tìm thấy vật tư.");
                        }
                        before = rs.getInt("quantity_on_hand");
                        reserved = rs.getInt("quantity_reserved");
                        if ("INACTIVE".equals(rs.getString("status"))) {
                            conn.rollback();
                            return new Outcome(false, "Vật tư đã ngừng sử dụng, không thể nhập/xuất.");
                        }
                    }
                }

                int after;
                int delta;
                switch (type) {
                    case "IN" -> {
                        if (quantity <= 0) {
                            conn.rollback();
                            return new Outcome(false, "Số lượng nhập phải lớn hơn 0.");
                        }
                        after = before + quantity;
                        delta = quantity;
                    }
                    case "OUT" -> {
                        if (quantity <= 0) {
                            conn.rollback();
                            return new Outcome(false, "Số lượng xuất phải lớn hơn 0.");
                        }
                        int available = before - reserved;
                        if (quantity > available) {
                            conn.rollback();
                            return new Outcome(false, "Không thể xuất " + quantity + " — chỉ còn "
                                    + Math.max(available, 0) + " khả dụng (đã trừ " + reserved + " đang giữ).");
                        }
                        after = before - quantity;
                        delta = -quantity;
                    }
                    case "ADJUST", "STOCKTAKE" -> {
                        if (quantity < 0) {
                            conn.rollback();
                            return new Outcome(false, "Số tồn thực tế không được âm.");
                        }
                        if (quantity < reserved) {
                            conn.rollback();
                            return new Outcome(false, "Số tồn thực tế (" + quantity
                                    + ") không được nhỏ hơn số lượng đang giữ (" + reserved + ").");
                        }
                        after = quantity;
                        delta = after - before;
                    }
                    default -> {
                        conn.rollback();
                        return new Outcome(false, "Loại giao dịch không hợp lệ.");
                    }
                }

                if (after < 0) {
                    conn.rollback();
                    return new Outcome(false, "Tồn kho không được âm.");
                }

                try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                    ps.setInt(1, after);
                    ps.setInt(2, itemId);
                    ps.executeUpdate();
                }
                try (PreparedStatement ps = conn.prepareStatement(txSql)) {
                    ps.setInt(1, itemId);
                    ps.setString(2, type);
                    ps.setInt(3, delta);
                    ps.setInt(4, before);
                    ps.setInt(5, after);
                    if (unitCost != null && unitCost > 0) ps.setLong(6, unitCost);
                    else ps.setNull(6, Types.BIGINT);
                    ps.setString(7, emptyToNull(reason));
                    ps.setString(8, emptyToNull(note));
                    ps.setString(9, emptyToNull(referenceCode));
                    ps.setInt(10, actorId);
                    ps.executeUpdate();
                }
                conn.commit();
                String label = switch (type) {
                    case "IN" -> "nhập kho";
                    case "OUT" -> "xuất kho";
                    case "ADJUST" -> "điều chỉnh tồn";
                    default -> "kiểm kê";
                };
                return new Outcome(true, "Đã " + label + ": " + before + " → " + after + ".");
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public List<Movement> listMovements(Integer itemId, int limit) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT t.transaction_id, t.item_id, i.item_code, i.name AS item_name, t.type, "
                        + "t.quantity, t.quantity_before, t.quantity_after, t.unit_cost, t.reason, "
                        + "t.note, t.reference_code, u.full_name AS performed_by, t.created_at "
                        + "FROM inventory_transactions t "
                        + "JOIN inventory_items i ON i.item_id = t.item_id "
                        + "JOIN users u ON u.user_id = t.performed_by ");
        if (itemId != null && itemId > 0) {
            sql.append("WHERE t.item_id = ? ");
        }
        sql.append("ORDER BY t.created_at DESC, t.transaction_id DESC LIMIT ?");

        List<Movement> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int idx = 1;
            if (itemId != null && itemId > 0) {
                ps.setInt(idx++, itemId);
            }
            ps.setInt(idx, Math.max(1, Math.min(limit, 200)));
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) {
                    long cost = rs.getLong("unit_cost");
                    Long unitCost = rs.wasNull() ? null : cost;
                    list.add(new Movement(
                            rs.getLong("transaction_id"),
                            rs.getInt("item_id"),
                            rs.getString("item_code"),
                            rs.getString("item_name"),
                            rs.getString("type"),
                            rs.getInt("quantity"),
                            rs.getInt("quantity_before"),
                            rs.getInt("quantity_after"),
                            unitCost,
                            rs.getString("reason"),
                            rs.getString("note"),
                            rs.getString("reference_code"),
                            rs.getString("performed_by"),
                            rs.getTimestamp("created_at") == null ? ""
                                    : rs.getTimestamp("created_at").toLocalDateTime().toString().replace('T', ' ').substring(0, 16)));
                }
            }
        }
        return list;
    }

    // ------------------------------------------------------------------
    // Phiếu kho chờ duyệt (inventory_movement_requests)
    // ------------------------------------------------------------------

    private static final String REQUEST_SELECT =
            "SELECT r.request_id, r.request_code, r.type, r.item_id, i.item_code, "
                    + "i.name AS item_name, i.unit, r.warehouse_id, w.name AS warehouse_name, "
                    + "r.quantity, r.unit_cost, r.reason, r.note, r.reference_code, r.status, "
                    + "r.created_by, cu.full_name AS created_by_name, r.reviewed_by, "
                    + "ru.full_name AS reviewed_by_name, r.reviewed_at, r.reject_reason, "
                    + "r.resulting_quantity, r.created_at, i.quantity_on_hand, "
                    + "i.quantity_reserved, (i.quantity_on_hand - i.quantity_reserved) AS available, "
                    + "i.status AS item_status "
                    + "FROM inventory_movement_requests r "
                    + "JOIN inventory_items i ON i.item_id = r.item_id "
                    + "LEFT JOIN warehouses w ON w.warehouse_id = r.warehouse_id "
                    + "JOIN users cu ON cu.user_id = r.created_by "
                    + "LEFT JOIN users ru ON ru.user_id = r.reviewed_by ";

    public long createRequest(String code, String type, int itemId, Integer warehouseId,
                              int quantity, Long unitCost, String reason, String note,
                              String referenceCode, int createdBy) throws SQLException {
        final String sql = "INSERT INTO inventory_movement_requests "
                + "(request_code, type, item_id, warehouse_id, quantity, unit_cost, reason, note, "
                + "reference_code, status, created_by) "
                + "VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, 'PENDING', ?)";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            ps.setString(1, code);
            ps.setString(2, type);
            ps.setInt(3, itemId);
            if (warehouseId != null) ps.setInt(4, warehouseId);
            else ps.setNull(4, Types.INTEGER);
            ps.setInt(5, quantity);
            if (unitCost != null && unitCost > 0) ps.setLong(6, unitCost);
            else ps.setNull(6, Types.BIGINT);
            ps.setString(7, emptyToNull(reason));
            ps.setString(8, emptyToNull(note));
            ps.setString(9, emptyToNull(referenceCode));
            ps.setInt(10, createdBy);
            ps.executeUpdate();
            try (ResultSet rs = ps.getGeneratedKeys()) {
                if (!rs.next()) throw new SQLException("Không lấy được request_id");
                return rs.getLong(1);
            }
        }
    }

    public List<MovementRequest> listRequests(RequestFilter filter) throws SQLException {
        StringBuilder sql = new StringBuilder(REQUEST_SELECT).append("WHERE 1 = 1 ");
        List<Object> params = new ArrayList<>();
        appendRequestFilters(sql, params, filter);
        int page = Math.max(1, filter.page());
        int size = Math.max(1, Math.min(filter.pageSize(), 50));
        sql.append("ORDER BY FIELD(r.status, 'PENDING', 'APPROVED', 'REJECTED', 'CANCELLED'), ")
                .append("r.created_at DESC, r.request_id DESC LIMIT ? OFFSET ?");

        List<MovementRequest> list = new ArrayList<>();
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            int idx = 1;
            for (Object param : params) {
                ps.setObject(idx++, param);
            }
            ps.setInt(idx++, size);
            ps.setInt(idx, (page - 1) * size);
            try (ResultSet rs = ps.executeQuery()) {
                while (rs.next()) list.add(mapRequest(rs));
            }
        }
        return list;
    }

    public int countRequests(RequestFilter filter) throws SQLException {
        StringBuilder sql = new StringBuilder(
                "SELECT COUNT(*) FROM inventory_movement_requests r "
                        + "JOIN inventory_items i ON i.item_id = r.item_id "
                        + "JOIN users cu ON cu.user_id = r.created_by WHERE 1 = 1 ");
        List<Object> params = new ArrayList<>();
        appendRequestFilters(sql, params, filter);
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql.toString())) {
            for (int i = 0; i < params.size(); i++) {
                ps.setObject(i + 1, params.get(i));
            }
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? rs.getInt(1) : 0;
            }
        }
    }

    public RequestStats requestStats(Integer createdBy) throws SQLException {
        final String sql = "SELECT "
                + "COALESCE(SUM(status = 'PENDING'), 0) AS pending, "
                + "COALESCE(SUM(status = 'PENDING' AND type = 'IN'), 0) AS pending_in, "
                + "COALESCE(SUM(status = 'PENDING' AND type = 'OUT'), 0) AS pending_out, "
                + "COALESCE(SUM(status = 'APPROVED'), 0) AS approved, "
                + "COALESCE(SUM(status = 'REJECTED'), 0) AS rejected "
                + "FROM inventory_movement_requests"
                + (createdBy == null ? "" : " WHERE created_by = ?");
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            if (createdBy != null) ps.setInt(1, createdBy);
            try (ResultSet rs = ps.executeQuery()) {
                if (rs.next()) {
                    return new RequestStats(rs.getInt("pending"), rs.getInt("pending_in"),
                            rs.getInt("pending_out"), rs.getInt("approved"),
                            rs.getInt("rejected"));
                }
            }
        }
        return new RequestStats(0, 0, 0, 0, 0);
    }

    public Optional<MovementRequest> findRequest(long requestId) throws SQLException {
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(
                     REQUEST_SELECT + "WHERE r.request_id = ?")) {
            ps.setLong(1, requestId);
            try (ResultSet rs = ps.executeQuery()) {
                return rs.next() ? Optional.of(mapRequest(rs)) : Optional.empty();
            }
        }
    }

    /**
     * Duyệt phiếu: TOÀN BỘ nằm trong một transaction, khóa dòng phiếu và dòng
     * vật tư. Không cập nhật tồn nếu phiếu không còn PENDING hoặc điều kiện
     * tồn kho không thỏa — khi đó rollback và phiếu vẫn PENDING.
     */
    public Outcome approveRequest(long requestId, int adminId) throws SQLException {
        final String requestSql = "SELECT type, item_id, warehouse_id, quantity, unit_cost, reason, "
                + "note, request_code, status FROM inventory_movement_requests "
                + "WHERE request_id = ? FOR UPDATE";
        final String itemSql = "SELECT quantity_on_hand, quantity_reserved, status "
                + "FROM inventory_items WHERE item_id = ? FOR UPDATE";
        final String updateItemSql = "UPDATE inventory_items SET quantity_on_hand = ? "
                + "WHERE item_id = ?";
        final String txSql = "INSERT INTO inventory_transactions "
                + "(item_id, type, quantity, quantity_before, quantity_after, unit_cost, reason, "
                + "note, reference_code, performed_by) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)";
        final String updateRequestSql = "UPDATE inventory_movement_requests SET status = 'APPROVED', "
                + "reviewed_by = ?, reviewed_at = NOW(), reject_reason = NULL, "
                + "resulting_quantity = ?, applied_transaction_id = ? "
                + "WHERE request_id = ? AND status = 'PENDING'";

        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                String type, code, itemStatus, reason, note;
                int itemId, quantity, required = 0;
                Long unitCost;
                try (PreparedStatement ps = conn.prepareStatement(requestSql)) {
                    ps.setLong(1, requestId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            return new Outcome(false, "Không tìm thấy phiếu kho.");
                        }
                        if (!"PENDING".equals(rs.getString("status"))) {
                            conn.rollback();
                            return new Outcome(false, "Phiếu này đã được xử lý, không thể duyệt lại.");
                        }
                        type = rs.getString("type");
                        itemId = rs.getInt("item_id");
                        quantity = rs.getInt("quantity");
                        long cost = rs.getLong("unit_cost");
                        unitCost = rs.wasNull() ? null : cost;
                        code = rs.getString("request_code");
                        reason = rs.getString("reason");
                        note = rs.getString("note");
                    }
                }

                int before, reserved;
                try (PreparedStatement ps = conn.prepareStatement(itemSql)) {
                    ps.setInt(1, itemId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            return new Outcome(false, "Vật tư của phiếu không còn tồn tại.");
                        }
                        before = rs.getInt("quantity_on_hand");
                        reserved = rs.getInt("quantity_reserved");
                        itemStatus = rs.getString("status");
                    }
                }
                if ("INACTIVE".equals(itemStatus)) {
                    conn.rollback();
                    return new Outcome(false, "Vật tư đã ngừng sử dụng, không thể duyệt phiếu.");
                }

                int after;
                int delta;
                switch (type) {
                    case "IN" -> {
                        if (quantity <= 0) {
                            conn.rollback();
                            return new Outcome(false, "Số lượng nhập phải lớn hơn 0.");
                        }
                        after = before + quantity;
                        delta = quantity;
                    }
                    case "OUT" -> {
                        int available = before - reserved;
                        if (quantity <= 0) {
                            conn.rollback();
                            return new Outcome(false, "Số lượng xuất phải lớn hơn 0.");
                        }
                        if (quantity > available) {
                            conn.rollback();
                            return new Outcome(false, "Không thể duyệt: cần xuất " + quantity
                                    + " nhưng chỉ còn " + Math.max(available, 0)
                                    + " khả dụng (tồn " + before + " − đang giữ " + reserved + ").");
                        }
                        after = before - quantity;
                        delta = -quantity;
                    }
                    case "ADJUST", "STOCKTAKE" -> {
                        if (quantity < 0) {
                            conn.rollback();
                            return new Outcome(false, "Số tồn thực tế không được âm.");
                        }
                        if (quantity < reserved) {
                            conn.rollback();
                            return new Outcome(false, "Số tồn thực tế (" + quantity
                                    + ") không được nhỏ hơn số lượng đang giữ (" + reserved + ").");
                        }
                        after = quantity;
                        delta = after - before;
                    }
                    default -> {
                        conn.rollback();
                        return new Outcome(false, "Loại phiếu không hợp lệ.");
                    }
                }

                try (PreparedStatement ps = conn.prepareStatement(updateItemSql)) {
                    ps.setInt(1, after);
                    ps.setInt(2, itemId);
                    ps.executeUpdate();
                }

                long txId;
                try (PreparedStatement ps = conn.prepareStatement(txSql,
                        Statement.RETURN_GENERATED_KEYS)) {
                    ps.setInt(1, itemId);
                    ps.setString(2, type);
                    ps.setInt(3, delta);
                    ps.setInt(4, before);
                    ps.setInt(5, after);
                    if (unitCost != null && unitCost > 0) ps.setLong(6, unitCost);
                    else ps.setNull(6, Types.BIGINT);
                    ps.setString(7, emptyToNull(reason));
                    ps.setString(8, emptyToNull(note));
                    ps.setString(9, code);
                    ps.setInt(10, adminId);
                    ps.executeUpdate();
                    try (ResultSet rs = ps.getGeneratedKeys()) {
                        txId = rs.next() ? rs.getLong(1) : 0L;
                    }
                }

                int updated;
                try (PreparedStatement ps = conn.prepareStatement(updateRequestSql)) {
                    ps.setInt(1, adminId);
                    ps.setInt(2, after);
                    if (txId > 0) ps.setLong(3, txId);
                    else ps.setNull(3, Types.BIGINT);
                    ps.setLong(4, requestId);
                    updated = ps.executeUpdate();
                }
                if (updated != 1) {
                    conn.rollback();
                    return new Outcome(false, "Phiếu vừa được người khác xử lý, vui lòng tải lại.");
                }
                conn.commit();
                return new Outcome(true, "Đã duyệt phiếu " + code + ": tồn " + before
                        + " → " + after + ".");
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    public Outcome rejectRequest(long requestId, int adminId, String reason) throws SQLException {
        final String selectSql = "SELECT status FROM inventory_movement_requests "
                + "WHERE request_id = ? FOR UPDATE";
        final String updateSql = "UPDATE inventory_movement_requests SET status = 'REJECTED', "
                + "reviewed_by = ?, reviewed_at = NOW(), reject_reason = ?, "
                + "resulting_quantity = NULL, applied_transaction_id = NULL "
                + "WHERE request_id = ? AND status = 'PENDING'";
        try (Connection conn = getConnection()) {
            conn.setAutoCommit(false);
            try {
                try (PreparedStatement ps = conn.prepareStatement(selectSql)) {
                    ps.setLong(1, requestId);
                    try (ResultSet rs = ps.executeQuery()) {
                        if (!rs.next()) {
                            conn.rollback();
                            return new Outcome(false, "Không tìm thấy phiếu kho.");
                        }
                        if (!"PENDING".equals(rs.getString("status"))) {
                            conn.rollback();
                            return new Outcome(false, "Phiếu này đã được xử lý, không thể từ chối lại.");
                        }
                    }
                }
                try (PreparedStatement ps = conn.prepareStatement(updateSql)) {
                    ps.setInt(1, adminId);
                    ps.setString(2, reason);
                    ps.setLong(3, requestId);
                    if (ps.executeUpdate() != 1) {
                        conn.rollback();
                        return new Outcome(false, "Phiếu vừa được người khác xử lý, vui lòng tải lại.");
                    }
                }
                conn.commit();
                return new Outcome(true, "Đã từ chối phiếu. Tồn kho không thay đổi.");
            } catch (SQLException e) {
                conn.rollback();
                throw e;
            } finally {
                conn.setAutoCommit(true);
            }
        }
    }

    /** Nhân viên hủy phiếu của mình khi còn PENDING. */
    public Outcome cancelRequest(long requestId, int userId) throws SQLException {
        final String sql = "UPDATE inventory_movement_requests SET status = 'CANCELLED' "
                + "WHERE request_id = ? AND created_by = ? AND status = 'PENDING'";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql)) {
            ps.setLong(1, requestId);
            ps.setInt(2, userId);
            if (ps.executeUpdate() == 1) {
                return new Outcome(true, "Đã hủy phiếu. Tồn kho không thay đổi.");
            }
            return new Outcome(false, "Chỉ hủy được phiếu của bạn đang chờ duyệt.");
        }
    }

    private static void appendRequestFilters(StringBuilder sql, List<Object> params,
                                             RequestFilter filter) {
        if (filter.keyword() != null && !filter.keyword().isBlank()) {
            sql.append("AND (r.request_code LIKE ? OR cu.full_name LIKE ? ");
            String like = "%" + filter.keyword().trim() + "%";
            params.add(like);
            params.add(like);
            sql.append("OR i.item_code LIKE ? OR i.name LIKE ?) ");
            params.add(like);
            params.add(like);
        }
        if (filter.type() != null && !filter.type().isBlank()) {
            sql.append("AND r.type = ? ");
            params.add(filter.type());
        }
        if (filter.status() != null && !filter.status().isBlank()) {
            sql.append("AND r.status = ? ");
            params.add(filter.status());
        }
        if (filter.warehouseId() != null && filter.warehouseId() > 0) {
            sql.append("AND r.warehouse_id = ? ");
            params.add(filter.warehouseId());
        }
        if (filter.createdBy() != null) {
            sql.append("AND r.created_by = ? ");
            params.add(filter.createdBy());
        }
        if (filter.from() != null && !filter.from().isBlank()) {
            sql.append("AND r.created_at >= ? ");
            params.add(filter.from() + " 00:00:00");
        }
        if (filter.to() != null && !filter.to().isBlank()) {
            sql.append("AND r.created_at <= ? ");
            params.add(filter.to() + " 23:59:59");
        }
    }

    private static MovementRequest mapRequest(ResultSet rs) throws SQLException {
        int reviewedByRaw = rs.getInt("reviewed_by");
        Integer reviewedBy = rs.wasNull() ? null : reviewedByRaw;
        int resultRaw = rs.getInt("resulting_quantity");
        Integer resultingQty = rs.wasNull() ? null : resultRaw;
        long cost = rs.getLong("unit_cost");
        Long unitCost = rs.wasNull() ? null : cost;
        int whRaw = rs.getInt("warehouse_id");
        Integer warehouseId = rs.wasNull() ? null : whRaw;
        return new MovementRequest(
                rs.getLong("request_id"),
                rs.getString("request_code"),
                rs.getString("type"),
                rs.getInt("item_id"),
                rs.getString("item_code"),
                rs.getString("item_name"),
                rs.getString("unit"),
                warehouseId,
                rs.getString("warehouse_name"),
                rs.getInt("quantity"),
                unitCost,
                rs.getString("reason"),
                rs.getString("note"),
                rs.getString("reference_code"),
                rs.getString("status"),
                rs.getInt("created_by"),
                rs.getString("created_by_name"),
                reviewedBy,
                rs.getString("reviewed_by_name"),
                fmt(rs.getTimestamp("reviewed_at")),
                rs.getString("reject_reason"),
                resultingQty,
                fmt(rs.getTimestamp("created_at")),
                rs.getInt("quantity_on_hand"),
                rs.getInt("quantity_reserved"),
                rs.getInt("available"),
                rs.getString("item_status"));
    }

    private static String fmt(Timestamp ts) {
        if (ts == null) return null;
        String text = ts.toLocalDateTime().toString().replace('T', ' ');
        return text.length() >= 16 ? text.substring(0, 16) : text;
    }

    /** Số vật tư đang dưới ngưỡng (dùng cho dashboard admin). */
    public int lowStockCount() throws SQLException {
        final String sql = "SELECT COUNT(*) FROM inventory_items "
                + "WHERE status = 'ACTIVE' AND (quantity_on_hand - quantity_reserved) <= min_stock";
        try (Connection conn = getConnection();
             PreparedStatement ps = conn.prepareStatement(sql);
             ResultSet rs = ps.executeQuery()) {
            return rs.next() ? rs.getInt(1) : 0;
        }
    }

    public static BigDecimal toMoney(long value) {
        return BigDecimal.valueOf(value);
    }

    private static Item mapItem(ResultSet rs) throws SQLException {
        int max = rs.getInt("max_stock");
        Integer maxStock = rs.wasNull() ? null : max;
        String updated = "";
        if (rs.getTimestamp("updated_at") != null) {
            updated = rs.getTimestamp("updated_at").toLocalDateTime().toString().replace('T', ' ').substring(0, 16);
        }
        return new Item(
                rs.getInt("item_id"),
                rs.getString("item_code"),
                rs.getString("name"),
                rs.getString("category"),
                rs.getString("unit"),
                rs.getInt("warehouse_id"),
                rs.getString("warehouse_name"),
                rs.getInt("quantity_on_hand"),
                rs.getInt("quantity_reserved"),
                rs.getInt("available"),
                rs.getInt("min_stock"),
                maxStock,
                rs.getString("note"),
                rs.getString("status"),
                updated);
    }

    private static String emptyToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
