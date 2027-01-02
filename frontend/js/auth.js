(() => {
  const messageElement = document.querySelector("#auth-message");
  const buttonContainer = document.querySelector("#google-signin-button");
  const configHint = document.querySelector("#auth-config-hint");

  function showMessage(text, isError = false) {
    if (!messageElement) return;
    messageElement.textContent = text;
    messageElement.dataset.state = isError ? "error" : "success";
    messageElement.hidden = !text;
  }

  function getGoogleClientId() {
    return (window.SYNDEO_CONFIG && window.SYNDEO_CONFIG.googleClientId) || "";
  }

  function isPlaceholderClientId(clientId) {
    return !clientId || clientId === "YOUR_GOOGLE_CLIENT_ID";
  }

  async function handleCredentialResponse(response) {
    if (!response || !response.credential) {
      showMessage("Google did not return a sign-in token. Please try again.", true);
      return;
    }

    showMessage("Signing you in with Google…");

    try {
      const result = await window.SyndeoAPI.googleLogin(response.credential);

      if (!result || !result.accessToken) {
        throw new Error("The server did not return an access token.");
      }

      window.SyndeoAPI.saveToken(result.accessToken);
      showMessage("Sign-in successful. Opening SYNDEO…");

      window.location.href = "dashboard.html";
    } catch (error) {
      window.SyndeoAPI.clearToken();
      showMessage(
        error?.message || "Google sign-in failed. Please try again.",
        true
      );
    }
  }

  function initializeGoogleSignIn() {
    const clientId = getGoogleClientId();

    if (isPlaceholderClientId(clientId)) {
      if (configHint) {
        configHint.hidden = false;
      }
      showMessage(
        "Google sign-in is not configured yet. Set your Google Client ID in frontend/js/config.js.",
        true
      );
      return;
    }

    if (!window.google || !window.google.accounts || !window.google.accounts.id) {
      window.setTimeout(initializeGoogleSignIn, 100);
      return;
    }

    try {
      window.google.accounts.id.initialize({
        client_id: clientId,
        callback: handleCredentialResponse,
        auto_select: false,
        cancel_on_tap_outside: true
      });

      if (buttonContainer) {
        window.google.accounts.id.renderButton(buttonContainer, {
          theme: "outline",
          size: "large",
          type: "standard",
          shape: "rectangular",
          text: "signin_with",
          logo_alignment: "left"
        });
      }

      showMessage("");
    } catch (error) {
      console.error("Could not initialize Google sign-in.", error);
      showMessage("Google sign-in could not be initialized.", true);
    }
  }

  document.addEventListener("DOMContentLoaded", initializeGoogleSignIn);
})();
