/* Tab "Phiếu kho chờ duyệt" — Admin duyệt/từ chối phiếu do nhân viên kho gửi.
   Dữ liệu thật từ /admin/api/inventory/requests; không localStorage.
   Tồn kho chỉ thay đổi khi backend duyệt thành công (transaction). */
(function () {
  'use strict';

  const PK = window.PK_ADMIN || { ctx: '', csrf: '' };
  const API = PK.ctx + '/admin/api/inventory';

  const state = {
    requests: [],
    stats: { pending: 0, pendingIn: 0, pendingOut: 0, approved: 0, rejected: 0 },
    warehouses: [],
    total: 0,
    page: 1,
    pageSize: 10,
    current: null,
    loaded: false
  };

  const TYPE_LABEL = { IN: 'Nhập kho', OUT: 'Xuất kho', ADJUST: 'Điều chỉnh', STOCKTAKE: 'Kiểm kê' };
  const STATUS = {
    PENDING: ['Chờ duyệt', 'amber'],
    APPROVED: ['Đã duyệt', 'green'],
    REJECTED: ['Từ chối', 'red'],
    CANCELLED: ['Đã hủy', 'gray']
  };

  let searchTimer;

  function el(id) {
    return document.getElementById(id);
  }

  function esc(value) {
    return String(value == null ? '' : value).replace(/[&<>"']/g, ch => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#039;'
    }[ch]));
  }

  function toast(message) {
    if (typeof window.toast === 'function') {
      window.toast(message);
      return;
    }
    const node = el('toast');
    if (!node) return;
    node.textContent = message;
    node.classList.add('show');
    setTimeout(() => node.classList.remove('show'), 2600);
  }

  function pill(label, tone) {
    return '<span class="pill ' + tone + '"><span class="dot"></span>' + esc(label) + '</span>';
  }

  function statusPill(status) {
    const meta = STATUS[status] || [status, 'gray'];
    return pill(meta[0], meta[1]);
  }

  function fmtDate(value) {
    if (!value) return '—';
    const parts = String(value).split(' ');
    if (parts.length < 2) return value;
    const d = parts[0].split('-');
    return d.length === 3 ? d[2] + '/' + d[1] + '/' + d[0] + ' ' + parts[1] : value;
  }

  async function api(path, options) {
    const opts = options || {};
    const res = await fetch(API + path, {
      method: opts.method || 'GET',
      credentials: 'same-origin',
      headers: opts.method === 'POST' ? { 'X-Requested-With': PK.csrf } : {},
      body: opts.body ? new URLSearchParams(opts.body) : null
    });
    let data = {};
    try { data = await res.json(); } catch (e) { data = { error: 'Phản hồi không hợp lệ.' }; }
    if (!res.ok) throw new Error(data.error || 'Không thực hiện được thao tác.');
    return data;
  }

  /* ------------------------------ tabs --------------------------------- */

  window.switchInventoryTab = function (tab) {
    const items = tab !== 'requests';
    el('tabItemsPane').hidden = !items;
    el('tabRequestsPane').hidden = items;
    el('tabBtnItems').classList.toggle('active', items);
    el('tabBtnRequests').classList.toggle('active', !items);
    if (!items && !state.loaded) {
      state.loaded = true;
      initFilters();
      loadInventoryRequests();
    } else if (!items) {
      loadInventoryRequests();
    }
  };

  /* ------------------------------- load -------------------------------- */

  async function loadWarehouses() {
    if (state.warehouses.length) return;
    try {
      const data = await api('/warehouses');
      state.warehouses = Array.isArray(data) ? data : [];
      const select = el('reqWarehouseFilter');
      if (select) {
        select.innerHTML = '<option value="">Tất cả kho</option>'
          + state.warehouses.map(w => '<option value="' + w.id + '">' + esc(w.name)
            + '</option>').join('');
      }
    } catch (error) {
      /* danh mục kho không tải được thì vẫn xem/duyệt phiếu bình thường */
    }
  }

  window.loadInventoryRequests = async function () {
    const body = el('reqTableBody');
    if (!body) return;
    body.innerHTML = '<tr><td colspan="9"><div class="empty-state">Đang tải dữ liệu…</div></td></tr>';
    const params = new URLSearchParams();
    params.set('page', state.page);
    const q = el('reqSearch') ? el('reqSearch').value.trim() : '';
    if (q) params.set('q', q);
    if (el('reqTypeFilter').value) params.set('type', el('reqTypeFilter').value);
    if (el('reqStatusFilter').value) params.set('status', el('reqStatusFilter').value);
    if (el('reqWarehouseFilter').value) params.set('warehouse', el('reqWarehouseFilter').value);
    if (el('reqFrom').value) params.set('from', el('reqFrom').value);
    if (el('reqTo').value) params.set('to', el('reqTo').value);

    try {
      const data = await api('/requests?' + params.toString());
      state.requests = data.requests || [];
      state.stats = data.stats || state.stats;
      state.total = data.total || 0;
      renderStats();
      renderTable();
      renderPagination();
    } catch (error) {
      body.innerHTML = '<tr><td colspan="9"><div class="empty-state"><strong>Không tải được phiếu kho</strong>'
        + esc(error.message) + '</div></td></tr>';
    }
  };

  /* ------------------------------ render ------------------------------- */

  function renderStats() {
    el('reqPending').textContent = state.stats.pending || 0;
    el('reqPendingIn').textContent = state.stats.pendingIn || 0;
    el('reqPendingOut').textContent = state.stats.pendingOut || 0;
    el('reqApproved').textContent = state.stats.approved || 0;
    el('reqRejected').textContent = state.stats.rejected || 0;

    const badge = el('reqPendingBadge');
    if (badge) {
      const pending = state.stats.pending || 0;
      badge.hidden = pending === 0;
      badge.innerHTML = '<span class="dot"></span>' + pending;
    }
  }

  function renderTable() {
    const body = el('reqTableBody');
    if (!body) return;
    if (!state.requests.length) {
      body.innerHTML = '<tr><td colspan="9"><div class="empty-state"><strong>Không có phiếu phù hợp</strong>'
        + 'Thử đổi bộ lọc hoặc chờ nhân viên kho gửi phiếu.</div></td></tr>';
      return;
    }
    body.innerHTML = state.requests.map(r => {
      const actions = '<div class="action-menu">'
        + '<button class="mini-btn" type="button" data-req-detail="' + r.id + '">Chi tiết</button>'
        + (r.status === 'PENDING'
          ? '<button class="mini-btn success" type="button" data-req-approve="' + r.id + '">Duyệt</button>'
            + '<button class="mini-btn danger" type="button" data-req-reject="' + r.id + '">Từ chối</button>'
          : '')
        + '</div>';
      return '<tr>'
        + '<td class="mono"><strong>' + esc(r.code) + '</strong>'
        + (r.referenceCode ? '<div class="table-note">CT: ' + esc(r.referenceCode) + '</div>' : '') + '</td>'
        + '<td>' + esc(TYPE_LABEL[r.type] || r.type) + '</td>'
        + '<td>' + esc(r.createdByName || '—') + '</td>'
        + '<td><strong>' + esc(r.itemCode) + '</strong>'
        + '<div class="table-note">' + esc(r.itemName) + '</div></td>'
        + '<td class="num">' + r.quantity + ' <span class="table-note">' + esc(r.unit) + '</span></td>'
        + '<td>' + esc(r.warehouse || '—') + '</td>'
        + '<td>' + esc(fmtDate(r.createdAt)) + '</td>'
        + '<td>' + statusPill(r.status) + '</td>'
        + '<td>' + actions + '</td></tr>';
    }).join('');
  }

  function renderPagination() {
    const pages = Math.max(1, Math.ceil(state.total / state.pageSize));
    el('reqPageInfo').textContent = 'Trang ' + state.page + '/' + pages + ' · ' + state.total + ' phiếu';
    el('reqPrev').disabled = state.page <= 1;
    el('reqNext').disabled = state.page >= pages;
  }

  /* ------------------------------ detail ------------------------------- */

  async function openDetail(id) {
    try {
      const data = await api('/requests/detail?id=' + encodeURIComponent(id));
      if (!data.request) {
        toast('Không tìm thấy phiếu.');
        return;
      }
      const r = data.request;
      state.current = r;
      const typeLabel = TYPE_LABEL[r.type] || r.type;
      const qtyLabel = (r.type === 'ADJUST' || r.type === 'STOCKTAKE')
        ? 'Số tồn thực tế' : 'Số lượng yêu cầu';

      el('reqDetailTitle').textContent = 'Phiếu ' + r.code;
      el('reqDetailSubtitle').textContent = typeLabel + ' · ' + statusText(r.status);

      const rows = [
        ['Mã phiếu', r.code],
        ['Loại phiếu', typeLabel],
        ['Trạng thái', statusText(r.status)],
        ['Người tạo', r.createdByName],
        ['Thời gian tạo', fmtDate(r.createdAt)],
        ['Vật tư', r.itemCode + ' — ' + r.itemName],
        ['Kho', r.warehouse || '—'],
        [qtyLabel, r.quantity + ' ' + (r.unit || '')],
        ['Đơn giá nhập', r.unitCost ? Number(r.unitCost).toLocaleString('vi-VN') + 'đ' : '—'],
        ['Tồn hiện tại', r.onHand + ' ' + (r.unit || '')],
        ['Đang giữ', r.reserved],
        ['Khả dụng', r.available],
        ['Lý do', r.reason || '—'],
        ['Ghi chú', r.note || '—'],
        ['Mã chứng từ', r.referenceCode || '—'],
        ['Người duyệt', r.reviewedByName || '—'],
        ['Thời gian duyệt', fmtDate(r.reviewedAt)],
        ['Tồn sau khi duyệt', r.resultingQty == null ? '—' : r.resultingQty]
      ];
      if (r.type === 'ADJUST' || r.type === 'STOCKTAKE') {
        rows.splice(8, 0, ['Chênh lệch so với hệ thống',
          (r.quantity - r.onHand > 0 ? '+' : '') + (r.quantity - r.onHand) + ' ' + (r.unit || '')]);
      }

      let html = '<div class="detail-grid">' + rows.map(row =>
        '<div><span>' + esc(row[0]) + '</span><b>' + esc(row[1]) + '</b></div>').join('') + '</div>';

      if (r.type === 'OUT') {
        html += '<div class="alert" style="margin-top:8px;"><strong>Kiểm tra xuất kho:</strong> cần '
          + r.quantity + ', khả dụng ' + r.available
          + (r.quantity > r.available ? ' — KHÔNG đủ tồn khả dụng, duyệt sẽ bị từ chối.' : ' — đủ điều kiện.')
          + '</div>';
      }
      if (r.status === 'REJECTED' && r.rejectReason) {
        html += '<div class="alert" style="margin-top:8px;"><strong>Lý do từ chối:</strong> '
          + esc(r.rejectReason) + '</div>';
      }

      el('reqDetailBody').innerHTML = html;
      el('reqDetailActions').innerHTML = (r.status === 'PENDING'
        ? '<button class="btn danger" type="button" data-req-reject="' + r.id + '">Từ chối</button>'
          + '<button class="btn primary" type="button" data-req-approve="' + r.id + '">Duyệt phiếu</button>'
        : '')
        + '<button class="btn" type="button" onclick="closeAll()">Đóng</button>';

      document.getElementById('overlay').classList.add('show');
      const modal = el('requestDetailModal');
      modal.classList.add('show');
      modal.setAttribute('aria-hidden', 'false');
    } catch (error) {
      toast(error.message);
    }
  }

  function statusText(status) {
    const meta = STATUS[status] || [status, 'gray'];
    return meta[0];
  }

  /* ------------------------------- approve ----------------------------- */

  function impactText(r) {
    if (r.type === 'IN') {
      return 'Tồn ' + r.itemCode + ' sẽ TĂNG ' + r.quantity + ': ' + r.onHand
        + ' → ' + (r.onHand + r.quantity) + ' ' + (r.unit || '') + '.';
    }
    if (r.type === 'OUT') {
      return 'Tồn ' + r.itemCode + ' sẽ GIẢM ' + r.quantity + ': ' + r.onHand
        + ' → ' + (r.onHand - r.quantity) + ' ' + (r.unit || '')
        + '. Khả dụng hiện tại: ' + r.available + '.'
        + (r.quantity > r.available ? ' Không đủ tồn khả dụng — backend sẽ từ chối duyệt.' : '');
    }
    return 'Đặt tồn thực tế của ' + r.itemCode + ' thành ' + r.quantity + ' ' + (r.unit || '')
      + ' (hiện tại ' + r.onHand + '). Không được thấp hơn số đang giữ (' + r.reserved + ').';
  }

  async function fetchRequest(id) {
    const data = await api('/requests/detail?id=' + encodeURIComponent(id));
    if (!data.request) throw new Error('Không tìm thấy phiếu.');
    return data.request;
  }

  async function openApprove(id) {
    try {
      const r = await fetchRequest(id);
      state.current = r;
      if (r.status !== 'PENDING') {
        toast('Phiếu đã được xử lý.');
        return;
      }
      el('reqApproveMessage').textContent = impactText(r);
      const button = el('reqApproveButton');
      button.disabled = false;
      button.textContent = 'Duyệt & cập nhật tồn';
      button.onclick = () => confirmApprove(r.id);
      document.getElementById('overlay').classList.add('show');
      const modal = el('requestApproveModal');
      modal.classList.add('show');
      modal.setAttribute('aria-hidden', 'false');
    } catch (error) {
      toast(error.message);
    }
  }

  async function confirmApprove(id) {
    const button = el('reqApproveButton');
    button.disabled = true;
    button.textContent = 'Đang duyệt…';
    try {
      const res = await api('/requests/approve', {
        method: 'POST', body: { requestId: id }
      });
      closeAll();
      toast(res.message || 'Đã duyệt phiếu.');
      await loadInventoryRequests();
      if (typeof window.refreshInventoryData === 'function') window.refreshInventoryData();
    } catch (error) {
      closeAll();
      toast(error.message);
    } finally {
      button.disabled = false;
      button.textContent = 'Duyệt & cập nhật tồn';
    }
  }

  /* ------------------------------- reject ------------------------------ */

  async function openReject(id) {
    try {
      const r = await fetchRequest(id);
      state.current = r;
      if (r.status !== 'PENDING') {
        toast('Phiếu đã được xử lý.');
        return;
      }
      el('reqRejectSubtitle').textContent = 'Phiếu ' + r.code + ' · ' + r.itemCode
        + ' · ' + r.createdByName;
      el('reqRejectReason').value = '';
      el('reqRejectError').hidden = true;
      el('reqRejectError').innerHTML = '';
      const button = el('reqRejectSubmit');
      button.disabled = false;
      button.textContent = 'Từ chối phiếu';
      document.getElementById('overlay').classList.add('show');
      const modal = el('requestRejectModal');
      modal.classList.add('show');
      modal.setAttribute('aria-hidden', 'false');
      el('reqRejectReason').focus();
    } catch (error) {
      toast(error.message);
    }
  }

  async function submitReject(event) {
    event.preventDefault();
    const reason = el('reqRejectReason').value.trim();
    const errorHost = el('reqRejectError');
    if (!reason) {
      errorHost.hidden = false;
      errorHost.innerHTML = '<div class="alert" style="margin:0 0 10px;">Vui lòng nhập lý do từ chối.</div>';
      return;
    }
    if (!state.current) return;
    const button = el('reqRejectSubmit');
    button.disabled = true;
    button.textContent = 'Đang gửi…';
    try {
      const res = await api('/requests/reject', {
        method: 'POST', body: { requestId: state.current.id, reason: reason }
      });
      closeAll();
      toast(res.message || 'Đã từ chối phiếu.');
      await loadInventoryRequests();
    } catch (error) {
      errorHost.hidden = false;
      errorHost.innerHTML = '<div class="alert" style="margin:0 0 10px;">' + esc(error.message) + '</div>';
    } finally {
      button.disabled = false;
      button.textContent = 'Từ chối phiếu';
    }
  }

  /* -------------------------------- init ------------------------------- */

  function initFilters() {
    loadWarehouses();
    el('reqSearch').addEventListener('input', () => {
      clearTimeout(searchTimer);
      searchTimer = setTimeout(() => {
        state.page = 1;
        loadInventoryRequests();
      }, 280);
    });
    ['reqTypeFilter', 'reqStatusFilter', 'reqWarehouseFilter', 'reqFrom', 'reqTo'].forEach(id => {
      el(id).addEventListener('change', () => {
        state.page = 1;
        loadInventoryRequests();
      });
    });
    el('reqPrev').addEventListener('click', () => {
      if (state.page > 1) {
        state.page--;
        loadInventoryRequests();
      }
    });
    el('reqNext').addEventListener('click', () => {
      state.page++;
      loadInventoryRequests();
    });
    el('reqRejectForm').addEventListener('submit', submitReject);
  }

  document.addEventListener('click', event => {
    const detail = event.target.closest('[data-req-detail]');
    if (detail) { openDetail(detail.getAttribute('data-req-detail')); return; }
    const approve = event.target.closest('[data-req-approve]');
    if (approve) { openApprove(approve.getAttribute('data-req-approve')); return; }
    const reject = event.target.closest('[data-req-reject]');
    if (reject) { openReject(reject.getAttribute('data-req-reject')); }
  });
})();
