<%@ page contentType="text/html; charset=UTF-8" pageEncoding="UTF-8" %>
<!DOCTYPE html>
<html lang="vi">
<head>
<meta charset="UTF-8">
<title>PrintKraft Admin - Quản lý kho</title>
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<link href="https://fonts.googleapis.com/css2?family=IBM+Plex+Sans:wght@400;500;600;700&family=IBM+Plex+Mono:wght@400;500;600&display=swap" rel="stylesheet">
<link rel="stylesheet" href="admin-inventory.css">
</head>
<body>
<div class="layout">
  <aside class="sidebar">
    <div class="brand"><span class="sq"></span> PrintKraft Admin</div>

    <div class="nav-group">
      <div class="nav-label">Tổng quan</div>
      <a class="nav-item" href="admin.jsp#dashboard"><span class="ic">▤</span> Bảng điều khiển</a>
      <a class="nav-item" href="admin.jsp#reports"><span class="ic">📈</span> Báo cáo &amp; Doanh thu</a>
    </div>
    <div class="nav-group">
      <div class="nav-label">Vận hành</div>
      <a class="nav-item" href="admin.jsp#products"><span class="ic">🏷️</span> Sản phẩm</a>
      <a class="nav-item" href="<%= request.getContextPath() %>/Admin/quan-ly-don-hang"><span class="ic">📦</span> Đơn hàng</a>
      <a class="nav-item" href="admin.jsp#suppliers"><span class="ic">🏭</span> Xưởng in đối tác</a>
      <a class="nav-item" href="admin-ncc.jsp"><span class="ic">🏢</span> Nhà cung cấp</a>
      <a class="nav-item active" href="admin-inventory.jsp"><span class="ic">▦</span> Quản lý kho</a>
      <a class="nav-item" href="admin-contracts.jsp"><span class="ic">§</span> Hợp đồng <span class="demo-tag">demo</span></a>
      <a class="nav-item" href="admin.jsp#disputes"><span class="ic">⚠️</span> Tranh chấp</a>
    </div>
    <div class="nav-group">
      <div class="nav-label">Truy cập</div>
      <a class="nav-item" href="admin-users.jsp"><span class="ic">👥</span> Quản lý người dùng</a>
      <a class="nav-item" href="admin-rbac.jsp"><span class="ic">🔐</span> Phân quyền RBAC <span class="demo-tag">demo</span></a>
    </div>
    <div class="nav-group">
      <div class="nav-label">Hệ thống</div>
      <a class="nav-item" href="admin-platform.jsp"><span class="ic">◈</span> Quản lý nền tảng <span class="demo-tag">demo</span></a>
      <a class="nav-item" href="admin-notifications.jsp"><span class="ic">🔔</span> Thông báo</a>
      <a class="nav-item" href="admin.jsp#settings"><span class="ic">⚙️</span> Cấu hình</a>
      <a class="nav-item" href="admin.jsp#logs"><span class="ic">📜</span> Nhật ký hoạt động</a>
    </div>

    <div class="sidebar-foot">
      <div class="avatar">AD</div>
      <div><strong>Quản trị viên</strong><span>PrintKraft Admin</span></div>
    </div>
  </aside>

  <div class="main">
    <div class="topbar">
      <div>
        <h1>Quản lý kho vật tư</h1>
        <div class="sub">Nhập – xuất – điều chỉnh – kiểm kê, lưu lịch sử giao dịch thật</div>
      </div>
      <div class="topbar-right">
        <a class="search-box" href="admin-notifications.jsp" style="text-decoration:none;">🔔 Thông báo hệ thống</a>
        <a class="icon-btn" href="<%= request.getContextPath() %>/Admin/admin.jsp" title="Về bảng điều khiển">▤</a>
      </div>
    </div>

    <div class="content">
      <div id="inventoryAlert"></div>

      <div class="tabs" style="padding:0 0 16px;">
        <div class="tab active" id="tabBtnItems" onclick="switchInventoryTab('items')">Danh mục &amp; giao dịch</div>
        <div class="tab" id="tabBtnRequests" onclick="switchInventoryTab('requests')">Phiếu kho chờ duyệt
          <span class="pill amber" id="reqPendingBadge" hidden><span class="dot"></span>0</span>
        </div>
      </div>

      <div id="tabItemsPane">
      <div class="section-grid">
        <div class="metric-card"><div><div class="metric-title">SKU đang quản lý</div><div class="metric-value num" id="inventorySkuCount">0</div><div class="metric-note">Vật tư đang hoạt động</div></div><div class="metric-icon">▦</div></div>
        <div class="metric-card"><div><div class="metric-title">Cảnh báo tồn thấp</div><div class="metric-value num" id="inventoryLowCount">0</div><div class="metric-note">Khả dụng dưới ngưỡng tối thiểu</div></div><div class="metric-icon amber">!</div></div>
        <div class="metric-card"><div><div class="metric-title">Tổng tồn khả dụng</div><div class="metric-value num" id="inventoryAvailableCount">0</div><div class="metric-note">Đã trừ số lượng đang giữ</div></div><div class="metric-icon green">∑</div></div>
      </div>

      <div class="cols">
        <div class="panel">
          <div class="panel-head">
            <div><h3>Danh mục vật tư</h3><div class="panel-subtitle">Số lượng cập nhật theo từng phiếu kho đã lưu trong database</div></div>
            <div class="inline-actions">
              <button class="btn" type="button" onclick="openInventoryItemForm()">+ Vật tư</button>
              <button class="btn" type="button" onclick="openStockMovement('out')">Xuất kho</button>
              <button class="btn" type="button" onclick="openStockMovement('adjust')">Điều chỉnh</button>
              <button class="btn primary" type="button" onclick="openStockMovement('in')">+ Nhập kho</button>
            </div>
          </div>
          <div class="toolbar">
            <input id="inventorySearch" placeholder="Mã hoặc tên vật tư">
            <select id="inventoryWarehouseFilter"><option value="">Tất cả kho</option></select>
            <select id="inventoryStateFilter">
              <option value="">Đang hoạt động</option>
              <option value="OK">Đủ hàng</option>
              <option value="LOW">Sắp thiếu</option>
              <option value="OUT">Cần nhập</option>
              <option value="INACTIVE">Ngừng sử dụng</option>
            </select>
          </div>
          <div class="table-wrap">
            <table>
              <thead><tr><th>Mã vật tư</th><th>Tên hàng</th><th>Tồn</th><th>Đã giữ</th><th>Khả dụng</th><th>Kho</th><th>Trạng thái</th><th></th></tr></thead>
              <tbody id="inventoryTableBody"></tbody>
            </table>
          </div>
          <div class="table-footer"><span id="inventoryResultCount">0 vật tư</span><span>Tồn khả dụng = Tồn − Đang giữ</span></div>
        </div>

        <div class="panel">
          <div class="panel-head">
            <div><h3>Giao dịch kho gần đây</h3><div class="panel-subtitle">Lưu người thực hiện, thời gian, lý do</div></div>
            <button class="btn" type="button" onclick="openStockMovement('audit')">Kiểm kê</button>
          </div>
          <div id="movementList"><div class="empty-state">Đang tải dữ liệu…</div></div>
        </div>
      </div>
      </div><!-- /tabItemsPane -->

      <div id="tabRequestsPane" hidden>
        <div class="section-grid">
          <div class="metric-card"><div><div class="metric-title">Phiếu chờ duyệt</div><div class="metric-value num" id="reqPending">0</div><div class="metric-note">Cần Admin xử lý</div></div><div class="metric-icon amber">⏳</div></div>
          <div class="metric-card"><div><div class="metric-title">Nhập kho chờ duyệt</div><div class="metric-value num" id="reqPendingIn">0</div><div class="metric-note">Sẽ cộng tồn khi duyệt</div></div><div class="metric-icon green">+</div></div>
          <div class="metric-card"><div><div class="metric-title">Xuất kho chờ duyệt</div><div class="metric-value num" id="reqPendingOut">0</div><div class="metric-note">Kiểm tra tồn khả dụng khi duyệt</div></div><div class="metric-icon">−</div></div>
          <div class="metric-card"><div><div class="metric-title">Đã duyệt / Từ chối</div><div class="metric-value num"><span id="reqApproved">0</span> / <span id="reqRejected">0</span></div><div class="metric-note">Toàn bộ lịch sử phiếu</div></div><div class="metric-icon">✓</div></div>
        </div>

        <div class="panel">
          <div class="panel-head">
            <div><h3>Phiếu kho từ nhân viên</h3><div class="panel-subtitle">Duyệt mới cập nhật tồn kho — dữ liệu thật từ database</div></div>
            <button class="btn" type="button" onclick="loadInventoryRequests()">↻ Tải lại</button>
          </div>
          <div class="toolbar">
            <input id="reqSearch" placeholder="Mã phiếu, người tạo, vật tư…">
            <select id="reqTypeFilter">
              <option value="">Tất cả loại</option>
              <option value="IN">Nhập kho</option>
              <option value="OUT">Xuất kho</option>
              <option value="ADJUST">Điều chỉnh</option>
              <option value="STOCKTAKE">Kiểm kê</option>
            </select>
            <select id="reqStatusFilter">
              <option value="PENDING">Chờ duyệt</option>
              <option value="">Tất cả trạng thái</option>
              <option value="APPROVED">Đã duyệt</option>
              <option value="REJECTED">Từ chối</option>
              <option value="CANCELLED">Đã hủy</option>
            </select>
            <select id="reqWarehouseFilter"><option value="">Tất cả kho</option></select>
            <input id="reqFrom" type="date" title="Từ ngày">
            <input id="reqTo" type="date" title="Đến ngày">
          </div>
          <div class="table-wrap">
            <table>
              <thead><tr><th>Mã phiếu</th><th>Loại</th><th>Người gửi</th><th>Vật tư</th><th>Số lượng</th><th>Kho</th><th>Ngày gửi</th><th>Trạng thái</th><th></th></tr></thead>
              <tbody id="reqTableBody"><tr><td colspan="9"><div class="empty-state">Đang tải dữ liệu…</div></td></tr></tbody>
            </table>
          </div>
          <div class="req-pagination">
            <span id="reqPageInfo">Trang 1</span>
            <button class="mini-btn" type="button" id="reqPrev">‹ Trước</button>
            <button class="mini-btn" type="button" id="reqNext">Sau ›</button>
          </div>
        </div>
      </div><!-- /tabRequestsPane -->
    </div>
  </div>
