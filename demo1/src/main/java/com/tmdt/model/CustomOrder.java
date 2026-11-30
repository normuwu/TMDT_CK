package com.tmdt.model;

import java.io.Serializable;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Model biểu diễn một đơn đặt in 3D theo yêu cầu (Custom 3D Print Order).
 */
public class CustomOrder implements Serializable {

    private static final long serialVersionUID = 1L;
    private static final DateTimeFormatter DATE_TIME_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private int orderId;
    private String orderCode;
    private int userId;
    private String customerName;
    private String customerEmail;
    private String customerPhone;
    private Integer shopId;
    private String shopName;

    // File 3D
    private String fileName;
    private String filePath;
    private long fileSize;
    private String fileExt;

    // Thông số kỹ thuật
    private Double dimX;
    private Double dimY;
    private Double dimZ;
    private Double volumeCm3;
    private int scalePercent = 100;
    private int quantity = 1;
    private String technology;
    private String material;
    private String colorName;
    private String colorHex;
    private String layerHeight;
    private String surfaceFinish;
    private String tolerance;
    private Integer infillPercent;
    private String customerNotes;

    // Thông tin nhận hàng
    private String recipientName;
    private String recipientPhone;
    private String shippingAddress;

    // Báo giá
    private Long quotePrice;
    private String quoteNote;
    private String quoteStatus = "PENDING_QUOTE"; // PENDING_QUOTE, QUOTED, ACCEPTED, REJECTED
    private LocalDateTime quotedAt;
    private Long finalPrice;

    // Trạng thái đơn & Thanh toán
    private String orderStatus = "PENDING_QUOTE"; // PENDING_QUOTE, QUOTED, WAITING_PAYMENT, PAID, PRODUCING, SHIPPING, COMPLETED, CANCELLED
    private String paymentMethod = "COD";         // COD, VNPAY, BANK_TRANSFER
    private String paymentStatus = "UNPAID";      // UNPAID, PAID
    private LocalDateTime paidAt;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public CustomOrder() {
    }

    // --- Helper Methods ---

    public String getStatusLabel() {
        if (orderStatus == null) return "Không xác định";
        return switch (orderStatus) {
            case "PENDING_QUOTE" -> "Chờ xưởng báo giá";
            case "QUOTED" -> "Đã có báo giá";
            case "WAITING_PAYMENT" -> "Chờ thanh toán";
            case "PAID" -> "Đã thanh toán";
            case "PRODUCING" -> "Đang in / gia công";
            case "SHIPPING" -> "Đang giao hàng";
            case "COMPLETED" -> "Hoàn thành";
            case "CANCELLED" -> "Đã hủy";
            case "REJECTED" -> "Báo giá bị từ chối";
            default -> orderStatus;
        };
    }

    public String getStatusBadgeClass() {
        if (orderStatus == null) return "st-pending";
        return switch (orderStatus) {
            case "PENDING_QUOTE" -> "st-pending";
            case "QUOTED", "WAITING_PAYMENT" -> "st-quote";
            case "PAID", "PRODUCING" -> "st-producing";
            case "SHIPPING" -> "st-shipping";
            case "COMPLETED" -> "st-delivered";
            case "CANCELLED", "REJECTED" -> "st-cancelled";
            default -> "st-pending";
        };
    }

    public String getFormattedQuotePrice() {
        if (quotePrice == null || quotePrice <= 0) return "Chờ báo giá";
        return String.format("%,d", quotePrice).replace(',', '.') + "đ";
    }

    public String getFormattedFinalPrice() {
        long price = (finalPrice != null && finalPrice > 0)
                ? finalPrice
                : (quotePrice != null ? quotePrice : 0L);
        if (price <= 0) return "Chờ báo giá";
        return String.format("%,d", price).replace(',', '.') + "đ";
    }

    public String getCreatedAtText() {
        return createdAt != null ? DATE_TIME_FMT.format(createdAt) : "";
    }

    public String getQuotedAtText() {
        return quotedAt != null ? DATE_TIME_FMT.format(quotedAt) : "";
    }

    public String getDimensionsText() {
        if (dimX == null || dimY == null || dimZ == null) return "—";
        return String.format("%.1f × %.1f × %.1f mm", dimX, dimY, dimZ);
    }

