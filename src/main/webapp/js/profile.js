/* Shared by profile.html (member) and admin-profile.html (admin). */
(function () {
    var isAdmin = document.body.getAttribute("data-role") === "admin";
    renderSidebar(isAdmin ? "admin" : "user");

    function fill(p) {
        document.getElementById("fullName").value = p.full_name || "";
        document.getElementById("email").value = p.email || "";
        if (isAdmin) {
            document.getElementById("username").value = p.username || "";
        } else {
            document.getElementById("phone").value = p.phone || "";
            document.getElementById("since").textContent = p.member_since || "";
            setKids(document.getElementById("status"), badge(p.status));
        }
    }

    function load() {
        api("ProfileServlet").then(fill).catch(function (e) { showMsg(e.message, "error"); });
    }

    document.getElementById("profileForm").addEventListener("submit", function (ev) {
        ev.preventDefault();
        clearMsg();
        var fields = { action: "update", full_name: document.getElementById("fullName").value.trim() };
        if (!isAdmin) fields.phone = document.getElementById("phone").value.trim();
        post("ProfileServlet", fields)
            .then(function (r) { showMsg(r.message, "success"); })
            .catch(function (e) { showMsg(e.message, "error"); });
    });

    document.getElementById("passwordForm").addEventListener("submit", function (ev) {
        ev.preventDefault();
        clearMsg();
        var next = document.getElementById("newPassword").value;
        var confirm = document.getElementById("confirmPassword").value;
        if (next !== confirm) { showMsg("New passwords do not match.", "error"); return; }
        post("ProfileServlet", {
            action: "password",
            current_password: document.getElementById("currentPassword").value,
            new_password: next,
            confirm_password: confirm
        }).then(function (r) {
            showMsg(r.message, "success");
            document.getElementById("passwordForm").reset();
        }).catch(function (e) { showMsg(e.message, "error"); });
    });

    load();
})();
