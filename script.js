const API_BASE = window.location.protocol === "file:" ? "http://localhost:8080/api" : "/api";

const state = {
  activeTab: "overview",
  activeCacheKey: "connections",
  billStatusFilter: "ALL",
  connections: [],
  readings: [],
  allBills: [],
  bills: [],
  unpaidBills: [],
  payments: [],
  caches: null,
};

const TAB_META = {
  overview: {
    title: "Dashboard Overview",
    subtitle: "Summary metrics and water billing overview",
  },
  connections: {
    title: "Connections Module",
    subtitle: "Register domestic/commercial service lines and manage connection status",
  },
  readings: {
    title: "Meter Readings Module",
    subtitle: "Record meter consumption (auto-fetches previous reading) and generate bills",
  },
  bills: {
    title: "Bills & Tariff Module",
    subtitle: "Filter Paid/Unpaid bills and inspect itemized polymorphic slab calculations",
  },
  payments: {
    title: "Payments Module",
    subtitle: "Settle unpaid bills via Cash, UPI, or Card and view transaction history",
  },
};

// Tariff mirror for instant client-side preview while backend remains authoritative
const TARIFF_PREVIEW = {
  DOMESTIC: {
    fixed: 50,
    slabs: [
      [15, 4.0],
      [30, 7.5],
      [50, 12.0],
      [Infinity, 18.0],
    ],
  },
  COMMERCIAL: {
    fixed: 200,
    slabs: [
      [25, 10.0],
      [60, 16.0],
      [100, 24.0],
      [Infinity, 32.0],
    ],
  },
};

function formatCurrency(val) {
  const num = Number(val || 0);
  return "Rs. " + num.toLocaleString("en-IN", { minimumFractionDigits: 2, maximumFractionDigits: 2 });
}

function escapeHtml(str) {
  return String(str ?? "")
    .replace(/&/g, "&amp;")
    .replace(/</g, "&lt;")
    .replace(/>/g, "&gt;")
    .replace(/"/g, "&quot;");
}

function showToast(message, type = "success") {
  const container = document.getElementById("toastContainer");
  const toast = document.createElement("div");
  toast.className = `toast ${type}`;
  toast.textContent = message;
  container.appendChild(toast);
  setTimeout(() => toast.remove(), 4200);
}

async function apiRequest(path, options = {}) {
  const response = await fetch(`${API_BASE}${path}`, {
    headers: { "Content-Type": "application/json", ...(options.headers || {}) },
    ...options,
  });
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    throw new Error(data.error || `Request failed (${response.status})`);
  }
  return data;
}

function switchTab(tabName) {
  state.activeTab = tabName;
  document.querySelectorAll(".nav-item").forEach((btn) => {
    btn.classList.toggle("active", btn.dataset.tab === tabName);
  });
  document.querySelectorAll(".tab-panel").forEach((panel) => {
    panel.classList.toggle("active", panel.id === `tab-${tabName}`);
  });
  const meta = TAB_META[tabName] || TAB_META.overview;
  document.getElementById("pageTitle").textContent = meta.title;
  document.getElementById("pageSubtitle").textContent = meta.subtitle;
  document.getElementById("sidebar").classList.remove("open");
}

async function checkHealth() {
  const pill = document.getElementById("dbStatusPill");
  const text = document.getElementById("dbStatusText");
  if (!pill || !text) return;
  try {
    const res = await apiRequest("/health");
    if (res.connected) {
      pill.className = "db-pill up";
      text.textContent = `MySQL Connected (${res.database})`;
    } else if (res.demoMode) {
      pill.className = "db-pill demo";
      text.textContent = "Sample Data (In-Memory)";
      pill.title = res.error || "MySQL unavailable — running with built-in sample data";
    } else {
      pill.className = "db-pill down";
      text.textContent = "MySQL Disconnected";
    }
  } catch (err) {
    pill.className = "db-pill down";
    text.textContent = "Server Unreachable";
  }
}

