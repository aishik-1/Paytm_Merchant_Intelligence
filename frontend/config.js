// Frontend runtime configuration.
// For production (e.g., Vercel), set API_BASE_URL to your deployed backend URL.
// GOOGLE_CLIENT_ID is a public OAuth identifier so the Sign-In button renders immediately,
// even while a sleeping free-tier backend is waking up.
(function () {
  const host = window.location.hostname || "localhost";
  const isLocal = host === "localhost" || host === "127.0.0.1";
  const defaultLocalApi = `http://${host}:8080/api`;

  window.APP_CONFIG = {
    API_BASE_URL: isLocal
      ? defaultLocalApi
      : "https://paytm-merchant-intelligence-1.onrender.com/api",
    GOOGLE_CLIENT_ID: "542183937507-srbqi9kff5ihi57umcobinqbp9fcmp7i.apps.googleusercontent.com",
  };
})();
