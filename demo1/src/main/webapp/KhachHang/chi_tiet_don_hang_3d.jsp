<%-- Trang chi tiết đơn in 3D: dữ liệu thật của đơn được chọn (My3DOrdersServlet) --%>
<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isELIgnored="true" %>
<%@ page import="java.util.List" %>
<%@ page import="java.time.format.DateTimeFormatter" %>
<%@ page import="com.tmdt.model.CustomOrder" %>
<%@ page import="com.tmdt.dao.CustomOrderDAO" %>
<%!
    private static String h(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }

    private static String money(Long value) {
        if (value == null || value <= 0) return "—";
        return String.format("%,d", value).replace(',', '.') + "đ";
    }

    private static String statusLabel(String status) {
        if (status == null) return "Không xác định";
        switch (status) {
            case "PENDING_QUOTE": return "Chờ xưởng báo giá";
            case "QUOTED": return "Đã có báo giá";
            case "WAITING_PAYMENT": return "Chờ thanh toán";
            case "PAID": return "Đã thanh toán";
            case "PRODUCING": return "Đang in / gia công";
            case "SHIPPING": return "Đang giao hàng";
            case "COMPLETED": return "Hoàn thành";
            case "CANCELLED": return "Đã hủy";
            default: return status;
        }
    }
%>
<%
    CustomOrder order = (CustomOrder) request.getAttribute("order");
    if (order == null) {
        response.sendRedirect(request.getContextPath() + "/KhachHang/don-hang-3d");
        return;
    }
    @SuppressWarnings("unchecked")
    List<CustomOrderDAO.StatusEvent> history = (List<CustomOrderDAO.StatusEvent>) request.getAttribute("history");
    String ctx = request.getContextPath();
    String csrf = (String) session.getAttribute("csrfToken");
    DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    String createdText = order.getCreatedAt() != null ? dtf.format(order.getCreatedAt()) : "—";
    int step = order.getProgressStep();
    String[] stepLabels = {"Gửi yêu cầu", "Đã báo giá", "Xác nhận", "Thanh toán", "Sản xuất", "Hoàn thành"};
    boolean cancelled = order.isCancelled();