    public String getFileSizeText() {
        if (fileSize < 1024) return fileSize + " B";
        if (fileSize < 1024 * 1024) return String.format("%.0f KB", fileSize / 1024.0);
        return String.format("%.1f MB", fileSize / (1024.0 * 1024.0));
    }

    /** Bước tiến độ thực tế (1..6) suy ra từ order_status trong database. */
    public int getProgressStep() {
        if (orderStatus == null) return 0;
        return switch (orderStatus) {
            case "PENDING_QUOTE" -> 1;
            case "QUOTED", "WAITING_PAYMENT" -> 2;
            case "PAID" -> 3;
            case "PRODUCING" -> 4;
            case "SHIPPING" -> 5;
            case "COMPLETED" -> 6;
            default -> 0; // CANCELLED / REJECTED: dừng tiến độ
        };
    }

    public int getProgressPercent() {
        return getProgressStep() * 100 / 6;
    }

    public boolean isCancelled() {
        return "CANCELLED".equals(orderStatus) || "REJECTED".equals(orderStatus);
    }

    /** Khách chỉ được hủy khi đơn chưa vào sản xuất. */
    public boolean isCancellable() {
        return "PENDING_QUOTE".equals(orderStatus)
                || "QUOTED".equals(orderStatus)
                || "WAITING_PAYMENT".equals(orderStatus);
    }

    /** Có báo giá đang chờ khách xác nhận/từ chối hay không. */
    public boolean isQuoteActionable() {
        return "QUOTED".equals(quoteStatus) && quotePrice != null && quotePrice > 0;
    }

    public String getPaymentStatusText() {
        if ("PAID".equals(paymentStatus)) return "Đã thanh toán";
        if ("UNPAID".equals(paymentStatus)) return "Chưa thanh toán";
        return paymentStatus == null ? "—" : paymentStatus;
    }

    public String getPaymentMethodText() {
        if (paymentMethod == null) return "—";
        return switch (paymentMethod) {
            case "COD" -> "Thanh toán khi nhận hàng (COD)";
            case "VNPAY" -> "VNPay trực tuyến";
            case "BANK_TRANSFER" -> "Chuyển khoản ngân hàng";
            default -> paymentMethod;
        };
    }

    public String getPaidAtText() {
        return paidAt != null ? DATE_TIME_FMT.format(paidAt) : "—";
    }

    // --- Getters & Setters ---

    public int getOrderId() {
        return orderId;
    }

    public void setOrderId(int orderId) {
        this.orderId = orderId;
    }

    public String getOrderCode() {
        return orderCode;
    }

    public void setOrderCode(String orderCode) {
        this.orderCode = orderCode;
    }

    public int getUserId() {
        return userId;
    }

    public void setUserId(int userId) {
        this.userId = userId;
    }

    public String getCustomerName() {
        return customerName;
    }

    public void setCustomerName(String customerName) {
        this.customerName = customerName;
    }

    public String getCustomerEmail() {
        return customerEmail;
    }

    public void setCustomerEmail(String customerEmail) {
        this.customerEmail = customerEmail;
    }

    public String getCustomerPhone() {
        return customerPhone;
    }

    public void setCustomerPhone(String customerPhone) {
        this.customerPhone = customerPhone;
    }

    public Integer getShopId() {
        return shopId;
    }

    public void setShopId(Integer shopId) {
        this.shopId = shopId;
    }

    public String getShopName() {
        return shopName;
    }

    public void setShopName(String shopName) {
        this.shopName = shopName;
    }

    public String getFileName() {
        return fileName;
    }

    public void setFileName(String fileName) {
        this.fileName = fileName;
    }

    public String getFilePath() {
        return filePath;
    }

    public void setFilePath(String filePath) {
        this.filePath = filePath;
    }

    public long getFileSize() {
        return fileSize;
    }

    public void setFileSize(long fileSize) {
        this.fileSize = fileSize;
    }

    public String getFileExt() {
        return fileExt;
    }

    public void setFileExt(String fileExt) {
        this.fileExt = fileExt;
    }

    public Double getDimX() {
        return dimX;
    }

