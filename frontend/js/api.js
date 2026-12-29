
(() => {
 const API_BASE_URL = "http://localhost:8080/api";
  const TOKEN_KEY = "syndeo.accessToken.v1";

  async function request(path, options = {}) {
    const headers = new Headers(options.headers || {});
    const token = sessionStorage.getItem(TOKEN_KEY);

    if (options.body !== undefined) {
      headers.set("Content-Type", "application/json");
    }

    if (token) {
      headers.set("Authorization", `Bearer ${token}`);
    }

    let response;

    try {
      response = await fetch(`${API_BASE_URL}${path}`, {
        ...options,
        headers
      });
    } catch {
      throw new Error(
        "Could not connect to SYNDEO's server. It may be starting up or temporarily unavailable. Please try again shortly."
      );
    }

    const contentType = response.headers.get("content-type") || "";
    let data = null;
    if (contentType.includes("application/json")) {
      try {
        data = await response.json();
      } catch (error) {
        if (response.ok) {
          throw new Error("SYNDEO returned an unreadable response.", {
            cause: error
          });
        }
      }
    }

    if (!response.ok) {
      const error = new Error(
        data?.message ||
        `Request failed with HTTP ${response.status}.`
      );
      error.status = response.status;
      error.code = data?.code;
      throw error;
    }

    return data;
  }

  window.SyndeoAPI = Object.freeze({
    login(email, password) {
      return request("/auth/login", {
        method: "POST",
        body: JSON.stringify({ email, password })
      });
    },

    register({ email, password, displayName, accountType }) {
      return request("/auth/register", {
        method: "POST",
        body: JSON.stringify({
          email,
          password,
          displayName,
          accountType
        })
      });
    },
    getMyProfile() {
    return request("/users/me");
    },
    updateMyProfile(profile) {
  return request("/users/me", {
    method: "PUT",
    body: JSON.stringify(profile)
  });
},
    getDiscoveryProfiles({ search, skill, interest } = {}) {
      const params = new URLSearchParams();
      if (search) params.set("search", search);
      if (skill) params.set("skill", skill);
      if (interest) params.set("interest", interest);
      const query = params.toString();
      return request(`/discovery${query ? `?${query}` : ""}`);
    },
    getSkillRecommendations() {
      return request("/discovery/recommendations");
    },
    getCircles() {
      return request("/circles");
    },
    getCircle(circleId) {
      return request(`/circles/${encodeURIComponent(circleId)}`);
    },
    createCircle(circle) {
      return request("/circles", {
        method: "POST",
        body: JSON.stringify(circle)
      });
    },
    joinCircle(circleId) {
      return request(`/circles/${encodeURIComponent(circleId)}/join`, {
        method: "POST"
      });
    },
    leaveCircle(circleId) {
      return request(`/circles/${encodeURIComponent(circleId)}/leave`, {
        method: "POST"
      });
    },
    getProjects() {
      return request("/projects");
    },
    getProject(projectId) {
      return request(`/projects/${encodeURIComponent(projectId)}`);
    },
    createProject(project) {
      return request("/projects", {
        method: "POST",
        body: JSON.stringify(project)
      });
    },
    joinProject(projectId) {
      return request(`/projects/${encodeURIComponent(projectId)}/join`, {
        method: "POST"
      });
    },
    leaveProject(projectId) {
      return request(`/projects/${encodeURIComponent(projectId)}/membership`, {
        method: "DELETE"
      });
    },
    getTasks(projectId) {
      return request(`/projects/${encodeURIComponent(projectId)}/tasks`);
    },
    createTask(projectId, task) {
      return request(`/projects/${encodeURIComponent(projectId)}/tasks`, {
        method: "POST",
        body: JSON.stringify(task)
      });
    },
    updateTask(projectId, taskId, updates) {
      return request(
        `/projects/${encodeURIComponent(projectId)}/tasks/${encodeURIComponent(taskId)}`,
        {
          method: "PATCH",
          body: JSON.stringify(updates)
        }
      );
    },
    createInvitation({ recipientUserId, circleId, projectId }) {
      return request("/invitations", {
        method: "POST",
        body: JSON.stringify({ recipientUserId, circleId, projectId })
      });
    },

    getIncomingInvitations() {
      return request("/invitations/incoming");
    },

    getOutgoingInvitations() {
      return request("/invitations/outgoing");
    },

    acceptInvitation(invitationId) {
      return request(`/invitations/${encodeURIComponent(invitationId)}/accept`, {
        method: "POST"
      });
    },

    declineInvitation(invitationId) {
      return request(`/invitations/${encodeURIComponent(invitationId)}/decline`, {
        method: "POST"
      });
    },
    sendMessage({ recipientUserId, content }) {
      return request("/messages", {
        method: "POST",
        body: JSON.stringify({ recipientUserId, content })
      });
    },

    getInbox() {
      return request("/messages/inbox");
    },

    getConversation(otherUserId) {
      return request(`/messages/conversation/${encodeURIComponent(otherUserId)}`);
    },

    getToken() {
      return sessionStorage.getItem(TOKEN_KEY);
    },

    saveToken(token) {
      if (!token) throw new Error("The server did not return an access token.");
      sessionStorage.setItem(TOKEN_KEY, token);
    },

    clearToken() {
      sessionStorage.removeItem(TOKEN_KEY);
    }
  });
})();
