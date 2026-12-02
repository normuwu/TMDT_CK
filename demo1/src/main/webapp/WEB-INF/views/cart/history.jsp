<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>

<fmt:setLocale value="vi_VN"/>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<c:set var="listUrl" value="${ctx}/KhachHang/san_pham.jsp"/>
<!DOCTYPE html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <title>Lịch sử mua hàng — PrintKraft</title>
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link href="https://fonts.googleapis.com/css2?family=Space+Grotesk:wght@400;500;600;700&family=IBM+Plex+Sans:wght@400;500;600&display=swap" rel="stylesheet">
    <link rel="stylesheet" href="${ctx}/assets/css/printkraft.css">
    <link rel="stylesheet" href="${ctx}/assets/css/order.css">
    <style>
        /* Đơn in 3D trong "Đơn hàng của tôi" */
        .ord-3d-head{display:flex;justify-content:space-between;align-items:center;gap:12px;flex-wrap:wrap;margin:4px 0 12px}
        .ord-3d-head h2{font-size:20px}
        .ord-3d-count{background:#F2EFFF;color:var(--violet);border-radius:999px;padding:2px 10px;font-size:12.5px;font-weight:700;margin-left:6px}
        .ord-section-title{font-size:16px;color:var(--ink-soft);margin:22px 0 10px}
        .status.st-pending{background:#FFF4E0;color:#B26A00}
        .status.st-quote{background:#FFF6D6;color:#8A6D00}
        .status.st-producing{background:#EDE9FF;color:#5A46D6}
        .status.st-shipping{background:#E1F0FF;color:#0C63B8}
        .status.st-delivered{background:#E9F9F2;color:#0B6B4F}
        .status.st-cancelled{background:#FFECEC;color:#C0392B}
    </style>
</head>
<body data-page="donhang" data-search="san_pham.jsp">
<jsp:include page="/WEB-INF/views/common/session-info.jsp" />
<div id="site-header"></div>
<jsp:include page="/WEB-INF/views/common/cart-drawer.jsp" />

<main class="ord-wrap">
    <nav class="ord-breadcrumb" aria-label="Đường dẫn">
        <a href="${ctx}/KhachHang/trang_chu.jsp">Trang chủ</a><span class="sep">›</span>
        <span>Lịch sử mua hàng</span>
    </nav>

    <div class="ord-head">
        <h1>Lịch sử mua hàng</h1>
        <p>Các đơn hàng của tài khoản <b><c:out value="${sessionScope.currentUser.fullName}"/></b>.</p>
    </div>

    <c:if test="${not empty success or not empty error}">
        <div class="alerts">
            <c:if test="${not empty success}"><div class="alert ok" role="status"><c:out value="${success}"/></div></c:if>
            <c:if test="${not empty error}"><div class="alert err" role="alert"><c:out value="${error}"/></div></c:if>
        </div>
    </c:if>

    <%-- Đơn in 3D theo yêu cầu: lưu ở bảng custom_orders, nạp riêng từ OrderHistoryServlet --%>
    <c:if test="${not empty customOrders}">
        <section aria-label="Đơn in 3D của tôi">
            <div class="ord-3d-head">
                <h2>Đơn in 3D của tôi <span class="ord-3d-count">${customOrders.size()}</span></h2>
                <a class="btn-secondary" style="padding:10px 20px;font-size:13.5px;" href="${ctx}/KhachHang/don-hang-3d">Quản lý đơn in 3D</a>
            </div>
            <c:forEach items="${customOrders}" var="co">
                <article class="order-card">
                    <div class="order-top">
                        <div>
                            <div class="order-code">#<c:out value="${co.orderCode}"/></div>
                            <div class="order-date"><c:out value="${co.createdAtText}"/> · <c:out value="${co.fileName}"/></div>
                        </div>
                        <span class="status ${co.statusBadgeClass}"><c:out value="${co.statusLabel}"/></span>
                    </div>

                    <div class="order-grid">
                        <div class="order-cell">
                            <div class="lbl">Công nghệ / vật liệu</div>
                            <div class="val"><c:out value="${co.technology}"/> · <c:out value="${co.material}"/></div>
                        </div>
                        <div class="order-cell">
                            <div class="lbl">Kích thước</div>
                            <div class="val"><c:out value="${co.dimensionsText}"/></div>
                        </div>
                        <div class="order-cell">
                            <div class="lbl">Số lượng</div>
                            <div class="val"><c:out value="${co.quantity}"/> sản phẩm</div>
                        </div>
                        <div class="order-cell">
                            <div class="lbl">Báo giá</div>
                            <div class="val"><c:out value="${co.formattedFinalPrice}"/></div>
                        </div>
                    </div>

                    <div class="order-foot">
                        <span class="order-date">File: <c:out value="${co.fileName}"/> · <c:out value="${co.fileSizeText}"/> · Xưởng: <c:out value="${co.shopName}" default="PrintKraft tự điều phối"/></span>
                        <a class="btn-secondary" style="padding:10px 20px;font-size:13.5px;"
                           href="${ctx}/KhachHang/don-hang-3d">Mở đơn in 3D</a>
                    </div>
                </article>
            </c:forEach>
        </section>
    </c:if>

    <c:choose>
        <c:when test="${empty orders and empty customOrders}">
            <div class="ord-empty">
                <div class="big">🧾</div>
                <strong>Bạn chưa có đơn hàng nào</strong>
                <p>Các đơn đặt hàng COD sẽ xuất hiện tại đây ngay sau khi đặt thành công.</p>
                <a class="btn-primary" href="${listUrl}">Mua sắm ngay</a>
            </div>
        </c:when>
        <c:when test="${empty orders}">
            <%-- Chỉ có đơn in 3D: đã hiển thị ở khối phía trên --%>
        </c:when>
        <c:otherwise>
            <c:if test="${not empty customOrders}">
                <h2 class="ord-section-title">Đơn hàng sản phẩm</h2>
            </c:if>
            <c:forEach items="${orders}" var="o">
                <article class="order-card">
                    <div class="order-top">
                        <div>
                            <div class="order-code">#<c:out value="${o.orderCode}"/></div>
                            <div class="order-date"><c:out value="${o.createdAtText}"/> · <c:out value="${o.shopName}"/></div>
                        </div>
                        <span class="status ${o.status.css}"><c:out value="${o.status.label}"/></span>
                    </div>

                    <div class="order-grid">
                        <div class="order-cell">
                            <div class="lbl">Thanh toán</div>
                            <div class="val">
                                <c:choose>
                                    <c:when test="${o.paymentMethod.code == 'ONLINE'}">Thanh toán trực tuyến (VNPay)</c:when>
                                    <c:otherwise><c:out value="${o.paymentMethodLabel}"/></c:otherwise>
                                </c:choose>
                            </div>
                        </div>
                        <div class="order-cell">
                            <div class="lbl">Trạng thái thanh toán</div>
                            <div class="val">
                                <span class="status ${o.paymentStatus.code == 'PENDING' ? 'unpaid' : o.paymentStatus.css}">
                                    <c:out value="${o.paymentStatus.label}"/>
                                </span>
                            </div>
                        </div>
                        <div class="order-cell">
                            <div class="lbl">Người nhận</div>
                            <div class="val"><c:out value="${o.recipientName}"/></div>
                        </div>
                        <div class="order-cell">
                            <div class="lbl">Tổng tiền</div>
                            <div class="val"><fmt:formatNumber value="${o.totalAmount}" groupingUsed="true"/>đ</div>
                        </div>
                    </div>

                    <div class="order-foot">
                        <span class="order-date">Giao tới: <c:out value="${o.shippingAddress}"/></span>
                        <a class="btn-secondary" style="padding:10px 20px;font-size:13.5px;"
                           href="${ctx}/KhachHang/chi-tiet-don-hang?id=${o.orderId}">Xem chi tiết</a>
                    </div>
                </article>
            </c:forEach>
        </c:otherwise>
    </c:choose>
</main>

<div id="site-footer"></div>
<jsp:include page="/WEB-INF/views/common/chatbot.jsp"/>
<script src="${ctx}/assets/js/printkraft.js"></script>
</body>
</html>
