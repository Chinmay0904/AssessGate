// AssessGate — shared page behaviour (progressive enhancement only).
(function () {
    'use strict';

    // Confirmation prompts for destructive actions.
    document.querySelectorAll('form[data-confirm]').forEach(function (form) {
        form.addEventListener('submit', function (event) {
            var message = form.getAttribute('data-confirm') || 'Are you sure?';
            if (!window.confirm(message)) {
                event.preventDefault();
            }
        });
    });

    // Disable a submit button after the first click so an action is never posted twice.
    document.querySelectorAll('form[data-single-submit]').forEach(function (form) {
        form.addEventListener('submit', function () {
            var button = form.querySelector('button[type="submit"]');
            if (button) {
                button.disabled = true;
                button.setAttribute('aria-busy', 'true');
            }
        });
    });

    // Highlight the nav entry that matches the current path.
    var path = window.location.pathname;
    document.querySelectorAll('.nav-links a, .sidebar-link').forEach(function (link) {
        var href = link.getAttribute('href');
        if (href && href !== '/' && path.indexOf(href) === 0) {
            link.classList.add('active');
        }
    });

    // ---- left sidebar: collapse / expand, persisted per browser ----
    var body = document.body;
    var sidebar = document.getElementById('app-sidebar');
    if (!sidebar) {
        return;
    }

    body.classList.add('has-sidebar');

    var COLLAPSE_KEY = 'assessgate.sidebar';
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
            if (STORAGE) { STORAGE.setItem(COLLAPSE_KEY, value); }
        } catch (ignored) { /* private mode, ignore */ }
    }

    // The sidebar begins under the top bar, so its height is measured rather than guessed.
    function syncTopbarHeight() {
        var header = document.querySelector('.topbar');
        if (header) {
            document.documentElement.style.setProperty('--topbar-h', header.offsetHeight + 'px');
        }
    }
    syncTopbarHeight();
    window.addEventListener('resize', syncTopbarHeight);

    var collapseButtons = document.querySelectorAll('[data-sidebar-toggle]');

    function applyCollapsed(collapsed) {
        body.classList.toggle('sidebar-collapsed', collapsed);
        collapseButtons.forEach(function (button) {
            button.setAttribute('aria-expanded', String(!collapsed));
            button.setAttribute('aria-label', collapsed ? 'Expand sidebar' : 'Collapse sidebar');
            button.setAttribute('title', collapsed ? 'Expand sidebar' : 'Collapse sidebar');
            var icon = button.querySelector('i');
            if (icon) {
                icon.className = collapsed ? 'bi bi-layout-sidebar-inset-reverse' : 'bi bi-layout-sidebar-inset';
            }
        });
    }

    applyCollapsed(stored() === 'collapsed');

    collapseButtons.forEach(function (button) {
        button.addEventListener('click', function () {
            var collapsed = !body.classList.contains('sidebar-collapsed');
            applyCollapsed(collapsed);
            remember(collapsed ? 'collapsed' : 'expanded');
        });
    });

    // ---- small screens: the sidebar becomes an off-canvas drawer ----
    var drawerButtons = document.querySelectorAll('[data-sidebar-drawer]');
    var backdrop = document.querySelector('[data-sidebar-backdrop]');

    function applyDrawer(open) {
        body.classList.toggle('sidebar-open', open);
        drawerButtons.forEach(function (button) {
            button.setAttribute('aria-expanded', String(open));
        });
        if (backdrop) {
            backdrop.hidden = !open;
        }
    }

    drawerButtons.forEach(function (button) {
        button.addEventListener('click', function () {
            applyDrawer(!body.classList.contains('sidebar-open'));
        });
    });

    if (backdrop) {
        backdrop.addEventListener('click', function () {
            applyDrawer(false);
        });
    }

    document.addEventListener('keydown', function (event) {
        if (event.key === 'Escape' && body.classList.contains('sidebar-open')) {
            applyDrawer(false);
        }
    });
}());
