package com.tmdt.model;

import java.util.List;

/**
 * Một gian hàng (nhà cung cấp/xưởng in) hiển thị cho khách hàng.
 * Dữ liệu đọc từ supplier_profiles + đếm sản phẩm ACTIVE trong products.
 * Plain bean (getters) để JSP EL đọc được trên Tomcat 10.1.
 */
public class SupplierShop {

    private int supplierId;
    private int shopId;
    private String shopName;
    private String description;
    private String address;
    private String logoUrl;
    private double avgRating;
    private int reviewCount;
    private long productCount;
    private List<String> materialNames;

    public int getSupplierId() { return supplierId; }
    public void setSupplierId(int supplierId) { this.supplierId = supplierId; }

    /** shops.shop_id tương ứng (0 nếu xưởng chưa mở shop). */
    public int getShopId() { return shopId; }
    public void setShopId(int shopId) { this.shopId = shopId; }

    public String getShopName() { return shopName; }
    public void setShopName(String shopName) { this.shopName = shopName; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getAddress() { return address; }
    public void setAddress(String address) { this.address = address; }

    public String getLogoUrl() { return logoUrl; }
    public void setLogoUrl(String logoUrl) { this.logoUrl = logoUrl; }

    public double getAvgRating() { return avgRating; }
    public void setAvgRating(double avgRating) { this.avgRating = avgRating; }

    public int getReviewCount() { return reviewCount; }
    public void setReviewCount(int reviewCount) { this.reviewCount = reviewCount; }

    public long getProductCount() { return productCount; }
    public void setProductCount(long productCount) { this.productCount = productCount; }

    public List<String> getMaterialNames() { return materialNames; }
    public void setMaterialNames(List<String> materialNames) { this.materialNames = materialNames; }

    /** Hai chữ cái đầu của tên xưởng, dùng khi chưa có logo. */
    public String getInitials() {
        if (shopName == null || shopName.isBlank()) return "PK";
        String[] parts = shopName.trim().split("\\s+");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < Math.min(2, parts.length); i++) {
            sb.append(Character.toUpperCase(parts[i].charAt(0)));
        }
        return sb.toString();
    }
}
