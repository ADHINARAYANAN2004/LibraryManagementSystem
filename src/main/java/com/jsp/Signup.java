package com.jsp;

import java.io.IOException;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.regex.Pattern;

import jakarta.servlet.ServletException;
import jakarta.servlet.annotation.WebServlet;
import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Member self-registration. Admin accounts are created by an existing admin/DBA only. */
@WebServlet("/signup")
public class Signup extends HttpServlet {

    private static final long serialVersionUID = 1L;
    static final Pattern EMAIL = Pattern.compile("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$");
    static final Pattern PHONE = Pattern.compile("^[0-9+()\\- ]{7,15}$");
    static final int MIN_PASSWORD = 6;

    @Override
    protected void doPost(HttpServletRequest req, HttpServletResponse resp)
            throws ServletException, IOException {
        req.setCharacterEncoding("UTF-8");
        try (Connection con = DBConnection.getConnection()) {
            String name = Params.maxLen(Params.required(req, "full_name"), 100, "Full name");
            String email = Params.maxLen(Params.required(req, "email"), 100, "Email");
            String phone = Params.optional(req, "phone");
            String password = req.getParameter("password");
            String confirm = req.getParameter("confirm_password");

            if (!EMAIL.matcher(email).matches()) {
                throw new IllegalArgumentException("Please enter a valid email address.");
            }
            if (phone != null && !PHONE.matcher(phone).matches()) {
                throw new IllegalArgumentException("Phone number must be 7-15 digits (you may use + - ( ) and spaces).");
            }
            if (password == null || password.length() < MIN_PASSWORD) {
                throw new IllegalArgumentException("Password must be at least " + MIN_PASSWORD + " characters.");
            }
            if (!password.equals(confirm)) {
                throw new IllegalArgumentException("Passwords do not match.");
            }

            Db.update(con, "INSERT INTO users (full_name, email, phone, password, status) "
                    + "VALUES (?, ?, ?, ?, 'ACTIVE')", name, email, phone, PasswordUtil.hash(password));
            JsonUtil.message(resp, 200, "Account created. You can sign in now.");
        } catch (IllegalArgumentException | SQLException e) {
            if (e instanceof SQLException && ((SQLException) e).getErrorCode() == 1062) {
                JsonUtil.message(resp, 409, "This email is already registered.");
            } else {
                Api.fail(this, resp, e);
            }
        }
    }
}
