package com.tmdt.service;

import com.tmdt.dao.InventoryDAO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.sql.SQLException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * Nghiệp vụ kho vật tư. Mọi kiểm tra dữ liệu (số lượng, ngưỡng, lý do) nằm ở
 * đây trước khi DAO mở transaction; DAO vẫn kiểm tra lại tồn khả dụng bên
 * trong transaction để chống ghi đè khi có nhiều thao tác đồng thời.
 */
public class InventoryService {

    private static final Logger LOG = LoggerFactory.getLogger(InventoryService.class);
    private static final int CODE_MAX = 40;
    private static final int NAME_MAX = 150;

    private final InventoryDAO dao = new InventoryDAO();

    public record Outcome(boolean ok, String message) {
    }

    /** Kết quả tạo phiếu — cần trả về requestId cho giao diện. */
    public record RequestResult(boolean ok, String message, long requestId) {
    }

    public List<InventoryDAO.Warehouse> warehouses() {
        try {
            return dao.listWarehouses();
        } catch (SQLException e) {
            LOG.error("Không tải được danh mục kho", e);
            return List.of();
        }
    }

    public List<InventoryDAO.Item> items(String keyword, Integer warehouseId, String state) {
        try {
            return dao.listItems(keyword, warehouseId, state);
        } catch (SQLException e) {
            LOG.error("Không tải được danh sách vật tư", e);
            return List.of();
        }
    }

    public InventoryDAO.Stats stats() {
        try {
            return dao.stats();
        } catch (SQLException e) {
            LOG.error("Không tính được thống kê kho", e);
            return new InventoryDAO.Stats(0, 0, 0);
        }
    }

    public List<InventoryDAO.Movement> movements(Integer itemId, int limit) {
        try {
            return dao.listMovements(itemId, limit);
        } catch (SQLException e) {
            LOG.error("Không tải được lịch sử kho itemId={}", itemId, e);
            return List.of();
        }
    }

    public Outcome createItem(String code, String name, String category, String unit,
                             Integer warehouseId, Integer minStock, Integer maxStock,
                             String note, Integer initialQuantity, int actorId) {
        String cleanCode = normalizeCode(code);
        if (cleanCode.isEmpty()) {
            return new Outcome(false, "Mã vật tư không hợp lệ (chỉ dùng chữ, số, gạch ngang).");
        }
        if (cleanCode.length() > CODE_MAX) {
            return new Outcome(false, "Mã vật tư tối đa " + CODE_MAX + " ký tự.");
        }
        if (name == null || name.isBlank() || name.trim().length() > NAME_MAX) {
            return new Outcome(false, "Tên vật tư bắt buộc và tối đa " + NAME_MAX + " ký tự.");
        }
        if (warehouseId == null || warehouseId <= 0) {
            return new Outcome(false, "Vui lòng chọn kho.");
        }
        int min = minStock == null ? 0 : minStock;
        if (min < 0) {
            return new Outcome(false, "Ngưỡng tồn tối thiểu không được âm.");
        }
        if (maxStock != null && maxStock < min) {
            return new Outcome(false, "Ngưỡng tồn tối đa phải lớn hơn hoặc bằng tối thiểu.");
        }
        int initial = initialQuantity == null ? 0 : initialQuantity;
        if (initial < 0) {
            return new Outcome(false, "Số lượng tồn đầu kỳ không được âm.");
        }
        try {
            if (!dao.warehouseExists(warehouseId)) {
                return new Outcome(false, "Kho đã chọn không tồn tại hoặc đã ngừng hoạt động.");
            }
            dao.createItem(cleanCode, name.trim(), category, unit, warehouseId, min, maxStock,
                    note, initial, actorId, "Tồn đầu kỳ khi tạo vật tư");
            return new Outcome(true, "Đã thêm vật tư " + cleanCode + ".");
        } catch (SQLException e) {
            if (isDuplicate(e)) {
                return new Outcome(false, "Mã vật tư " + cleanCode + " đã tồn tại.");
            }
            LOG.error("Lỗi khi tạo vật tư {}", cleanCode, e);
            return new Outcome(false, "Lỗi cơ sở dữ liệu khi tạo vật tư.");
        }
    }