async function loadAllData() {
  await checkHealth();
  try {
    const [dashboard, connections, readings, allBills, payments] = await Promise.all([
      apiRequest("/dashboard"),
      apiRequest("/connections"),
      apiRequest("/readings"),
      apiRequest("/bills?status=ALL"),
      apiRequest("/payments"),
    ]);

    state.connections = connections;
    state.readings = readings;
    state.allBills = allBills;
    state.bills =
      state.billStatusFilter === "ALL"
        ? allBills
        : allBills.filter((b) => b.status === state.billStatusFilter);
    state.unpaidBills = allBills.filter((b) => b.status === "Unpaid");
    state.payments = payments;
    state.caches = dashboard.caches;

    renderDashboard(dashboard);
    renderConnections();
    renderReadings();
    renderBills();
    renderPayments();
    populateConnectionDropdown();
    populateUnpaidBillsDropdown();
  } catch (err) {
    showToast(err.message, "error");
  }
}

function renderDashboard(dashboard) {
  document.getElementById("kpiTotalConnections").textContent = dashboard.totalConnections;
  document.getElementById("kpiActiveConnections").textContent =
    `${dashboard.activeConnections} active service lines`;

  document.getElementById("kpiUnpaidBills").textContent = dashboard.unpaidBills;
  document.getElementById("kpiUnpaidAmount").textContent =
    `${formatCurrency(dashboard.unpaidAmount)} outstanding`;

  document.getElementById("kpiTotalRevenue").textContent = formatCurrency(dashboard.totalRevenue);
  document.getElementById("kpiPaidBills").textContent = `${dashboard.paidBills} settled bills`;

  const totalUnits = state.readings.reduce((sum, r) => sum + Number(r.unitsConsumed || 0), 0);
  const totalBilledAmt = Number(dashboard.totalRevenue || 0) + Number(dashboard.unpaidAmount || 0);
  const collectionPct = totalBilledAmt > 0 ? ((Number(dashboard.totalRevenue || 0) * 100) / totalBilledAmt).toFixed(1) : "100.0";

  const unitsEl = document.getElementById("kpiTotalUnits");
  const rateEl = document.getElementById("kpiCollectionRate");
  if (unitsEl) unitsEl.textContent = `${totalUnits.toLocaleString("en-IN")} u`;
  if (rateEl) rateEl.textContent = `${collectionPct}% revenue collected`;

  renderRevenueSplit(dashboard);
  renderConsumptionChart();
  renderOverviewUnpaid();
  renderOverviewPayments();
}

function renderRevenueSplit(dashboard) {
  const container = document.getElementById("revenueSplitBody");
  if (!container) return;

  const paid = Number(dashboard.totalRevenue || 0);
  const unpaid = Number(dashboard.unpaidAmount || 0);
  const total = paid + unpaid;
  const paidPct = total > 0 ? Math.round((paid * 100) / total) : 100;

  const r = 64;
  const circumference = 2 * Math.PI * r;
  const paidDash = total > 0 ? (paid / total) * circumference : circumference;

  let domTotal = 0;
  let comTotal = 0;
  for (const b of state.allBills) {
    if (b.connectionType === "COMMERCIAL") comTotal += Number(b.amount || 0);
    else domTotal += Number(b.amount || 0);
  }
  const typeSum = domTotal + comTotal;
  const domPct = typeSum > 0 ? Math.round((domTotal * 100) / typeSum) : 0;
  const comPct = typeSum > 0 ? 100 - domPct : 0;

  container.innerHTML = `
    <div class="donut-wrap">
      <svg class="donut-svg" viewBox="0 0 160 160" aria-hidden="true">
        <circle cx="80" cy="80" r="${r}" fill="none" stroke="#fef3c7" stroke-width="18" />
        <circle cx="80" cy="80" r="${r}" fill="none" stroke="#059669" stroke-width="18"
          stroke-dasharray="${paidDash} ${circumference}" stroke-linecap="round" />
      </svg>
      <div class="donut-center">
        <strong>${paidPct}%</strong>
        <span>Collected</span>
      </div>
    </div>
    <div class="split-details">
      <div class="split-stat-row">
        <span class="split-legend"><span class="legend-dot paid"></span>Settled (${dashboard.paidBills} bills)</span>
        <strong>${formatCurrency(paid)}</strong>
      </div>
      <div class="split-stat-row">
        <span class="split-legend"><span class="legend-dot unpaid"></span>Pending (${dashboard.unpaidBills} bills)</span>
        <strong>${formatCurrency(unpaid)}</strong>
      </div>
      <div class="type-bars">
        <div>
          <div class="type-bar-head">
            <span>Domestic Share (${domPct}%)</span>
            <strong>${formatCurrency(domTotal)}</strong>
          </div>
          <div class="progress-track">
            <div class="progress-fill domestic" style="width:${domPct}%"></div>
          </div>
        </div>
        <div>
          <div class="type-bar-head">
            <span>Commercial Share (${comPct}%)</span>
            <strong>${formatCurrency(comTotal)}</strong>
          </div>
          <div class="progress-track">
            <div class="progress-fill commercial" style="width:${comPct}%"></div>
          </div>
        </div>
      </div>
    </div>
  `;
}

