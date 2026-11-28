package com.jsp;

import java.io.IOException;
import java.sql.SQLException;

import jakarta.servlet.http.HttpServlet;
import jakarta.servlet.http.HttpServletResponse;

/** Maps exceptions to consistent JSON error responses. */
public final class Api {

    private Api() {
    }

    public static void fail(HttpServlet servlet, HttpServletResponse resp, Exception e) throws IOException {
        if (e instanceof IllegalArgumentException) {
            JsonUtil.message(resp, 400, e.getMessage());
            return;
        }
        if (e instanceof SQLException) {
            int code = ((SQLException) e).getErrorCode();
            if (code == 1062) {
                JsonUtil.message(resp, 409,
                        "A record with the same unique value (for example ISBN or email) already exists.");
                return;
            }
            if (code == 1451 || code == 1452) {
                JsonUtil.message(resp, 409, "This record is linked to other records and cannot be changed.");
                return;
            }
        }
        servlet.getServletContext().log("Request failed", e);
        JsonUtil.message(resp, 500, "Server error. Please try again or check the Tomcat/MySQL logs.");
    }
}
