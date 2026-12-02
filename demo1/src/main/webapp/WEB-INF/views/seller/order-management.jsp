<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<%@ taglib prefix="fn" uri="jakarta.tags.functions" %>

<fmt:setLocale value="vi_VN"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<!DOCTYPE html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <title>Đơn hàng của xưởng — PrintKraft</title>
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <link href="https://fonts.googleapis.com/css2?family=IBM+Plex+Sans:wght@400;500;600;700&family=IBM+Plex+Mono:wght@400;500;600&display=swap" rel="stylesheet">
    <link rel="stylesheet" href="${ctx}/Admin/admin.css">
    <style>
        .alert.ok{background:#EBFBEE; border-color:#B2F2BB; color:#2B8A3E;}
        .alert.err{background:#FFF0F0; border-color:#FFC9C9; color:#C92A2A;}
        .status-form{display:flex; gap:6px; align-items:center; flex-wrap:wrap;}
        .status-form select,
        .status-form input{border:1px solid var(--line); border-radius:7px; padding:6px 8px; font-size:12px; background:white; font-family:inherit;}
        .status-form input{width:110px;}
        .status-form select:focus,
        .status-form input:focus{outline:none; border-color:var(--cobalt);}
        .table-wrap table{min-width:900px;}
        .thanks-note{font-size:12px; color:var(--muted); font-style:italic;}
        .pager{display:flex; justify-content:space-between; align-items:center; gap:12px;
            padding:12px 20px; border-top:1px solid var(--line); flex-wrap:wrap;}
        .pager .pager-info{font-size:11.5px; color:var(--muted);}
        .pager .pager-btns{display:flex; gap:6px; align-items:center;}
        .pager .pager-btns a, .pager .pager-btns span{
            border:1px solid var(--line); border-radius:7px; padding:6px 10px;
            font-size:12px; font-weight:500; background:white; color:var(--text);}
        .pager .pager-btns span.current{background:var(--cobalt); border-color:var(--cobalt); color:white;}
        .pager .pager-btns a:hover{border-color:var(--cobalt); color:var(--cobalt);}
        .filter-range{display:flex; gap:8px; align-items:center; flex-wrap:wrap;}
        .filter-range input{border:1px solid var(--line); border-radius:7px; padding:7px 9px;
            font-size:12.5px; font-family:inherit; background:white;}
        .filter-range label{font-size:12px; color:var(--muted);}
    </style>
</head>
<body>
<div class="layout">

    <aside class="sidebar">
        <div class="brand"><span class="sq"></span> PrintKraft Xưởng</div>

        <div class="nav-group">
            <div class="nav-label">Vận hành</div>
            <a class="nav-item" href="${ctx}/NhaCungCap/dashBoard.jsp"><span class="ic">▤</span> Bảng sản xuất</a>
            <a class="nav-item" href="${ctx}/NhaCungCap/quan-ly-san-pham.jsp"><span class="ic">🏷️</span> Sản phẩm</a>
            <a class="nav-item active" href="${ctx}${baseUrl}"><span class="ic">📦</span> Đơn hàng</a>
            <a class="nav-item" href="${ctx}/NhaCungCap/thong-ke-doanh-thu.jsp"><span class="ic">📈</span> Doanh thu</a>
        </div>

        <div class="sidebar-foot">
            <div class="avatar">
                <c:out value="${fn:toUpperCase(fn:substring(sessionScope.currentUser.fullName, 0, 1))}"/>
            </div>
            <div>
                <strong><c:out value="${sessionScope.currentUser.fullName}"/></strong>
                <span>Người bán</span>
            </div>
        </div>
    </aside>

    <div class="main">
        <div class="topbar">
            <div>
                <h1>Đơn hàng của xưởng</h1>
                <div class="sub">Đơn hàng thuộc cửa hàng của bạn · Chờ xác nhận → Đã xác nhận → Đang giao hàng → Đã giao hàng (có thể hủy khi chưa giao)</div>
            </div>
            <div class="topbar-right">
                <a class="btn" href="${ctx}/NhaCungCap/dashBoard.jsp">← Bảng điều khiển</a>
                <form method="post" action="${ctx}/logout" style="display:inline;">
                    <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                    <button class="btn" type="submit">Đăng xuất</button>
                </form>
            </div>
        </div>

        <div class="content">

            <c:if test="${not empty success or not empty error}">
                <c:if test="${not empty success}">
                    <div class="alert ok" role="status"><span>✓</span><span><c:out value="${success}"/></span></div>
                </c:if>
                <c:if test="${not empty error}">
                    <div class="alert err" role="alert"><span>⚠️</span><span><c:out value="${error}"/></span></div>
                </c:if>
            </c:if>

            <div style="display:flex; gap:10px; margin-bottom:16px;">
                <a href="${ctx}${baseUrl}" class="btn ${empty is3D or not is3D ? 'primary' : ''}" style="text-decoration:none; padding:8px 16px; font-weight:600;">📦 Đơn hàng thường</a>
                <a href="${ctx}${baseUrl}?type=3d" class="btn ${is3D ? 'primary' : ''}" style="text-decoration:none; padding:8px 16px; font-weight:600; display:inline-flex; align-items:center; gap:6px;">
                    🧊 Đơn in 3D theo yêu cầu
                    <c:if test="${pendingQuotes > 0}">
                        <span style="background:#e03131; color:white; border-radius:10px; padding:1px 7px; font-size:11px; font-weight:700;">${pendingQuotes}</span>
                    </c:if>
                </a>
            </div>

            <c:choose>
                <c:when test="${is3D}">
                    <div class="section-grid">
                        <div class="metric-card">
                            <div>
                                <div class="metric-title">Tổng đơn in 3D</div>
                                <div class="metric-value num">${fn:length(customOrders)}</div>
                                <div class="metric-note">Tất cả đơn in 3D gửi đến xưởng</div>
                            </div>
                            <div class="metric-icon">🧊</div>
                        </div>
                        <div class="metric-card">
                            <div>
                                <div class="metric-title">Chờ báo giá</div>
                                <div class="metric-value num">${pendingQuotes}</div>
                                <div class="metric-note">Đơn mới cần xưởng nhập giá</div>
                            </div>
                            <div class="metric-icon amber">⏱</div>
                        </div>
                        <div class="metric-card">
                            <div>
                                <div class="metric-title">Xưởng gia công</div>
                                <div class="metric-value" style="font-size:18px; font-weight:600; color:var(--text);"><c:out value="${shopName}"/></div>
                                <div class="metric-note">Nhận file & sản xuất theo yêu cầu</div>
                            </div>
                            <div class="metric-icon green">🏭</div>
                        </div>
                    </div>

                    <div class="panel">
                        <div class="panel-head">
                            <div>
                                <h3>Danh sách đơn in 3D theo yêu cầu</h3>
                                <div class="panel-subtitle">Dữ liệu đơn từ khách hàng kèm file 3D (.STL / .OBJ)</div>
                            </div>
                            <div class="inline-actions">
                                <a class="btn" href="${ctx}${baseUrl}?type=3d">↻ Tải lại</a>
                            </div>
                        </div>

                        <form method="get" action="${ctx}${baseUrl}" class="toolbar">
                            <input type="hidden" name="type" value="3d">
                            <label for="statusFilter3d" style="font-size:12.5px; color:var(--muted); font-weight:600;">Lọc theo trạng thái</label>
                            <select id="statusFilter3d" name="status">
                                <option value="" ${empty selected3DStatus ? 'selected' : ''}>Tất cả trạng thái</option>
                                <option value="PENDING_QUOTE" ${selected3DStatus == 'PENDING_QUOTE' ? 'selected' : ''}>Chờ xưởng báo giá</option>
                                <option value="QUOTED" ${selected3DStatus == 'QUOTED' ? 'selected' : ''}>Đã gửi báo giá</option>
                                <option value="WAITING_PAYMENT" ${selected3DStatus == 'WAITING_PAYMENT' ? 'selected' : ''}>Chờ khách thanh toán</option>
                                <option value="PRODUCING" ${selected3DStatus == 'PRODUCING' ? 'selected' : ''}>Đang in / gia công</option>
                                <option value="SHIPPING" ${selected3DStatus == 'SHIPPING' ? 'selected' : ''}>Đang giao hàng</option>
                                <option value="COMPLETED" ${selected3DStatus == 'COMPLETED' ? 'selected' : ''}>Hoàn thành</option>
                            </select>
                            <button type="submit" class="btn primary">Lọc</button>
                            <a class="btn" href="${ctx}${baseUrl}?type=3d">Bỏ lọc</a>
                        </form>

                        <c:choose>
                            <c:when test="${empty customOrders}">
                                <div class="empty-state">
                                    <strong>Chưa có đơn in 3D nào</strong>
                                    Hiện chưa có khách hàng nào gửi đơn in 3D theo tiêu chí lọc này.
                                </div>
                            </c:when>
                            <c:otherwise>
                                <div class="table-wrap">
                                    <table>
                                        <thead>
                                        <tr>
                                            <th>Mã đơn</th>
                                            <th>Khách hàng & Giao nhận</th>
                                            <th>Mô hình 3D</th>
                                            <th>Thông số in</th>
                                            <th>Báo giá</th>
                                            <th>Trạng thái</th>
                                            <th>Thao tác xưởng</th>
                                        </tr>
                                        </thead>
                                        <tbody>
                                        <c:forEach items="${customOrders}" var="co">
                                            <tr>
                                                <td>
                                                    <div class="order-id">#<c:out value="${co.orderCode}"/></div>
                                                    <div class="mono" style="font-size:11px; color:var(--muted); margin-top:3px;"><c:out value="${co.createdAtText}"/></div>
                                                </td>
                                                <td>
                                                    <strong><c:out value="${co.recipientName}"/></strong>
                                                    <div class="table-note">📞 <c:out value="${co.recipientPhone}"/></div>
                                                    <div class="table-note" style="max-width:200px; word-break:break-word;">📍 <c:out value="${co.shippingAddress}"/></div>
                                                    <c:if test="${not empty co.customerNotes}">
                                                        <div style="font-size:11.5px; color:#495057; background:#f8f9fa; border-left:2px solid #adb5bd; padding:2px 6px; margin-top:4px; border-radius:3px;">
                                                            💬 <c:out value="${co.customerNotes}"/>
                                                        </div>
                                                    </c:if>
                                                </td>
                                                <td>
                                                    <div style="font-weight:600; display:flex; align-items:center; gap:4px;">
                                                        📦 <c:out value="${co.fileName}"/>
                                                    </div>
                                                    <div class="table-note">Định dạng: <span style="text-transform:uppercase; font-weight:600;"><c:out value="${co.fileExt}"/></span> · <c:out value="${co.fileSizeText}"/></div>
                                                    <div class="table-note">Kích thước: <c:out value="${co.dimensionsText}"/></div>
                                                    <div style="margin-top:6px;">
                                                        <a href="${ctx}/download-3d-model?id=${co.orderId}" class="btn" style="padding:4px 8px; font-size:11.5px; display:inline-flex; align-items:center; gap:4px; color:var(--cobalt); text-decoration:none;" download>
                                                            ⬇ Tải file 3D
                                                        </a>
                                                    </div>
                                                </td>
                                                <td>
                                                    <div><strong>Công nghệ:</strong> <c:out value="${co.technology}"/></div>
                                                    <div class="table-note"><strong>Vật liệu:</strong> <c:out value="${co.material}"/></div>
                                                    <div class="table-note" style="display:flex; align-items:center; gap:4px;">
                                                        <strong>Màu:</strong>
                                                        <span style="display:inline-block; width:10px; height:10px; border-radius:50%; background:<c:out value='${co.colorHex}'/>; border:1px solid #dee2e6;"></span>
                                                        <c:out value="${co.colorName}"/>
                                                    </div>
                                                    <div class="table-note"><strong>Số lượng:</strong> <span style="font-weight:700; color:#1864ab;"><c:out value="${co.quantity}"/></span> cái</div>
                                                </td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${not empty co.quotePrice and co.quotePrice > 0}">
                                                            <div style="font-size:14px; font-weight:700; color:#2b8a3e;">
                                                                <fmt:formatNumber value="${co.quotePrice}" groupingUsed="true"/>đ
                                                            </div>
                                                            <c:if test="${not empty co.quoteNote}">
                                                                <div class="table-note" style="font-style:italic; max-width:160px;">"<c:out value="${co.quoteNote}"/>"</div>
                                                            </c:if>
                                                            <div class="table-note" style="font-size:10.5px; color:var(--muted);"><c:out value="${co.quotedAtText}"/></div>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <span style="color:#e03131; font-size:12px; font-weight:600;">Chưa báo giá</span>
                                                        </c:otherwise>
                                                    </c:choose>
                                                </td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${co.orderStatus == 'PENDING_QUOTE'}"><span class="pill amber"><span class="dot"></span>Chờ báo giá</span></c:when>
                                                        <c:when test="${co.orderStatus == 'QUOTED'}"><span class="pill blue"><span class="dot"></span>Đã báo giá</span></c:when>
                                                        <c:when test="${co.orderStatus == 'WAITING_PAYMENT'}"><span class="pill blue"><span class="dot"></span>Chờ thanh toán</span></c:when>
                                                        <c:when test="${co.orderStatus == 'PRODUCING'}"><span class="pill blue" style="background:#e7f5ff; color:#1864ab;"><span class="dot"></span>Đang in 3D</span></c:when>
                                                        <c:when test="${co.orderStatus == 'SHIPPING'}"><span class="pill blue"><span class="dot"></span>Đang giao</span></c:when>
                                                        <c:when test="${co.orderStatus == 'COMPLETED'}"><span class="pill green"><span class="dot"></span>Hoàn tất</span></c:when>
                                                        <c:otherwise><span class="pill red"><span class="dot"></span><c:out value="${co.statusLabel}"/></span></c:otherwise>
                                                    </c:choose>
                                                    <div class="table-note" style="margin-top:3px;">
                                                        <c:out value="${co.paymentMethod}"/> · <span style="font-weight:600; color:${co.paymentStatus == 'PAID' ? '#2b8a3e' : '#e03131'}"><c:out value="${co.paymentStatus == 'PAID' ? 'Đã TT' : 'Chưa TT'}"/></span>
                                                    </div>
                                                </td>
                                                <td>
                                                    <c:choose>
                                                        <c:when test="${co.orderStatus == 'PENDING_QUOTE' or empty co.quotePrice or co.quotePrice <= 0}">
                                                            <form method="post" action="${ctx}${baseUrl}" class="status-form js-status-form" style="display:flex; flex-direction:column; gap:6px; align-items:flex-start;">
                                                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                                                <input type="hidden" name="action" value="quote_3d">
                                                                <input type="hidden" name="orderId" value="${co.orderId}">
                                                                <input type="number" name="quotePrice" min="1000" step="1000" placeholder="Giá tiền (VNĐ)" required style="width:130px; font-weight:600;">
                                                                <input type="text" name="quoteNote" maxlength="255" placeholder="Ghi chú báo giá..." style="width:130px;">
                                                                <button type="submit" class="mini-btn primary" style="background:#1971c2; color:white; border:none; padding:6px 12px; border-radius:6px; cursor:pointer; font-weight:600;">Gửi báo giá</button>
                                                            </form>
                                                        </c:when>
                                                        <c:when test="${co.orderStatus == 'QUOTED' or co.orderStatus == 'WAITING_PAYMENT'}">
                                                            <div style="display:flex; flex-direction:column; gap:4px;">
                                                                <span class="thanks-note">Chờ khách duyệt</span>
                                                                <form method="post" action="${ctx}${baseUrl}" class="status-form js-status-form">
                                                                    <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                                                    <input type="hidden" name="action" value="quote_3d">
                                                                    <input type="hidden" name="orderId" value="${co.orderId}">
                                                                    <input type="number" name="quotePrice" value="${co.quotePrice}" min="1000" step="1000" placeholder="Sửa giá" required style="width:110px;">
                                                                    <button type="submit" class="mini-btn" style="background:#f1f3f5; border:1px solid #ced4da; padding:4px 8px; border-radius:5px; cursor:pointer; font-size:11px;">Cập nhật lại giá</button>
                                                                </form>
                                                            </div>
                                                        </c:when>
                                                        <c:when test="${co.orderStatus == 'PRODUCING'}">
                                                            <form method="post" action="${ctx}${baseUrl}" class="status-form js-status-form" style="display:flex; flex-direction:column; gap:6px; align-items:flex-start;">
                                                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                                                <input type="hidden" name="action" value="update_status_3d">
                                                                <input type="hidden" name="orderId" value="${co.orderId}">
                                                                <select name="status" style="width:140px;">
                                                                    <option value="SHIPPING">Chuyển sang: Đang giao hàng</option>
                                                                    <option value="COMPLETED">Chuyển sang: Hoàn tất</option>
                                                                </select>
                                                                <button type="submit" class="mini-btn primary" style="background:#2f9e44; color:white; border:none; padding:6px 10px; border-radius:6px; cursor:pointer;">Cập nhật tiến độ</button>
                                                            </form>
                                                        </c:when>
                                                        <c:when test="${co.orderStatus == 'SHIPPING'}">
                                                            <form method="post" action="${ctx}${baseUrl}" class="status-form js-status-form">
                                                                <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                                                <input type="hidden" name="action" value="update_status_3d">
                                                                <input type="hidden" name="orderId" value="${co.orderId}">
                                                                <input type="hidden" name="status" value="COMPLETED">
                                                                <button type="submit" class="mini-btn primary" style="background:#2f9e44; color:white; border:none; padding:6px 12px; border-radius:6px; cursor:pointer;">✓ Xác nhận đã giao</button>
                                                            </form>
                                                        </c:when>
                                                        <c:when test="${co.orderStatus == 'COMPLETED'}">
                                                            <span style="color:#2b8a3e; font-size:12.5px; font-weight:600;">✓ Đơn đã hoàn tất</span>
                                                        </c:when>
                                                        <c:otherwise>
                                                            <span class="thanks-note">—</span>
                                                        </c:otherwise>
                                                    </c:choose>
                                                </td>
                                            </tr>
                                        </c:forEach>
                                        </tbody>
                                    </table>
                                </div>
                            </c:otherwise>
                        </c:choose>
                    </div>
                </c:when>
                <c:otherwise>
            <div class="section-grid">
                <div class="metric-card">
                    <div>
                        <div class="metric-title">Tổng đơn hàng</div>
                        <div class="metric-value num"><c:out value="${totalCount}"/></div>
                        <div class="metric-note"><c:out value="${completedCount}"/> đã giao · <c:out value="${cancelledCount}"/> đã hủy</div>
                    </div>
                    <div class="metric-icon">📦</div>
                </div>
                <div class="metric-card">
                    <div>
                        <div class="metric-title">Chờ xác nhận</div>
                        <div class="metric-value num"><c:out value="${pendingCount}"/></div>
                        <div class="metric-note">Đơn mới cần xưởng xử lý</div>
                    </div>
                    <div class="metric-icon amber">⏱</div>
                </div>
                <div class="metric-card">
                    <div>
                        <div class="metric-title">Đang xử lý / giao</div>
                        <div class="metric-value num"><c:out value="${activeCount}"/></div>
                        <div class="metric-note">Chờ xác nhận + đã xác nhận + đang giao</div>
                    </div>
                    <div class="metric-icon green">✓</div>
                </div>
            </div>

            <div class="panel">
                <div class="panel-head">
                    <div>
                        <h3>Danh sách đơn hàng</h3>
                        <div class="panel-subtitle">Dữ liệu đọc trực tiếp từ bảng orders / order_items</div>
                    </div>
                    <div class="inline-actions">
                        <a class="btn" href="${ctx}${baseUrl}">↻ Tải lại</a>
                    </div>
                </div>

                <form method="get" action="${ctx}${baseUrl}" class="toolbar">
                    <label for="statusFilter" style="font-size:12.5px; color:var(--muted); font-weight:600;">Lọc theo trạng thái</label>
                    <select id="statusFilter" name="status">
                        <option value="">Tất cả trạng thái</option>
                        <c:forEach items="${statuses}" var="s">
                            <option value="${s.code}" <c:if test="${selectedStatus == s.code}">selected</c:if>>
                                <c:out value="${s.label}"/>
                            </option>
                        </c:forEach>
                    </select>
                    <div class="filter-range">
                        <label for="fromDate">Từ ngày</label>
                        <input type="date" id="fromDate" name="from" value="<c:out value='${fromDate}'/>">
                        <label for="toDate">Đến ngày</label>
                        <input type="date" id="toDate" name="to" value="<c:out value='${toDate}'/>">
                    </div>
                    <button type="submit" class="btn primary">Lọc</button>
                    <a class="btn" href="${ctx}${baseUrl}">Bỏ lọc</a>
                </form>

                <c:choose>
                    <c:when test="${empty orders}">
                        <div class="empty-state">
                            <strong>Không có đơn hàng nào</strong>
                            Chưa có đơn phù hợp với bộ lọc hiện tại.
                        </div>
                    </c:when>
                    <c:otherwise>
                        <div class="table-wrap">
                            <table>
                                <thead>
                                <tr>
                                    <th>Mã đơn</th>
                                    <th>Khách hàng</th>
                                    <th>Trạng thái</th>
                                    <th>Giá trị</th>
                                    <th>Ngày tạo</th>
                                    <th>Thao tác</th>
                                </tr>
                                </thead>
                                <tbody>
                                <c:forEach items="${orders}" var="o">
                                    <tr>
                                        <td>
                                            <div class="order-id">#<c:out value="${o.orderCode}"/></div>
                                            <div class="table-note">
                                                <a href="${ctx}/KhachHang/chi-tiet-don-hang?id=${o.orderId}"
                                                   style="color:var(--cobalt); font-weight:600;">Xem chi tiết →</a>
                                            </div>
                                        </td>
                                        <td>
                                            <strong><c:out value="${o.customerName}"/></strong>
                                            <div class="table-note"><c:out value="${o.recipientName}"/> · <c:out value="${o.recipientPhone}"/></div>
                                        </td>
                                        <td>
                                            <c:choose>
                                                <c:when test="${o.status.code == 'PENDING'}"><span class="pill amber"><span class="dot"></span><c:out value="${o.status.label}"/></span></c:when>
                                                <c:when test="${o.status.code == 'CONFIRMED'}"><span class="pill blue"><span class="dot"></span><c:out value="${o.status.label}"/></span></c:when>
                                                <c:when test="${o.status.code == 'SHIPPING'}"><span class="pill blue"><span class="dot"></span><c:out value="${o.status.label}"/></span></c:when>
                                                <c:when test="${o.status.code == 'COMPLETED'}"><span class="pill green"><span class="dot"></span><c:out value="${o.status.label}"/></span></c:when>
                                                <c:otherwise><span class="pill red"><span class="dot"></span><c:out value="${o.status.label}"/></span></c:otherwise>
                                            </c:choose>
                                            <div class="table-note">
                                                <c:choose>
                                                    <c:when test="${o.paymentMethod.code == 'ONLINE'}">Thanh toán trực tuyến (VNPay)</c:when>
                                                    <c:otherwise><c:out value="${o.paymentMethodLabel}"/></c:otherwise>
                                                </c:choose>
                                                · <c:out value="${o.paymentStatus.label}"/>
                                            </div>
                                        </td>
                                        <td class="num">
                                            <b><fmt:formatNumber value="${o.totalAmount}" groupingUsed="true"/>đ</b>
                                            <c:if test="${o.discountAmount > 0}">
                                                <div class="table-note">Đã giảm <fmt:formatNumber value="${o.discountAmount}" groupingUsed="true"/>đ</div>
                                            </c:if>
                                        </td>
                                        <td class="mono"><c:out value="${o.createdAtText}"/></td>
                                        <td>
                                            <div class="action-menu">
                                                <c:choose>
                                                    <c:when test="${empty nextStatusMap[o.orderId]}">
                                                        <span class="thanks-note">Không còn bước tiếp theo</span>
                                                    </c:when>
                                                    <c:otherwise>
                                                        <form method="post" action="${ctx}${baseUrl}" class="status-form js-status-form">
                                                            <input type="hidden" name="csrfToken" value="<c:out value='${csrfToken}'/>">
                                                            <input type="hidden" name="action" value="update">
                                                            <input type="hidden" name="orderId" value="${o.orderId}">
                                                            <input type="hidden" name="filter" value="<c:out value='${selectedStatus}'/>">
                                                            <input type="hidden" name="from" value="<c:out value='${fromDate}'/>">
                                                            <input type="hidden" name="to" value="<c:out value='${toDate}'/>">
                                                            <input type="hidden" name="page" value="${page}">
                                                            <select name="status" aria-label="Trạng thái mới cho đơn #<c:out value='${o.orderCode}'/>">
                                                                <c:forEach items="${nextStatusMap[o.orderId]}" var="s">
                                                                    <option value="${s.code}"><c:out value="${s.label}"/></option>
                                                                </c:forEach>
                                                            </select>
                                                            <input type="text" name="note" maxlength="300" placeholder="Ghi chú (không bắt buộc)">
                                                            <button type="submit" class="mini-btn primary">Cập nhật</button>
                                                        </form>
                                                    </c:otherwise>
                                                </c:choose>
                                            </div>
                                        </td>
                                    </tr>
                                </c:forEach>
                                </tbody>
                            </table>
                        </div>
                        <div class="pager">
                            <span class="pager-info">
                                Trang <c:out value="${page}"/><c:if test="${pages > 0}"> / <c:out value="${pages}"/></c:if>
                                · <c:out value="${filteredCount}"/> đơn khớp bộ lọc
                            </span>
                            <div class="pager-btns">
                                <c:choose>
                                    <c:when test="${page > 1}">
                                        <a href="${pagerBase}page=${page - 1}">← Trước</a>
                                    </c:when>
                                    <c:otherwise><span>← Trước</span></c:otherwise>
                                </c:choose>
                                <c:if test="${pages > 0}"><span class="current"><c:out value="${page}"/></span></c:if>
                                <c:choose>
                                    <c:when test="${pages > 0 and page < pages}">
                                        <a href="${pagerBase}page=${page + 1}">Sau →</a>
                                    </c:when>
                                    <c:otherwise><span>Sau →</span></c:otherwise>
                                </c:choose>
                            </div>
                            <span class="pager-info">Mọi thay đổi trạng thái được ghi vào order_status_history.</span>
                        </div>
                    </c:otherwise>
                </c:choose>
            </div>
            </c:otherwise>
            </c:choose>

        </div>
    </div>
</div>

<script>
    /* Tránh bấm đúp: lần gửi thứ hai sẽ bị từ chối vì trạng thái đã đổi. */
    document.querySelectorAll('.js-status-form').forEach(function (form) {
        form.addEventListener('submit', function () {
            var btn = form.querySelector('button[type="submit"]');
            if (btn) {
                btn.disabled = true;
                btn.textContent = 'Đang cập nhật…';
            }
        });
    });
</script>
</body>
</html>
