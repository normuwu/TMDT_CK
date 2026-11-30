<%-- Trang danh sách đơn in 3D: dữ liệu thật từ custom_orders (My3DOrdersServlet) --%>
<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isELIgnored="true" %>
<%@ page import="java.util.List" %>
<%@ page import="java.time.format.DateTimeFormatter" %>
<%@ page import="com.tmdt.model.CustomOrder" %>
<%@ page import="com.tmdt.model.CustomOrderNotification" %>
<%!
    private static String h(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\"", "&quot;").replace("'", "&#39;");
    }
%>
<%
    @SuppressWarnings("unchecked")
    List<CustomOrder> orders = (List<CustomOrder>) request.getAttribute("orders");
    if (orders == null) {
        response.sendRedirect(request.getContextPath() + "/KhachHang/don-hang-3d");
        return;
    }
    @SuppressWarnings("unchecked")
    List<CustomOrderNotification> notifications = (List<CustomOrderNotification>) request.getAttribute("notifications");
    String ctx = request.getContextPath();
    String csrf = (String) session.getAttribute("csrfToken");
    Integer unreadAttr = (Integer) request.getAttribute("unreadCount");
    int unread = unreadAttr == null ? 0 : unreadAttr;
    Integer quotedAttr = (Integer) request.getAttribute("quotedCount");
    int quotedCount = quotedAttr == null ? 0 : quotedAttr;

    int countPending = 0, countQuoted = 0, countActive = 0, countDone = 0;
    for (CustomOrder o : orders) {
        String st = o.getOrderStatus() == null ? "" : o.getOrderStatus();
        if ("PENDING_QUOTE".equals(st)) {
            countPending++;
        } else if ("QUOTED".equals(st) || "WAITING_PAYMENT".equals(st)) {
            countQuoted++;
        } else if ("PAID".equals(st) || "PRODUCING".equals(st) || "SHIPPING".equals(st)) {
            countActive++;
        } else if ("COMPLETED".equals(st)) {
            countDone++;
        }
    }
    DateTimeFormatter dtf = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