function renderConsumptionChart() {
  const container = document.getElementById("consumptionChart");
  if (!container) return;

  const byConn = new Map();
  for (const r of state.readings) {
    const key = r.connectionId;
    const prev = byConn.get(key) || {
      connectionId: key,
      name: r.consumerName || `Conn #${key}`,
      type: r.connectionType || "DOMESTIC",
      units: 0,
    };
    prev.units += Number(r.unitsConsumed || 0);
    byConn.set(key, prev);
  }

  const ranked = Array.from(byConn.values())
    .sort((a, b) => b.units - a.units)
    .slice(0, 6);

  if (ranked.length === 0) {
    container.innerHTML = `<div class="empty-cell">No meter consumption recorded yet.</div>`;
    return;
  }

  const maxUnits = Math.max(...ranked.map((item) => item.units), 1);
  container.innerHTML = ranked
    .map((item) => {
      const pct = Math.max(6, Math.round((item.units * 100) / maxUnits));
      const cls = item.type === "COMMERCIAL" ? "commercial" : "domestic";
      return `
        <div>
          <div class="bar-item-head">
            <span><strong>${escapeHtml(item.name)}</strong> <span class="bar-item-meta">#${item.connectionId} • ${item.type}</span></span>
            <strong>${item.units} u</strong>
          </div>
          <div class="progress-track">
            <div class="progress-fill ${cls}" style="width:${pct}%"></div>
          </div>
        </div>
      `;
    })
    .join("");
}

function renderOverviewUnpaid() {
  const tbody = document.getElementById("overviewUnpaidBody");
  if (!tbody) return;
  if (state.unpaidBills.length === 0) {
    tbody.innerHTML = `<tr><td colspan="6" class="empty-cell">All bills are settled!</td></tr>`;
    return;
  }

  tbody.innerHTML = state.unpaidBills
    .slice(0, 5)
    .map(
      (b) => `
      <tr>
        <td class="mono">#${b.billId}</td>
        <td>
          <strong>${escapeHtml(b.consumerName || "Consumer")}</strong>
          <div class="mono" style="color:var(--text-muted)">${escapeHtml(b.connectionType || "")}</div>
        </td>
        <td class="mono">${b.unitsConsumed} u</td>
        <td><strong>${formatCurrency(b.amount)}</strong></td>
        <td class="mono">${escapeHtml(b.dueDate)}</td>
        <td>
          <div class="action-group">
            <button class="btn btn-primary btn-sm" onclick="jumpToPayBill(${b.billId})">Pay</button>
            <button class="btn btn-secondary btn-sm" onclick="openSlabModal(${b.billId})">Slabs</button>
          </div>
        </td>
      </tr>
    `
    )
    .join("");
}

function renderOverviewPayments() {
  const tbody = document.getElementById("overviewPaymentsBody");
  if (!tbody) return;
  if (state.payments.length === 0) {
    tbody.innerHTML = `<tr><td colspan="5" class="empty-cell">No payment transactions yet.</td></tr>`;
    return;
  }

  tbody.innerHTML = state.payments
    .slice(0, 5)
    .map(
      (p) => `
      <tr>
        <td class="mono">#${p.paymentId}</td>
        <td>
          <strong>${escapeHtml(p.consumerName || "Consumer")}</strong>
          <div class="mono" style="color:var(--text-muted)">Bill #${p.billId}</div>
        </td>
        <td><span class="badge badge-active">${escapeHtml(p.paymentMode)}</span></td>
        <td><strong>${formatCurrency(p.amountPaid)}</strong></td>
        <td class="mono">${escapeHtml(p.paymentDate)}</td>
      </tr>
    `
    )
    .join("");
}

