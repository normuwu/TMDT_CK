package com.tmdt.model;

import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;

/** Một đánh giá công khai (sản phẩm hoặc nhà cung cấp) cho trang /KhachHang/danh-gia.jsp. */
public class ReviewFeedItem {

    public static final String TYPE_PRODUCT = "product";
    public static final String TYPE_SUPPLIER = "supplier";

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");

    private int reviewId;
    private String type;
    private int targetId;
    private String targetName;
    private String reviewerName;
    private int rating;
    private String comment;
    private LocalDateTime createdAt;

    public int getReviewId() { return reviewId; }
    public void setReviewId(int reviewId) { this.reviewId = reviewId; }

    public String getType() { return type; }
    public void setType(String type) { this.type = type; }

    public int getTargetId() { return targetId; }
    public void setTargetId(int targetId) { this.targetId = targetId; }

    public String getTargetName() { return targetName; }
    public void setTargetName(String targetName) { this.targetName = targetName; }

    public String getReviewerName() { return reviewerName; }
    public void setReviewerName(String reviewerName) { this.reviewerName = reviewerName; }

    public int getRating() { return rating; }
    public void setRating(int rating) { this.rating = rating; }

    public String getComment() { return comment; }
    public void setComment(String comment) { this.comment = comment; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    public String getCreatedDate() {
        return createdAt == null ? "" : createdAt.format(DATE);
    }

    public boolean isSupplier() {
        return TYPE_SUPPLIER.equals(type);
    }

    public String getTypeLabel() {
        return isSupplier() ? "Nhà cung cấp" : "Sản phẩm";
    }

    /** ★★★★☆ */
    public String getStars() {
        int r = Math.max(0, Math.min(5, rating));
        return "★".repeat(r) + "☆".repeat(5 - r);
    }

    public String getInitials() {
        if (reviewerName == null || reviewerName.isBlank()) return "U";
        String[] parts = reviewerName.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = Math.max(0, parts.length - 2); i < parts.length; i++) {
            sb.append(Character.toUpperCase(parts[i].charAt(0)));
        }
        return sb.toString();
    }
}
