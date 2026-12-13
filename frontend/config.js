// Frontend runtime configuration.
// For production (e.g., Vercel), set API_BASE_URL to your deployed backend URL.
// GOOGLE_CLIENT_ID can be supplied here or automatically loaded from GET /api/auth/config.
(function () {
  const host = window.location.hostname || "localhost";
  const isLocal = host === "localhost" || host === "127.0.0.1";
  const defaultLocalApi = `http://${host}:8080/api`;

  window.APP_CONFIG = {
    API_BASE_URL: isLocal
      ? defaultLocalApi
      : "https://paytm-merchant-intelligence-1.onrender.com/api",
    GOOGLE_CLIENT_ID: "",
  };
})();