function renderCacheInspector() {
  if (!state.caches) return;
  const stats = state.caches[state.activeCacheKey];
  const metricsBar = document.getElementById("cacheMetricsBar");
  const grid = document.getElementById("bucketsGrid");
  if (!stats || !metricsBar || !grid) return;

  metricsBar.innerHTML = `
    <div class="metric-chip"><span>Size (Entries)</span><strong>${stats.size}</strong></div>
    <div class="metric-chip"><span>Capacity (Prime)</span><strong>${stats.capacity}</strong></div>
    <div class="metric-chip"><span>Load Factor</span><strong>${stats.loadFactor} / ${stats.maxLoadFactor}</strong></div>
    <div class="metric-chip"><span>Used Buckets</span><strong>${stats.nonEmptyBuckets} / ${stats.capacity}</strong></div>
    <div class="metric-chip"><span>Collisions</span><strong>${stats.collisionCount}</strong></div>
    <div class="metric-chip"><span>Max Chain</span><strong>${stats.maxChainLength}</strong></div>
    <div class="metric-chip"><span>Resizes</span><strong>${stats.resizeCount}</strong></div>
    <div class="metric-chip"><span>Hits / Misses</span><strong>${stats.hits} / ${stats.misses}</strong></div>
  `;

  const gridEl = document.getElementById("bucketsGrid");
  gridEl.innerHTML = stats.buckets
    .map((bucket) => {
      const hasItems = bucket.chainLength > 0;
      const hasCollision = bucket.chainLength > 1;
      const cls = `bucket-card ${hasItems ? "has-items" : ""} ${hasCollision ? "has-collision" : ""}`;
      const body = hasItems
        ? `<div class="bucket-chain">
            ${bucket.entries
              .map(
                (entry) => `
              <div class="chain-node">
                <div class="chain-node-top">
                  <span>Key: ${escapeHtml(entry.key)}</span>
                  <span>hash: ${entry.hash}</span>
                </div>
                <div class="chain-node-sub" title="${escapeHtml(entry.summary)}">${escapeHtml(entry.summary)}</div>
              </div>`
              )
              .join("")}
          </div>`
        : `<div class="bucket-empty">null (empty bucket)</div>`;

      return `
        <div class="${cls}">
          <div class="bucket-head">
            <span>Bucket [${bucket.bucketIndex}]</span>
            <span>chain: ${bucket.chainLength}</span>
          </div>
          ${body}
        </div>
      `;
    })
    .join("");
}

function renderConnections() {
  const search = document.getElementById("connSearchInput").value.trim().toLowerCase();
  const typeFilter = document.getElementById("connTypeFilter").value;

  const filtered = state.connections.filter((c) => {
    const matchesType = typeFilter === "ALL" || c.connectionType === typeFilter;
    const matchesSearch =
      !search ||
      String(c.connectionId).includes(search) ||
      c.consumerName.toLowerCase().includes(search) ||
      c.address.toLowerCase().includes(search);
    return matchesType && matchesSearch;
  });

  const tbody = document.getElementById("connectionsTableBody");
  if (filtered.length === 0) {
    tbody.innerHTML = `<tr><td colspan="6" class="empty-cell">No connections match your filter.</td></tr>`;
    return;
  }

  tbody.innerHTML = filtered
    .map((c) => {
      const nextStatus = c.status === "ACTIVE" ? "INACTIVE" : "ACTIVE";
      const typeCls = c.connectionType === "DOMESTIC" ? "badge-domestic" : "badge-commercial";
      const statusCls = c.status === "ACTIVE" ? "badge-active" : "badge-inactive";
      return `
        <tr>
          <td class="mono">#${c.connectionId}</td>
          <td><strong>${escapeHtml(c.consumerName)}</strong></td>
          <td>${escapeHtml(c.address)}</td>
          <td><span class="badge ${typeCls}">${c.connectionType}</span></td>
          <td><span class="badge ${statusCls}">${c.status}</span></td>
          <td>
            <button class="btn btn-secondary btn-sm" onclick="toggleConnectionStatus(${c.connectionId}, '${nextStatus}')">
              Set ${nextStatus}
            </button>
          </td>
        </tr>
      `;
    })
    .join("");
}