%>
<!DOCTYPE html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <title>Chi tiết đơn #<%= h(order.getOrderCode()) %> — PrintKraft</title>
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link href="https://fonts.googleapis.com/css2?family=Space+Grotesk:wght@400;500;600;700&family=IBM+Plex+Sans:wght@400;500;600&display=swap" rel="stylesheet">
    <link rel="stylesheet" href="<%= ctx %>/assets/css/site.css">
    <style>
        .page-wrap{max-width:1140px;margin:0 auto;padding:24px 28px 64px;min-height:60vh;}
        .breadcrumb{font-size:13px;color:var(--ink-soft);margin-bottom:14px;}
        .breadcrumb a{color:var(--violet);}
        .detail-head{display:flex;justify-content:space-between;gap:16px;flex-wrap:wrap;align-items:flex-start;margin-bottom:16px;}
        .detail-head h1{font-size:30px;margin:0;font-family:'Space Grotesk';}
        .detail-head .sub{font-size:13.5px;color:var(--ink-soft);margin-top:6px;}
        .status-badge{font-size:12px;font-weight:700;padding:7px 14px;border-radius:999px;white-space:nowrap;}
        .st-pending{background:#FFF4E0;color:#9A6200;}
        .st-quote{background:#FFF6D6;color:#8A6D00;}
        .st-producing{background:#EDE9FF;color:#5A46D6;}
        .st-shipping{background:#E1F0FF;color:#0C63B8;}
        .st-delivered{background:#E1FBF3;color:#0A7A5E;}
        .st-cancelled{background:#FFE9E9;color:#C0392B;}
        .alerts{margin-bottom:14px;}
        .alert{padding:11px 16px;border-radius:10px;font-size:13.5px;margin-bottom:8px;}
        .alert.ok{background:#E9F9F2;color:#0B6B4F;border:1px solid #B7EBD9;}
        .alert.err{background:#FFF0F0;color:#B02A2A;border:1px solid #FFC9C9;}
        .steps{display:grid;grid-template-columns:repeat(6,1fr);gap:6px;margin:18px 0 22px;}
        .step{background:var(--surface);border:1px solid var(--line);border-radius:10px;padding:10px 8px;text-align:center;font-size:11.5px;color:var(--ink-soft);}
        .step .dot{width:22px;height:22px;border-radius:50%;background:#EDEBF5;color:#8A8AA3;display:flex;align-items:center;justify-content:center;margin:0 auto 6px;font-weight:700;font-size:11px;}
        .step.done{border-color:#C9C1FF;color:var(--violet);}
        .step.done .dot{background:var(--violet);color:#fff;}
        .step.current{border-color:var(--violet);box-shadow:0 0 0 3px rgba(108,92,231,.12);}
        .cancelled-note{background:#FFF0F0;border:1px solid #FFC9C9;color:#B02A2A;padding:12px 16px;border-radius:10px;font-size:13.5px;margin-bottom:18px;}
        .cols{display:grid;grid-template-columns:1fr 340px;gap:18px;align-items:start;}
        .panel{background:var(--surface);border:1px solid var(--line);border-radius:var(--r-md);padding:18px 20px;margin-bottom:16px;}
        .panel h2{font-size:16px;margin:0 0 14px;font-family:'Space Grotesk';}
        .grid2{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:10px 22px;font-size:13.5px;}
        .grid2 .lbl{color:var(--ink-soft);font-size:11.5px;text-transform:uppercase;letter-spacing:.04em;font-weight:700;}
        .grid2 .val{font-weight:600;margin-top:2px;word-break:break-word;}
        .file-box{display:flex;gap:14px;align-items:center;flex-wrap:wrap;background:#F8F7FF;border:1px dashed #C9C1FF;border-radius:12px;padding:14px;}
        .file-ic{width:46px;height:46px;border-radius:12px;background:var(--violet);color:#fff;display:flex;align-items:center;justify-content:center;font-size:20px;}
        .file-info{flex:1;min-width:180px;}
        .file-info strong{display:block;word-break:break-word;}
        .file-info span{font-size:12px;color:var(--ink-soft);}
        .hint{font-size:12px;color:var(--ink-soft);margin-top:8px;line-height:1.5;}
        .quote-box{background:#FFFDF5;border:1px solid #FFE0A3;border-radius:12px;padding:14px 16px;margin-bottom:12px;}
        .quote-box .amount{font-family:'Space Grotesk';font-size:26px;font-weight:700;color:#8A5A00;}
        .form-row{display:grid;grid-template-columns:1fr 1fr;gap:10px;margin-bottom:10px;}
        .form-row.full{grid-template-columns:1fr;}
        .form-row label{display:block;font-size:12px;font-weight:700;color:var(--ink-soft);margin-bottom:4px;}
        .form-row input,.form-row select,.form-row textarea{width:100%;padding:10px 12px;border:1.5px solid var(--line-strong);border-radius:9px;background:#fff;font-size:13.5px;}
        .form-row textarea{min-height:64px;resize:vertical;}
        .actions{display:flex;gap:8px;flex-wrap:wrap;margin-top:10px;}
        .btn-sm{padding:9px 14px;font-size:13px;border-radius:9px;}
        .danger-text{color:#C0392B;border-color:#FFC9C9;}
        .timeline{list-style:none;padding:0;margin:0;}
        .timeline li{padding:10px 0 10px 18px;border-left:2px solid var(--line);position:relative;font-size:13px;}
        .timeline li:before{content:"";position:absolute;left:-6px;top:16px;width:10px;height:10px;border-radius:50%;background:var(--violet);}
        .timeline .tl-time{font-size:11.5px;color:var(--ink-soft);}
        .timeline .tl-note{color:var(--ink-soft);font-size:12.5px;margin-top:2px;}
        .side-note{font-size:12.5px;color:var(--ink-soft);line-height:1.6;}
        .empty-mini{font-size:13px;color:var(--ink-soft);}
        @media(max-width:900px){.cols{grid-template-columns:1fr;}.steps{grid-template-columns:repeat(3,1fr);}.form-row{grid-template-columns:1fr;}.grid2{grid-template-columns:1fr;}}
    </style>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="active" value="donhang"/>
</jsp:include>

<main>
<div class="page-wrap">
    <div class="breadcrumb">
        <a href="<%= ctx %>/KhachHang/don-hang-3d">← Danh sách đơn in 3D</a>
    </div>

    <div class="detail-head">
        <div>
            <h1>Đơn #<%= h(order.getOrderCode()) %></h1>
            <div class="sub">
                Đặt lúc <%= h(createdText) %>
                <% if (order.getShopName() != null) { %> · Xưởng phụ trách: <b><%= h(order.getShopName()) %></b><% } %>
                <% if (order.getQuotedAt() != null) { %> · Báo giá lúc <%= h(order.getQuotedAtText()) %><% } %>
            </div>
        </div>
        <span class="status-badge <%= h(order.getStatusBadgeClass()) %>"><%= h(order.getStatusLabel()) %></span>
    </div>

    <% if (request.getAttribute("success") != null || request.getAttribute("error") != null) { %>
    <div class="alerts">
        <% if (request.getAttribute("success") != null) { %>
        <div class="alert ok"><%= h(String.valueOf(request.getAttribute("success"))) %></div>
        <% } %>
        <% if (request.getAttribute("error") != null) { %>
        <div class="alert err"><%= h(String.valueOf(request.getAttribute("error"))) %></div>
        <% } %>
    </div>
    <% } %>

    <% if (cancelled) { %>
    <div class="cancelled-note">
        Đơn hàng đã dừng ở trạng thái <b><%= h(order.getStatusLabel()) %></b>.
        <% if ("REJECTED".equals(order.getQuoteStatus())) { %>Báo giá đã bị từ chối. <% } %>
        Nếu cần hỗ trợ, vui lòng liên hệ bộ phận chăm sóc khách hàng.
    </div>
    <% } else { %>
    <div class="steps" aria-label="Tiến độ đơn hàng">
        <% for (int i = 1; i <= 6; i++) {
            String cls = step > i ? "done" : (step == i ? "done current" : "");
        %>
        <div class="step <%= cls %>">
            <div class="dot"><%= step > i ? "✓" : i %></div>
            <%= stepLabels[i - 1] %>
        </div>
        <% } %>
    </div>
    <% } %>

    <div class="cols">
        <div>
            <div class="panel">
                <h2>File mô hình 3D</h2>
                <div class="file-box">
                    <div class="file-ic">◫</div>
                    <div class="file-info">
                        <strong><%= h(order.getFileName()) %></strong>
                        <span><%= h(order.getFileExt() == null ? "" : order.getFileExt().toUpperCase()) %>
                            · <%= h(order.getFileSizeText()) %>
                            · <%= h(order.getDimensionsText()) %></span>
                    </div>
                    <div style="display:flex;gap:8px;flex-wrap:wrap;">
                        <a class="btn-primary btn-sm" href="<%= ctx %>/download-3d-model?id=<%= order.getOrderId() %>">⬇ Tải file</a>
                        <a class="btn-secondary btn-sm" href="<%= ctx %>/download-3d-model?id=<%= order.getOrderId() %>&amp;inline=true" target="_blank" rel="noopener">Mở trong tab mới</a>
                    </div>
                </div>
                <p class="hint">
                    Đây là file gốc bạn đã tải lên, được lưu trên máy chủ PrintKraft và chỉ chủ đơn / xưởng phụ trách / quản trị viên mới tải được.
                    Trình duyệt không có sẵn trình xem STL/OBJ nên nếu tab mới không hiển thị mô hình, hãy tải file và mở bằng phần mềm 3D.
                </p>
            </div>

            <div class="panel">
                <h2>Thông số in</h2>
                <div class="grid2">
                    <div><div class="lbl">Công nghệ in</div><div class="val"><%= h(order.getTechnology()) %></div></div>
                    <div><div class="lbl">Vật liệu</div><div class="val"><%= h(order.getMaterial()) %></div></div>
                    <div><div class="lbl">Màu sắc</div><div class="val">
                        <% if (order.getColorHex() != null && !order.getColorHex().isBlank()) { %>
                        <span style="display:inline-block;width:12px;height:12px;border-radius:3px;border:1px solid #ccc;background:<%= h(order.getColorHex()) %>;vertical-align:-1px;"></span>
                        <% } %>
                        <%= h(order.getColorName() == null ? "—" : order.getColorName()) %></div></div>
                    <div><div class="lbl">Số lượng</div><div class="val"><%= order.getQuantity() %></div></div>
                    <div><div class="lbl">Kích thước (mm)</div><div class="val"><%= h(order.getDimensionsText()) %></div></div>
                    <div><div class="lbl">Tỷ lệ</div><div class="val"><%= order.getScalePercent() %>%</div></div>
                    <div><div class="lbl">Độ dày lớp in</div><div class="val"><%= h(order.getLayerHeight() == null ? "—" : order.getLayerHeight()) %></div></div>
                    <div><div class="lbl">Mật độ infill</div><div class="val"><%= order.getInfillPercent() == null ? "—" : order.getInfillPercent() + "%" %></div></div>
                    <div><div class="lbl">Xử lý bề mặt</div><div class="val"><%= h(order.getSurfaceFinish() == null ? "—" : order.getSurfaceFinish()) %></div></div>
                    <div><div class="lbl">Dung sai</div><div class="val"><%= h(order.getTolerance() == null ? "—" : order.getTolerance()) %></div></div>
                    <% if (order.getVolumeCm3() != null) { %>
                    <div><div class="lbl">Thể tích</div><div class="val"><%= String.format("%.2f cm³", order.getVolumeCm3()) %></div></div>
                    <% } %>
                </div>
                <% if (order.getCustomerNotes() != null && !order.getCustomerNotes().isBlank()) { %>
                <div style="margin-top:12px;"><div class="lbl" style="font-size:11.5px;font-weight:700;color:var(--ink-soft);">Yêu cầu đặc biệt</div>
                    <div style="font-size:13.5px;margin-top:3px;"><%= h(order.getCustomerNotes()) %></div></div>
                <% } %>
            </div>

            <div class="panel">
                <h2>Thông tin giao hàng</h2>
                <div class="grid2">
                    <div><div class="lbl">Người nhận</div><div class="val"><%= h(order.getRecipientName() == null ? "—" : order.getRecipientName()) %></div></div>
                    <div><div class="lbl">Số điện thoại</div><div class="val"><%= h(order.getRecipientPhone() == null ? "—" : order.getRecipientPhone()) %></div></div>
                    <div style="grid-column:1/-1;"><div class="lbl">Địa chỉ</div><div class="val"><%= h(order.getShippingAddress() == null ? "—" : order.getShippingAddress()) %></div></div>
                </div>
            </div>

            <div class="panel">
                <h2>Lịch sử trạng thái</h2>
                <% if (history == null || history.isEmpty()) { %>
                <div class="empty-mini">Chưa có bản ghi lịch sử cho đơn này.</div>
                <% } else { %>
                <ul class="timeline">
                    <% for (CustomOrderDAO.StatusEvent ev : history) { %>
                    <li>
                        <div><b><%= h(statusLabel(ev.toStatus())) %></b></div>
                        <div class="tl-time"><%= h(ev.createdAt()) %><% if (ev.actorName() != null) { %> · <%= h(ev.actorName()) %><% } %></div>
                        <% if (ev.note() != null && !ev.note().isBlank()) { %>
                        <div class="tl-note"><%= h(ev.note()) %></div>
                        <% } %>
                    </li>
                    <% } %>
                </ul>
                <% } %>
            </div>
        </div>

        <div>
            <div class="panel">
                <h2>Báo giá &amp; thanh toán</h2>
                <div class="quote-box">
                    <div class="lbl" style="font-size:11.5px;font-weight:700;color:var(--ink-soft);text-transform:uppercase;">Giá xưởng báo</div>
                    <div class="amount"><%= order.getQuotePrice() == null || order.getQuotePrice() <= 0 ? "Chờ báo giá" : money(order.getQuotePrice()) %></div>
                    <% if (order.getQuoteNote() != null && !order.getQuoteNote().isBlank()) { %>
                    <div style="font-size:12.5px;color:#8A6D00;margin-top:6px;"><%= h(order.getQuoteNote()) %></div>
                    <% } %>
                </div>
                <div class="grid2" style="grid-template-columns:1fr;">
                    <div><div class="lbl">Giá chốt</div><div class="val"><%= order.getFinalPrice() == null || order.getFinalPrice() <= 0 ? "—" : money(order.getFinalPrice()) %></div></div>
                    <div><div class="lbl">Phương thức thanh toán</div><div class="val"><%= h(order.getPaymentMethodText()) %></div></div>
                    <div><div class="lbl">Trạng thái thanh toán</div><div class="val"><%= h(order.getPaymentStatusText()) %></div></div>
                    <div><div class="lbl">Thời điểm thanh toán</div><div class="val"><%= h(order.getPaidAtText()) %></div></div>
                </div>

                <% if (order.isQuoteActionable()) { %>
                <hr style="border:none;border-top:1px solid var(--line);margin:14px 0;">
                <h2 style="font-size:14px;">Xác nhận báo giá</h2>
                <form method="post" action="<%= ctx %>/KhachHang/thanh-toan-don-3d">
                    <input type="hidden" name="csrfToken" value="<%= h(csrf) %>">
                    <input type="hidden" name="orderId" value="<%= order.getOrderId() %>">
                    <div class="form-row full">
                        <div><label>Người nhận</label>
                            <input name="recipientName" required maxlength="100" value="<%= h(order.getRecipientName()) %>"></div>
                    </div>
                    <div class="form-row">
                        <div><label>Số điện thoại</label>
                            <input name="recipientPhone" required maxlength="20" value="<%= h(order.getRecipientPhone()) %>"></div>
                        <div><label>Thanh toán</label>
                            <select name="paymentMethod">
                                <option value="COD">COD — khi nhận hàng</option>
                                <option value="VNPAY">VNPay trực tuyến</option>
                            </select></div>
                    </div>
                    <div class="form-row full">
                        <div><label>Địa chỉ giao hàng</label>
                            <textarea name="shippingAddress" required maxlength="300"><%= h(order.getShippingAddress()) %></textarea></div>
                    </div>
                    <div class="actions">
                        <button type="submit" class="btn-primary btn-sm">Xác nhận &amp; đặt in</button>
                    </div>
                </form>

                <form method="post" action="<%= ctx %>/KhachHang/don-hang-3d"
                      onsubmit="return confirm('Từ chối báo giá sẽ đóng đơn hàng. Bạn chắc chắn?');">
                    <input type="hidden" name="csrfToken" value="<%= h(csrf) %>">
                    <input type="hidden" name="action" value="reject-quote">
                    <input type="hidden" name="orderId" value="<%= order.getOrderId() %>">
                    <div class="form-row full" style="margin-top:12px;">
                        <div><label>Lý do từ chối (không bắt buộc)</label>
                            <input name="reason" maxlength="200" placeholder="VD: giá cao hơn dự kiến"></div>
                    </div>
                    <div class="actions">
                        <button type="submit" class="btn-secondary btn-sm danger-text">Từ chối báo giá</button>
                    </div>
                </form>

                <% } else if ("WAITING_PAYMENT".equals(order.getOrderStatus())) { %>
                <hr style="border:none;border-top:1px solid var(--line);margin:14px 0;">
                <p class="side-note">Bạn đã xác nhận báo giá nhưng chưa thanh toán VNPay.</p>
                <form method="post" action="<%= ctx %>/KhachHang/thanh-toan-don-3d">
                    <input type="hidden" name="csrfToken" value="<%= h(csrf) %>">
                    <input type="hidden" name="orderId" value="<%= order.getOrderId() %>">
                    <input type="hidden" name="paymentMethod" value="VNPAY">
                    <input type="hidden" name="recipientName" value="<%= h(order.getRecipientName()) %>">
                    <input type="hidden" name="recipientPhone" value="<%= h(order.getRecipientPhone()) %>">
                    <input type="hidden" name="shippingAddress" value="<%= h(order.getShippingAddress()) %>">
                    <div class="actions">
                        <button type="submit" class="btn-primary btn-sm">Thanh toán lại qua VNPay</button>
                    </div>
                </form>
                <% } else if (!cancelled) { %>
                <p class="side-note" style="margin-top:10px;">
                    <%= "PENDING_QUOTE".equals(order.getOrderStatus())
                            ? "Xưởng đang xem xét mô hình và sẽ gửi báo giá. Bạn sẽ nhận thông báo khi có báo giá."
                            : "Đơn hàng đã được xác nhận. Theo dõi tiến độ tại đây hoặc trong mục Thông báo." %>
                </p>
                <% } %>
            </div>

            <div class="panel">
                <h2>Thao tác khác</h2>
                <div class="actions">
                    <a class="btn-secondary btn-sm" href="<%= ctx %>/KhachHang/thong-bao">🔔 Thông báo</a>
                    <a class="btn-secondary btn-sm" href="<%= ctx %>/KhachHang/don-hang-3d">Danh sách đơn</a>
                </div>
                <% if (order.isCancellable()) { %>
                <form method="post" action="<%= ctx %>/KhachHang/don-hang-3d" style="margin-top:10px;"
                      onsubmit="return confirm('Hủy đơn này? Thao tác không thể hoàn tác.');">
                    <input type="hidden" name="csrfToken" value="<%= h(csrf) %>">
                    <input type="hidden" name="action" value="cancel">
                    <input type="hidden" name="orderId" value="<%= order.getOrderId() %>">
                    <div class="form-row full">
                        <div><label>Lý do hủy</label><input name="reason" maxlength="200" placeholder="Không bắt buộc"></div>
                    </div>
                    <div class="actions"><button type="submit" class="btn-secondary btn-sm danger-text">Hủy đơn</button></div>
                </form>
                <% } %>
            </div>
        </div>
    </div>
</div>
</main>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
<script src="<%= ctx %>/assets/js/site.js"></script>
</body>
</html>
