import { useEffect, useRef } from "react";
import { GlitterWarp } from "@/components/GlitterWarp";
// @ts-expect-error legacy JS module
import { initializeApp } from "./legacyApp.js";

export function App() {
  const initializedRef = useRef(false);

  useEffect(() => {
    if (initializedRef.current) return;
    initializedRef.current = true;
    initializeApp();
  }, []);

  return (
    <>
      <GlitterWarp />

      <div id="loginGate" className="login-gate">
        <div className="login-card">
          <div className="login-brand">
            <div className="logo-mark">P</div>
            <div>
              <small>MERCHANT INTELLIGENCE</small>
              <h1>Sign in to your workspace</h1>
            </div>
          </div>

          <p className="login-copy">
            Understand your payment mix, monitor failed transactions, reconcile settlements,
            and ask your AI Merchant Assistant backed by verified database metrics.
          </p>

          <div id="googleBtnWrap" className="google-btn-wrap">
            <div id="googleBtnContainer" />
            <div id="backendWarmupStatus" className="warmup-status">
              Connecting to backend server...
            </div>
            <div id="googleSetupHint" className="setup-hint hidden">
              <strong>Google Sign-In not configured yet</strong>
              <span>
                Set <code>GOOGLE_CLIENT_ID</code> on your backend to activate live Google OAuth.
              </span>
            </div>
          </div>

          <div id="demoDivider" className="login-divider hidden">
            <span>or</span>
          </div>
          <button id="demoLoginBtn" className="btn-demo hidden" type="button">
            Continue as Demo Merchant (Local Preview)
          </button>

          <div id="authStatus" className="auth-status hidden" />

          <div className="login-footer">
            Protected with Google Identity Services &amp; signed backend JWT sessions
          </div>
        </div>
      </div>

      <div id="appShell" className="hidden">
        <aside className="sidebar">
          <div className="logo">
            P <span>Merchant Intelligence</span>
          </div>
          <div className="merchant">
            <div className="merchant-profile">
              <img id="userAvatar" className="user-avatar hidden" alt="User avatar" />
              <div id="userInitials" className="user-initials">
                MS
              </div>
              <div className="merchant-meta">
                <strong id="userName">Metro Stores</strong>
                <small id="userEmail">Signed-in merchant</small>
              </div>
            </div>
            <button id="logoutBtn" className="btn-logout" type="button">
              Sign out
            </button>
          </div>
          <nav>
            <a className="active" href="#overview">
              Overview
            </a>
            <a id="navSourcesLink" href="#gateways">
              Import PDF
            </a>
            <a href="#smart-analytics">Smart Analytics</a>
            <a href="#growth-insights">Growth Insights</a>
            <a href="#reconciliation">Reconciliation</a>
            <a href="#transactions">Transactions</a>
            <a href="#assistant">AI Assistant</a>
          </nav>
          <small id="sidebarEnvNote" className="side-note">
            &#9679; Private PDF workspace
          </small>
        </aside>

        <main id="overview">
          <header>
            <div>
              <small>MERCHANT WORKSPACE</small>
              <h1>Overview</h1>
            </div>
            <div className="header-badges">
              <span id="activeMerchantBadge" className="pill">
                MERCHANT: —
              </span>
              <span id="liveStreamBadge" className="badge badge-neutral">
                LIVE STREAM: OFF
              </span>
            </div>
          </header>

          <section className="welcome">
            <div>
              <h2>
                Good to see you, <span id="welcomeMerchantName">Metro Stores</span>
              </h2>
              <p>
                Payment mix performance, transaction health, and live Razorpay history analytics.
              </p>
            </div>
            <div className="welcome-actions">
              <button id="syncGatewayBtn" className="btn-primary-sm hidden" type="button">
                &#8635; Sync Razorpay
              </button>
              <button id="refresh" className="btn-secondary" type="button">
                &#8635; Refresh
              </button>
            </div>
          </section>

          <div id="emptyWorkspaceBanner" className="welcome-empty-banner hidden">
            <div>
              <strong>Your private analytics workspace is empty</strong>
              <span>
                Upload your Google Pay, Paytm, or Bank statement PDF below to generate payment
                charts, insights, and AI analytics.
              </span>
            </div>
            <a href="#gateways" className="btn-primary-sm" style={{ textDecoration: "none" }}>
              Upload Statement PDF &darr;
            </a>
          </div>

          <section className="metrics">
            <article>
              <small>Successful payment value</small>
              <strong id="totalValue">&mdash;</strong>
              <small>Verified settled &amp; pending receipts</small>
            </article>
            <article>
              <small>Total transactions</small>
              <strong id="totalCount">&mdash;</strong>
              <small>Active merchant workspace</small>
            </article>
            <article>
              <small>Success rate</small>
              <strong id="successRate">&mdash;</strong>
              <small>Successful / all transactions</small>
            </article>
            <article>
              <small>Failed transactions</small>
              <strong id="failedCount">&mdash;</strong>
              <small>Requires root-cause review</small>
            </article>
          </section>

          <section className="grid">
            <article className="panel">
              <div className="panel-head">
                <div>
                  <small>PERFORMANCE TREND</small>
                  <h3>Successful payment value</h3>
                </div>
                <div className="segmented" role="group" aria-label="Analytics granularity">
                  <button className="seg-btn active" data-granularity="daily" type="button">
                    Daily
                  </button>
                  <button className="seg-btn" data-granularity="weekly" type="button">
                    Weekly
                  </button>
                  <button className="seg-btn" data-granularity="monthly" type="button">
                    Monthly
                  </button>
                </div>
              </div>
              <div className="chart-wrap">
                <canvas id="salesChart" />
              </div>
            </article>

            <article className="panel">
              <div className="panel-head">
                <div>
                  <small>PAYMENT MIX</small>
                  <h3>Channel breakdown</h3>
                </div>
              </div>
              <div className="mix-layout">
                <div className="doughnut-wrap">
                  <canvas id="mixChart" />
                </div>
                <div id="mixLegend" className="mix-legend" />
              </div>
              <div className="insight">
                <b id="topMethod">Loading...</b>
                <p id="insightText">Analysing transaction data.</p>
              </div>
            </article>
          </section>

          <section className="panel" id="gateways">
            <div className="panel-head">
              <div>
                <small id="sourcesEyebrow">STATEMENT IMPORT</small>
                <h3 id="sourcesHeading">Upload Your Transaction History (PDF)</h3>
              </div>
              <select
                id="merchantSwitcher"
                className="hidden"
                aria-label="Switch active merchant workspace"
              >
                <option value="">Loading workspace...</option>
              </select>
            </div>

            <div className="grid">
              <div id="adminRazorpayCard" className="subpanel hidden">
                <h4>Admin Razorpay Portal</h4>
                <p className="muted" style={{ marginBottom: "10px" }}>
                  Restricted to admin (<code>ziyadparkar01@gmail.com</code>). Pull read-only
                  Razorpay payment history for analytics.
                </p>
                <div id="envRazorpayBox" className="env-sync-box hidden">
                  <div>
                    <strong>Configured Razorpay Account Ready</strong>
                    <span id="envRazorpayKeyLabel" className="muted" />
                  </div>
                  <button id="syncEnvRazorpayBtn" className="btn-primary-sm" type="button">
                    Fetch My Razorpay History
                  </button>
                </div>
                <form id="connectGatewayForm" className="stacked-form">
                  <input id="gatewayProvider" type="hidden" defaultValue="RAZORPAY" />
                  <div className="form-row-2">
                    <input
                      id="gatewayMerchantId"
                      maxLength={64}
                      placeholder="Razorpay Key ID (rzp_test_... or rzp_live_...)"
                      required
                    />
                    <input
                      id="gatewaySecret"
                      type="password"
                      maxLength={200}
                      placeholder="Razorpay Key Secret (encrypted server-side)"
                      required
                    />
                  </div>
                  <div className="form-row-2">
                    <input
                      id="gatewayDisplayName"
                      maxLength={120}
                      placeholder="Store / Business Name (optional)"
                    />
                    <button type="submit">Connect &amp; Fetch History</button>
                  </div>
                  <div className="form-actions">
                    <span id="gatewayStatusMsg" className="muted" />
                  </div>
                </form>

                <div id="connectedGatewaysList" className="gateway-list" />
              </div>

              <div id="csvImportCard" className="subpanel">
                <h4>Upload Statement PDF</h4>
                <p className="muted">
                  Import transactions privately into your own workspace directly from Google Pay,
                  Paytm, PhonePe, or Bank statement PDFs.
                </p>
                <div className="csv-format-pills">
                  <span className="format-pill">Google Pay PDF</span>
                  <span className="format-pill">Paytm Passbook PDF</span>
                  <span className="format-pill">Bank Statement PDF</span>
                  <span className="format-pill">Private Workspace</span>
                </div>

                <div id="csvDropzone" className="csv-box">
                  <label htmlFor="csvFileInput" className="csv-drop-hint">
                    <span className="csv-drop-title">
                      Click to choose a .pdf statement or drag &amp; drop here
                    </span>
                    <span id="csvFileLabel" className="muted">
                      No PDF selected &middot; up to 10 MB (2,000 transactions max)
                    </span>
                  </label>
                  <input
                    id="csvFileInput"
                    type="file"
                    accept=".pdf,application/pdf"
                    className="hidden"
                  />
                  <div className="csv-controls">
                    <button id="uploadCsvBtn" className="btn-primary-sm" type="button">
                      Import PDF Statement
                    </button>
                  </div>
                  <div id="csvStatusMsg" className="muted" style={{ marginTop: "8px" }} />
                </div>

                <div id="liveFeedLog" className="live-feed-log">
                  <span className="muted">
                    Imported &amp; synced payment events appear here automatically.
                  </span>
                </div>
              </div>

              <div id="userUploadGuideCard" className="subpanel">
                <h4>How to Export &amp; Analyze Your PDF Statement</h4>
                <p className="muted">
                  Your Google account gets isolated storage—other users can never see your uploaded
                  PDF transactions.
                </p>
                <div className="guide-steps">
                  <div className="guide-step">
                    <span className="guide-step-num">1</span>
                    <div>
                      <strong>Download your statement PDF</strong>
                      <span className="muted">
                        In <strong>Google Pay</strong>: See transaction history &rarr; More &rarr;
                        Get statement. In <strong>Paytm / Bank</strong>: Export statement as PDF
                        (unlocked).
                      </span>
                    </div>
                  </div>
                  <div className="guide-step">
                    <span className="guide-step-num">2</span>
                    <div>
                      <strong>Drop &amp; import</strong>
                      <span className="muted">
                        We extract every date, time, counterparty name, Paid/Received direction,
                        UPI Transaction ID, and &#8377; amount across all pages.
                      </span>
                    </div>
                  </div>
                  <div className="guide-step">
                    <span className="guide-step-num">3</span>
                    <div>
                      <strong>Inspect Analytics &amp; Ask AI</strong>
                      <span className="muted">
                        Duplicate UPI Transaction IDs are automatically skipped when you upload
                        newer statements.
                      </span>
                    </div>
                  </div>
                </div>
              </div>
            </div>
          </section>

          <section className="panel" id="smart-analytics">
            <div className="panel-head">
              <div>
                <small>SMART ANALYTICS</small>
                <h3>Period Comparisons, Failure Diagnostics &amp; Anomalies</h3>
              </div>
            </div>
            <div id="businessSummary" className="summary-banner">
              Generating period summary...
            </div>

            <div className="comparison-grid" id="periodComparisons" />

            <div className="grid">
              <div className="subpanel">
                <h4>Channel Reliability &amp; MDR Cost</h4>
                <div className="scroll">
                  <table className="compact-table">
                    <thead>
                      <tr>
                        <th>Channel</th>
                        <th>Txns</th>
                        <th>Fail Rate</th>
                        <th>Fees Paid</th>
                        <th>Top Failure</th>
                      </tr>
                    </thead>
                    <tbody id="channelReliabilityRows">
                      <tr>
                        <td colSpan={5}>Loading...</td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </div>

              <div className="subpanel">
                <h4>Top Failure Causes &amp; Unusual Patterns</h4>
                <div id="failureReasonsList" className="reason-list" />
                <div id="anomalyList" className="anomaly-list" />
              </div>
            </div>
          </section>

          <section className="panel" id="growth-insights">
            <div className="panel-head">
              <div>
                <small>MERCHANT GROWTH INSIGHTS &middot; WIN THE PAYMENT MIX</small>
                <h3>Peak Windows &amp; Actionable Recommendations</h3>
              </div>
            </div>

            <div className="metrics growth-kpis" id="growthKpis" />
            <div className="recommendations-grid" id="recommendationsGrid" />
          </section>

          <section className="panel" id="reconciliation">
            <div className="table-head">
              <div>
                <small>SMART RECONCILIATION</small>
                <h3>Settlement Summary, Batches &amp; Discrepancies</h3>
              </div>
              <select id="reconFilter" aria-label="Filter reconciliation exceptions">
                <option value="">All exceptions</option>
                <option value="DISCREPANCY">DISCREPANCY</option>
                <option value="UNMATCHED">UNMATCHED</option>
                <option value="PENDING_SETTLEMENT">PENDING_SETTLEMENT</option>
              </select>
            </div>

            <div className="metrics growth-kpis" id="reconKpis" />

            <div className="grid">
              <div className="subpanel">
                <h4>Unmatched &amp; Discrepancy Queue</h4>
                <div className="scroll">
                  <table className="compact-table">
                    <thead>
                      <tr>
                        <th>Reference</th>
                        <th>Channel</th>
                        <th>Status</th>
                        <th>Expected Net</th>
                        <th>Settled</th>
                        <th>Variance</th>
                      </tr>
                    </thead>
                    <tbody id="reconExceptionRows">
                      <tr>
                        <td colSpan={6}>Loading...</td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </div>

              <div className="subpanel">
                <h4>Recent Settlement Batches</h4>
                <div className="scroll">
                  <table className="compact-table">
                    <thead>
                      <tr>
                        <th>Batch ID</th>
                        <th>Txns</th>
                        <th>Gross</th>
                        <th>Settled</th>
                        <th>Flags</th>
                      </tr>
                    </thead>
                    <tbody id="reconBatchRows">
                      <tr>
                        <td colSpan={5}>Loading...</td>
                      </tr>
                    </tbody>
                  </table>
                </div>
              </div>
            </div>
          </section>

          <section className="panel" id="transactions">
            <div className="table-head">
              <div>
                <small>TRANSACTION EXPLORER</small>
                <h3>Transactions</h3>
              </div>
              <div className="filtered-summary" id="filteredSummary">
                Loading summary...
              </div>
            </div>

            <div className="filters-bar">
              <input
                id="searchInput"
                type="search"
                placeholder="Search reference, customer, or failure reason..."
                aria-label="Search transactions"
              />
              <select id="statusFilter" aria-label="Filter by status">
                <option value="">All statuses</option>
                <option value="SUCCESS">SUCCESS</option>
                <option value="FAILED">FAILED</option>
                <option value="PENDING">PENDING</option>
              </select>
              <select id="methodFilter" aria-label="Filter by payment method">
                <option value="">All methods</option>
                <option value="UPI">UPI</option>
                <option value="CARD">CARD</option>
                <option value="WALLET">WALLET</option>
                <option value="NETBANKING">NETBANKING</option>
              </select>
              <input id="fromDate" type="date" aria-label="From date" />
              <input id="toDate" type="date" aria-label="To date" />
              <button id="resetFilters" className="btn-secondary" type="button">
                Reset
              </button>
            </div>

            <div className="scroll">
              <table>
                <thead>
                  <tr>
                    <th>Reference</th>
                    <th>Customer</th>
                    <th>Channel / Method</th>
                    <th>Date &amp; Time</th>
                    <th>Amount</th>
                    <th>Status</th>
                    <th>Settlement / Note</th>
                  </tr>
                </thead>
                <tbody id="rows">
                  <tr>
                    <td colSpan={7}>Loading...</td>
                  </tr>
                </tbody>
              </table>
            </div>

            <div className="pagination-bar">
              <span id="pageInfo" className="muted">
                Page 1
              </span>
              <div className="pagination-actions">
                <button id="prevPage" className="btn-secondary" type="button" disabled>
                  &larr; Previous
                </button>
                <button id="nextPage" className="btn-secondary" type="button" disabled>
                  Next &rarr;
                </button>
              </div>
            </div>
          </section>

          <section className="panel" id="assistant">
            <div className="panel-head">
              <div>
                <small>AI FINANCIAL ASSISTANT</small>
                <h3>Ask about your spending, receipts, people &amp; trends</h3>
              </div>
              <span id="assistantMode" className="badge badge-neutral">
                READY
              </span>
            </div>
            <p className="muted">
              Every figure is queried from your database records first—ask about any person, shop,
              month, or cash-flow trend.
            </p>
            <div className="chips">
              <button className="chip" type="button">
                How much did I spend vs receive?
              </button>
              <button className="chip" type="button">
                Who did I pay the most?
              </button>
              <button className="chip" type="button">
                Who sent me the most money?
              </button>
              <button className="chip" type="button">
                Show monthly breakdown
              </button>
              <button className="chip" type="button">
                What was my largest transaction?
              </button>
              <button className="chip" type="button">
                Which day had the highest value?
              </button>
            </div>
            <form id="askForm">
              <input
                id="question"
                maxLength={500}
                placeholder="Try: 'How much did I pay Dominos?', 'October spending', or 'Top recipients'..."
                required
              />
              <button type="submit">Ask assistant &rarr;</button>
            </form>
            <div id="answer" className="answer">
              Ask a question above (or type a store/friend&apos;s name) to inspect backend-verified
              insights.
            </div>
            <div id="verifiedFacts" className="facts-strip" />
            <small id="assistantDisclaimer" className="muted">
              Backend-verified metrics from your active workspace.
            </small>
          </section>

          <footer>Independent concept prototype &middot; Not an official Paytm product</footer>
        </main>
      </div>
    </>
  );
}

export default App;