function renderReadings() {
  const tbody = document.getElementById("readingsTableBody");
  if (state.readings.length === 0) {
    tbody.innerHTML = `<tr><td colspan="6" class="empty-cell">No meter readings recorded yet.</td></tr>`;
    return;
  }

  tbody.innerHTML = state.readings
    .map(
      (r) => `
      <tr>
        <td class="mono">#${r.readingId}</td>
        <td>
          <strong>${escapeHtml(r.consumerName || "Consumer")}</strong>
          <div class="mono" style="color:var(--text-muted)">Conn #${r.connectionId}</div>
        </td>
        <td class="mono">${r.previousReading}</td>
        <td class="mono">${r.currentReading}</td>
        <td><strong>${r.unitsConsumed} units</strong></td>
        <td class="mono">${escapeHtml(r.readingDate)}</td>
      </tr>
    `
    )
    .join("");
}

function renderBills() {
  const search = document.getElementById("billSearchInput").value.trim().toLowerCase();
  const filtered = state.bills.filter((b) => {
    if (!search) return true;
    return (
      String(b.billId).includes(search) ||
      String(b.connectionId).includes(search) ||
      (b.consumerName || "").toLowerCase().includes(search)
    );
  });

  const tbody = document.getElementById("billsTableBody");
  if (filtered.length === 0) {
    tbody.innerHTML = `<tr><td colspan="8" class="empty-cell">No bills found for this filter.</td></tr>`;
    return;
  }

  tbody.innerHTML = filtered
    .map((b) => {
      const statusCls = b.status === "Paid" ? "badge-paid" : "badge-unpaid";
      const typeCls = b.connectionType === "DOMESTIC" ? "badge-domestic" : "badge-commercial";
      const payBtn =
        b.status === "Unpaid"
          ? `<button class="btn btn-primary btn-sm" onclick="jumpToPayBill(${b.billId})">Pay Now</button>`
          : "";
      return `
        <tr>
          <td class="mono">#${b.billId}</td>
          <td>
            <strong>${escapeHtml(b.consumerName || "Consumer")}</strong>
            <div class="mono" style="color:var(--text-muted)">Conn #${b.connectionId}</div>
          </td>
          <td><span class="badge ${typeCls}">${escapeHtml(b.connectionType || "")}</span></td>
          <td class="mono">${b.unitsConsumed} u</td>
          <td><strong>${formatCurrency(b.amount)}</strong></td>
          <td class="mono">${escapeHtml(b.dueDate)}</td>
          <td><span class="badge ${statusCls}">${b.status}</span></td>
          <td>
            <div class="action-group">
              <button class="btn btn-secondary btn-sm" onclick="openSlabModal(${b.billId})">Inspect Slabs</button>
              ${payBtn}
            </div>
          </td>
        </tr>
      `;
    })
    .join("");
}

function renderPayments() {
  const tbody = document.getElementById("paymentsTableBody");
  if (state.payments.length === 0) {
    tbody.innerHTML = `<tr><td colspan="6" class="empty-cell">No payments recorded yet.</td></tr>`;
    return;
  }

  tbody.innerHTML = state.payments
    .map(
      (p) => `
      <tr>
        <td class="mono">#${p.paymentId}</td>
        <td class="mono">Bill #${p.billId}</td>
        <td>
          <strong>${escapeHtml(p.consumerName || "Consumer")}</strong>
          <div class="mono" style="color:var(--text-muted)">Conn #${p.connectionId}</div>
        </td>
        <td><strong>${formatCurrency(p.amountPaid)}</strong></td>
        <td><span class="badge badge-active">${escapeHtml(p.paymentMode)}</span></td>
        <td class="mono">${escapeHtml(p.paymentDate)}</td>
      </tr>
    `
    )
    .join("");
}

function populateConnectionDropdown() {
  const select = document.getElementById("readingConnSelect");
  const currentVal = select.value;
  const activeConns = state.connections.filter((c) => c.status === "ACTIVE");

  select.innerHTML =
    `<option value="">Select an active connection...</option>` +
    activeConns
      .map(
        (c) =>
          `<option value="${c.connectionId}">#${c.connectionId} — ${escapeHtml(c.consumerName)} (${c.connectionType})</option>`
      )
      .join("");

  if (currentVal && activeConns.some((c) => String(c.connectionId) === currentVal)) {
    select.value = currentVal;
  }
}

function populateUnpaidBillsDropdown() {
  const select = document.getElementById("payBillSelect");
  const currentVal = select.value;
  const unpaid = state.unpaidBills;

  select.innerHTML =
    `<option value="">Choose an unpaid bill...</option>` +
    unpaid
      .map(
        (b) =>
          `<option value="${b.billId}" data-amount="${b.amount}">Bill #${b.billId} — ${escapeHtml(b.consumerName)} (${formatCurrency(b.amount)})</option>`
      )
      .join("");

  if (currentVal && unpaid.some((b) => String(b.billId) === currentVal)) {
    select.value = currentVal;
    syncSelectedBillAmount();
  }
}