    public Outcome updateItem(int itemId, String code, String name, String category, String unit,
                             Integer warehouseId, Integer minStock, Integer maxStock, String note) {
        if (itemId <= 0) return new Outcome(false, "Vật tư không hợp lệ.");
        // Mã vật tư là khóa nghiệp vụ nên không cho sửa; tham số code chỉ để
        // đối chiếu và không được ghi vào UPDATE.
        if (name == null || name.isBlank() || name.trim().length() > NAME_MAX) {
            return new Outcome(false, "Tên vật tư bắt buộc và tối đa " + NAME_MAX + " ký tự.");
        }
        if (warehouseId == null || warehouseId <= 0) {
            return new Outcome(false, "Vui lòng chọn kho.");
        }
        int min = minStock == null ? 0 : minStock;
        if (min < 0) return new Outcome(false, "Ngưỡng tồn tối thiểu không được âm.");
        if (maxStock != null && maxStock < min) {
            return new Outcome(false, "Ngưỡng tồn tối đa phải lớn hơn hoặc bằng tối thiểu.");
        }
        try {
            if (!dao.warehouseExists(warehouseId)) {
                return new Outcome(false, "Kho đã chọn không tồn tại hoặc đã ngừng hoạt động.");
            }
            boolean ok = dao.updateItem(itemId, name.trim(), category, unit, warehouseId,
                    min, maxStock, note);
            return ok ? new Outcome(true, "Đã cập nhật vật tư.")
                    : new Outcome(false, "Không tìm thấy vật tư đang hoạt động để cập nhật.");
        } catch (SQLException e) {
            LOG.error("Lỗi khi cập nhật vật tư {}", itemId, e);
            return new Outcome(false, "Lỗi cơ sở dữ liệu khi cập nhật vật tư.");
        }
    }

    public Outcome deactivateItem(int itemId) {
        if (itemId <= 0) return new Outcome(false, "Vật tư không hợp lệ.");
        try {
            InventoryDAO.Outcome result = dao.deactivateItem(itemId);
            return new Outcome(result.ok(), result.message());
        } catch (SQLException e) {
            LOG.error("Lỗi khi ngừng sử dụng vật tư {}", itemId, e);
            return new Outcome(false, "Lỗi cơ sở dữ liệu khi ngừng sử dụng vật tư.");
        }
    }

    public Outcome recordMovement(int itemId, String type, Integer quantity, Long unitCost,
                                  String reason, String note, String referenceCode, int actorId) {
        if (itemId <= 0) return new Outcome(false, "Vui lòng chọn vật tư.");
        String cleanType = type == null ? "" : type.trim().toUpperCase();
        if (!cleanType.equals("IN") && !cleanType.equals("OUT")
                && !cleanType.equals("ADJUST") && !cleanType.equals("STOCKTAKE")) {
            return new Outcome(false, "Loại giao dịch không hợp lệ.");
        }
        if (quantity == null) return new Outcome(false, "Vui lòng nhập số lượng.");
        if (cleanType.equals("IN") || cleanType.equals("OUT")) {
            if (quantity <= 0) return new Outcome(false, "Số lượng phải lớn hơn 0.");
        } else if (quantity < 0) {
            return new Outcome(false, "Số tồn thực tế không được âm.");
        }
        if ((cleanType.equals("ADJUST") || cleanType.equals("STOCKTAKE"))
                && (reason == null || reason.isBlank())) {
            return new Outcome(false, "Điều chỉnh/kiểm kê bắt buộc nhập lý do.");
        }
        // Mỗi phiếu kho cần một mã tham chiếu để tra cứu lịch sử; nếu người
        // dùng để trống thì sinh mã theo loại phiếu + thời gian.
        String reference = referenceCode == null ? "" : referenceCode.trim();
        if (reference.isEmpty()) {
            String prefix = switch (cleanType) {
                case "IN" -> "PN";
                case "OUT" -> "PX";
                case "ADJUST" -> "DC";
                default -> "KK";
            };
            reference = prefix + "-" + DateTimeFormatter.ofPattern("yyMMddHHmmss")
                    .format(LocalDateTime.now());
        }
        try {
            InventoryDAO.Outcome result = dao.recordMovement(itemId, cleanType, quantity,
                    unitCost, reason, note, reference, actorId);
            return new Outcome(result.ok(), result.message());
        } catch (SQLException e) {
            LOG.error("Lỗi ghi giao dịch kho itemId={} type={}", itemId, cleanType, e);
            return new Outcome(false, "Lỗi cơ sở dữ liệu khi ghi giao dịch kho.");
        }
    }