    public void setDimX(Double dimX) {
        this.dimX = dimX;
    }

    public Double getDimY() {
        return dimY;
    }

    public void setDimY(Double dimY) {
        this.dimY = dimY;
    }

    public Double getDimZ() {
        return dimZ;
    }

    public void setDimZ(Double dimZ) {
        this.dimZ = dimZ;
    }

    public Double getVolumeCm3() {
        return volumeCm3;
    }

    public void setVolumeCm3(Double volumeCm3) {
        this.volumeCm3 = volumeCm3;
    }

    public int getScalePercent() {
        return scalePercent;
    }

    public void setScalePercent(int scalePercent) {
        this.scalePercent = scalePercent;
    }

    public int getQuantity() {
        return quantity;
    }

    public void setQuantity(int quantity) {
        this.quantity = quantity;
    }

    public String getTechnology() {
        return technology;
    }

    public void setTechnology(String technology) {
        this.technology = technology;
    }

    public String getMaterial() {
        return material;
    }

    public void setMaterial(String material) {
        this.material = material;
    }

    public String getColorName() {
        return colorName;
    }

    public void setColorName(String colorName) {
        this.colorName = colorName;
    }

    public String getColorHex() {
        return colorHex;
    }

    public void setColorHex(String colorHex) {
        this.colorHex = colorHex;
    }

    public String getLayerHeight() {
        return layerHeight;
    }

    public void setLayerHeight(String layerHeight) {
        this.layerHeight = layerHeight;
    }

    public String getSurfaceFinish() {
        return surfaceFinish;
    }

    public void setSurfaceFinish(String surfaceFinish) {
        this.surfaceFinish = surfaceFinish;
    }

    public String getTolerance() {
        return tolerance;
    }

    public void setTolerance(String tolerance) {
        this.tolerance = tolerance;
    }

    public Integer getInfillPercent() {
        return infillPercent;
    }

    public void setInfillPercent(Integer infillPercent) {
        this.infillPercent = infillPercent;
    }

    public String getCustomerNotes() {
        return customerNotes;
    }

    public void setCustomerNotes(String customerNotes) {
        this.customerNotes = customerNotes;
    }

    public String getRecipientName() {
        return recipientName;
    }

    public void setRecipientName(String recipientName) {
        this.recipientName = recipientName;
    }

    public String getRecipientPhone() {
        return recipientPhone;
    }

    public void setRecipientPhone(String recipientPhone) {
        this.recipientPhone = recipientPhone;
    }

    public String getShippingAddress() {
        return shippingAddress;
    }

    public void setShippingAddress(String shippingAddress) {
        this.shippingAddress = shippingAddress;
    }

    public Long getQuotePrice() {
        return quotePrice;
    }

    public void setQuotePrice(Long quotePrice) {
        this.quotePrice = quotePrice;
    }

    public String getQuoteNote() {
        return quoteNote;
    }

    public void setQuoteNote(String quoteNote) {
        this.quoteNote = quoteNote;
    }

    public String getQuoteStatus() {
        return quoteStatus;
    }

    public void setQuoteStatus(String quoteStatus) {
        this.quoteStatus = quoteStatus;
    }

    public LocalDateTime getQuotedAt() {
        return quotedAt;
    }

    public void setQuotedAt(LocalDateTime quotedAt) {
        this.quotedAt = quotedAt;
    }

    public Long getFinalPrice() {
        return finalPrice;
    }

    public void setFinalPrice(Long finalPrice) {
        this.finalPrice = finalPrice;
    }

    public String getOrderStatus() {
        return orderStatus;
    }

    public void setOrderStatus(String orderStatus) {
        this.orderStatus = orderStatus;
    }

    public String getPaymentMethod() {
        return paymentMethod;
    }

    public void setPaymentMethod(String paymentMethod) {
        this.paymentMethod = paymentMethod;
    }

    public String getPaymentStatus() {
        return paymentStatus;
    }

    public void setPaymentStatus(String paymentStatus) {
        this.paymentStatus = paymentStatus;
    }

    public LocalDateTime getPaidAt() {
        return paidAt;
    }

    public void setPaidAt(LocalDateTime paidAt) {
        this.paidAt = paidAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}