function syncSelectedBillAmount() {
  const select = document.getElementById("payBillSelect");
  const selected = select.options[select.selectedIndex];
  const amountInput = document.getElementById("payAmountInput");
  amountInput.value = selected && selected.dataset.amount ? Number(selected.dataset.amount).toFixed(2) : "";
}

function updateReadingEstimate() {
  const connId = Number(document.getElementById("readingConnSelect").value);
  const prev = Number(document.getElementById("prevReadingInput").value || 0);
  const currRaw = document.getElementById("currReadingInput").value;
  const estUnitsEl = document.getElementById("estUnits");
  const estAmountEl = document.getElementById("estAmount");

  if (!connId || currRaw === "") {
    estUnitsEl.textContent = "0 units";
    estAmountEl.textContent = formatCurrency(0);
    return;
  }

  const curr = Number(currRaw);
  const units = curr - prev;
  if (units < 0) {
    estUnitsEl.textContent = "Invalid (< previous)";
    estAmountEl.textContent = "--";
    return;
  }

  const conn = state.connections.find((c) => c.connectionId === connId);
  const tariff = conn ? TARIFF_PREVIEW[conn.connectionType] : TARIFF_PREVIEW.DOMESTIC;

  let total = tariff.fixed;
  let remaining = units;
  let lower = 0;
  for (const [upper, rate] of tariff.slabs) {
    if (remaining <= 0) break;
    const cap = Number.isFinite(upper) ? upper - lower : remaining;
    const used = Math.min(remaining, cap);
    total += used * rate;
    remaining -= used;
    if (Number.isFinite(upper)) lower = upper;
  }

  estUnitsEl.textContent = `${units} units`;
  estAmountEl.textContent = formatCurrency(total);
}

// Exposed actions for inline table buttons
window.toggleConnectionStatus = async function (connectionId, nextStatus) {
  try {
    await apiRequest(`/connections/${connectionId}/status`, {
      method: "PATCH",
      body: JSON.stringify({ status: nextStatus }),
    });
    showToast(`Connection #${connectionId} updated to ${nextStatus}`);
    await loadAllData();
  } catch (err) {
    showToast(err.message, "error");
  }
};

window.openSlabModal = async function (billId) {
  try {
    const res = await apiRequest(`/bills/${billId}`);
    const bill = res.bill;
    document.getElementById("slabModalTitle").textContent = `Bill #${bill.billId} — Slab Breakdown`;
    document.getElementById("slabModalSubtitle").textContent =
      `${bill.consumerName} (Conn #${bill.connectionId} • ${bill.connectionType} • ${bill.unitsConsumed} units • ${res.cacheHit ? "Served from HashTable O(1)" : "Loaded from MySQL"})`;

    const tbody = document.getElementById("slabModalBody");
    tbody.innerHTML = (bill.slabBreakdown || [])
      .map(
        (s) => `
        <tr>
          <td>${escapeHtml(s.label)}</td>
          <td class="mono">${s.fixedCharge ? "—" : `${s.units} u`}</td>
          <td class="mono">${s.fixedCharge ? "Fixed" : formatCurrency(s.ratePerUnit)}</td>
          <td class="mono"><strong>${formatCurrency(s.charge)}</strong></td>
        </tr>
      `
      )
      .join("");

    document.getElementById("slabModalTotal").textContent = formatCurrency(bill.amount);
    document.getElementById("slabModal").hidden = false;
  } catch (err) {
    showToast(err.message, "error");
  }
};

window.jumpToPayBill = async function (billId) {
  switchTab("payments");
  // Ensure unpaid bills list includes it
  if (state.billStatusFilter !== "ALL" && state.billStatusFilter !== "Unpaid") {
    state.billStatusFilter = "ALL";
    state.bills = await apiRequest("/bills?status=ALL");
    populateUnpaidBillsDropdown();
  }
  const select = document.getElementById("payBillSelect");
  select.value = String(billId);
  syncSelectedBillAmount();
};