</div>

<div class="overlay" id="overlay" onclick="closeAll()"></div>

<div class="modal" id="entityModal" aria-hidden="true">
  <div class="modal-box" id="entityModalBox">
    <button class="modal-close" type="button" onclick="closeAll()">✕</button>
    <h3 id="entityModalTitle">Cập nhật dữ liệu</h3>
    <div class="sub" id="entityModalSubtitle"></div>
    <form id="entityForm">
      <div class="form-grid modal-form-grid" id="entityFormFields"></div>
      <div class="modal-actions">
        <button class="btn" type="button" onclick="closeAll()">Hủy</button>
        <button class="btn primary" type="submit" id="entitySubmitButton">Lưu thay đổi</button>
      </div>
    </form>
    <div id="entityInfoContent" hidden></div>
  </div>
</div>

<div class="modal" id="confirmModal" aria-hidden="true">
  <div class="modal-box confirm-box">
    <button class="modal-close" type="button" onclick="closeAll()">✕</button>
    <div class="confirm-icon">!</div>
    <h3 id="confirmTitle">Xác nhận thao tác</h3>
    <div class="sub" id="confirmMessage"></div>
    <div class="modal-actions">
      <button class="btn" type="button" onclick="closeAll()">Hủy</button>
      <button class="btn danger" type="button" id="confirmButton">Xác nhận</button>
    </div>
  </div>
