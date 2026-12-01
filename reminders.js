(function () {
  "use strict";

  var REMINDERS_KEY = "lifeclock:reminders:v1";
  var SETTINGS_KEY = "lifeclock:reminders:settings:v1";
  var DEFAULT_SLOTS = ["09:00", "13:00", "18:00", "21:00"];
  var WEEKDAYS = ["日", "一", "二", "三", "四", "五", "六"];
  var INTENSITY_LABEL = { low: "低", medium: "中", high: "高" };
  var MODES = ["once", "yearly", "weekly", "monthly"];

  var state = {
    reminders: [],
    enabled: true,
    editingId: null,
    mode: "once",
    intensity: "low",
    weekday: new Date().getDay(),
    confirmId: null
  };

  /* ---------------- helpers ---------------- */

  function $(id) {
    return document.getElementById(id);
  }

  function pad2(n) {
    return String(n).padStart(2, "0");
  }

  function todayISO() {
    var d = new Date();
    return d.getFullYear() + "-" + pad2(d.getMonth() + 1) + "-" + pad2(d.getDate());
  }

  function tomorrowISO() {
    var d = new Date();
    d.setDate(d.getDate() + 1);
    return d.getFullYear() + "-" + pad2(d.getMonth() + 1) + "-" + pad2(d.getDate());
  }

  function fmtDateCn(iso) {
    if (!iso) return "—";
    var parts = String(iso).split("-");
    if (parts.length !== 3) return iso;
    return parts[0] + " 年 " + Number(parts[1]) + " 月 " + Number(parts[2]) + " 日";
  }

  function monthDayText(iso) {
    if (!iso) return "—";
    var parts = String(iso).split("-");
    if (parts.length !== 3) return iso;
    return Number(parts[1]) + " 月 " + Number(parts[2]) + " 日";
  }

  function combine(iso, time) {
    if (!iso || !time) return null;
    var dparts = String(iso).split("-");
    var tparts = String(time).split(":");
    if (dparts.length !== 3 || tparts.length !== 2) return null;
    var date = new Date(
      Number(dparts[0]),
      Number(dparts[1]) - 1,
      Number(dparts[2]),
      Number(tparts[0]),
      Number(tparts[1]),
      0,
      0
    );
    return isFinite(date.getTime()) ? date.getTime() : null;
  }

  function isTime(value) {
    return /^\d{1,2}:\d{2}$/.test(String(value || ""));
  }

  function normalizeTime(value) {
    if (!isTime(value)) return "";
    var parts = value.split(":");
    return pad2(Math.min(23, Math.max(0, Number(parts[0])))) + ":" + pad2(Math.min(59, Math.max(0, Number(parts[1]))));
  }

  function sortTimes(times) {
    var seen = {};
    return times
      .map(normalizeTime)
      .filter(function (time) {
        if (!time || seen[time]) return false;
        seen[time] = true;
        return true;
      })
      .sort();
  }

  function loadJSON(key, fallback) {
    try {
      var raw = localStorage.getItem(key);
      if (!raw) return fallback;
      var parsed = JSON.parse(raw);
      return parsed == null ? fallback : parsed;
    } catch (err) {
      return fallback;
    }
  }

  function saveJSON(key, value) {
    try {
      localStorage.setItem(key, JSON.stringify(value));
    } catch (err) {
      /* 本地存储不可用时静默忽略 */
    }
  }

  function normalizeReminder(item) {
    if (!item || typeof item !== "object") return null;
    var mode = MODES.indexOf(item.mode) !== -1 ? item.mode : "once";
    var intensity = ["low", "medium", "high"].indexOf(item.intensity) !== -1 ? item.intensity : "low";
    var times = Array.isArray(item.times) ? sortTimes(item.times) : [];
    if (intensity === "high" && !times.length) times = DEFAULT_SLOTS.slice();
    var time = normalizeTime(item.time) || times[0] || "09:00";
    var title = String(item.title || "").slice(0, 60);
    if (!title) return null;
    return {
      id: String(item.id || Date.now() + "-" + Math.random().toString(16).slice(2, 7)),
      title: title,
      detail: String(item.detail || "").slice(0, 200),
      showDetail: !!item.showDetail,
      mode: mode,
      date: typeof item.date === "string" ? item.date : "",
      weekday: Number.isFinite(Number(item.weekday)) ? Math.min(6, Math.max(0, Number(item.weekday))) : 0,
      monthDay: Number.isFinite(Number(item.monthDay)) ? Math.min(31, Math.max(1, Number(item.monthDay))) : 1,
      time: time,
      times: intensity === "high" ? times : [],
      intensity: intensity,
      enabled: item.enabled !== false,
      createdAt: Number(item.createdAt) || Date.now()
    };
  }

  function loadState() {
    var list = loadJSON(REMINDERS_KEY, []);
    if (Array.isArray(list)) {
      state.reminders = list.map(normalizeReminder).filter(Boolean);
    }
    var settings = loadJSON(SETTINGS_KEY, null);
    if (settings && typeof settings.enabled === "boolean") {
      state.enabled = settings.enabled;
    }

    var bridge = getBridge();
    if (bridge) {
      try {
        if (!state.reminders.length) {
          var nativeData = JSON.parse(bridge.getReminders() || "{}");
          if (nativeData && Array.isArray(nativeData.reminders) && nativeData.reminders.length) {
            state.reminders = nativeData.reminders.map(normalizeReminder).filter(Boolean);
          }
          if (typeof nativeData.enabled === "boolean" && !settings) {
            state.enabled = nativeData.enabled;
          }
        }
      } catch (err) {
        /* 原生桥不可用时保持本地数据 */
      }
    }
  }

  function saveAll() {
    saveJSON(REMINDERS_KEY, state.reminders);
    saveJSON(SETTINGS_KEY, { enabled: state.enabled });
    syncNative();
  }

  function getBridge() {
    return window.LifeClockNative || null;
  }

  function syncNative() {
    var bridge = getBridge();
    if (!bridge) return;
    try {
      bridge.syncReminders(JSON.stringify({ enabled: state.enabled, reminders: state.reminders }));
    } catch (err) {
      /* 原生同步失败时保留本地数据 */
    }
  }

  function ruleText(reminder) {
    var times = reminder.intensity === "high" && reminder.times.length
      ? reminder.times.join(" / ")
      : reminder.time;
    var base = "—";
    if (reminder.mode === "once") base = fmtDateCn(reminder.date);
    else if (reminder.mode === "yearly") base = "每年 " + monthDayText(reminder.date);
    else if (reminder.mode === "weekly") base = "每周" + WEEKDAYS[reminder.weekday] || "每周";
    else if (reminder.mode === "monthly") base = "每月 " + reminder.monthDay + " 日";
    return base + (times ? " · " + times : "");
  }

  /* ---------------- rendering ---------------- */

  function render() {
    $("remindersEnabled").checked = state.enabled;
    $("reminderSection").classList.toggle("is-paused", !state.enabled);
    updateEnvNote();

    var list = $("reminderList");
    list.textContent = "";

    if (!state.reminders.length) {
      var empty = document.createElement("div");
      empty.className = "reminder-empty";
      var mark = document.createElement("b");
      mark.textContent = "00:00";
      var title = document.createElement("span");
      title.textContent = "还没有重要时刻提醒";
      var hint = document.createElement("small");
      hint.textContent = "把生日、体检、续费或任何需要记住的日期记在这里。";
      empty.appendChild(mark);
      empty.appendChild(title);
      empty.appendChild(hint);
      list.appendChild(empty);
      return;
    }

    state.reminders.forEach(function (reminder) {
      list.appendChild(createCard(reminder));
    });
  }

  function createCard(reminder) {
    var card = document.createElement("article");
    card.className = "reminder-card intensity-" + reminder.intensity + (reminder.enabled ? "" : " is-off");
    card.dataset.id = reminder.id;

    var main = document.createElement("div");
    main.className = "reminder-card-main";

    var top = document.createElement("div");
    top.className = "reminder-card-top";

    var title = document.createElement("h3");
    title.className = "reminder-card-title";
    title.textContent = reminder.title;
    title.title = reminder.title;

    var intensity = document.createElement("span");
    intensity.className = "reminder-badge intensity-" + reminder.intensity;
    intensity.textContent = INTENSITY_LABEL[reminder.intensity];

    var content = document.createElement("span");
    content.className = "reminder-badge";
    content.textContent = reminder.showDetail ? "含详情" : "仅事项";

    top.appendChild(title);
    top.appendChild(intensity);
    top.appendChild(content);

    var rule = document.createElement("p");
    rule.className = "reminder-rule";
    rule.textContent = ruleText(reminder);

    var detail = document.createElement("p");
    detail.className = "reminder-detail-preview" + (reminder.showDetail && reminder.detail ? "" : " is-hidden");
    detail.textContent = reminder.showDetail && reminder.detail ? reminder.detail : "提醒时仅显示事项名称";

    main.appendChild(top);
    main.appendChild(rule);
    main.appendChild(detail);

    var actions = document.createElement("div");
    actions.className = "reminder-card-actions";

    var switchLabel = document.createElement("label");
    switchLabel.className = "switch";
    switchLabel.title = reminder.enabled ? "暂停这条提醒" : "启用这条提醒";
    var toggle = document.createElement("input");
    toggle.type = "checkbox";
    toggle.className = "reminder-toggle";
    toggle.checked = reminder.enabled;
    toggle.setAttribute("aria-label", "启用或暂停 " + reminder.title);
    var track = document.createElement("span");
    track.className = "switch-track";
    track.setAttribute("aria-hidden", "true");
    var sr = document.createElement("span");
    sr.className = "sr-only";
    sr.textContent = "启用或暂停 " + reminder.title;
    switchLabel.appendChild(toggle);
    switchLabel.appendChild(track);
    switchLabel.appendChild(sr);

    var edit = document.createElement("button");
    edit.type = "button";
    edit.className = "reminder-card-btn";
    edit.dataset.action = "edit";
    edit.textContent = "编辑";

    var del = document.createElement("button");
    del.type = "button";
    del.className = "reminder-card-btn danger";
    del.dataset.action = "delete";
    del.textContent = "删除";

    actions.appendChild(switchLabel);
    actions.appendChild(edit);
    actions.appendChild(del);

    card.appendChild(main);
    card.appendChild(actions);
    return card;
  }

  function updateEnvNote() {
    var bridge = getBridge();
    var note = $("reminderEnvNote");
    if (!bridge) {
      $("reminderPermissionBar").hidden = true;
      note.hidden = false;
      note.textContent = state.enabled
        ? "当前为网页或桌面预览：提醒会保存在本机，系统通知只在 Android 安装包中生效。"
        : "提醒已暂停。当前为网页或桌面预览，系统通知只在 Android 安装包中生效。";
      return;
    }

    $("reminderPermissionBar").hidden = false;
    if (!state.enabled) {
      note.hidden = false;
      note.textContent = "提醒已暂停：系统调度已取消，记录仍然保留。重新开启后会恢复调度。";
    } else {
      note.hidden = true;
      note.textContent = "";
    }
  }

  /* ---------------- permissions ---------------- */

  function refreshPermissions() {
    var bridge = getBridge();
    if (!bridge) return;
    try {
      var status = JSON.parse(bridge.getPermissionStatus() || "{}");
      setPermissionChip("permissionNotifications", !!status.notifications);
      setPermissionChip("permissionExact", !!status.exact);
      setPermissionChip("permissionFullscreen", !!status.fullscreen);
    } catch (err) {
      /* 权限状态读取失败时保持默认展示 */
    }
  }

  function setPermissionChip(id, ok) {
    var chip = $(id);
    if (!chip) return;
    chip.classList.toggle("is-ok", ok);
    chip.querySelector("b").textContent = ok ? "已开启" : "未开启";
  }

  function requestPermission(kind) {
    var bridge = getBridge();
    if (!bridge) return;
    try {
      if (kind === "notifications") bridge.requestNotificationPermission();
      else if (kind === "exact") bridge.requestExactAlarmPermission();
      else if (kind === "fullscreen") bridge.requestFullScreenPermission();
    } catch (err) {
      /* 忽略权限请求失败 */
    }
    setTimeout(refreshPermissions, 600);
  }

  /* ---------------- modal ---------------- */

  function populateWeekdayButtons() {
    var container = $("reminderWeekdays");
    container.textContent = "";
    [1, 2, 3, 4, 5, 6, 0].forEach(function (day) {
      var btn = document.createElement("button");
      btn.type = "button";
      btn.dataset.weekday = String(day);
      btn.textContent = WEEKDAYS[day];
      btn.addEventListener("click", function () {
        state.weekday = day;
        setWeekdayActive(day);
        updatePreview();
      });
      container.appendChild(btn);
    });
  }

  function setWeekdayActive(day) {
    Array.prototype.forEach.call($("reminderWeekdays").querySelectorAll("button"), function (btn) {
      var active = Number(btn.dataset.weekday) === day;
      btn.classList.toggle("active", active);
      btn.setAttribute("aria-pressed", active ? "true" : "false");
    });
  }

  function populateMonthDays() {
    var select = $("reminderMonthDay");
    select.textContent = "";
    for (var i = 1; i <= 31; i++) {
      var option = document.createElement("option");
      option.value = String(i);
      option.textContent = i + " 日";
      select.appendChild(option);
    }
  }

  function openModal(reminder) {
    state.editingId = reminder ? reminder.id : null;
    $("reminderDialogTitle").textContent = reminder ? "编辑提醒" : "新建提醒";
    $("reminderTitleInput").value = reminder ? reminder.title : "";
    $("reminderDetailInput").value = reminder ? reminder.detail : "";
    $("reminderShowDetail").checked = reminder ? reminder.showDetail : false;

    var mode = reminder ? reminder.mode : "once";
    state.mode = mode;
    state.intensity = reminder ? reminder.intensity : "low";
    state.weekday = reminder && mode === "weekly" ? reminder.weekday : new Date().getDay();

    $("reminderDate").value = reminder && (mode === "once" || mode === "yearly")
      ? reminder.date
      : tomorrowISO();
    $("reminderTime").value = reminder ? reminder.time : "09:00";
    $("reminderMonthDay").value = String(reminder && mode === "monthly" ? reminder.monthDay : new Date().getDate());
    setWeekdayActive(state.weekday);

    setMode(mode, true);
    setIntensity(state.intensity, true);
    setSlots(reminder && reminder.times.length ? reminder.times : DEFAULT_SLOTS.slice());

    $("reminderFormError").hidden = true;
    $("reminderFormError").textContent = "";
    $("reminderModal").hidden = false;
    document.body.classList.add("reminder-lock");
    setTimeout(function () {
      $("reminderTitleInput").focus();
    }, 30);
    updatePreview();
  }

  function closeModal() {
    $("reminderModal").hidden = true;
    document.body.classList.remove("reminder-lock");
    state.editingId = null;
  }

  function setMode(mode, skipPreview) {
    state.mode = mode;
    Array.prototype.forEach.call($("reminderModeGroup").querySelectorAll("button"), function (btn) {
      var active = btn.dataset.mode === mode;
      btn.classList.toggle("active", active);
      btn.setAttribute("aria-pressed", active ? "true" : "false");
    });
    $("reminderDateField").hidden = mode !== "once" && mode !== "yearly";
    $("reminderWeeklyField").hidden = mode !== "weekly";
    $("reminderMonthlyField").hidden = mode !== "monthly";
    if (!skipPreview) updatePreview();
  }

  function setIntensity(intensity, skipPreview) {
    state.intensity = intensity;
    Array.prototype.forEach.call($("reminderIntensityGroup").querySelectorAll("button"), function (btn) {
      var active = btn.dataset.intensity === intensity;
      btn.classList.toggle("active", active);
      btn.setAttribute("aria-pressed", active ? "true" : "false");
    });
    var high = intensity === "high";
    $("reminderSingleTime").hidden = high;
    $("reminderTimeSlots").hidden = !high;
    if (high && !$("reminderSlots").children.length) {
      setSlots(DEFAULT_SLOTS.slice());
    }
    if (!high && !$("reminderTime").value) {
      var first = readSlots()[0];
      $("reminderTime").value = first || "09:00";
    }
    if (!skipPreview) updatePreview();
  }

  function setSlots(times) {
    var container = $("reminderSlots");
    container.textContent = "";
    var list = sortTimes(times);
    if (!list.length) list = DEFAULT_SLOTS.slice();
    list.forEach(function (time) {
      container.appendChild(createSlot(time));
    });
    updateSlotButtons();
  }

  function createSlot(time) {
    var row = document.createElement("div");
    row.className = "reminder-slot";
    var input = document.createElement("input");
    input.type = "time";
    input.value = time;
    input.className = "reminder-slot-input";
    input.addEventListener("input", updatePreview);
    var remove = document.createElement("button");
    remove.type = "button";
    remove.className = "reminder-slot-remove";
    remove.innerHTML = "&times;";
    remove.setAttribute("aria-label", "删除这个提醒时段");
    remove.addEventListener("click", function () {
      var times = readSlots();
      if (times.length <= 1) return;
      var index = Array.prototype.indexOf.call(container.children, row);
      times.splice(index, 1);
      setSlots(times);
      updatePreview();
    });
    row.appendChild(input);
    row.appendChild(remove);
    return row;
  }

  function updateSlotButtons() {
    var rows = $("reminderSlots").querySelectorAll(".reminder-slot");
    Array.prototype.forEach.call(rows, function (row) {
      var btn = row.querySelector(".reminder-slot-remove");
      if (btn) btn.disabled = rows.length <= 1;
    });
  }

  function readSlots() {
    var times = [];
    Array.prototype.forEach.call($("reminderSlots").querySelectorAll(".reminder-slot-input"), function (input) {
      if (isTime(input.value)) times.push(normalizeTime(input.value));
    });
    return sortTimes(times);
  }

  function previewReminder() {
    return {
      title: $("reminderTitleInput").value.trim(),
      detail: $("reminderDetailInput").value.trim(),
      showDetail: $("reminderShowDetail").checked,
      mode: state.mode,
      date: $("reminderDate").value,
      weekday: state.weekday,
      monthDay: Number($("reminderMonthDay").value),
      time: normalizeTime($("reminderTime").value) || "09:00",
      times: state.intensity === "high" ? readSlots() : [],
      intensity: state.intensity
    };
  }

  function updatePreview() {
    var reminder = previewReminder();
    if (reminder.mode === "once" && !reminder.date) {
      $("reminderPreview").textContent = "请选择提醒日期";
      return;
    }
    if (reminder.mode === "yearly" && !reminder.date) {
      $("reminderPreview").textContent = "请选择提醒日期";
      return;
    }
    if (reminder.intensity === "high" && !reminder.times.length) {
      $("reminderPreview").textContent = "请至少设置一个提醒时段";
      return;
    }
    $("reminderPreview").textContent = ruleText(reminder);
  }

  /* ---------------- save / delete ---------------- */

  function showFormError(message) {
    var el = $("reminderFormError");
    el.textContent = message;
    el.hidden = false;
  }

  function submitReminder(event) {
    event.preventDefault();
    var title = $("reminderTitleInput").value.trim();
    var detail = $("reminderDetailInput").value.trim();
    var showDetail = $("reminderShowDetail").checked;
    var mode = state.mode;
    var intensity = state.intensity;
    var date = $("reminderDate").value;
    var time = normalizeTime($("reminderTime").value) || "09:00";
    var times = intensity === "high" ? readSlots() : [];
    var weekday = state.weekday;
    var monthDay = Number($("reminderMonthDay").value) || 1;

    if (!title) {
      showFormError("请填写提醒事项。");
      $("reminderTitleInput").focus();
      return;
    }
    if (mode === "once") {
      if (!date) {
        showFormError("请选择提醒日期。");
        return;
      }
      if (intensity === "high" ? !times.length : !isTime($("reminderTime").value)) {
        showFormError("请设置提醒时间。");
        return;
      }
      var firstTime = intensity === "high" ? times[0] : time;
      if (!combine(date, firstTime) || combine(date, firstTime) <= Date.now()) {
        showFormError("一次性提醒需要选择未来的日期和时间。");
        return;
      }
    }
    if (mode === "yearly" && !date) {
      showFormError("请选择提醒日期。");
      return;
    }
    if (mode === "weekly" && !Number.isFinite(Number(weekday))) {
      showFormError("请选择每周的提醒日。");
      return;
    }
    if (mode === "monthly" && !(monthDay >= 1 && monthDay <= 31)) {
      showFormError("请选择每月的提醒日。");
      return;
    }
    if (intensity === "high" && !times.length) {
      showFormError("高强度提醒至少需要一个时段，例如 09:00。");
      return;
    }
    if (intensity !== "high" && !isTime($("reminderTime").value)) {
      showFormError("请设置提醒时间。");
      return;
    }

    var existing = state.reminders.filter(function (item) { return item.id === state.editingId; })[0];
    var reminder = {
      id: existing ? existing.id : String(Date.now()) + "-" + Math.random().toString(16).slice(2, 7),
      title: title,
      detail: detail,
      showDetail: showDetail,
      mode: mode,
      date: date,
      weekday: Number(weekday),
      monthDay: monthDay,
      time: intensity === "high" ? times[0] : time,
      times: times,
      intensity: intensity,
      enabled: existing ? existing.enabled : true,
      createdAt: existing ? existing.createdAt : Date.now()
    };

    if (existing) {
      state.reminders = state.reminders.map(function (item) {
        return item.id === reminder.id ? reminder : item;
      });
    } else {
      state.reminders.unshift(reminder);
    }
    saveAll();
    render();
    closeModal();
  }

  function deleteReminder(id) {
    state.reminders = state.reminders.filter(function (item) { return item.id !== id; });
    saveAll();
    render();
    closeConfirm();
  }

  function openConfirm(reminder) {
    state.confirmId = reminder.id;
    $("reminderConfirmMessage").textContent = "将删除「" + reminder.title + "」，删除后无法恢复。";
    $("reminderConfirm").hidden = false;
    document.body.classList.add("reminder-lock");
  }

  function closeConfirm() {
    $("reminderConfirm").hidden = true;
    state.confirmId = null;
    if ($("reminderModal").hidden) document.body.classList.remove("reminder-lock");
  }

  /* ---------------- events ---------------- */

  function bindEvents() {
    $("addReminderBtn").addEventListener("click", function () {
      openModal(null);
    });

    $("remindersEnabled").addEventListener("change", function () {
      state.enabled = this.checked;
      saveAll();
      render();
    });

    $("reminderModeGroup").addEventListener("click", function (event) {
      var btn = event.target.closest("button[data-mode]");
      if (!btn) return;
      setMode(btn.dataset.mode);
    });

    $("reminderIntensityGroup").addEventListener("click", function (event) {
      var btn = event.target.closest("button[data-intensity]");
      if (!btn) return;
      setIntensity(btn.dataset.intensity);
    });

    $("addTimeSlotBtn").addEventListener("click", function () {
      var times = readSlots();
      var candidates = ["09:00", "12:00", "15:00", "18:00", "21:00", "08:00", "10:00", "14:00", "20:00", "22:00"];
      var next = candidates.filter(function (time) { return times.indexOf(time) === -1; })[0] || "12:00";
      times.push(next);
      setSlots(times);
      updatePreview();
    });

    $("reminderForm").addEventListener("submit", submitReminder);

    Array.prototype.forEach.call(document.querySelectorAll("[data-close-reminder]"), function (el) {
      el.addEventListener("click", closeModal);
    });
    Array.prototype.forEach.call(document.querySelectorAll("[data-close-confirm]"), function (el) {
      el.addEventListener("click", closeConfirm);
    });

    $("reminderConfirmDelete").addEventListener("click", function () {
      if (state.confirmId) deleteReminder(state.confirmId);
    });

    $("reminderList").addEventListener("click", function (event) {
      var card = event.target.closest(".reminder-card");
      if (!card) return;
      var reminder = state.reminders.filter(function (item) { return item.id === card.dataset.id; })[0];
      if (!reminder) return;
      var action = event.target.closest("[data-action]");
      if (!action) return;
      if (action.dataset.action === "edit") openModal(reminder);
      if (action.dataset.action === "delete") openConfirm(reminder);
    });

    $("reminderList").addEventListener("change", function (event) {
      var toggle = event.target.closest(".reminder-toggle");
      if (!toggle) return;
      var card = toggle.closest(".reminder-card");
      if (!card) return;
      state.reminders = state.reminders.map(function (item) {
        return item.id === card.dataset.id ? Object.assign({}, item, { enabled: toggle.checked }) : item;
      });
      saveAll();
      render();
    });

    Array.prototype.forEach.call(document.querySelectorAll("[data-permission]"), function (btn) {
      btn.addEventListener("click", function () {
        requestPermission(btn.dataset.permission);
      });
    });

    $("testReminderBtn").addEventListener("click", function () {
      var bridge = getBridge();
      if (!bridge) return;
      try {
        bridge.testNotification("medium");
        var button = this;
        var original = button.textContent;
        button.textContent = "已发送";
        setTimeout(function () { button.textContent = original; }, 2000);
      } catch (err) {
        /* 测试失败时保持界面稳定 */
      }
    });

    $("batterySettingsBtn").addEventListener("click", function () {
      var bridge = getBridge();
      if (!bridge) return;
      try { bridge.openBatterySettings(); } catch (err) { /* ignore */ }
    });

    ["reminderTitleInput", "reminderDetailInput", "reminderShowDetail", "reminderDate", "reminderTime", "reminderMonthDay"].forEach(function (id) {
      var el = $(id);
      if (!el) return;
      el.addEventListener("input", updatePreview);
      el.addEventListener("change", updatePreview);
    });

    document.addEventListener("keydown", function (event) {
      if (event.key !== "Escape") return;
      if (!$("reminderConfirm").hidden) closeConfirm();
      else if (!$("reminderModal").hidden) closeModal();
    });

    document.addEventListener("visibilitychange", function () {
      if (!document.hidden) refreshPermissions();
    });

    window.addEventListener("pageshow", refreshPermissions);
  }

  function init() {
    populateWeekdayButtons();
    populateMonthDays();
    loadState();
    bindEvents();
    render();
    window.__refreshReminderPermissions = refreshPermissions;
    if (getBridge()) {
      refreshPermissions();
      syncNative();
    }
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else {
    init();
  }
})();
