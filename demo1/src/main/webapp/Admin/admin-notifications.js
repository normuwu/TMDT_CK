/* Thông báo admin — dữ liệu thật từ /admin/api/notifications.
   Không còn seed data/localStorage; trạng thái gửi email lấy từ database. */
(function () {
  'use strict';

  const PK = window.PK_ADMIN || { ctx: '', csrf: '' };
  const API = PK.ctx + '/admin/api/notifications';

  const state = { items: [], counts: { sent: 0, scheduled: 0, draft: 0 }, audiences: [] };
  let toastTimer;
  let confirmHandler = null;

  const statusMeta = {
    DRAFT: ['Bản nháp', 'gray'],
    SCHEDULED: ['Đã lên lịch', 'blue'],
    SENT: ['Đã gửi', 'green']
  };
  const channelLabel = { IN_APP: 'In-app', EMAIL: 'Email', IN_APP_EMAIL: 'In-app + Email' };
  const audienceLabel = {
    ALL: 'Tất cả người dùng', CUSTOMER: 'Khách hàng',
    SELLER: 'Xưởng in / Nhà cung cấp', ADMIN: 'Quản trị viên'
  };
  const levelLabel = { INFO: 'Thông tin', WARNING: 'Cảnh báo', URGENT: 'Khẩn cấp' };

  /* ---------------------------- UI helpers ---------------------------- */

  window.toast = function (message) {
    const el = document.getElementById('toast');
    if (!el) return;
    el.textContent = message;
    el.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => el.classList.remove('show'), 2800);
  };

  window.closeAll = function () {
    document.querySelectorAll('.modal, .overlay').forEach(el => el.classList.remove('show'));
    document.querySelectorAll('.modal').forEach(el => el.setAttribute('aria-hidden', 'true'));
    confirmHandler = null;
  };

  function showModal(id) {
    document.getElementById('overlay').classList.add('show');
    const modal = document.getElementById(id);
    modal.classList.add('show');
    modal.setAttribute('aria-hidden', 'false');
  }

  function escapeHtml(value) {
    return String(value == null ? '' : value).replace(/[&<>"']/g, ch => ({
      '&': '&amp;', '<': '&lt;', '>': '&gt;', '"': '&quot;', "'": '&#039;'
    }[ch]));
  }

  function pill(label, tone) {
    return '<span class="pill ' + (tone || 'gray') + '"><span class="dot"></span>'
      + escapeHtml(label) + '</span>';
  }

  function field(label, control, full) {
    return '<div class="form-field' + (full ? ' full-span' : '') + '"><label>' + label
      + '</label>' + control + '</div>';
  }

  function input(name, value, type, attrs) {
    return '<input type="' + (type || 'text') + '" name="' + name + '" value="'
      + escapeHtml(value == null ? '' : value) + '" ' + (attrs || '') + '>';
  }

  function select(name, options, selected) {
    return '<select name="' + name + '">' + options.map(option =>
      '<option value="' + escapeHtml(option.value) + '"'
      + (String(option.value) === String(selected) ? ' selected' : '') + '>'
      + escapeHtml(option.label) + '</option>').join('') + '</select>';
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

  async function loadAll() {
    try {
      const data = await request('/list');
      state.items = data.items || [];
      state.counts = data.counts || state.counts;
      state.audiences = data.audiences || [];
      renderCounts();
      renderAudienceLabels();
      renderNotifications();
    } catch (error) {
      toast(error.message || 'Không tải được thông báo.');
      const host = document.getElementById('notificationList');
      if (host) {
        host.innerHTML = '<div class="empty-state"><strong>Không tải được dữ liệu</strong>'
          + escapeHtml(error.message || '') + '</div>';
      }
    }
  }

  /* ----------------------------- Rendering ---------------------------- */

  function renderCounts() {
    document.getElementById('sentNotificationCount').textContent = state.counts.sent || 0;
    document.getElementById('scheduledNotificationCount').textContent = state.counts.scheduled || 0;
    document.getElementById('draftNotificationCount').textContent = state.counts.draft || 0;
  }

  function renderAudienceLabels() {
    const total = state.audiences.reduce((sum, a) => sum + a.count, 0);
    const byRole = {};
    state.audiences.forEach(a => { byRole[a.role] = a.count; });
    const select = document.getElementById('notificationAudience');
    if (!select) return;
    const current = select.value;
    select.innerHTML =
      '<option value="ALL">Tất cả người dùng (' + total + ')</option>'
      + '<option value="CUSTOMER">Khách hàng (' + (byRole.CUSTOMER || 0) + ')</option>'
      + '<option value="SELLER">Nhà cung cấp / Xưởng in (' + (byRole.SELLER || 0) + ')</option>'
      + '<option value="ADMIN">Quản trị viên (' + (byRole.ADMIN || 0) + ')</option>';
    select.value = current || 'ALL';
  }

  window.renderNotifications = function () {
    const host = document.getElementById('notificationList');
    if (!host) return;
    const keyword = (document.getElementById('notificationSearch').value || '')
      .toLocaleLowerCase('vi').trim();
    const status = document.getElementById('notificationStatusFilter').value;

    const rows = state.items.filter(row => {
      const matchesText = !keyword || String(row.title).toLocaleLowerCase('vi').indexOf(keyword) >= 0;
      const matchesStatus = !status || row.status === status;
      return matchesText && matchesStatus;
    });

    if (!rows.length) {
      host.innerHTML = '<div class="empty-state"><strong>Chưa có thông báo phù hợp</strong>'
        + 'Soạn thông báo mới hoặc đổi bộ lọc.</div>';
      return;
    }

    host.innerHTML = rows.map(row => {
      const meta = statusMeta[row.status] || [row.status, 'gray'];
      const actions = [];
      if (row.status === 'DRAFT') {
        actions.push('<button class="mini-btn" onclick="editNotification(' + row.id + ')">Sửa</button>');
        actions.push('<button class="mini-btn success" onclick="sendNotification(' + row.id + ')">Gửi</button>');
        actions.push('<button class="mini-btn danger" onclick="deleteNotification(' + row.id + ')">Xóa</button>');
      } else if (row.status === 'SCHEDULED') {
        actions.push('<button class="mini-btn" onclick="editNotification(' + row.id + ')">Sửa</button>');
        actions.push('<button class="mini-btn success" onclick="sendNotification(' + row.id + ')">Gửi ngay</button>');
      }
      actions.push('<button class="mini-btn" onclick="viewNotification(' + row.id + ')">Chi tiết</button>');

      return '<div class="notification-card" style="padding:14px 20px;border-bottom:1px solid var(--line);">'
        + '<div style="display:flex;justify-content:space-between;gap:12px;flex-wrap:wrap;">'
        + '<div style="min-width:0;">'
        + '<strong style="font-size:13.5px;">' + escapeHtml(row.title) + '</strong>'
        + '<div class="table-note">' + escapeHtml(audienceLabel[row.audience] || row.audience)
        + ' · ' + escapeHtml(channelLabel[row.channel] || row.channel)
        + ' · ' + escapeHtml(levelLabel[row.level] || row.level) + '</div>'
        + '<div class="notification-message table-note" style="margin-top:6px;max-width:560px;">'
        + escapeHtml(row.message) + '</div>'
        + '</div>'
        + '<div style="text-align:right;">' + pill(meta[0], meta[1])
        + '<div class="table-note" style="margin-top:6px;">' + escapeHtml(row.createdAt) + '</div>'
        + (row.status === 'SCHEDULED' && row.scheduledAt
          ? '<div class="table-note">Hẹn: ' + escapeHtml(row.scheduledAt) + '</div>' : '')
        + (row.status === 'SENT'
          ? '<div class="table-note">' + row.recipients + ' người nhận · ' + row.readCount + ' đã đọc'
            + (row.emailSent || row.emailFailed
              ? '<br>Email: ' + row.emailSent + ' gửi được · ' + row.emailFailed + ' lỗi' : '')
            + '</div>' : '')
        + '<div class="notification-actions action-menu" style="justify-content:flex-end;margin-top:8px;">'
        + actions.join('') + '</div>'
        + '</div></div></div>';
    }).join('');
  };

  /* ------------------------------ Actions ----------------------------- */

  window.toggleScheduleField = function () {
    const timing = document.getElementById('notificationTiming').value;
    const fieldEl = document.getElementById('notificationScheduleField');
    const inputEl = document.getElementById('notificationScheduleAt');
    fieldEl.hidden = timing !== 'schedule';
    if (timing === 'schedule' && !inputEl.value) {
      const now = new Date(Date.now() + 10 * 60 * 1000);
      const local = new Date(now.getTime() - now.getTimezoneOffset() * 60000)
        .toISOString().slice(0, 16);
      inputEl.value = local;
    }
  };

  function formPayload() {
    return {
      title: document.getElementById('notificationTitle').value.trim(),
      message: document.getElementById('notificationMessage').value.trim(),
      audience: document.getElementById('notificationAudience').value,
      channel: document.getElementById('notificationChannel').value,
      level: document.getElementById('notificationLevel').value
    };
  }

  function validate(payload, needSchedule) {
    if (!payload.title) return 'Vui lòng nhập tiêu đề thông báo.';
    if (!payload.message) return 'Vui lòng nhập nội dung thông báo.';
    if (needSchedule) {
      const at = document.getElementById('notificationScheduleAt').value;
      if (!at) return 'Vui lòng chọn ngày giờ gửi.';
      if (new Date(at).getTime() <= Date.now()) return 'Thời điểm gửi phải ở tương lai.';
    }
    return null;
  }

  window.submitNotification = async function (event) {
    event.preventDefault();
    const timing = document.getElementById('notificationTiming').value;
    const payload = formPayload();
    const error = validate(payload, timing === 'schedule');
    if (error) { toast(error); return; }

    try {
      let res;
      if (timing === 'schedule') {
        payload.status = 'SCHEDULED';
        payload.scheduledAt = document.getElementById('notificationScheduleAt').value;
        res = await request('/save', { method: 'POST', body: payload });
      } else {
        res = await request('/send', { method: 'POST', body: payload });
      }
      toast(res.message || 'Đã xử lý thông báo.');
      resetForm();
      loadAll();
    } catch (err) {
      toast(err.message);
    }
  };

  window.saveNotificationDraft = async function () {
    const payload = formPayload();
    const error = validate(payload, false);
    if (error) { toast(error); return; }
    payload.status = 'DRAFT';
    try {
      const res = await request('/save', { method: 'POST', body: payload });
      toast(res.message || 'Đã lưu bản nháp.');
      resetForm();
      loadAll();
    } catch (err) {
      toast(err.message);
    }
  };

  function resetForm() {
    document.getElementById('notificationTitle').value = '';
    document.getElementById('notificationMessage').value = '';
    document.getElementById('notificationCharCount').textContent = '0';
    document.getElementById('notificationTiming').value = 'now';
    document.getElementById('notificationScheduleField').hidden = true;
    document.getElementById('notificationLevel').value = 'INFO';
  }

  window.viewNotification = async function (id) {
    try {
      const data = await request('/detail?id=' + id);
      const row = data.notification;
      const recipients = data.recipients || [];
      const meta = statusMeta[row.status] || [row.status, 'gray'];
      const readRate = row.recipients ? Math.round(row.readCount * 100 / row.recipients) : 0;

      const recipientHtml = recipients.length
        ? recipients.map(r => '<div class="activity-item"><span class="activity-mark '
          + (r.read ? 'green' : '') + '"></span><div><strong>' + escapeHtml(r.name)
          + (r.read ? ' · đã đọc' : ' · chưa đọc') + '</strong>'
          + '<span>' + escapeHtml(r.email) + ' · ' + escapeHtml(r.role)
          + (r.emailStatus && r.emailStatus !== 'NONE' ? ' · Email: ' + escapeHtml(r.emailStatus) : '')
          + '</span></div></div>').join('')
        : '<div class="empty-state">Chưa có người nhận (thông báo chưa gửi).</div>';

      openInfoModal('Chi tiết thông báo', row.title,
        '<div class="detail-grid">'
        + '<div class="field"><label>Trạng thái</label><strong>' + pill(meta[0], meta[1]) + '</strong></div>'
        + '<div class="field"><label>Đối tượng</label><strong>' + escapeHtml(audienceLabel[row.audience] || row.audience) + '</strong></div>'
        + '<div class="field"><label>Kênh</label><strong>' + escapeHtml(channelLabel[row.channel] || row.channel) + '</strong></div>'
        + '<div class="field"><label>Mức độ</label><strong>' + escapeHtml(levelLabel[row.level] || row.level) + '</strong></div>'
        + '<div class="field"><label>Người nhận</label><strong>' + row.recipients + '</strong></div>'
        + '<div class="field"><label>Đã đọc</label><strong>' + row.readCount + ' (' + readRate + '%)</strong></div>'
        + '<div class="field"><label>Email gửi được</label><strong>' + row.emailSent + '</strong></div>'
        + '<div class="field"><label>Email lỗi</label><strong>' + row.emailFailed + '</strong></div>'
        + '<div class="field"><label>Tạo lúc</label><strong>' + escapeHtml(row.createdAt) + '</strong></div>'
        + '<div class="field"><label>Gửi lúc</label><strong>' + escapeHtml(row.sentAt || '—') + '</strong></div>'
        + '</div>'
        + '<div style="margin:14px 0 6px;font-weight:600;">Nội dung</div>'
        + '<div class="notification-message" style="font-size:13.5px;line-height:1.6;">' + escapeHtml(row.message) + '</div>'
        + '<div style="margin:16px 0 6px;font-weight:600;">Danh sách người nhận</div>'
        + recipientHtml);
    } catch (err) {
      toast(err.message);
    }
  };

  window.editNotification = function (id) {
    const row = state.items.find(item => item.id === id);
    if (!row) return;
    const audienceOptions = Object.keys(audienceLabel).map(value => ({
      value, label: audienceLabel[value]
    }));
    const channelOptions = Object.keys(channelLabel).map(value => ({
      value, label: channelLabel[value]
    }));
    const levelOptions = Object.keys(levelLabel).map(value => ({ value, label: levelLabel[value] }));

    openEntityModal({
      title: 'Sửa thông báo',
      subtitle: 'Chỉ bản nháp / thông báo chưa gửi mới sửa được',
      fields:
        field('Tiêu đề', input('title', row.title, 'text', 'required maxlength="200"'), true) +
        field('Đối tượng', select('audience', audienceOptions, row.audience)) +
        field('Kênh gửi', select('channel', channelOptions, row.channel)) +
        field('Mức độ', select('level', levelOptions, row.level)) +
        field('Ngày giờ gửi (nếu lên lịch)', input('scheduledAt',
          (row.scheduledAt || '').replace(' ', 'T'), 'datetime-local')) +
        field('Nội dung', '<textarea name="message" required maxlength="2000">'
          + escapeHtml(row.message) + '</textarea>', true),
      submitText: 'Lưu thay đổi',
      onSubmit: async (data, form) => {
        const payload = {};
        data.forEach((value, key) => { payload[key] = value; });
        payload.id = row.id;
        payload.status = row.status === 'SCHEDULED' ? 'SCHEDULED' : 'DRAFT';
        if (payload.status === 'SCHEDULED' && !payload.scheduledAt) {
          showFormError('Thông báo đã hẹn giờ cần ngày giờ gửi.');
          return;
        }
        try {
          const res = await request('/save', { method: 'POST', body: payload });
          closeAll();
          toast(res.message || 'Đã cập nhật thông báo.');
          loadAll();
        } catch (err) {
          showFormError(err.message);
        }
      }
    });
  };

  window.sendNotification = function (id) {
    const row = state.items.find(item => item.id === id);
    if (!row) return;
    confirmAction('Gửi thông báo',
      'Gửi "' + row.title + '" tới ' + (audienceLabel[row.audience] || row.audience)
      + '? Danh sách người nhận được tạo từ tài khoản đang hoạt động trong hệ thống.',
      async () => {
        try {
          const res = await request('/send', { method: 'POST', body: { id: row.id } });
          toast(res.message || 'Đã gửi thông báo.');
          loadAll();
        } catch (err) {
          toast(err.message);
        }
      }, 'Gửi ngay');
  };

  window.deleteNotification = function (id) {
    const row = state.items.find(item => item.id === id);
    if (!row) return;
    confirmAction('Xóa bản nháp', 'Bản nháp "' + row.title + '" sẽ bị xóa vĩnh viễn.', async () => {
      try {
        const res = await request('/delete', { method: 'POST', body: { id: row.id } });
        toast(res.message || 'Đã xóa bản nháp.');
        loadAll();
      } catch (err) {
        toast(err.message);
      }
    }, 'Xóa');
  };

  document.addEventListener('DOMContentLoaded', () => {
    const message = document.getElementById('notificationMessage');
    if (message) {
      message.addEventListener('input', () => {
        document.getElementById('notificationCharCount').textContent = message.value.length;
      });
    }
    loadAll();
  });
})();