    // ------------------------------------------------------------------
    // Phiếu kho có duyệt
    // ------------------------------------------------------------------

    public List<InventoryDAO.MovementRequest> requests(InventoryDAO.RequestFilter filter) {
        try {
            return dao.listRequests(filter);
        } catch (SQLException e) {
            LOG.error("Không tải được danh sách phiếu kho", e);
            return List.of();
        }
    }

    public int requestCount(InventoryDAO.RequestFilter filter) {
        try {
            return dao.countRequests(filter);
        } catch (SQLException e) {
            LOG.error("Không đếm được phiếu kho", e);
            return 0;
        }
    }

    public InventoryDAO.RequestStats requestStats(Integer createdBy) {
        try {
            return dao.requestStats(createdBy);
        } catch (SQLException e) {
            LOG.error("Không thống kê được phiếu kho", e);
            return new InventoryDAO.RequestStats(0, 0, 0, 0, 0);
        }
    }

    public java.util.Optional<InventoryDAO.MovementRequest> request(long requestId) {
        try {
            return dao.findRequest(requestId);
        } catch (SQLException e) {
            LOG.error("Không đọc được phiếu kho id={}", requestId, e);
            return java.util.Optional.empty();
        }
    }

    /**
     * Nhân viên kho gửi phiếu. KHÔNG cập nhật tồn kho — chỉ ghi phiếu PENDING.
     * Kho lấy theo kho hiện tại của vật tư (không tin tham số client).
     */
    public RequestResult createRequest(String type, Integer itemId, Integer quantity,
                                       Long unitCost, String reason, String note,
                                       String referenceCode, int actorId) {
        String cleanType = type == null ? "" : type.trim().toUpperCase();
        if (!cleanType.equals("IN") && !cleanType.equals("OUT")
                && !cleanType.equals("ADJUST") && !cleanType.equals("STOCKTAKE")) {
            return new RequestResult(false, "Loại phiếu không hợp lệ.", -1);
        }
        if (itemId == null || itemId <= 0) {
            return new RequestResult(false, "Vui lòng chọn vật tư.", -1);
        }
        if (quantity == null) {
            return new RequestResult(false, "Vui lòng nhập số lượng.", -1);
        }
        if (cleanType.equals("IN") || cleanType.equals("OUT")) {
            if (quantity <= 0) return new RequestResult(false, "Số lượng phải lớn hơn 0.", -1);
        } else if (quantity < 0) {
            return new RequestResult(false, "Số tồn thực tế không được âm.", -1);
        }
        if (!cleanType.equals("IN") && !cleanType.equals("OUT")
                && (reason == null || reason.isBlank())) {
            return new RequestResult(false, "Điều chỉnh/kiểm kê bắt buộc nhập lý do.", -1);
        }
        if (reason != null && reason.trim().length() > 255) {
            return new RequestResult(false, "Lý do tối đa 255 ký tự.", -1);
        }
        if (note != null && note.trim().length() > 500) {
            return new RequestResult(false, "Ghi chú tối đa 500 ký tự.", -1);
        }
        if (referenceCode != null && referenceCode.trim().length() > 50) {
            return new RequestResult(false, "Mã chứng từ tối đa 50 ký tự.", -1);
        }
        if (unitCost != null && unitCost < 0) {
            return new RequestResult(false, "Đơn giá không được âm.", -1);
        }

        try {
            InventoryDAO.Item item = dao.findItem(itemId).orElse(null);
            if (item == null) {
                return new RequestResult(false, "Vật tư không tồn tại.", -1);
            }
            if (!"ACTIVE".equals(item.status())) {
                return new RequestResult(false, "Vật tư đã ngừng sử dụng, không thể lập phiếu.", -1);
            }

            String prefix = switch (cleanType) {
                case "IN" -> "PN";
                case "OUT" -> "PX";
                case "ADJUST" -> "DC";
                default -> "KK";
            };
            for (int attempt = 0; attempt < 3; attempt++) {
                String code = prefix + "-" + DateTimeFormatter.ofPattern("yyMMddHHmmss")
                        .format(LocalDateTime.now())
                        + "-" + String.format("%03d", (int) (Math.random() * 1000));
                try {
                    long id = dao.createRequest(code, cleanType, itemId, item.warehouseId(),
                            quantity, unitCost, reason, note, referenceCode, actorId);
                    return new RequestResult(true, "Đã gửi phiếu " + code
                            + " — đang chờ Admin duyệt. Tồn kho chưa thay đổi.", id);
                } catch (SQLException e) {
                    if (isDuplicate(e) && attempt < 2) continue;
                    throw e;
                }
            }
            return new RequestResult(false, "Không sinh được mã phiếu duy nhất, vui lòng thử lại.", -1);
        } catch (SQLException e) {
            LOG.error("Lỗi tạo phiếu kho itemId={} type={}", itemId, cleanType, e);
            return new RequestResult(false, "Lỗi cơ sở dữ liệu khi tạo phiếu.", -1);
        }
    }