document.addEventListener("DOMContentLoaded", () => {
  const today = new Date().toISOString().slice(0, 10);
  document.getElementById("readingDateInput").value = today;
  document.getElementById("payDateInput").value = today;

  // Sidebar navigation & quick-action jumps
  document.querySelectorAll(".nav-item").forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.dataset.tab));
  });

  document.querySelectorAll("[data-nav-jump]").forEach((btn) => {
    btn.addEventListener("click", () => switchTab(btn.dataset.navJump));
  });

  document.getElementById("menuToggle").addEventListener("click", () => {
    document.getElementById("sidebar").classList.toggle("open");
  });

  document.getElementById("refreshBtn").addEventListener("click", loadAllData);

  // HashTable Inspector controls
  document.querySelectorAll("[data-cache]").forEach((btn) => {
    btn.addEventListener("click", () => {
      state.activeCacheKey = btn.dataset.cache;
      document.querySelectorAll("[data-cache]").forEach((b) => b.classList.toggle("active", b === btn));
      renderCacheInspector();
    });
  });

  const lookupTestBtn = document.getElementById("lookupTestBtn");
  if (lookupTestBtn) {
    lookupTestBtn.addEventListener("click", async () => {
    const id = Number(document.getElementById("lookupIdInput").value);
    if (!id || id <= 0) {
      showToast("Enter a valid numeric ID to lookup", "error");
      return;
    }
    try {
      const res = await apiRequest(
        `/cache/lookup?table=${encodeURIComponent(state.activeCacheKey)}&id=${id}`
      );
      state.caches = res.caches;
      renderCacheInspector();
      const box = document.getElementById("lookupResultBox");
      if (!res.found) {
        box.innerHTML = `<strong>NOT FOUND</strong> — ID #${id} does not exist in ${state.activeCacheKey} or MySQL (${res.elapsedNanos} ns).`;
      } else if (res.cacheHit) {
        box.innerHTML = `<strong>CACHE HIT (O(1))</strong> — Found ID #${id} in <code>Bucket [${res.bucketIndex}]</code> in <strong>${res.elapsedNanos} ns</strong> without querying MySQL.`;
      } else {
        box.innerHTML = `<strong>CACHE MISS</strong> — Queried MySQL and indexed ID #${id} into <code>Bucket [${res.bucketIndex}]</code> (${res.elapsedNanos} ns). Click Lookup again to see a Cache Hit!`;
      }
      // Update KPI hit rate
      const connCache = state.caches.connections;
      const billCache = state.caches.bills;
      const hits = connCache.hits + billCache.hits;
      const misses = connCache.misses + billCache.misses;
      const total = hits + misses;
      document.getElementById("kpiCacheHitRate").textContent =
        total === 0 ? "100%" : `${((hits * 100) / total).toFixed(1)}%`;
      document.getElementById("kpiCacheLookups").textContent = `${hits} hits / ${misses} misses`;
    } catch (err) {
      showToast(err.message, "error");
    }
    });
  }

  const evictKeyBtn = document.getElementById("evictKeyBtn");
  if (evictKeyBtn) {
    evictKeyBtn.addEventListener("click", async () => {
    const id = Number(document.getElementById("lookupIdInput").value);
    if (!id || id <= 0) {
      showToast("Enter a valid numeric ID to evict", "error");
      return;
    }
    try {
      const res = await apiRequest(
        `/cache/evict?table=${encodeURIComponent(state.activeCacheKey)}&id=${id}`,
        { method: "DELETE" }
      );
      state.caches = res.caches;
      renderCacheInspector();
      document.getElementById("lookupResultBox").innerHTML =
        `Evicted key <strong>#${id}</strong> from <code>${state.activeCacheKey}</code>. Next Lookup will trigger a <strong>CACHE MISS</strong> and reload from MySQL.`;
    } catch (err) {
      showToast(err.message, "error");
    }
    });
  }

  // Connections form & filters
  document.getElementById("connType").addEventListener("change", (e) => {
    const box = document.getElementById("connTariffPreview");
    if (e.target.value === "COMMERCIAL") {
      box.innerHTML =
        "<strong>Commercial Tariff:</strong> Fixed Rs. 200 | 1–25: Rs. 10/u | 26–60: Rs. 16/u | 61–100: Rs. 24/u | &gt;100: Rs. 32/u";
    } else {
      box.innerHTML =
        "<strong>Domestic Tariff:</strong> Fixed Rs. 50 | 1–15: Rs. 4/u | 16–30: Rs. 7.50/u | 31–50: Rs. 12/u | &gt;50: Rs. 18/u";
    }
  });

  document.getElementById("connectionForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      const payload = {
        consumerName: document.getElementById("connName").value.trim(),
        address: document.getElementById("connAddress").value.trim(),
        connectionType: document.getElementById("connType").value,
        status: document.getElementById("connStatus").value,
      };
      const created = await apiRequest("/connections", {
        method: "POST",
        body: JSON.stringify(payload),
      });
      e.target.reset();
      showToast(`Registered Connection #${created.connectionId} (${created.consumerName})`);
      await loadAllData();
    } catch (err) {
      showToast(err.message, "error");
    }
  });

  document.getElementById("connSearchInput").addEventListener("input", renderConnections);
  document.getElementById("connTypeFilter").addEventListener("change", renderConnections);

  // Meter readings form
  document.getElementById("readingConnSelect").addEventListener("change", async (e) => {
    const connId = e.target.value;
    const prevInput = document.getElementById("prevReadingInput");
    const currInput = document.getElementById("currReadingInput");
    if (!connId) {
      prevInput.value = "0";
      updateReadingEstimate();
      return;
    }
    try {
      const res = await apiRequest(`/connections/${connId}/latest-reading`);
      prevInput.value = res.previousReading;
      currInput.min = res.previousReading;
      updateReadingEstimate();
    } catch (err) {
      showToast(err.message, "error");
    }
  });

  document.getElementById("currReadingInput").addEventListener("input", updateReadingEstimate);

  document.getElementById("readingForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      const payload = {
        connectionId: Number(document.getElementById("readingConnSelect").value),
        currentReading: Number(document.getElementById("currReadingInput").value),
        readingDate: document.getElementById("readingDateInput").value,
      };
      const res = await apiRequest("/readings", {
        method: "POST",
        body: JSON.stringify(payload),
      });
      document.getElementById("currReadingInput").value = "";
      showToast(
        `Reading #${res.reading.readingId} saved (${res.reading.unitsConsumed} units). Generated Bill #${res.bill.billId} for ${formatCurrency(res.bill.amount)}.`
      );
      await loadAllData();
      // Refresh previous reading for same selected connection
      const selectedConn = document.getElementById("readingConnSelect").value;
      if (selectedConn) {
        const latest = await apiRequest(`/connections/${selectedConn}/latest-reading`);
        document.getElementById("prevReadingInput").value = latest.previousReading;
        updateReadingEstimate();
      }
    } catch (err) {
      showToast(err.message, "error");
    }
  });

  // Bills filters & modal
  document.querySelectorAll("[data-bill-status]").forEach((btn) => {
    btn.addEventListener("click", async () => {
      state.billStatusFilter = btn.dataset.billStatus;
      document.querySelectorAll("[data-bill-status]").forEach((b) => b.classList.toggle("active", b === btn));
      try {
        state.bills = await apiRequest(`/bills?status=${encodeURIComponent(state.billStatusFilter)}`);
        renderBills();
      } catch (err) {
        showToast(err.message, "error");
      }
    });
  });

  document.getElementById("billSearchInput").addEventListener("input", renderBills);

  document.getElementById("closeSlabModal").addEventListener("click", () => {
    document.getElementById("slabModal").hidden = true;
  });
  document.getElementById("slabModal").addEventListener("click", (e) => {
    if (e.target.id === "slabModal") {
      document.getElementById("slabModal").hidden = true;
    }
  });

  // Payments form
  document.getElementById("payBillSelect").addEventListener("change", syncSelectedBillAmount);

  document.getElementById("paymentForm").addEventListener("submit", async (e) => {
    e.preventDefault();
    try {
      const mode = document.querySelector('input[name="paymentMode"]:checked').value;
      const payload = {
        billId: Number(document.getElementById("payBillSelect").value),
        amountPaid: Number(document.getElementById("payAmountInput").value),
        paymentDate: document.getElementById("payDateInput").value,
        paymentMode: mode,
      };
      const payment = await apiRequest("/payments", {
        method: "POST",
        body: JSON.stringify(payload),
      });
      showToast(`Payment #${payment.paymentId} processed via ${payment.paymentMode}. Bill #${payment.billId} is now Paid.`);
      document.getElementById("payAmountInput").value = "";
      await loadAllData();
    } catch (err) {
      showToast(err.message, "error");
    }
  });

  loadAllData();
});
