(() => {
  const existing = window.SYNDEO_CONFIG || {};

  const metaClientId = document
    .querySelector('meta[name="google-client-id"]')
    ?.getAttribute("content")
    ?.trim();

  window.SYNDEO_CONFIG = Object.assign({}, existing, {
    googleClientId:
      existing.googleClientId ||
      metaClientId ||
      "YOUR_GOOGLE_CLIENT_ID"
  });
})();
