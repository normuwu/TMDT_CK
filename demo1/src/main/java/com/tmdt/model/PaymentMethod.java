package com.tmdt.model;

import java.util.Locale;

/**
 * Phương thức thanh toán của đơn hàng.
 *
 * Mã {@link #getCode()} được dùng CHUNG cho:
 *   - giá trị form thanh toán (checkout.jsp gửi lên), và
 *   - cột payments.payment_method trong database.
 *
 * Database chỉ chấp nhận hai giá trị COD / ONLINE (xem migration
 * main/resources/sql/migration_payment_promotion_soldcount.sql).
 * Thanh toán trực tuyến (VNPay) lưu là ONLINE, không phải BANK_TRANSFER.
 */
public enum PaymentMethod {
    COD("COD", "Thanh toán khi nhận hàng (COD)"),
    ONLINE("ONLINE", "Thanh toán trực tuyến (VNPay)");

    private final String code;
    private final String label;

    PaymentMethod(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public String getCode() {
        return code;
    }

    public String getLabel() {
        return label;
    }

    /**
     * Đọc giá trị từ form thanh toán. Trả về null nếu không xác định
     * (KHÔNG tự động coi là COD).
     *
     * "BANK_TRANSFER" / "VNPAY" là giá trị form của phiên bản cũ, vẫn được
     * chấp nhận và quy về ONLINE để không làm hỏng trang đang mở.
     */
    public static PaymentMethod fromForm(String value) {
        if (value == null) return null;
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) return null;
        if ("BANK_TRANSFER".equals(normalized) || "VNPAY".equals(normalized)) {
            return ONLINE;
        }
        for (PaymentMethod m : values()) {
            if (m.code.equals(normalized)) return m;
        }
        return null;
    }

    /**
     * Đọc giá trị từ payments.payment_method.
     * Trả về null nếu giá trị không xác định — nơi hiển thị phải có nhãn dự phòng,
     * không được tự coi là COD.
     *
     * Bản ghi cũ lưu "BANK_TRANSFER" được đọc thành ONLINE cho tới khi migration
     * chuẩn hóa dữ liệu được chạy.
     */
    public static PaymentMethod fromDb(String value) {
        if (value == null) return null;
        String normalized = value.trim().toUpperCase(Locale.ROOT);
        if (normalized.isEmpty()) return null;
        if ("BANK_TRANSFER".equals(normalized)) return ONLINE;
        for (PaymentMethod m : values()) {
            if (m.code.equals(normalized)) return m;
        }
        return null;
    }

    /** Nhãn hiển thị an toàn cho phương thức có thể null (dữ liệu cũ/không xác định). */
    public static String labelOf(PaymentMethod method) {
        return method == null ? "Không xác định" : method.getLabel();
    }
}
