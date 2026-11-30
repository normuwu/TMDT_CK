package com.tmdt.util;

import com.tmdt.dao.InventoryDAO;

import java.util.List;

/**
 * Chuyển phiếu kho sang JSON cho cả API admin và API nhân viên kho, để hai
 * servlet không phải giữ hai bản mapping khác nhau.
 */
public final class InventoryRequestJson {

    private InventoryRequestJson() {
    }

    public static String one(InventoryDAO.MovementRequest r) {
        return new JsonUtil.Obj()
                .putNumber("id", r.id())
                .putString("code", r.code())
                .putString("type", r.type())
                .putNumber("itemId", r.itemId())
                .putString("itemCode", r.itemCode())
                .putString("itemName", r.itemName())
                .putString("unit", r.unit())
                .put("warehouseId", nullable(r.warehouseId()))
                .putString("warehouse", r.warehouseName())
                .putNumber("quantity", r.quantity())
                .put("unitCost", nullable(r.unitCost()))
                .putString("reason", r.reason())
                .putString("note", r.note())
                .putString("referenceCode", r.referenceCode())
                .putString("status", r.status())
                .putNumber("createdBy", r.createdBy())
                .putString("createdByName", r.createdByName())
                .put("reviewedBy", nullable(r.reviewedBy()))
                .putString("reviewedByName", r.reviewedByName())
                .putString("reviewedAt", r.reviewedAt())
                .putString("rejectReason", r.rejectReason())
                .put("resultingQty", nullable(r.resultingQty()))
                .putString("createdAt", r.createdAt())
                .putNumber("onHand", r.onHand())
                .putNumber("reserved", r.reserved())
                .putNumber("available", r.available())
                .putString("itemStatus", r.itemStatus())
                .end();
    }

    public static String list(List<InventoryDAO.MovementRequest> rows) {
        JsonUtil.Arr arr = new JsonUtil.Arr();
        for (InventoryDAO.MovementRequest row : rows) {
            arr.add(one(row));
        }
        return arr.end();
    }

    public static String stats(InventoryDAO.RequestStats s) {
        return new JsonUtil.Obj()
                .putNumber("pending", s.pending())
                .putNumber("pendingIn", s.pendingIn())
                .putNumber("pendingOut", s.pendingOut())
                .putNumber("approved", s.approved())
                .putNumber("rejected", s.rejected())
                .end();
    }

    private static String nullable(Number value) {
        return value == null ? "null" : value.toString();
    }
}
