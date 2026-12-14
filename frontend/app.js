const API_BASE = window.APP_CONFIG?.API_BASE_URL || "http://localhost:8080/api";
const SESSION_STORAGE_KEY = "pmi_session";

const MIX_COLORS = {
  UPI: "#00baf2",
  CARD: "#1769aa",
  WALLET: "#16845b",
  NETBANKING: "#64748b",
};

const state = {
  granularity: "daily",
  page: 0,
  size: 12,
  totalPages: 0,
  authConfig: null,
  session: null,
};

let salesChart;
let mixChart;
let searchTimer;
let latestReconciliation = null;
let liveEventSource = null;

function loadStoredSession() {
  try {
    const raw = sessionStorage.getItem(SESSION_STORAGE_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

function saveSession(authResponse) {
  state.session = authResponse;
  sessionStorage.setItem(SESSION_STORAGE_KEY, JSON.stringify(authResponse));
}

function clearSession() {
  state.session = null;
  sessionStorage.removeItem(SESSION_STORAGE_KEY);
}

function showAuthError(message) {
  const statusEl = document.getElementById("authStatus");
  statusEl.textContent = message;
  statusEl.classList.remove("hidden", "info");
}

function showAuthInfo(message) {
  const statusEl = document.getElementById("authStatus");
  statusEl.textContent = message;
  statusEl.classList.remove("hidden");
  statusEl.classList.add("info");
}

function clearAuthError() {
  const statusEl = document.getElementById("authStatus");
  statusEl.textContent = "";
  statusEl.classList.add("hidden");
  statusEl.classList.remove("info");
}

function setWarmupStatus(message, isReady = false) {
  const el = document.getElementById("backendWarmupStatus");
  if (!el) return;
  el.textContent = message;
  el.classList.toggle("ready", isReady);
}

function initialsFor(name) {
  const parts = String(name || "MS").trim().split(/\s+/);
  return parts
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() || "")
    .join("") || "MS";
}

function applyUserProfile(user) {
  const nameEl = document.getElementById("userName");
  const emailEl = document.getElementById("userEmail");
  const avatarEl = document.getElementById("userAvatar");
  const initialsEl = document.getElementById("userInitials");
  const activeMerchant = user.activeMerchantId || "DEMO_STORE";

  nameEl.textContent = user.fullName || user.merchantName || "Metro Stores";
  emailEl.textContent = user.email || "";
  initialsEl.textContent = initialsFor(user.fullName || user.merchantName);

  const badgeEl = document.getElementById("activeMerchantBadge");
  if (badgeEl) {
    badgeEl.textContent = `MERCHANT: ${activeMerchant}`;
  }
  const welcomeNameEl = document.getElementById("welcomeMerchantName");
  if (welcomeNameEl) {
    welcomeNameEl.textContent = user.merchantName || "Metro Stores";
  }

  if (user.pictureUrl) {
    avatarEl.src = user.pictureUrl;
    avatarEl.classList.remove("hidden");
    initialsEl.classList.add("hidden");
  } else {
    avatarEl.classList.add("hidden");
    initialsEl.classList.remove("hidden");
  }
}

function closeLiveStream() {
  if (liveEventSource) {
    liveEventSource.close();
    liveEventSource = null;
  }
  const badge = document.getElementById("liveStreamBadge");
  if (badge) {
    badge.textContent = "LIVE STREAM: OFF";
    badge.className = "badge badge-neutral";
  }
}

function prependLiveFeedItem(tx) {
  const log = document.getElementById("liveFeedLog");
  if (!log) return;
  if (log.querySelector("span.muted")) {
    log.innerHTML = "";
  }
  const item = document.createElement("div");
  item.className = "live-feed-item";
  item.innerHTML = `
    <span><strong>${escapeHtml(tx.referenceId)}</strong> &middot; ${escapeHtml(tx.paymentChannel || tx.paymentMethod)} &middot; ${escapeHtml(tx.customerLabel)}</span>
    <span>${formatCurrency(tx.amount)} <span class="badge ${statusBadgeClass(tx.status)}">${escapeHtml(tx.status)}</span></span>
  `;
  log.prepend(item);
  while (log.children.length > 8) {
    log.removeChild(log.lastChild);
  }
}

function startLiveStream() {
  closeLiveStream();
  const token = state.session?.token;
  if (!token || typeof EventSource === "undefined") {
    return;
  }

  const badge = document.getElementById("liveStreamBadge");
  const url = `${API_BASE}/payments/stream?token=${encodeURIComponent(token)}`;
  liveEventSource = new EventSource(url);

  liveEventSource.addEventListener("connected", () => {
    if (badge) {
      badge.textContent = "LIVE STREAM: ON";
      badge.className = "badge badge-success";
    }
  });

  liveEventSource.addEventListener("payment", async (event) => {
    try {
      const tx = JSON.parse(event.data);
      prependLiveFeedItem(tx);
      await loadDashboard();
    } catch {
      // Ignore malformed SSE frame
    }
  });

  liveEventSource.onerror = () => {
    if (badge) {
      badge.textContent = "LIVE STREAM: RECONNECTING";
      badge.className = "badge badge-pending";
    }
  };
}

function showLoginGate() {
  document.getElementById("appShell").classList.add("hidden");
  document.getElementById("loginGate").classList.remove("hidden");
}

function showWorkspace(user) {
  applyUserProfile(user);
  document.getElementById("loginGate").classList.add("hidden");
  document.getElementById("appShell").classList.remove("hidden");
  startLiveStream();
}

async function handleGoogleCredentialResponse(response) {
  showAuthInfo("Signing in with Google and connecting to backend...");
  try {
    const auth = await apiRequest("/auth/google", {
      method: "POST",
      body: JSON.stringify({ idToken: response.credential }),
      skipAuthHeader: true,
      retries: 1,
    });
    clearAuthError();
    saveSession(auth);
    showWorkspace(auth.user);
    await loadDashboard();
  } catch (err) {
    showAuthError(`Google sign-in failed: ${err.message}`);
  }
}

let googleButtonRenderedFor = "";

function renderGoogleSignInButton(clientId, retries = 20) {
  if (!clientId || googleButtonRenderedFor === clientId) {
    return;
  }
  const container = document.getElementById("googleBtnContainer");
  if (window.google?.accounts?.id) {
    googleButtonRenderedFor = clientId;
    container.innerHTML = "";
    window.google.accounts.id.initialize({
      client_id: clientId,
      callback: handleGoogleCredentialResponse,
    });
    window.google.accounts.id.renderButton(container, {
      theme: "outline",
      size: "large",
      shape: "pill",
      width: 320,
      text: "signin_with",
    });
    return;
  }

  if (retries > 0) {
    setTimeout(() => renderGoogleSignInButton(clientId, retries - 1), 250);
  } else {
    showAuthError(
      "Google Sign-In script was blocked or failed to load. If using Brave or an ad blocker, allow Google scripts for this site and refresh."
    );
  }
}

async function handleDemoLogin() {
  clearAuthError();
  try {
    const auth = await apiRequest("/auth/demo", {
      method: "POST",
      skipAuthHeader: true,
    });
    saveSession(auth);
    showWorkspace(auth.user);
    await loadDashboard();
  } catch (err) {
    showAuthError(`Demo sign-in failed: ${err.message}`);
  }
}

function handleLogout() {
  closeLiveStream();
  clearSession();
  if (window.google?.accounts?.id) {
    window.google.accounts.id.disableAutoSelect();
  }
  showLoginGate();
}

function formatCurrency(value, maximumFractionDigits = 0) {
  return new Intl.NumberFormat("en-IN", {
    style: "currency",
    currency: "INR",
    maximumFractionDigits,
  }).format(Number(value || 0));
}

function escapeHtml(value) {
  return String(value ?? "").replace(/[&<>"']/g, (char) => ({
    "&": "&amp;",
    "<": "&lt;",
    ">": "&gt;",
    '"': "&quot;",
    "'": "&#39;",
  }[char]));
}

async function apiRequest(path, options = {}) {
  const { skipAuthHeader = false, retries = 0, timeoutMs = 45000, ...fetchOptions } = options;
  const isFormData = fetchOptions.body instanceof FormData;
  const headers = {
    ...(isFormData ? {} : { "Content-Type": "application/json" }),
    ...(fetchOptions.headers || {}),
  };

  if (!skipAuthHeader && state.session?.token) {
    headers.Authorization = `Bearer ${state.session.token}`;
  }

  let lastError;
  for (let attempt = 0; attempt <= retries; attempt += 1) {
    const controller = new AbortController();
    const timer = setTimeout(() => controller.abort(), timeoutMs);
    try {
      const response = await fetch(API_BASE + path, {
        ...fetchOptions,
        headers,
        signal: controller.signal,
      });
      clearTimeout(timer);

      if (response.status === 401 && !skipAuthHeader) {
        clearSession();
        showLoginGate();
        showAuthError("Your session expired. Please sign in again.");
        throw new Error("Unauthorized");
      }

      if ([502, 503, 504].includes(response.status) && attempt < retries) {
        await new Promise((r) => setTimeout(r, 2000));
        continue;
      }

      if (!response.ok) {
        const rawBody = await response.text();
        let errorMessage = rawBody || `Request failed (${response.status})`;
        try {
          const parsed = JSON.parse(rawBody);
          if (parsed && parsed.message) {
            errorMessage = parsed.message;
          }
        } catch {
          // Keep rawBody fallback when response is not JSON
        }
        throw new Error(errorMessage);
      }

      return response.json();
    } catch (err) {
      clearTimeout(timer);
      lastError = err.name === "AbortError"
        ? new Error("Backend is still waking up (request timed out). Please try again.")
        : err;
      if (attempt < retries && lastError.message !== "Unauthorized") {
        await new Promise((r) => setTimeout(r, 2000));
        continue;
      }
      throw lastError;
    }
  }
  throw lastError;
}

function renderSalesChart(periodMetrics) {
  if (salesChart) {
    salesChart.destroy();
  }

  const canvas = document.getElementById("salesChart");
  salesChart = new Chart(canvas, {
    type: state.granularity === "daily" ? "line" : "bar",
    data: {
      labels: periodMetrics.map((point) => point.label),
      datasets: [
        {
          label: "Successful Volume",
          data: periodMetrics.map((point) => Number(point.totalAmount)),
          borderColor: "#1769aa",
          backgroundColor:
            state.granularity === "daily"
              ? "rgba(23, 105, 170, 0.12)"
              : "rgba(23, 105, 170, 0.85)",
          borderRadius: 6,
          fill: state.granularity === "daily",
          tension: 0.3,
        },
      ],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      plugins: {
        legend: { display: false },
        tooltip: {
          callbacks: {
            afterLabel(context) {
              const point = periodMetrics[context.dataIndex];
              return `${point.transactionCount} txns · ${point.successRate}% success`;
            },
          },
        },
      },
      scales: {
        y: { beginAtZero: true },
      },
    },
  });
}

function renderPaymentMixChart(methodTotals) {
  if (mixChart) {
    mixChart.destroy();
  }

  const entries = Object.entries(methodTotals || {});
  const totalAmount = entries.reduce((sum, [, val]) => sum + Number(val || 0), 0);
  const labels = entries.map(([method]) => method);
  const values = entries.map(([, val]) => Number(val));
  const colors = labels.map((label) => MIX_COLORS[label] || "#94a3b8");

  mixChart = new Chart(document.getElementById("mixChart"), {
    type: "doughnut",
    data: {
      labels,
      datasets: [
        {
          data: values,
          backgroundColor: colors,
          borderWidth: 2,
          borderColor: "#ffffff",
        },
      ],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      cutout: "66%",
      plugins: {
        legend: { display: false },
      },
    },
  });

  const legendEl = document.getElementById("mixLegend");
  legendEl.innerHTML = entries
    .map(([method, value]) => {
      const share = totalAmount > 0 ? ((Number(value) / totalAmount) * 100).toFixed(1) : "0.0";
      const color = MIX_COLORS[method] || "#94a3b8";
      return `
        <div class="mix-row">
          <span class="mix-label">
            <span class="mix-dot" style="background:${color}"></span>
            ${escapeHtml(method)}
          </span>
          <span>${formatCurrency(value)} (${share}%)</span>
        </div>`;
    })
    .join("");
}

function statusBadgeClass(status) {
  if (status === "SUCCESS") return "badge-success";
  if (status === "FAILED") return "badge-failed";
  if (status === "PENDING") return "badge-pending";
  return "badge-neutral";
}

function formatRowDetail(tx) {
  if (tx.status === "FAILED" && tx.failureReason) {
    return `<span class="badge badge-failed">${escapeHtml(tx.failureReason)}</span>`;
  }
  if (tx.settlementStatus === "DISCREPANCY" || tx.settlementStatus === "UNMATCHED") {
    return `<span class="badge badge-pending">${escapeHtml(tx.settlementStatus)}</span>`;
  }
  if (tx.settlementStatus && tx.settlementStatus !== "NOT_APPLICABLE") {
    return `<span class="badge badge-neutral">${escapeHtml(tx.settlementStatus)}</span>`;
  }
  return '<span class="muted">&mdash;</span>';
}

function buildTransactionParams() {
  const params = new URLSearchParams();
  params.set("page", String(state.page));
  params.set("size", String(state.size));

  const search = document.getElementById("searchInput").value.trim();
  const status = document.getElementById("statusFilter").value;
  const method = document.getElementById("methodFilter").value;
  const from = document.getElementById("fromDate").value;
  const to = document.getElementById("toDate").value;

  if (search) params.set("search", search);
  if (status) params.set("status", status);
  if (method) params.set("paymentMethod", method);
  if (from) params.set("from", from);
  if (to) params.set("to", to);

  return params.toString();
}

async function loadTransactions() {
  try {
    const query = buildTransactionParams();
    const paged = await apiRequest(`/transactions/search?${query}`);
    state.totalPages = paged.totalPages;

    const rowsHtml = paged.items
      .map((tx) => {
        const channelText = tx.paymentChannel && tx.paymentChannel !== tx.paymentMethod
          ? `<span class="channel-sub">${escapeHtml(tx.paymentChannel)}</span>`
          : "";
        return `
          <tr>
            <td><strong>${escapeHtml(tx.referenceId)}</strong></td>
            <td>${escapeHtml(tx.customerLabel)}</td>
            <td>${escapeHtml(tx.paymentMethod)}${channelText}</td>
            <td>${new Date(tx.transactionTime).toLocaleString("en-IN")}</td>
            <td>${formatCurrency(tx.amount)}</td>
            <td><span class="badge ${statusBadgeClass(tx.status)}">${escapeHtml(tx.status)}</span></td>
            <td>${formatRowDetail(tx)}</td>
          </tr>`;
      })
      .join("");

    document.getElementById("rows").innerHTML =
      rowsHtml || '<tr><td colspan="7">No transactions match the selected filters.</td></tr>';

    document.getElementById("filteredSummary").textContent =
      `${paged.totalElements} matching · Successful total: ${formatCurrency(paged.filteredSuccessAmount)}`;

    const displayPage = paged.totalPages === 0 ? 0 : paged.page + 1;
    document.getElementById("pageInfo").textContent =
      `Page ${displayPage} of ${paged.totalPages} (${paged.totalElements} records)`;

    document.getElementById("prevPage").disabled = paged.page <= 0;
    document.getElementById("nextPage").disabled = paged.page + 1 >= paged.totalPages;
  } catch (err) {
    document.getElementById("rows").innerHTML =
      `<tr><td colspan="7">Could not load transactions: ${escapeHtml(err.message)}</td></tr>`;
  }
}

async function loadPeriodChart() {
  const periodMetrics = await apiRequest(
    `/analytics/period?granularity=${encodeURIComponent(state.granularity)}`
  );
  renderSalesChart(periodMetrics);
}

function renderSmartAnalytics(smart) {
  document.getElementById("businessSummary").textContent = smart.businessSummary;

  const comparisons = [smart.weeklyComparison, smart.monthlyComparison];
  document.getElementById("periodComparisons").innerHTML = comparisons
    .map((item) => {
      const up = item.volumeChangePct >= 0;
      const badgeClass = up ? "badge-success" : "badge-failed";
      const sign = up ? "+" : "";
      const rateSign = item.successRateDelta >= 0 ? "+" : "";
      return `
        <div class="compare-card">
          <div class="compare-head">
            <strong>${escapeHtml(item.label)}</strong>
            <span class="badge ${badgeClass}">${sign}${item.volumeChangePct}% vol</span>
          </div>
          <div class="compare-values">
            <span class="compare-main">${formatCurrency(item.currentVolume)}</span>
            <span class="compare-sub">Prev: ${formatCurrency(item.previousVolume)}</span>
          </div>
          <div class="compare-sub" style="margin-top:6px;">
            Success rate: ${item.currentSuccessRate}% (${rateSign}${item.successRateDelta} pts vs ${item.previousSuccessRate}%)
          </div>
        </div>`;
    })
    .join("");

  document.getElementById("channelReliabilityRows").innerHTML = (smart.channelReliability || [])
    .map((ch) => {
      const rateClass = ch.failureRatePct >= 15 ? "badge-failed" : "badge-neutral";
      return `
        <tr>
          <td><strong>${escapeHtml(ch.paymentChannel)}</strong></td>
          <td>${ch.totalCount}</td>
          <td><span class="badge ${rateClass}">${ch.failureRatePct}%</span></td>
          <td>${formatCurrency(ch.feePaid, 2)}</td>
          <td>${escapeHtml(ch.topFailureReason)}</td>
        </tr>`;
    })
    .join("");

  const reasonsHtml = (smart.topFailureReasons || [])
    .map(
      (r) => `
      <div class="reason-row">
        <span><strong>${escapeHtml(r.reason)}</strong> &middot; ${r.count} failed</span>
        <span>${formatCurrency(r.lostVolume)} at risk</span>
      </div>`
    )
    .join("");
  document.getElementById("failureReasonsList").innerHTML =
    reasonsHtml || '<p class="muted">No failed transactions recorded.</p>';

  const anomaliesHtml = (smart.anomalies || [])
    .map((a) => {
      const sevClass = a.severity === "WARN" ? "badge-pending" : "badge-neutral";
      return `
        <div class="anomaly-item">
          <div class="compare-head" style="margin-bottom:4px;">
            <strong>${escapeHtml(a.title)}</strong>
            <span class="badge ${sevClass}">${escapeHtml(a.severity)}</span>
          </div>
          <p>${escapeHtml(a.description)}</p>
        </div>`;
    })
    .join("");
  document.getElementById("anomalyList").innerHTML =
    anomaliesHtml || '<p class="muted">No unusual anomalies detected.</p>';

  const peak = smart.peakActivity;
  const econ = smart.paymentMixEconomics;
  document.getElementById("growthKpis").innerHTML = `
    <article>
      <small>Peak activity window</small>
      <strong>${escapeHtml(peak.peakHourWindow)}</strong>
      <small>${peak.peakHourTransactions} txns · Peak day: ${escapeHtml(peak.peakDayOfWeek)}</small>
    </article>
    <article>
      <small>Highest revenue day</small>
      <strong>${formatCurrency(peak.highestDayVolume)}</strong>
      <small>Recorded on ${escapeHtml(peak.highestDayDate)}</small>
    </article>
    <article>
      <small>Paytm channel share</small>
      <strong>${econ.paytmChannelSharePct}%</strong>
      <small>Overall UPI share: ${econ.upiVolumeSharePct}%</small>
    </article>
    <article>
      <small>Est. monthly MDR savings</small>
      <strong>${formatCurrency(econ.estimatedMonthlyFeeSavingsIfShift)}</strong>
      <small>90-day fees paid: ${formatCurrency(econ.totalFeesPaid)}</small>
    </article>
  `;

  document.getElementById("recommendationsGrid").innerHTML = (smart.recommendations || [])
    .map((rec) => {
      const pClass = rec.priority === "HIGH" ? "badge-failed" : "badge-pending";
      return `
        <div class="rec-card">
          <div class="rec-top">
            <span class="badge ${pClass}">${escapeHtml(rec.priority)} PRIORITY</span>
          </div>
          <h4>${escapeHtml(rec.title)}</h4>
          <div class="rec-impact">${escapeHtml(rec.impact)}</div>
          <p>${escapeHtml(rec.rationale)}</p>
        </div>`;
    })
    .join("");
}

function renderReconciliationExceptions() {
  if (!latestReconciliation) {
    return;
  }

  const filter = document.getElementById("reconFilter").value;
  const items = (latestReconciliation.exceptions || []).filter(
    (ex) => !filter || ex.settlementStatus === filter
  );

  const html = items
    .map((ex) => {
      const badgeClass =
        ex.settlementStatus === "DISCREPANCY" || ex.settlementStatus === "UNMATCHED"
          ? "badge-failed"
          : "badge-pending";
      return `
        <tr>
          <td><strong>${escapeHtml(ex.referenceId)}</strong><span class="channel-sub">${escapeHtml(ex.customerLabel)}</span></td>
          <td>${escapeHtml(ex.paymentChannel)}</td>
          <td><span class="badge ${badgeClass}">${escapeHtml(ex.settlementStatus)}</span></td>
          <td>${formatCurrency(ex.expectedNetAmount, 2)}</td>
          <td>${formatCurrency(ex.actualSettledAmount, 2)}</td>
          <td><strong>${formatCurrency(ex.varianceAmount, 2)}</strong></td>
        </tr>`;
    })
    .join("");

  document.getElementById("reconExceptionRows").innerHTML =
    html || '<tr><td colspan="6">No reconciliation exceptions match this filter.</td></tr>';
}

function renderReconciliation(recon) {
  latestReconciliation = recon;
  const s = recon.summary;

  document.getElementById("reconKpis").innerHTML = `
    <article>
      <small>Expected net settlement</small>
      <strong>${formatCurrency(s.expectedNetAmount, 2)}</strong>
      <small>Gross ${formatCurrency(s.grossSuccessfulAmount)} &minus; fees ${formatCurrency(s.totalFeesDeducted, 2)}</small>
    </article>
    <article>
      <small>Actual settled</small>
      <strong>${formatCurrency(s.actualSettledAmount, 2)}</strong>
      <small>${s.settledCount} of ${s.totalSuccessfulCount} settled (${s.reconciledRatePct}%)</small>
    </article>
    <article>
      <small>Pending &amp; unmatched</small>
      <strong>${formatCurrency(Number(s.pendingSettlementAmount) + Number(s.unmatchedAmount), 2)}</strong>
      <small>${s.pendingSettlementCount} pending · ${s.unmatchedCount} unmatched</small>
    </article>
    <article>
      <small>Discrepancy shortfall</small>
      <strong>${formatCurrency(s.totalDiscrepancyGap, 2)}</strong>
      <small>${s.discrepancyCount} records need review</small>
    </article>
  `;

  renderReconciliationExceptions();

  document.getElementById("reconBatchRows").innerHTML = (recon.batches || [])
    .map((b) => {
      const flagBadge =
        b.discrepancyCount > 0
          ? `<span class="badge badge-failed">${b.discrepancyCount} issue</span>`
          : '<span class="badge badge-success">Clean</span>';
      return `
        <tr>
          <td><strong>${escapeHtml(b.batchId)}</strong></td>
          <td>${b.transactionCount}</td>
          <td>${formatCurrency(b.grossAmount)}</td>
          <td>${formatCurrency(b.settledAmount, 2)}</td>
          <td>${flagBadge}</td>
        </tr>`;
    })
    .join("") || '<tr><td colspan="5">No settlement batches available.</td></tr>';
}

async function loadGateways() {
  const connections = await apiRequest("/gateways");
  const activeMerchant = state.session?.user?.activeMerchantId || "DEMO_STORE";

  const switcher = document.getElementById("merchantSwitcher");
  const options = ['<option value="DEMO_STORE">DEMO_STORE (Demo Dataset)</option>'];
  connections.forEach((conn) => {
    options.push(
      `<option value="${escapeHtml(conn.merchantId)}">${escapeHtml(conn.displayName)} (${escapeHtml(conn.provider)} · ${conn.transactionCount} txns)</option>`
    );
  });
  switcher.innerHTML = options.join("");
  switcher.value = activeMerchant;

  const listEl = document.getElementById("connectedGatewaysList");
  listEl.innerHTML = connections
    .map((conn) => {
      const statusBadge = conn.active
        ? '<span class="badge badge-success">ACTIVE</span>'
        : `<button class="btn-secondary switch-gw-btn" data-merchant="${escapeHtml(conn.merchantId)}" type="button">Use Workspace</button>`;
      return `
        <div class="gateway-item">
          <div>
            <strong>${escapeHtml(conn.displayName)} (${escapeHtml(conn.provider)})</strong>
            <span class="muted">ID: ${escapeHtml(conn.maskedKeyHint || conn.merchantId)} &middot; ${conn.transactionCount} txns</span>
          </div>
          ${statusBadge}
        </div>`;
    })
    .join("");

  listEl.querySelectorAll(".switch-gw-btn").forEach((btn) => {
    btn.addEventListener("click", () => switchMerchantWorkspace(btn.dataset.merchant));
  });
}

async function switchMerchantWorkspace(merchantId) {
  const statusEl = document.getElementById("gatewayStatusMsg");
  statusEl.textContent = "Switching merchant workspace...";
  try {
    const updatedProfile = await apiRequest("/gateways/switch", {
      method: "POST",
      body: JSON.stringify({ merchantId }),
    });
    saveSession({ token: state.session.token, user: updatedProfile });
    applyUserProfile(updatedProfile);
    startLiveStream();
    await loadDashboard();
    statusEl.textContent = `Active workspace: ${updatedProfile.activeMerchantId}`;
  } catch (err) {
    statusEl.textContent = `Switch failed: ${err.message}`;
  }
}

async function handleConnectGateway(event) {
  event.preventDefault();
  const statusEl = document.getElementById("gatewayStatusMsg");
  statusEl.textContent = "Connecting gateway and fetching transactions...";

  const provider = document.getElementById("gatewayProvider").value;
  const merchantId = document.getElementById("gatewayMerchantId").value.trim();
  const displayName = document.getElementById("gatewayDisplayName").value.trim();
  const apiSecret = document.getElementById("gatewaySecret").value.trim();

  try {
    const result = await apiRequest("/gateways/connect", {
      method: "POST",
      body: JSON.stringify({ provider, merchantId, displayName, apiSecret }),
    });
    statusEl.textContent = result.message;
    document.getElementById("gatewaySecret").value = "";

    const profile = await apiRequest("/auth/me");
    saveSession({ token: state.session.token, user: profile });
    applyUserProfile(profile);
    startLiveStream();
    await loadDashboard();
  } catch (err) {
    statusEl.textContent = `Connection failed: ${err.message}`;
  }
}

async function handleSyncActiveGateway() {
  const statusEl = document.getElementById("gatewayStatusMsg");
  statusEl.textContent = "Syncing gateway transactions...";
  try {
    const result = await apiRequest("/gateways/sync", { method: "POST" });
    statusEl.textContent = result.message;
    await loadDashboard();
  } catch (err) {
    statusEl.textContent = `Sync failed: ${err.message}`;
  }
}

async function handleSimulateLivePayment() {
  const statusEl = document.getElementById("gatewayStatusMsg");
  try {
    const tx = await apiRequest("/payments/simulate", { method: "POST" });
    statusEl.textContent = `Live payment recorded: ${tx.referenceId} (${tx.paymentChannel} · ${formatCurrency(tx.amount)} · ${tx.status})`;
    if (!liveEventSource || liveEventSource.readyState !== EventSource.OPEN) {
      prependLiveFeedItem(tx);
      await loadDashboard();
    }
  } catch (err) {
    statusEl.textContent = `Simulation failed: ${err.message}`;
  }
}

async function handleIngestCustomPayment(event) {
  event.preventDefault();
  const statusEl = document.getElementById("gatewayStatusMsg");
  const channel = document.getElementById("ingestChannel").value;
  const method = channel.includes("CARD")
    ? "CARD"
    : (channel.includes("WALLET") ? "WALLET" : (channel.includes("NETBANKING") ? "NETBANKING" : "UPI"));

  const payload = {
    customerLabel: document.getElementById("ingestCustomer").value.trim(),
    paymentChannel: channel,
    paymentMethod: method,
    amount: Number(document.getElementById("ingestAmount").value),
    status: document.getElementById("ingestStatus").value,
  };

  try {
    const tx = await apiRequest("/payments/ingest", {
      method: "POST",
      body: JSON.stringify(payload),
    });
    document.getElementById("ingestCustomer").value = "";
    document.getElementById("ingestAmount").value = "";
    statusEl.textContent = `Recorded ${tx.referenceId} (${formatCurrency(tx.amount)})`;
    if (!liveEventSource || liveEventSource.readyState !== EventSource.OPEN) {
      prependLiveFeedItem(tx);
      await loadDashboard();
    }
  } catch (err) {
    statusEl.textContent = `Ingest failed: ${err.message}`;
  }
}

async function handleCsvUpload() {
  const fileInput = document.getElementById("csvFileInput");
  const statusEl = document.getElementById("csvStatusMsg");
  if (!fileInput.files || fileInput.files.length === 0) {
    statusEl.textContent = "Please choose a .csv file first.";
    return;
  }

  const formData = new FormData();
  formData.append("file", fileInput.files[0]);
  statusEl.textContent = "Uploading and importing CSV records...";

  try {
    const result = await apiRequest("/transactions/import", {
      method: "POST",
      body: formData,
    });
    statusEl.textContent = result.message;
    fileInput.value = "";
    await loadDashboard();
  } catch (err) {
    statusEl.textContent = `CSV import failed: ${err.message}`;
  }
}

function downloadSampleCsv() {
  const today = new Date().toISOString().slice(0, 10);
  const sample = [
    "reference_id,customer_label,payment_method,payment_channel,amount,status,failure_reason,settlement_status,transaction_time",
    `CSV-DEMO-101,Aarav@okaxis,UPI,GPAY_UPI,850.00,SUCCESS,,PENDING_SETTLEMENT,${today}T10:15:00`,
    `CSV-DEMO-102,Neha Stores,UPI,PAYTM_UPI_QR,1420.00,SUCCESS,,PENDING_SETTLEMENT,${today}T11:20:00`,
    `CSV-DEMO-103,Rohan Card,CARD,CREDIT_CARD,2600.00,FAILED,ISSUER_DECLINED,NOT_APPLICABLE,${today}T12:05:00`,
    `CSV-DEMO-104,Priya@ybl,UPI,PHONEPE_UPI,540.00,SUCCESS,,PENDING_SETTLEMENT,${today}T13:10:00`,
  ].join("\n");

  const blob = new Blob([sample], { type: "text/csv;charset=utf-8;" });
  const url = URL.createObjectURL(blob);
  const link = document.createElement("a");
  link.href = url;
  link.download = "paytm_merchant_sample.csv";
  link.click();
  URL.revokeObjectURL(url);
}

function setCheckoutStatus(message, variant = "info") {
  const el = document.getElementById("checkoutStatusMsg");
  if (!el) return;
  el.textContent = message;
  el.className = "checkout-status";
  if (variant === "success") el.classList.add("success");
  if (variant === "error") el.classList.add("error");
  el.classList.remove("hidden");
}

async function handleRazorpayCheckout() {
  const amountInr = Number(document.getElementById("checkoutAmountInr").value);
  const amountPaise = Math.round(amountInr * 100);
  if (!Number.isFinite(amountPaise) || amountPaise < 100) {
    setCheckoutStatus("Minimum Razorpay order amount is ₹1.00 (100 paise).", "error");
    return;
  }

  if (typeof window.Razorpay !== "function") {
    setCheckoutStatus(
      "Razorpay checkout.js failed to load. Check your connection or browser blocker.",
      "error"
    );
    return;
  }

  const payBtn = document.getElementById("razorpayPayBtn");
  payBtn.disabled = true;
  setCheckoutStatus("Creating Razorpay order...", "info");

  try {
    const order = await apiRequest("/create-order", {
      method: "POST",
      body: JSON.stringify({
        amount: amountPaise,
        currency: "INR",
        receipt: `pmi_rcpt_${Date.now()}`,
      }),
    });

    const user = state.session?.user || {};
    const rzp = new window.Razorpay({
      key: order.key_id,
      amount: order.amount,
      currency: order.currency,
      name: user.merchantName || "Paytm Merchant Intelligence",
      description: "Live Standard Checkout",
      order_id: order.order_id,
      prefill: {
        name: user.fullName || "",
        email: user.email || "",
      },
      handler: async (paymentRes) => {
        setCheckoutStatus("Verifying payment signature with backend...", "info");
        try {
          const verification = await apiRequest("/verify-payment", {
            method: "POST",
            body: JSON.stringify({
              razorpay_payment_id: paymentRes.razorpay_payment_id,
              razorpay_order_id: paymentRes.razorpay_order_id,
              razorpay_signature: paymentRes.razorpay_signature,
              amount: order.amount,
            }),
          });
          setCheckoutStatus(
            `Payment verified (${verification.paymentId})! Added to live ledger.`,
            "success"
          );
          if (verification.transaction) {
            prependLiveFeedItem(verification.transaction);
          }
          await loadDashboard();
        } catch (verifyErr) {
          setCheckoutStatus(`Verification failed: ${verifyErr.message}`, "error");
        } finally {
          payBtn.disabled = false;
        }
      },
      modal: {
        ondismiss: () => {
          payBtn.disabled = false;
          setCheckoutStatus("Payment cancelled by user before completion.", "error");
        },
      },
    });

    rzp.on("payment.failed", (failure) => {
      payBtn.disabled = false;
      const reason = failure?.error?.description || failure?.error?.reason || "Payment failed";
      setCheckoutStatus(`Razorpay payment failed: ${reason}`, "error");
    });

    rzp.open();
  } catch (err) {
    payBtn.disabled = false;
    setCheckoutStatus(`Could not start checkout: ${err.message}`, "error");
  }
}

async function loadDashboard() {
  try {
    const [dashboard, insights, periodMetrics, smartAnalytics, reconciliation] = await Promise.all([
      apiRequest("/dashboard"),
      apiRequest("/insights"),
      apiRequest(`/analytics/period?granularity=${encodeURIComponent(state.granularity)}`),
      apiRequest("/analytics/smart"),
      apiRequest("/reconciliation"),
    ]);

    document.getElementById("totalValue").textContent = formatCurrency(dashboard.totalTransactionValue);
    document.getElementById("totalCount").textContent = dashboard.totalTransactions;
    document.getElementById("successRate").textContent = `${dashboard.successRate}%`;
    document.getElementById("failedCount").textContent = dashboard.failedTransactions;

    document.getElementById("topMethod").textContent = `Leading method: ${insights.topPaymentMethod}`;
    document.getElementById("insightText").textContent = insights.message;

    renderSalesChart(periodMetrics);
    renderPaymentMixChart(insights.paymentMethodTotals);
    renderSmartAnalytics(smartAnalytics);
    renderReconciliation(reconciliation);
    await loadGateways();
    await loadTransactions();
  } catch (err) {
    document.getElementById("answer").textContent =
      `Could not load backend. Start Spring Boot and MySQL. ${err.message}`;
  }
}

async function handleAssistantSubmit(event) {
  event.preventDefault();
  const answerEl = document.getElementById("answer");
  const modeEl = document.getElementById("assistantMode");
  const factsEl = document.getElementById("verifiedFacts");
  const disclaimerEl = document.getElementById("assistantDisclaimer");

  const question = document.getElementById("question").value;
  answerEl.textContent = "Querying verified merchant data...";
  factsEl.innerHTML = "";

  try {
    const result = await apiRequest("/assistant", {
      method: "POST",
      body: JSON.stringify({ question }),
    });
    answerEl.textContent = result.answer;
    modeEl.textContent = result.mode;
    modeEl.className =
      result.mode === "LLM_GROUNDED" ? "badge badge-success" : "badge badge-neutral";

    factsEl.innerHTML = (result.verifiedFacts || [])
      .map((fact) => `<span class="fact-pill">${escapeHtml(fact)}</span>`)
      .join("");

    if (result.disclaimer) {
      disclaimerEl.textContent = result.disclaimer;
    }
  } catch (err) {
    modeEl.textContent = "ERROR";
    modeEl.className = "badge badge-failed";
    answerEl.textContent = `Assistant error: ${err.message}`;
  }
}

function resetAllFilters() {
  document.getElementById("searchInput").value = "";
  document.getElementById("statusFilter").value = "";
  document.getElementById("methodFilter").value = "";
  document.getElementById("fromDate").value = "";
  document.getElementById("toDate").value = "";
  state.page = 0;
  loadTransactions();
}

document.getElementById("demoLoginBtn").addEventListener("click", handleDemoLogin);
document.getElementById("logoutBtn").addEventListener("click", handleLogout);

document.getElementById("refresh").addEventListener("click", loadDashboard);
document.getElementById("simulateBtn").addEventListener("click", handleSimulateLivePayment);
document.getElementById("syncGatewayBtn").addEventListener("click", handleSyncActiveGateway);
document.getElementById("merchantSwitcher").addEventListener("change", (e) => {
  switchMerchantWorkspace(e.target.value);
});
document.getElementById("connectGatewayForm").addEventListener("submit", handleConnectGateway);
document.getElementById("ingestPaymentForm").addEventListener("submit", handleIngestCustomPayment);
document.getElementById("uploadCsvBtn").addEventListener("click", handleCsvUpload);
document.getElementById("downloadSampleCsvBtn").addEventListener("click", downloadSampleCsv);
document.getElementById("razorpayPayBtn").addEventListener("click", handleRazorpayCheckout);
document.getElementById("reconFilter").addEventListener("change", renderReconciliationExceptions);

document.querySelectorAll(".seg-btn").forEach((btn) => {
  btn.addEventListener("click", async () => {
    document.querySelectorAll(".seg-btn").forEach((b) => b.classList.remove("active"));
    btn.classList.add("active");
    state.granularity = btn.dataset.granularity;
    await loadPeriodChart();
  });
});

document.getElementById("searchInput").addEventListener("input", () => {
  clearTimeout(searchTimer);
  searchTimer = setTimeout(() => {
    state.page = 0;
    loadTransactions();
  }, 250);
});

["statusFilter", "methodFilter", "fromDate", "toDate"].forEach((id) => {
  document.getElementById(id).addEventListener("change", () => {
    state.page = 0;
    loadTransactions();
  });
});

document.getElementById("resetFilters").addEventListener("click", resetAllFilters);

document.getElementById("prevPage").addEventListener("click", () => {
  if (state.page > 0) {
    state.page -= 1;
    loadTransactions();
  }
});

document.getElementById("nextPage").addEventListener("click", () => {
  if (state.page + 1 < state.totalPages) {
    state.page += 1;
    loadTransactions();
  }
});

document.getElementById("askForm").addEventListener("submit", handleAssistantSubmit);

document.querySelectorAll(".chip").forEach((chip) => {
  chip.addEventListener("click", () => {
    document.getElementById("question").value = chip.textContent;
    document.getElementById("askForm").requestSubmit();
  });
});

async function initializeApp() {
  clearAuthError();
  showLoginGate();

  // Render Google Sign-In immediately if Client ID is known locally/from config.js
  // so the login screen never appears blank while a sleeping backend wakes up.
  const preconfiguredClientId = window.APP_CONFIG?.GOOGLE_CLIENT_ID || "";
  if (preconfiguredClientId) {
    document.getElementById("googleSetupHint").classList.add("hidden");
    renderGoogleSignInButton(preconfiguredClientId);
  }

  const stored = loadStoredSession();
  if (stored?.token && stored?.user) {
    state.session = stored;
    showWorkspace(stored.user);
    setWarmupStatus("Verifying session...", false);
    try {
      const profile = await apiRequest("/auth/me", { retries: 1 });
      saveSession({ token: stored.token, user: profile });
      applyUserProfile(profile);
      await loadDashboard();
      return;
    } catch {
      clearSession();
      showLoginGate();
    }
  }

  setWarmupStatus("Waking up backend server (free tier may take ~45–60s)...");
  try {
    const config = await apiRequest("/auth/config", {
      skipAuthHeader: true,
      retries: 1,
      timeoutMs: 45000,
    });
    state.authConfig = config;
    setWarmupStatus("Backend server connected", true);

    const clientId = config.googleClientId || preconfiguredClientId;
    const setupHint = document.getElementById("googleSetupHint");

    if (config.googleEnabled && clientId) {
      setupHint.classList.add("hidden");
      renderGoogleSignInButton(clientId);
    } else if (!preconfiguredClientId) {
      setupHint.classList.remove("hidden");
    }

    const demoBtn = document.getElementById("demoLoginBtn");
    const demoDivider = document.getElementById("demoDivider");
    if (config.demoLoginEnabled) {
      demoBtn.classList.remove("hidden");
      demoDivider.classList.remove("hidden");
    } else {
      demoBtn.classList.add("hidden");
      demoDivider.classList.add("hidden");
    }
  } catch (err) {
    setWarmupStatus("Backend server unreachable — click Retry or wait a moment.");
    showAuthError(
      `Could not reach backend server yet (${err.message}). If Render was sleeping, wait 20s and refresh the page.`
    );
  }
}

initializeApp();
