// AssessGate — shared page behaviour (progressive enhancement only).
(function () {
  "use strict";

  const account = document.querySelector(".account");
  document.addEventListener("click", (event) => {
    if (account && !account.contains(event.target)) account.open = false;
  });
  document.addEventListener("keydown", (event) => {
    if (event.key === "Escape" && account?.open) {
      account.open = false;
      account.querySelector("summary").focus();
    }
  });

  document.querySelectorAll("form").forEach((form) => {
    form.addEventListener("submit", (event) => {
      if (form.dataset.busy || (form.dataset.confirm && !confirm(form.dataset.confirm))) {
        event.preventDefault();
        return;
      }
      form.dataset.busy = "true";
      const button = event.submitter;
      if (button) {
        button.disabled = true;
        button.setAttribute("aria-busy", "true");
      }
    });
  });
  window.addEventListener("pageshow", (event) => {
    if (event.persisted) location.reload();
  });

  document.querySelectorAll("table.data").forEach((table) => {
    const labels = [...table.querySelectorAll("th")].map((th) => th.textContent.trim());
    table.querySelectorAll("td").forEach((cell) => (cell.dataset.label = labels[cell.cellIndex] || ""));
  });
  document.querySelectorAll(".form-error").forEach((error, index) => {
    const input = error.closest(".field")?.querySelector("input,textarea,select");
    if (input) {
      error.id = "validation-" + index;
      input.setAttribute("aria-invalid", "true");
      input.setAttribute("aria-describedby", error.id);
    }
  });
  const title = document.querySelector(".page-title");
  if (title) title.textContent = document.title.split(" · ")[0];

  // Highlight the nav entry that matches the current path.
  var path = window.location.pathname;
  if (/^\/student\/attempts\//.test(path)) path = "/student/results";
  document.querySelectorAll(".nav-links a, .sidebar-link").forEach(function (link) {
    var href = link.getAttribute("href");
    if (href && href !== "/" && path.indexOf(href) === 0) {
      link.classList.add("active");
      link.setAttribute("aria-current", "page");
    }
  });

  // Show or hide a password field without changing the submitted value.
  document.querySelectorAll("[data-password-toggle]").forEach(function (button) {
    button.addEventListener("click", function () {
      var input = button.parentElement.querySelector("input");
      if (!input) {
        return;
      }
      var show = input.type === "password";
      var fieldLabel = button.closest(".field")?.querySelector("label")?.textContent.trim().toLowerCase() || "password";
      input.type = show ? "text" : "password";
      button.setAttribute("aria-pressed", String(show));
      button.setAttribute("aria-label", (show ? "Hide " : "Show ") + fieldLabel);
      var icon = button.querySelector("i");
      if (icon) {
        icon.querySelector("use").setAttribute("href", "/img/icons.svg#" + (show ? "eye-slash" : "eye"));
      }
    });
  });

  // Administration: role pills and an instant search filter the account table in place.
  var accountRows = document.querySelectorAll("#accountsTable tbody tr");
  if (accountRows.length) {
    var filterButtons = document.querySelectorAll("[data-account-filter]");
    var searchInput = document.getElementById("accountSearch");
    var emptyNote = document.getElementById("accountSearchEmpty");
    var countLabel = document.getElementById("accountCount");
    var activeFilter = "all";

    var applyAccountFilter = function () {
      var term = (searchInput ? searchInput.value : "").trim().toLowerCase();
      var visible = 0;
      accountRows.forEach(function (row) {
        var roleMatches = activeFilter === "all" || row.dataset.role === activeFilter;
        var searchMatches = !term || (row.dataset.search || "").indexOf(term) !== -1;
        var show = roleMatches && searchMatches;
        row.classList.toggle("is-hidden", !show);
        if (show) {
          visible++;
        }
      });
      if (emptyNote) {
        emptyNote.hidden = visible !== 0;
      }
      if (countLabel) {
        countLabel.textContent = visible + " of " + accountRows.length + " shown";
      }
    };

    filterButtons.forEach(function (button) {
      button.addEventListener("click", function () {
        activeFilter = button.dataset.accountFilter;
        filterButtons.forEach(function (other) {
          var active = other === button;
          other.classList.toggle("is-active", active);
          other.setAttribute("aria-pressed", String(active));
        });
        applyAccountFilter();
      });
    });

    if (searchInput) {
      searchInput.addEventListener("input", applyAccountFilter);
    }
  }

  // ---- left sidebar: collapse / expand, persisted per browser ----
  var body = document.body;
  var sidebar = document.getElementById("app-sidebar");
  if (!sidebar) {
    return;
  }

  body.classList.add("has-sidebar");
  sidebar.querySelectorAll(".sidebar-link, .sidebar-foot button").forEach((control) => {
    control.setAttribute("aria-label", control.title);
  });

  var COLLAPSE_KEY = "assessgate.sidebar";
  var STORAGE = null;
  try {
    STORAGE = window.localStorage;
  } catch (ignored) {
    STORAGE = null;
  }

  function stored() {
    try {
      return STORAGE ? STORAGE.getItem(COLLAPSE_KEY) : null;
    } catch (ignored) {
      return null;
    }
  }

  function remember(value) {
    try {
      if (STORAGE) {
        STORAGE.setItem(COLLAPSE_KEY, value);
      }
    } catch (ignored) {
      /* private mode, ignore */
    }
  }

  // The sidebar begins under the top bar, so its height is measured rather than guessed.
  function syncTopbarHeight() {
    var header = document.querySelector(".topbar");
    if (header) {
      document.documentElement.style.setProperty("--topbar-h", header.offsetHeight + "px");
    }
  }
  syncTopbarHeight();
  window.addEventListener("resize", syncTopbarHeight);

  var collapseButtons = document.querySelectorAll("[data-sidebar-toggle]");

  function applyCollapsed(collapsed) {
    body.classList.toggle("sidebar-collapsed", collapsed);
    collapseButtons.forEach(function (button) {
      button.setAttribute("aria-expanded", String(!collapsed));
      button.setAttribute("aria-label", collapsed ? "Expand sidebar" : "Collapse sidebar");
      button.setAttribute("title", collapsed ? "Expand sidebar" : "Collapse sidebar");
      var icon = button.querySelector("i");
      if (icon) {
        icon
          .querySelector("use")
          .setAttribute("href", "/img/icons.svg#layout-sidebar-inset" + (collapsed ? "-reverse" : ""));
      }
    });
  }

  applyCollapsed(stored() === "collapsed");

  collapseButtons.forEach(function (button) {
    button.addEventListener("click", function () {
      var collapsed = !body.classList.contains("sidebar-collapsed");
      applyCollapsed(collapsed);
      remember(collapsed ? "collapsed" : "expanded");
    });
  });

  // ---- small screens: the sidebar becomes an off-canvas drawer ----
  var drawerButtons = document.querySelectorAll("[data-sidebar-drawer]");
  var backdrop = document.querySelector("[data-sidebar-backdrop]");

  function applyDrawer(open) {
    body.classList.toggle("sidebar-open", open);
    drawerButtons.forEach(function (button) {
      button.setAttribute("aria-expanded", String(open));
      button.setAttribute("aria-label", open ? "Close navigation" : "Open navigation");
    });
    if (backdrop) {
      backdrop.hidden = !open;
      document.querySelector("main").inert = open;
      if (open) {
        sidebar.querySelector("a").focus();
      } else {
        drawerButtons[0].focus();
      }
    }
  }

  window.matchMedia("(min-width: 981px)").addEventListener("change", () => {
    if (body.classList.contains("sidebar-open")) applyDrawer(false);
  });
  drawerButtons.forEach(function (button) {
    button.addEventListener("click", function () {
      applyDrawer(!body.classList.contains("sidebar-open"));
    });
  });

  if (backdrop) {
    backdrop.addEventListener("click", function () {
      applyDrawer(false);
    });
  }

  document.addEventListener("keydown", function (event) {
    if (event.key === "Escape" && body.classList.contains("sidebar-open")) {
      applyDrawer(false);
    }
  });
})();