    public Outcome approveRequest(long requestId, int adminId) {
        if (requestId <= 0) return new Outcome(false, "Phiếu không hợp lệ.");
        try {
            InventoryDAO.Outcome result = dao.approveRequest(requestId, adminId);
            return new Outcome(result.ok(), result.message());
        } catch (SQLException e) {
            LOG.error("Lỗi duyệt phiếu kho id={}", requestId, e);
            return new Outcome(false, "Lỗi cơ sở dữ liệu khi duyệt phiếu, tồn kho không thay đổi.");
        }
    }

    public Outcome rejectRequest(long requestId, int adminId, String reason) {
        if (requestId <= 0) return new Outcome(false, "Phiếu không hợp lệ.");
        if (reason == null || reason.isBlank()) {
            return new Outcome(false, "Vui lòng nhập lý do từ chối.");
        }
        if (reason.trim().length() > 500) {
            return new Outcome(false, "Lý do từ chối tối đa 500 ký tự.");
        }
        try {
            InventoryDAO.Outcome result = dao.rejectRequest(requestId, adminId, reason.trim());
            return new Outcome(result.ok(), result.message());
        } catch (SQLException e) {
            LOG.error("Lỗi từ chối phiếu kho id={}", requestId, e);
            return new Outcome(false, "Lỗi cơ sở dữ liệu khi từ chối phiếu.");
        }
    }

    public Outcome cancelRequest(long requestId, int actorId) {
        if (requestId <= 0) return new Outcome(false, "Phiếu không hợp lệ.");
        try {
            InventoryDAO.Outcome result = dao.cancelRequest(requestId, actorId);
            return new Outcome(result.ok(), result.message());
        } catch (SQLException e) {
            LOG.error("Lỗi hủy phiếu kho id={}", requestId, e);
            return new Outcome(false, "Lỗi cơ sở dữ liệu khi hủy phiếu.");
        }
    }

    public int lowStockCount() {
        try {
            return dao.lowStockCount();
        } catch (SQLException e) {
            return 0;
        }
    }

    private static String normalizeCode(String raw) {
        if (raw == null) return "";
        return raw.trim().toUpperCase().replaceAll("[^A-Z0-9._-]", "");
    }

    private static boolean isDuplicate(SQLException e) {
        return e.getSQLState() != null && e.getSQLState().startsWith("23");
    }
}
