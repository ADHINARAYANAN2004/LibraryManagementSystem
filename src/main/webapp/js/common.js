/* Shared helpers for all pages. No external dependencies. */

/** Replace all children of a node. Accepts nodes, strings, null and (nested) arrays. */
function setKids(parent) {
    while (parent.firstChild) parent.removeChild(parent.firstChild);
    (function add(list) {
        Array.prototype.forEach.call(list, function (n) {
            if (Array.isArray(n)) { add(n); return; }
            if (n === null || n === undefined || n === false) return;
            parent.appendChild(n.nodeType ? n : document.createTextNode(String(n)));
        });
    })(Array.prototype.slice.call(arguments, 1));
}

var ADMIN_NAV = [
    ["admin-dashboard.html", "🏠 Dashboard"],
    ["manage-books.html", "📚 Manage Books"],
    ["manage-users.html", "👥 Manage Users"],
    ["manage-issues.html", "📖 Issue / Return"],
    ["manage-reservations.html", "📋 Reservations"],
    ["admin-profile.html", "👤 My Profile"]
];

var USER_NAV = [
    ["user-dashboard.html", "🏠 Dashboard"],
    ["available-books.html", "🔎 Browse Books"],
    ["my-books.html", "📖 My Books"],
    ["reservations.html", "📅 Reservations"],
    ["profile.html", "👤 My Profile"]
];

/** Tiny DOM builder: el("tag", {class:"x", onclick: fn}, child, child...) */
function el(tag, attrs) {
    var node = document.createElement(tag);
    var a = attrs || {};
    Object.keys(a).forEach(function (k) {
        var v = a[k];
        if (v === false || v === null || v === undefined) return;
        if (k === "class") node.className = v;
        else if (k.indexOf("on") === 0 && typeof v === "function") node.addEventListener(k.slice(2), v);
        else node.setAttribute(k, v === true ? "" : v);
    });
    Array.prototype.slice.call(arguments, 2).forEach(function add(c) {
        if (Array.isArray(c)) { c.forEach(add); return; }
        if (c === null || c === undefined || c === false) return;
        node.appendChild(c.nodeType ? c : document.createTextNode(String(c)));
    });
    return node;
}

function renderSidebar(role) {
    var side = document.getElementById("sidebar");
    if (!side) return;
    var nav = role === "admin" ? ADMIN_NAV : USER_NAV;
    var page = location.pathname.split("/").pop();
    setKids(side, 
        el("div", { class: "brand" }, role === "admin" ? "📚 Library Admin" : "📚 My Library"),
        nav.map(function (n) {
            return el("a", { href: n[0], class: n[0] === page ? "active" : null }, n[1]);
        }),
        el("a", { href: "logout", class: "logout-link" }, "🚪 Logout")
    );
}

/** JSON request helper. Redirects to login on 401, throws Error(message) on failure. */
function api(url, options) {
    var opts = options || {};
    opts.credentials = "same-origin";
    opts.headers = Object.assign({ "Accept": "application/json" }, opts.headers || {});
    return fetch(url, opts).then(function (res) {
        return res.json().catch(function () { return null; }).then(function (data) {
            if (res.status === 401) {
                window.location.href = "login.html";
                throw new Error("Please log in again.");
            }
            if (!res.ok) {
                var msg = data && (data.message || data.error);
                throw new Error(msg || "Request failed (HTTP " + res.status + ").");
            }
            return data;
        });
    });
}

function post(url, fields) {
    return api(url, {
        method: "POST",
        headers: { "Content-Type": "application/x-www-form-urlencoded;charset=UTF-8" },
        body: new URLSearchParams(fields)
    });
}

function showMsg(text, type, id) {
    var box = document.getElementById(id || "message");
    if (!box) return;
    box.textContent = text;
    box.className = "message " + (type || "success");
}

function clearMsg(id) {
    var box = document.getElementById(id || "message");
    if (!box) return;
    box.textContent = "";
    box.className = "message";
}

function badge(status) {
    var s = String(status || "");
    return el("span", { class: "badge " + s.toLowerCase() }, s);
}

function emptyRow(tbody, cols, text) {
    setKids(tbody, el("tr", null, el("td", { colspan: cols, class: "empty" }, text)));
}

function todayISO() {
    var d = new Date();
    d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
    return d.toISOString().slice(0, 10);
}

function addDaysISO(days) {
    var d = new Date();
    d.setDate(d.getDate() + days);
    d.setMinutes(d.getMinutes() - d.getTimezoneOffset());
    return d.toISOString().slice(0, 10);
}

function money(v) {
    return "₹" + Number(v || 0).toFixed(2);
}

function debounce(fn, ms) {
    var t;
    return function () {
        var args = arguments, self = this;
        clearTimeout(t);
        t = setTimeout(function () { fn.apply(self, args); }, ms);
    };
}

function togglePassword(inputId, button) {
    var input = document.getElementById(inputId);
    var show = input.type === "password";
    input.type = show ? "text" : "password";
    button.textContent = show ? "🙈" : "👁️";
    button.setAttribute("aria-label", show ? "Hide password" : "Show password");
}
