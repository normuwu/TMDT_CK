/* Quản lý kho vật tư — toàn bộ dữ liệu đọc/ghi qua /admin/api/inventory.
   Không dùng localStorage, không có dữ liệu mẫu. */
(function () {
  'use strict';

  const PK = window.PK_ADMIN || { ctx: '', csrf: '' };
  const API = PK.ctx + '/admin/api/inventory';

  const state = {
    items: [],
    warehouses: [],
    movements: [],
    stats: { skuCount: 0, lowCount: 0, availableTotal: 0 },
    loading: false
  };

  let toastTimer;
  let searchTimer;
  let confirmHandler = null;

  /* ---------------------------- UI helpers ---------------------------- */

  window.toast = function (message) {
    const el = document.getElementById('toast');
    if (!el) return;
    el.textContent = message;
    el.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove('show'), 2600);
  };

  window.closeAll = function () {
    document.querySelectorAll('.modal, .overlay').forEach(el => el.classList.remove('show'));
    document.querySelectorAll('.modal').forEach(el => el.setAttribute('aria-hidden', 'true'));
    confirmHandler = null;
  };

  function showModal(id) {
    const modal = document.getElementById(id);
    document.getElementById('overlay').classList.add('show');
    modal.classList.add('show');
    modal.setAttribute('aria-hidden', 'false');
  }

  function escapeHtml(value) {
    return String(value == null ? '' : value).replace(/[&<>"']/g, ch => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#039;'
    }[ch]));
  }

  function normalize(value) {
    return String(value == null ? '' : value).toLocaleLowerCase('vi')
      .normalize('NFD').replace(/[\u0300-\u036f]/g, '').replace(/đ/g, 'd');
  }

  function pill(status, tone) {
    return '<span class="pill ' + (tone || 'gray') + '"><span class="dot"></span>'
      + escapeHtml(status) + '</span>';
  }

  function emptyRow(columns, title, detail) {
    return '<tr><td colspan="' + columns + '"><div class="empty-state"><strong>'
      + escapeHtml(title) + '</strong>' + escapeHtml(detail) + '</div></td></tr>';
  }

  function field(label, control, full) {
    return '<div class="form-field' + (full ? ' full-span' : '') + '"><label>' + label
      + '</label>' + control + '</div>';
  }

  function input(name, value, type, attrs) {
    return '<input type="' + (type || 'text') + '" name="' + name + '" value="'
      + escapeHtml(value == null ? '' : value) + '" ' + (attrs || '') + '>';
  }

  function select(name, options, selected, attrs) {
    return '<select name="' + name + '" ' + (attrs || '') + '>'
      + options.map(option => {
        const value = typeof option === 'string' ? option : option.value;
        const label = typeof option === 'string' ? option : option.label;
        return '<option value="' + escapeHtml(value) + '"'
          + (String(value) === String(selected) ? ' selected' : '') + '>'
          + escapeHtml(label) + '</option>';
      }).join('') + '</select>';
  }

  function openEntityModal(cfg) {
    document.getElementById('entityModalTitle').textContent = cfg.title;
    document.getElementById('entityModalSubtitle').textContent = cfg.subtitle || '';
    document.getElementById('entityFormFields').innerHTML = cfg.fields
      + '<div class="form-field full-span" id="formError" hidden></div>';
    document.getElementById('entitySubmitButton').textContent = cfg.submitText || 'Lưu thay đổi';
    document.getElementById('entitySubmitButton').disabled = false;
    document.getElementById('entityForm').hidden = false;
    document.getElementById('entityInfoContent').hidden = true;
    document.getElementById('entityForm').onsubmit = event => {
      event.preventDefault();
      cfg.onSubmit(new FormData(event.currentTarget), event.currentTarget);
    };
    showModal('entityModal');
  }

  function openInfoModal(title, subtitle, content) {
    document.getElementById('entityModalTitle').textContent = title;
    document.getElementById('entityModalSubtitle').textContent = subtitle || '';
    document.getElementById('entityForm').hidden = true;
    const host = document.getElementById('entityInfoContent');
    host.hidden = false;
    host.innerHTML = content
      + '<div class="modal-actions"><button class="btn primary" type="button" onclick="closeAll()">Đóng</button></div>';
    showModal('entityModal');
  }

  function confirmAction(title, message, action, buttonText) {
    document.getElementById('confirmTitle').textContent = title;
    document.getElementById('confirmMessage').textContent = message;
    const button = document.getElementById('confirmButton');
    button.textContent = buttonText || 'Xác nhận';
    confirmHandler = action;
    button.onclick = () => {
      const handler = confirmHandler;
      closeAll();
      if (handler) handler();
    };
    showModal('confirmModal');
  }

  function showFormError(message) {
    const el = document.getElementById('formError');
    if (!el) { toast(message); return; }
    el.hidden = false;
    el.innerHTML = '<div class="alert" style="margin:0;">' + escapeHtml(message) + '</div>';
  }

  /* ------------------------------- API -------------------------------- */

  async function request(path, options) {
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

  function currentFilters() {
    return {
      q: (document.getElementById('inventorySearch') || {}).value || '',
      warehouse: (document.getElementById('inventoryWarehouseFilter') || {}).value || '',
      state: (document.getElementById('inventoryStateFilter') || {}).value || ''
    };
  }

  async function loadItems() {
    const f = currentFilters();
    const params = new URLSearchParams();
    if (f.q.trim()) params.set('q', f.q.trim());
    if (f.warehouse) params.set('warehouse', f.warehouse);
    if (f.state) params.set('state', f.state);

    const data = await request('/items?' + params.toString());
    state.items = data.items || [];
    state.warehouses = data.warehouses || [];
    state.stats = data.stats || state.stats;
    renderWarehouseOptions();
    renderInventory();
  }

  async function loadMovements() {
    const data = await request('/movements?limit=20');
    state.movements = data.items || [];
    renderMovements();
  }

  /** Cho module phiếu kho (file JS riêng) gọi lại sau khi Admin duyệt. */
  window.refreshInventoryData = function () {
    loadItems().catch(() => {});
    loadMovements().catch(() => {});
  };

  function loadAll() {
    Promise.all([loadItems(), loadMovements()]).catch(error => {
      toast(error.message || 'Không tải được dữ liệu kho.');
      const body = document.getElementById('inventoryTableBody');
      if (body) body.innerHTML = emptyRow(8, 'Không tải được dữ liệu', 'Kiểm tra kết nối database rồi thử lại.');
    });
  }

  /* ----------------------------- Rendering ---------------------------- */

  function renderWarehouseOptions() {
    const filter = document.getElementById('inventoryWarehouseFilter');
    if (filter) {
      const previous = filter.value;
      filter.innerHTML = '<option value="">Tất cả kho</option>'
        + state.warehouses.filter(w => w.status === 'ACTIVE').map(w =>
          '<option value="' + w.id + '">' + escapeHtml(w.name) + '</option>').join('');
      filter.value = previous;
    }
  }

  function statePill(item) {
    if (item.status === 'INACTIVE') return pill('Ngừng sử dụng', 'gray');
    if (item.state === 'OUT') return pill('Cần nhập', 'red');
    if (item.state === 'LOW') return pill('Sắp thiếu', 'amber');
    return pill('Đủ hàng', 'green');
  }

  window.renderInventory = function () {
    const body = document.getElementById('inventoryTableBody');
    if (!body) return;

    document.getElementById('inventorySkuCount').textContent = state.stats.skuCount || 0;
    document.getElementById('inventoryLowCount').textContent = state.stats.lowCount || 0;
    document.getElementById('inventoryAvailableCount').textContent = state.stats.availableTotal || 0;
    document.getElementById('inventoryResultCount').textContent = state.items.length + ' vật tư';

    const alertHost = document.getElementById('inventoryAlert');
    if (alertHost) {
      alertHost.innerHTML = (state.stats.lowCount > 0)
        ? '<div class="alert"><strong>' + state.stats.lowCount + ' vật tư dưới ngưỡng tồn tối thiểu.</strong>'
          + ' Ưu tiên tạo phiếu nhập kho cho các vật tư này.'
          + '<a onclick="openStockMovement(\'in\')">Nhập kho ngay</a></div>'
        : '';
    }

    if (!state.items.length) {
      body.innerHTML = emptyRow(8, 'Chưa có vật tư phù hợp',
        'Thêm vật tư mới hoặc đổi bộ lọc/từ khóa.');
      return;
    }

    body.innerHTML = state.items.map(item => {
      const disabled = item.status === 'INACTIVE';
      return '<tr>'
        + '<td class="mono"><strong>' + escapeHtml(item.code) + '</strong>'
        + '<div class="table-note">' + escapeHtml(item.category || 'Chưa phân nhóm') + '</div></td>'
        + '<td><strong>' + escapeHtml(item.name) + '</strong>'
        + '<div class="table-note">Đơn vị: ' + escapeHtml(item.unit)
        + (item.note ? ' · ' + escapeHtml(item.note) : '') + '</div></td>'
        + '<td class="num">' + item.onHand + '</td>'
        + '<td class="num">' + item.reserved + '</td>'
        + '<td class="num"><strong>' + item.available + '</strong>'
        + '<div class="table-note">Tối thiểu ' + item.minStock + '</div></td>'
        + '<td>' + escapeHtml(item.warehouse) + '</td>'
        + '<td>' + statePill(item) + '</td>'
        + '<td><div class="action-menu">'
        + (disabled
          ? '<span class="table-note">Đã ngừng sử dụng</span>'
          : '<button class="mini-btn" onclick="editInventoryItem(' + item.itemId + ')">Sửa</button>'
            + '<button class="mini-btn success" onclick="openQuickMovement(' + item.itemId + ', \'in\')">Nhập</button>'
            + '<button class="mini-btn warning" onclick="openQuickMovement(' + item.itemId + ', \'out\')">Xuất</button>'
            + '<button class="mini-btn" onclick="openItemHistory(' + item.itemId + ')">Lịch sử</button>'
            + '<button class="mini-btn danger" onclick="deactivateInventoryItem(' + item.itemId + ')">Ngừng</button>')
        + '</div></td></tr>';
    }).join('');
  };

  const movementLabels = {
    IN: ['Nhập kho', 'green'],
    OUT: ['Xuất kho', 'red'],
    ADJUST: ['Điều chỉnh', 'amber'],
    STOCKTAKE: ['Kiểm kê', 'blue']
  };

  function renderMovements() {
    const host = document.getElementById('movementList');
    if (!host) return;
    if (!state.movements.length) {
      host.innerHTML = '<div class="empty-state"><strong>Chưa có giao dịch</strong>'
        + 'Tạo phiếu nhập/xuất kho để bắt đầu lưu lịch sử.</div>';
      return;
    }
    host.innerHTML = state.movements.map(m => {
      const meta = movementLabels[m.type] || [m.type, 'gray'];
      const delta = m.quantity > 0 ? '+' + m.quantity : String(m.quantity);
      return '<div class="activity-item">'
        + '<span class="activity-mark ' + (meta[1] === 'red' ? 'red' : meta[1] === 'amber' ? 'amber' : meta[1] === 'green' ? 'green' : '') + '"></span>'
        + '<div style="flex:1;">'
        + '<strong>' + escapeHtml(m.code) + ' · ' + escapeHtml(meta[0]) + ' ' + delta + '</strong>'
        + '<span>' + escapeHtml(m.name) + ' · ' + m.before + ' → ' + m.after
        + ' · ' + escapeHtml(m.performedBy || '') + '</span>'
        + '<span>' + escapeHtml(m.createdAt) + (m.reason ? ' · ' + escapeHtml(m.reason) : '')
        + (m.referenceCode ? ' · Phiếu ' + escapeHtml(m.referenceCode) : '') + '</span>'
        + '</div></div>';
    }).join('');
  }

  /* ------------------------------ Forms ------------------------------- */

  function warehouseOptions(selected) {
    return state.warehouses.filter(w => w.status === 'ACTIVE').map(w => ({
      value: w.id, label: w.name
    }));
  }

  window.openInventoryItemForm = function () {
    openEntityModal({
      title: 'Thêm vật tư mới',
      subtitle: 'Vật tư tiêu hao cho sản xuất (không phải tồn thành phẩm)',
      fields:
        field('Mã vật tư', input('code', '', 'text', 'required maxlength="40" placeholder="VD: RESIN-GREY-1L"')) +
        field('Tên vật tư', input('name', '', 'text', 'required maxlength="150"')) +
        field('Nhóm vật tư', input('category', '', 'text', 'maxlength="80" placeholder="VD: Nhựa in"')) +
        field('Đơn vị', input('unit', 'cái', 'text', 'required maxlength="30"')) +
        field('Kho', select('warehouseId', warehouseOptions(), '', 'required')) +
        field('Tồn tối thiểu', input('minStock', 0, 'number', 'min="0" required')) +
        field('Tồn tối đa (không bắt buộc)', input('maxStock', '', 'number', 'min="0"')) +
        field('Số lượng tồn đầu kỳ', input('initialQuantity', 0, 'number', 'min="0"')) +
        field('Ghi chú', input('note', '', 'text', 'maxlength="500"'), true),
      submitText: 'Tạo vật tư',
      onSubmit: async (data, form) => {
        try {
          setBusy(form, true);
          const res = await request('/items', { method: 'POST', body: formToObject(data) });
          closeAll();
          toast(res.message || 'Đã thêm vật tư.');
          loadAll();
        } catch (error) {
          showFormError(error.message);
          setBusy(form, false);
        }
      }
    });
  };

  window.editInventoryItem = function (itemId) {
    const item = state.items.find(i => i.itemId === itemId);
    if (!item) return;
    openEntityModal({
      title: 'Sửa vật tư ' + item.code,
      subtitle: 'Không sửa số lượng tại đây — dùng phiếu nhập/xuất/điều chỉnh để có lịch sử',
      fields:
        field('Mã vật tư', '<input type="text" value="' + escapeHtml(item.code) + '" disabled>') +
        field('Tên vật tư', input('name', item.name, 'text', 'required maxlength="150"')) +
        field('Nhóm vật tư', input('category', item.category || '', 'text', 'maxlength="80"')) +
        field('Đơn vị', input('unit', item.unit, 'text', 'required maxlength="30"')) +
        field('Kho', select('warehouseId', warehouseOptions(), item.warehouseId, 'required')) +
        field('Tồn tối thiểu', input('minStock', item.minStock, 'number', 'min="0" required')) +
        field('Tồn tối đa (không bắt buộc)', input('maxStock', item.maxStock || '', 'number', 'min="0"')) +
        field('Ghi chú', input('note', item.note || '', 'text', 'maxlength="500"'), true),
      submitText: 'Lưu thay đổi',
      onSubmit: async (data, form) => {
        const payload = formToObject(data);
        payload.itemId = item.itemId;
        payload.code = item.code;
        try {
          setBusy(form, true);
          const res = await request('/items/update', { method: 'POST', body: payload });
          closeAll();
          toast(res.message || 'Đã cập nhật vật tư.');
          loadAll();
        } catch (error) {
          showFormError(error.message);
          setBusy(form, false);
        }
      }
    });
  };

  window.deactivateInventoryItem = function (itemId) {
    const item = state.items.find(i => i.itemId === itemId);
    if (!item) return;
    confirmAction('Ngừng sử dụng vật tư',
      'Vật tư "' + item.code + ' — ' + item.name + '" sẽ không dùng cho phiếu kho mới. '
      + 'Lịch sử giao dịch vẫn được giữ lại.',
      async () => {
        try {
          const res = await request('/items/deactivate', {
            method: 'POST', body: { itemId: item.itemId }
          });
          toast(res.message || 'Đã ngừng sử dụng vật tư.');
          loadAll();
        } catch (error) {
          toast(error.message);
        }
      }, 'Ngừng sử dụng');
  };

  window.openQuickMovement = function (itemId, mode) {
    openStockMovement(mode, itemId);
  };

  const movementConfig = {
    in: {
      title: 'Tạo phiếu nhập kho', subtitle: 'Cộng tồn thực tế và ghi lịch sử giao dịch',
      endpoint: '/stock-in', quantityLabel: 'Số lượng nhập', showCost: true,
      reasonLabel: 'Lý do / nhà cung cấp', requireReason: false
    },
    out: {
      title: 'Tạo phiếu xuất kho', subtitle: 'Chỉ được xuất trong phạm vi tồn khả dụng',
      endpoint: '/stock-out', quantityLabel: 'Số lượng xuất', showCost: false,
      reasonLabel: 'Lý do xuất kho', requireReason: false
    },
    adjust: {
      title: 'Điều chỉnh tồn kho', subtitle: 'Nhập số tồn THỰC TẾ sau điều chỉnh',
      endpoint: '/adjust', quantityLabel: 'Tồn thực tế sau điều chỉnh', showCost: false,
      reasonLabel: 'Lý do điều chỉnh (bắt buộc)', requireReason: true
    },
    audit: {
      title: 'Kiểm kê kho', subtitle: 'Ghi nhận số đếm thực tế và chênh lệch',
      endpoint: '/stocktake', quantityLabel: 'Số đếm thực tế', showCost: false,
      reasonLabel: 'Ghi chú kiểm kê (bắt buộc)', requireReason: true
    }
  };

  window.openStockMovement = function (mode, presetItemId) {
    const cfg = movementConfig[mode] || movementConfig.in;
    const options = state.items.filter(i => i.status === 'ACTIVE').map(i => ({
      value: i.itemId,
      label: i.code + ' — ' + i.name + ' (khả dụng ' + i.available + ')'
    }));
    if (!options.length) {
      toast('Chưa có vật tư đang hoạt động để lập phiếu.');
      return;
    }
    openEntityModal({
      title: cfg.title,
      subtitle: cfg.subtitle,
      fields:
        field('Vật tư', select('itemId', options, presetItemId || '', 'required'), true) +
        field(cfg.quantityLabel, input('quantity', '', 'number',
          'min="' + (mode === 'adjust' || mode === 'audit' ? '0' : '1') + '" required')) +
        (cfg.showCost ? field('Đơn giá nhập (VNĐ, không bắt buộc)',
          input('unitCost', '', 'number', 'min="0"')) : '') +
        field('Số phiếu / tham chiếu', input('referenceCode', '', 'text', 'maxlength="50"')) +
        field(cfg.reasonLabel, input('reason', '', 'text',
          'maxlength="255"' + (cfg.requireReason ? ' required' : '')), true) +
        field('Ghi chú', input('note', '', 'text', 'maxlength="500"'), true),
      submitText: 'Lưu phiếu',
      onSubmit: async (data, form) => {
        const payload = formToObject(data);
        const item = state.items.find(i => String(i.itemId) === String(payload.itemId));
        if (mode === 'out' && item && Number(payload.quantity) > item.available) {
          showFormError('Không thể xuất ' + payload.quantity + ' — chỉ còn '
            + item.available + ' khả dụng.');
          return;
        }
        try {
          setBusy(form, true);
          const res = await request(cfg.endpoint, { method: 'POST', body: payload });
          closeAll();
          toast(res.message || 'Đã ghi nhận giao dịch kho.');
          loadAll();
        } catch (error) {
          showFormError(error.message);
          setBusy(form, false);
        }
      }
    });
  };

  window.openItemHistory = async function (itemId) {
    try {
      const data = await request('/movements?limit=50&itemId=' + itemId);
      const rows = data.items || [];
      const content = rows.length
        ? rows.map(m => {
          const meta = movementLabels[m.type] || [m.type, 'gray'];
          const delta = m.quantity > 0 ? '+' + m.quantity : String(m.quantity);
          return '<div class="activity-item"><span class="activity-mark"></span><div>'
            + '<strong>' + escapeHtml(meta[0]) + ' ' + delta + ' · ' + m.before + ' → ' + m.after + '</strong>'
            + '<span>' + escapeHtml(m.createdAt) + ' · ' + escapeHtml(m.performedBy || '') + '</span>'
            + '<span>' + escapeHtml(m.reason || 'Không ghi lý do')
            + (m.referenceCode ? ' · Phiếu ' + escapeHtml(m.referenceCode) : '') + '</span>'
            + '</div></div>';
        }).join('')
        : '<div class="empty-state">Vật tư này chưa có giao dịch kho.</div>';
      openInfoModal('Lịch sử giao dịch kho', 'Tối đa 50 giao dịch gần nhất', content);
    } catch (error) {
      toast(error.message);
    }
  };

  /* ----------------------------- Utilities ---------------------------- */

  function formToObject(formData) {
    const obj = {};
    formData.forEach((value, key) => { obj[key] = value; });
    return obj;
  }

  function setBusy(form, busy) {
    const button = form.querySelector('button[type="submit"]');
    if (button) {
      button.disabled = busy;
      if (busy) button.dataset.label = button.textContent;
      button.textContent = busy ? 'Đang lưu…' : (button.dataset.label || 'Lưu thay đổi');
    }
  }

  document.addEventListener('DOMContentLoaded', () => {
    const search = document.getElementById('inventorySearch');
    if (search) {
      search.addEventListener('input', () => {
        clearTimeout(searchTimer);
        searchTimer = setTimeout(() => {
          loadItems().catch(error => toast(error.message));
        }, 280);
      });
    }
    const warehouse = document.getElementById('inventoryWarehouseFilter');
    const stateFilter = document.getElementById('inventoryStateFilter');
    [warehouse, stateFilter].forEach(el => {
      if (el) el.addEventListener('change', () => loadItems().catch(error => toast(error.message)));
    });
    loadAll();
  });
})();