%>
<!DOCTYPE html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <title>Đơn in 3D của tôi — PrintKraft</title>
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link href="https://fonts.googleapis.com/css2?family=Space+Grotesk:wght@400;500;600;700&family=IBM+Plex+Sans:wght@400;500;600&display=swap" rel="stylesheet">
    <link rel="stylesheet" href="<%= ctx %>/assets/css/site.css">
    <style>
        .page-wrap{max-width:1180px;margin:0 auto;padding:26px 28px 64px;min-height:60vh;}
        .orders-head{display:flex;justify-content:space-between;align-items:flex-start;gap:18px;flex-wrap:wrap;margin-bottom:18px;}
        .orders-head h1{font-size:32px;margin:0;}
        .orders-head .sub{color:var(--ink-soft);font-size:14px;margin-top:6px;}
        .summary-grid{display:grid;grid-template-columns:repeat(4,1fr);gap:12px;margin:18px 0;}
        .sum-card{background:var(--surface);border:1px solid var(--line);border-radius:var(--r-md);padding:14px 16px;border-left:4px solid var(--violet);}
        .sum-card.warn{border-left-color:var(--amber);}
        .sum-card.done{border-left-color:var(--teal);}
        .sum-card .sc-label{font-size:11.5px;font-weight:700;color:var(--ink-soft);text-transform:uppercase;letter-spacing:.05em;}
        .sum-card .sc-value{font-family:'Space Grotesk';font-size:26px;font-weight:700;margin-top:4px;}
        .priority-banner{display:flex;gap:12px;align-items:center;flex-wrap:wrap;background:#FFF8E6;border:1px solid #FFE0A3;border-radius:var(--r-md);padding:14px 18px;margin-bottom:16px;}
        .priority-banner strong{font-family:'Space Grotesk';color:#8A5A00;}
        .priority-banner a{margin-left:auto;}
        .toolbar{display:flex;gap:10px;flex-wrap:wrap;align-items:center;margin:14px 0;}
        .toolbar input{flex:1 1 260px;padding:11px 16px;border:1.5px solid var(--line-strong);border-radius:999px;background:var(--surface);outline:none;}
        .toolbar input:focus{border-color:var(--violet);}
        .tabs{display:flex;gap:8px;flex-wrap:wrap;margin-bottom:14px;}
        .tab{background:var(--surface);border:1.5px solid var(--line-strong);border-radius:999px;padding:8px 15px;font-size:13px;font-weight:600;}
        .tab.active{background:var(--violet);border-color:var(--violet);color:#fff;}
        .order-list{display:flex;flex-direction:column;gap:14px;}
        .order-card{background:var(--surface);border:1px solid var(--line);border-radius:var(--r-md);padding:18px 20px;box-shadow:var(--shadow-xs);}
        .order-card.highlight{border-color:#FFD79A;background:linear-gradient(180deg,#FFFDF7,#fff 50%);}
        .oc-head{display:flex;justify-content:space-between;gap:12px;flex-wrap:wrap;align-items:flex-start;margin-bottom:10px;}
        .oc-id{font-family:'Space Grotesk';font-size:16px;font-weight:700;}
        .oc-date{font-size:12.5px;color:var(--ink-soft);margin-top:3px;}
        .status-badge{font-size:11.5px;font-weight:700;padding:6px 12px;border-radius:999px;white-space:nowrap;display:inline-flex;gap:6px;align-items:center;}
        .st-pending{background:#FFF4E0;color:#9A6200;}
        .st-quote{background:#FFF6D6;color:#8A6D00;}
        .st-producing{background:#EDE9FF;color:#5A46D6;}
        .st-shipping{background:#E1F0FF;color:#0C63B8;}
        .st-delivered{background:#E1FBF3;color:#0A7A5E;}
        .st-cancelled{background:#FFE9E9;color:#C0392B;}
        .oc-body{display:grid;grid-template-columns:1fr 220px;gap:18px;align-items:start;}
        .oc-meta{display:grid;grid-template-columns:repeat(2,minmax(0,1fr));gap:8px 18px;font-size:13px;color:var(--ink-soft);}
        .oc-meta b{color:var(--ink);font-weight:600;}
        .oc-file{font-weight:600;color:var(--ink);word-break:break-word;margin-bottom:8px;font-size:15px;}
        .oc-right{text-align:right;display:flex;flex-direction:column;gap:8px;align-items:flex-end;}
        .oc-price span{display:block;font-size:11px;font-weight:700;text-transform:uppercase;letter-spacing:.05em;color:var(--ink-soft);}
        .oc-price b{display:block;font-family:'Space Grotesk';font-size:20px;margin-top:2px;}
        .oc-price b.muted{font-size:13.5px;font-family:'IBM Plex Sans';font-weight:500;color:var(--ink-soft);}
        .order-progress{display:flex;gap:4px;margin-top:12px;}
        .order-progress .bar{flex:1;height:5px;border-radius:999px;background:#EDEBF5;}
        .order-progress .bar.on{background:var(--violet);}
        .oc-actions{display:flex;gap:8px;flex-wrap:wrap;margin-top:12px;}
        .btn-sm{padding:9px 14px;font-size:13px;border-radius:9px;}
        .empty-state{background:var(--surface);border:1px dashed var(--line-strong);border-radius:var(--r-md);padding:44px 20px;text-align:center;color:var(--ink-soft);}
        .empty-state h3{color:var(--ink);margin:8px 0 6px;}
        .alerts{margin-bottom:14px;}
        .alert{padding:11px 16px;border-radius:10px;font-size:13.5px;margin-bottom:8px;}
        .alert.ok{background:#E9F9F2;color:#0B6B4F;border:1px solid #B7EBD9;}
        .alert.err{background:#FFF0F0;color:#B02A2A;border:1px solid #FFC9C9;}
        .notif-link{position:relative;display:inline-flex;align-items:center;gap:8px;font-weight:600;}
        .notif-count{background:#E03131;color:#fff;border-radius:999px;font-size:11px;padding:1px 7px;}
        @media(max-width:820px){
            .summary-grid{grid-template-columns:repeat(2,1fr);}
            .oc-body{grid-template-columns:1fr;}
            .oc-right{text-align:left;align-items:flex-start;}
        }
    </style>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="active" value="donhang"/>
</jsp:include>

<main>
<div class="page-wrap">
    <div class="orders-head">
        <div>
            <h1>Đơn in 3D của tôi</h1>
            <p class="sub">Dữ liệu lấy trực tiếp từ hệ thống · <b><%= orders.size() %></b> đơn hàng</p>
        </div>
        <div style="display:flex;gap:10px;align-items:center;flex-wrap:wrap;">
            <a class="notif-link" href="<%= ctx %>/KhachHang/thong-bao">🔔 Thông báo
                <% if (unread > 0) { %><span class="notif-count"><%= unread %></span><% } %>
            </a>
            <a class="btn-primary btn-sm" href="<%= ctx %>/KhachHang/dat_in_3d.jsp">+ Đặt đơn in mới</a>
        </div>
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

    <% if (quotedCount > 0) { %>
    <div class="priority-banner">
        <span style="font-size:20px;">🔔</span>
        <div>
            <strong>Bạn có <%= quotedCount %> báo giá đang chờ xác nhận</strong>
            <div style="font-size:13px;color:#9A6200;">Xác nhận báo giá để xưởng bắt đầu sản xuất đơn của bạn.</div>
        </div>
        <a class="btn-primary btn-sm" href="#danh-sach" onclick="document.querySelector('.tab[data-status=QUOTED]').click();return false;">Xem báo giá</a>
    </div>
    <% } %>

    <div class="summary-grid">
        <div class="sum-card"><div class="sc-label">Tổng đơn</div><div class="sc-value"><%= orders.size() %></div></div>
        <div class="sum-card warn"><div class="sc-label">Chờ báo giá</div><div class="sc-value"><%= countPending %></div></div>
        <div class="sum-card warn"><div class="sc-label">Cần xác nhận / thanh toán</div><div class="sc-value"><%= countQuoted %></div></div>
        <div class="sum-card done"><div class="sc-label">Đang sản xuất / hoàn thành</div><div class="sc-value"><%= countActive + countDone %></div></div>
    </div>

    <% if (orders.isEmpty()) { %>
    <div class="empty-state">
        <div style="font-size:34px;">📦</div>
        <h3>Bạn chưa có đơn in 3D nào</h3>
        <p>Tải file mô hình (.stl/.obj) để nhận báo giá từ xưởng in.</p>
        <a class="btn-primary btn-sm" href="<%= ctx %>/KhachHang/dat_in_3d.jsp">Đặt in 3D ngay</a>
    </div>
    <% } else { %>
    <div class="toolbar">
        <input type="search" id="orderSearch" placeholder="🔍 Tìm theo mã đơn hoặc tên file..." aria-label="Tìm đơn hàng">
        <select id="orderSort" style="padding:11px 14px;border:1.5px solid var(--line-strong);border-radius:10px;background:var(--surface);">
            <option value="newest">Mới nhất</option>
            <option value="oldest">Cũ nhất</option>
            <option value="priceDesc">Giá cao → thấp</option>
            <option value="priceAsc">Giá thấp → cao</option>
        </select>
    </div>
    <div class="tabs" id="statusTabs">
        <button type="button" class="tab active" data-status="ALL">Tất cả (<%= orders.size() %>)</button>
        <button type="button" class="tab" data-status="PENDING_QUOTE">Chờ báo giá (<%= countPending %>)</button>
        <button type="button" class="tab" data-status="QUOTED">Có báo giá (<%= countQuoted %>)</button>
        <button type="button" class="tab" data-status="ACTIVE">Đang xử lý (<%= countActive %>)</button>
        <button type="button" class="tab" data-status="COMPLETED">Hoàn thành (<%= countDone %>)</button>
    </div>

    <div class="order-list" id="orderList" data-page>
        <%
            for (CustomOrder o : orders) {
                String status = o.getOrderStatus() == null ? "" : o.getOrderStatus();
                boolean highlight = "QUOTED".equals(status) || "WAITING_PAYMENT".equals(status);
                String bucket = "CANCELLED";
                if ("PENDING_QUOTE".equals(status)) {
                    bucket = "PENDING_QUOTE";
                } else if ("QUOTED".equals(status) || "WAITING_PAYMENT".equals(status)) {
                    bucket = "QUOTED";
                } else if ("PAID".equals(status) || "PRODUCING".equals(status)
                        || "SHIPPING".equals(status)) {
                    bucket = "ACTIVE";
                } else if ("COMPLETED".equals(status)) {
                    bucket = "COMPLETED";
                }
                long price = o.getFinalPrice() != null && o.getFinalPrice() > 0 ? o.getFinalPrice()
                        : (o.getQuotePrice() != null ? o.getQuotePrice() : 0);
                String createdText = o.getCreatedAt() != null ? dtf.format(o.getCreatedAt()) : "";
        %>
        <article class="order-card <%= highlight ? "highlight" : "" %>"
                 data-code="<%= h((o.getOrderCode() == null ? "" : o.getOrderCode()) + " " + (o.getFileName() == null ? "" : o.getFileName())) %>"
                 data-status="<%= bucket %>"
                 data-price="<%= price %>"
                 data-created="<%= o.getCreatedAt() == null ? "" : o.getCreatedAt().toString() %>">
            <div class="oc-head">
                <div>
                    <div class="oc-id">#<%= h(o.getOrderCode()) %></div>
                    <div class="oc-date">Đặt lúc <%= h(createdText) %><% if (o.getShopName() != null) { %> · Xưởng: <%= h(o.getShopName()) %><% } %></div>
                </div>
                <span class="status-badge <%= h(o.getStatusBadgeClass()) %>"><%= h(o.getStatusLabel()) %></span>
            </div>

            <div class="oc-body">
                <div>
                    <div class="oc-file">📄 <%= h(o.getFileName()) %></div>
                    <div class="oc-meta">
                        <div>Công nghệ: <b><%= h(o.getTechnology()) %></b></div>
                        <div>Vật liệu: <b><%= h(o.getMaterial()) %></b></div>
                        <div>Kích thước: <b><%= h(o.getDimensionsText()) %></b></div>
                        <div>Số lượng: <b><%= o.getQuantity() %></b></div>
                        <div>Màu sắc: <b><%= h(o.getColorName() == null ? "—" : o.getColorName()) %></b></div>
                        <div>Dung lượng: <b><%= h(o.getFileSizeText()) %></b></div>
                    </div>
                    <div class="order-progress" aria-label="Tiến độ đơn hàng">
                        <% for (int i = 1; i <= 6; i++) { %>
                        <span class="bar <%= o.getProgressStep() >= i ? "on" : "" %>"></span>
                        <% } %>
                    </div>
                </div>
                <div class="oc-right">
                    <div class="oc-price">
                        <span><%= "QUOTED".equals(status) || "WAITING_PAYMENT".equals(status) ? "Báo giá cần xác nhận" : "Giá đơn hàng" %></span>
                        <% if (price > 0) { %>
                        <b><%= String.format("%,d", price).replace(',', '.') %>đ</b>
                        <% } else { %>
                        <b class="muted">Chờ xưởng báo giá</b>
                        <% } %>
                    </div>
                    <div class="oc-actions">
                        <a class="btn-primary btn-sm" href="<%= ctx %>/KhachHang/chi-tiet-don-hang-3d?id=<%= o.getOrderId() %>">Xem chi tiết</a>
                        <a class="btn-secondary btn-sm" href="<%= ctx %>/download-3d-model?id=<%= o.getOrderId() %>">Tải file 3D</a>
                    </div>
                </div>
            </div>

            <% if (o.isCancellable()) { %>
            <form method="post" action="<%= ctx %>/KhachHang/don-hang-3d" style="margin-top:10px;"
                  onsubmit="return confirm('Hủy đơn <%= h(o.getOrderCode()) %>? Thao tác này không thể hoàn tác.');">
                <input type="hidden" name="csrfToken" value="<%= h(csrf) %>">
                <input type="hidden" name="action" value="cancel">
                <input type="hidden" name="orderId" value="<%= o.getOrderId() %>">
                <button type="submit" class="btn-secondary btn-sm" style="color:#C0392B;border-color:#FFC9C9;">Hủy đơn</button>
            </form>
            <% } %>
        </article>
        <% } %>
    </div>

    <div class="empty-state" id="noResult" hidden style="margin-top:14px;">
        <div style="font-size:28px;">🔍</div>
        <h3>Không tìm thấy đơn phù hợp</h3>
        <p>Thử từ khóa khác hoặc bỏ bộ lọc trạng thái.</p>
    </div>
    <% } %>
</div>
</main>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
<script src="<%= ctx %>/assets/js/site.js"></script>
<script>
(function () {
    var list = document.getElementById('orderList');
    if (!list) return;
    var cards = Array.prototype.slice.call(list.querySelectorAll('.order-card'));
    var search = document.getElementById('orderSearch');
    var sort = document.getElementById('orderSort');
    var noResult = document.getElementById('noResult');
    var activeStatus = 'ALL';

    function normalize(v) {
        return String(v || '').toLocaleLowerCase('vi').normalize('NFD')
            .replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd');
    }

    function apply() {
        var q = normalize(search ? search.value : '');
        var visible = 0;
        cards.forEach(function (card) {
            var matchesText = !q || normalize(card.dataset.code).indexOf(q) >= 0;
            var matchesStatus = activeStatus === 'ALL'
                || card.dataset.status === activeStatus
                || (activeStatus === 'QUOTED' && card.dataset.status === 'QUOTED')
                || (activeStatus === 'CANCELLED' && card.dataset.status === 'CANCELLED');
            // Tab "Có báo giá" gộp cả đơn đang chờ thanh toán.
            var ok = matchesText && (activeStatus === 'ALL' || matchesStatus);
            card.hidden = !ok;
            if (ok) visible++;
        });
        if (noResult) noResult.hidden = visible !== 0;

        var mode = sort ? sort.value : 'newest';
        cards.sort(function (a, b) {
            if (mode === 'oldest') return String(a.dataset.created).localeCompare(String(b.dataset.created));
            if (mode === 'priceAsc') return Number(a.dataset.price) - Number(b.dataset.price);
            if (mode === 'priceDesc') return Number(b.dataset.price) - Number(a.dataset.price);
            return String(b.dataset.created).localeCompare(String(a.dataset.created));
        });
        cards.forEach(function (card) { list.appendChild(card); });
    }

    document.querySelectorAll('#statusTabs .tab').forEach(function (tab) {
        tab.addEventListener('click', function () {
            document.querySelectorAll('#statusTabs .tab').forEach(function (t) { t.classList.remove('active'); });
            tab.classList.add('active');
            activeStatus = tab.dataset.status;
            apply();
        });
    });
    if (search) search.addEventListener('input', apply);
    if (sort) sort.addEventListener('change', apply);
    apply();
})();
</script>
</body>
</html>