</div>

<div class="modal" id="requestDetailModal" aria-hidden="true">
  <div class="modal-box">
    <button class="modal-close" type="button" onclick="closeAll()">✕</button>
    <h3 id="reqDetailTitle">Chi tiết phiếu kho</h3>
    <div class="sub" id="reqDetailSubtitle"></div>
    <div id="reqDetailBody"></div>
    <div class="modal-actions" id="reqDetailActions"></div>
  </div>
</div>

<div class="modal" id="requestApproveModal" aria-hidden="true">
  <div class="modal-box confirm-box">
    <button class="modal-close" type="button" onclick="closeAll()">✕</button>
    <div class="confirm-icon">✓</div>
    <h3>Duyệt phiếu kho</h3>
    <div class="sub" id="reqApproveMessage"></div>
    <div class="modal-actions">
      <button class="btn" type="button" onclick="closeAll()">Hủy</button>
      <button class="btn primary" type="button" id="reqApproveButton">Duyệt &amp; cập nhật tồn</button>
    </div>
  </div>
</div>

<div class="modal" id="requestRejectModal" aria-hidden="true">
  <div class="modal-box">
    <button class="modal-close" type="button" onclick="closeAll()">✕</button>
    <h3>Từ chối phiếu kho</h3>
    <div class="sub" id="reqRejectSubtitle"></div>
    <form id="reqRejectForm">
      <div class="form-field full-span">
        <label for="reqRejectReason">Lý do từ chối (bắt buộc, tối đa 500 ký tự)</label>
        <textarea id="reqRejectReason" maxlength="500" required placeholder="VD: Số lượng vượt tồn khả dụng, chứng từ không hợp lệ…"></textarea>
      </div>
      <div id="reqRejectError" hidden></div>
      <div class="modal-actions">
        <button class="btn" type="button" onclick="closeAll()">Hủy</button>
        <button class="btn danger" type="submit" id="reqRejectSubmit">Từ chối phiếu</button>
      </div>
    </form>
  </div>
</div>

<div class="toast" id="toast">Đã thực hiện</div>

<script>
  window.PK_ADMIN = {
    ctx: '<%= request.getContextPath() %>',
    csrf: '<%= session.getAttribute("csrfToken") %>'
  };
</script>
<script src="admin-inventory.js"></script>
<script src="admin-inventory-requests.js"></script>
</body>
</html>
