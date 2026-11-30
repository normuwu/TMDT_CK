<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" isELIgnored="false" %>
<%@ taglib prefix="c" uri="jakarta.tags.core" %>
<%@ taglib prefix="fmt" uri="jakarta.tags.fmt" %>
<c:set var="ctx" value="${pageContext.request.contextPath}"/>
<c:set var="productUrl" value="${ctx}/KhachHang/chi-tiet-san-pham"/>
<c:set var="shopUrl" value="${ctx}/KhachHang/gian-hang"/>
<!DOCTYPE html>
<html lang="vi">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>Đánh giá — PrintKraft</title>
    <link rel="preconnect" href="https://fonts.googleapis.com">
    <link href="https://fonts.googleapis.com/css2?family=Space+Grotesk:wght@400;500;600;700&family=IBM+Plex+Sans:wght@400;500;600&display=swap" rel="stylesheet">
    <link rel="stylesheet" href="${ctx}/assets/css/site.css">
    <style>
        .rv-wrap{max-width:1180px;margin:0 auto;padding:44px 32px 70px}
        .rv-head{display:flex;justify-content:space-between;align-items:flex-end;gap:20px;flex-wrap:wrap;margin-bottom:24px}
        .rv-head h1{font-size:34px}
        .rv-head p{color:var(--ink-soft);font-size:14.5px;margin-top:8px;max-width:62ch}
        .kpi-row{display:grid;grid-template-columns:repeat(4,1fr);gap:16px;margin-bottom:26px}
        .kpi{background:var(--surface);border:1px solid var(--line);border-radius:var(--r-md);padding:18px 20px;box-shadow:var(--shadow-xs)}
        .kpi .label{font-size:12.5px;color:var(--ink-soft);margin-bottom:8px}
        .kpi .value{font-family:'Space Grotesk';font-size:26px;font-weight:700}
        .kpi .value.amber{color:#9A6200}
        .toolbar{display:flex;gap:10px;flex-wrap:wrap;margin-bottom:24px;align-items:center}
        .toolbar input,.toolbar select{border:1.5px solid var(--line-strong);border-radius:999px;padding:10px 16px;font-size:13.5px;outline:none;background:var(--surface)}
        .toolbar input{flex:1;min-width:220px}
        .toolbar input:focus,.toolbar select:focus{border-color:var(--violet);box-shadow:0 0 0 4px rgba(108,92,231,.12)}
        .reviews{display:grid;grid-template-columns:repeat(3,1fr);gap:20px}
        .review{position:relative;background:var(--surface);border:1px solid var(--line);border-radius:var(--r-md);padding:22px;box-shadow:var(--shadow-xs);transition:.2s;display:flex;flex-direction:column;gap:10px}
        .review:hover{transform:translateY(-3px);box-shadow:var(--shadow-md)}
        .review-tag{position:absolute;top:18px;right:18px;font-size:10.5px;font-weight:700;padding:4px 10px;border-radius:999px;background:#EDE9FF;color:var(--violet)}
        .review-tag.supplier{background:#E1FBF3;color:#0A7A5E}
        .who{display:flex;align-items:center;gap:12px;padding-right:78px}
        .who strong{display:block;font-size:14px}
        .who span{font-size:11.5px;color:var(--ink-soft)}
        .avatar{width:34px;height:34px;border-radius:50%;background:var(--grad-primary);color:#fff;display:flex;align-items:center;justify-content:center;font-size:12px;font-weight:700;flex-shrink:0}
        .stars{color:var(--amber);font-size:14px;letter-spacing:2px}
        .review p{font-size:13.5px;color:var(--ink-soft);line-height:1.6;margin:0;flex:1}
        .review .target{font-size:12.5px;font-weight:600;border-top:1px solid var(--line);padding-top:10px;display:flex;justify-content:space-between;gap:10px}
        .review .target a{color:var(--violet)}
        .review .target time{color:var(--ink-soft);font-weight:400}
        .empty-state{grid-column:1/-1;text-align:center;padding:55px 20px;color:var(--ink-soft);border:1.5px dashed var(--line-strong);border-radius:var(--r-md);background:var(--surface)}
        .empty-state strong{display:block;color:var(--ink);font-size:17px;margin-bottom:6px;font-family:'Space Grotesk'}
        .alert-error{background:#FFECEC;color:#C0392B;border-radius:var(--r-sm);padding:12px 16px;font-size:13.5px;margin-bottom:18px}
        .no-result{display:none;grid-column:1/-1;text-align:center;padding:45px 20px;color:var(--ink-soft)}
        @media (max-width:980px){.reviews{grid-template-columns:repeat(2,1fr)}.kpi-row{grid-template-columns:repeat(2,1fr)}}
        @media (max-width:640px){
            .rv-wrap{padding:30px 16px 55px}
            .reviews{grid-template-columns:1fr}
            .kpi-row{grid-template-columns:1fr}
            .rv-head h1{font-size:27px}
        }
    </style>
</head>
<body>
<jsp:include page="/WEB-INF/views/common/header.jsp">
    <jsp:param name="active" value="danhgia"/>
</jsp:include>

<main class="rv-wrap">
    <div class="rv-head">
        <div>
            <h1>Đánh giá từ khách hàng</h1>
            <p>Nhận xét thật về sản phẩm và xưởng in trên PrintKraft. Bạn có thể đánh giá sản phẩm sau khi đơn hàng đã được giao thành công.</p>
        </div>
        <a class="btn-secondary" href="${ctx}/KhachHang/lich-su-mua-hang">Đơn hàng của tôi →</a>
    </div>

    <c:if test="${not empty error}">
        <div class="alert-error" role="alert"><c:out value="${error}"/></div>
    </c:if>

    <div class="kpi-row">
        <div class="kpi"><div class="label">Tổng đánh giá</div><div class="value">${reviews.size()}</div></div>
        <div class="kpi"><div class="label">Điểm trung bình</div>
            <div class="value amber"><c:choose><c:when test="${reviews.size() > 0}">
                <fmt:formatNumber value="${averageRating}" pattern="0.0"/> ★
            </c:when><c:otherwise>—</c:otherwise></c:choose></div></div>
        <div class="kpi"><div class="label">Đánh giá sản phẩm</div><div class="value">${productCount}</div></div>
        <div class="kpi"><div class="label">Đánh giá nhà cung cấp</div><div class="value">${supplierCount}</div></div>
    </div>

    <div class="toolbar">
        <input type="search" id="revSearch" placeholder="Tìm theo tên sản phẩm, xưởng, người đánh giá..." maxlength="100" aria-label="Tìm đánh giá">
        <select id="revTypeFilter" aria-label="Lọc loại đánh giá">
            <option value="all">Tất cả loại</option>
            <option value="product">Sản phẩm</option>
            <option value="supplier">Nhà cung cấp</option>
        </select>
        <select id="revRatingFilter" aria-label="Lọc theo số sao">
            <option value="all">Tất cả số sao</option>
            <option value="5">5 sao</option>
            <option value="4">4 sao</option>
            <option value="3">3 sao</option>
            <option value="2">2 sao</option>
            <option value="1">1 sao</option>
        </select>
    </div>

    <div class="reviews" id="reviewGrid">
        <c:choose>
            <c:when test="${empty reviews}">
                <div class="empty-state">
                    <div style="font-size:34px;margin-bottom:10px">⭐</div>
                    <strong>Chưa có đánh giá nào</strong>
                    Hãy mua hàng và đánh giá sản phẩm sau khi đơn được giao thành công.
                    <div style="margin-top:18px"><a class="btn-primary" href="${ctx}/KhachHang/san-pham">Xem sản phẩm</a></div>
                </div>
            </c:when>
            <c:otherwise>
                <c:forEach var="r" items="${reviews}">
                    <article class="review" data-type="${r.type}" data-rating="${r.rating}">
                        <span class="review-tag ${r.supplier ? 'supplier' : ''}"><c:out value="${r.typeLabel}"/></span>
                        <div class="who">
                            <div class="avatar"><c:out value="${r.initials}"/></div>
                            <div>
                                <strong><c:out value="${r.reviewerName}"/></strong>
                                <span><c:out value="${r.createdDate}"/></span>
                            </div>
                        </div>
                        <div class="stars"><c:out value="${r.stars}"/> ${r.rating}</div>
                        <p><c:out value="${r.comment}"/></p>
                        <div class="target">
                            <a href="${r.supplier ? shopUrl : productUrl}?id=${r.targetId}">
                                <c:out value="${r.targetName}"/>
                            </a>
                            <time><c:out value="${r.createdDate}"/></time>
                        </div>
                    </article>
                </c:forEach>
                <div class="no-result" id="revNoResult">
                    <strong>Không có đánh giá nào phù hợp</strong>
                    <p style="margin-top:6px">Thử từ khóa khác hoặc bỏ bộ lọc.</p>
                </div>
            </c:otherwise>
        </c:choose>
    </div>
</main>

<jsp:include page="/WEB-INF/views/common/footer.jsp"/>
<script src="${ctx}/assets/js/site.js"></script>
<script>
    (function () {
        var grid = document.getElementById('reviewGrid');
        if (!grid) return;
        var cards = Array.prototype.slice.call(grid.querySelectorAll('.review'));
        var search = document.getElementById('revSearch');
        var type = document.getElementById('revTypeFilter');
        var rating = document.getElementById('revRatingFilter');
        var noResult = document.getElementById('revNoResult');

        function apply() {
            var q = (search.value || '').toLowerCase().trim();
            var t = type.value;
            var r = rating.value;
            var visible = 0;
            cards.forEach(function (card) {
                var matchText = !q || card.textContent.toLowerCase().indexOf(q) !== -1;
                var matchType = t === 'all' || card.getAttribute('data-type') === t;
                var matchRating = r === 'all' || card.getAttribute('data-rating') === r;
                var show = matchText && matchType && matchRating;
                card.style.display = show ? '' : 'none';
                if (show) visible++;
            });
            if (noResult) noResult.style.display = visible === 0 ? 'block' : 'none';
        }

        search.addEventListener('input', apply);
        type.addEventListener('change', apply);
        rating.addEventListener('change', apply);
    })();
</script>
</body>
</html>
