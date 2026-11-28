package com.jsp;

import java.io.IOException;
import java.util.Set;

import jakarta.servlet.Filter;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.annotation.WebFilter;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/** Protects the admin and member pages and stops the browser caching them after logout. */
@WebFilter(urlPatterns = {
        "/admin-dashboard.html", "/manage-books.html", "/manage-users.html",
        "/manage-issues.html", "/manage-reservations.html", "/admin-profile.html",
        "/user-dashboard.html", "/available-books.html", "/my-books.html",
        "/reservations.html", "/profile.html"
})
public class AuthFilter implements Filter {

    private static final Set<String> ADMIN_PAGES = Set.of(
            "/admin-dashboard.html", "/manage-books.html", "/manage-users.html",
            "/manage-issues.html", "/manage-reservations.html", "/admin-profile.html");

    @Override
    public void doFilter(ServletRequest request, ServletResponse response, FilterChain chain)
            throws IOException, ServletException {
        HttpServletRequest req = (HttpServletRequest) request;
        HttpServletResponse resp = (HttpServletResponse) response;
        boolean adminPage = ADMIN_PAGES.contains(req.getServletPath());
        String ctx = req.getContextPath();

        if (adminPage ? Auth.isAdmin(req) : Auth.isUser(req)) {
            resp.setHeader("Cache-Control", "no-store, no-cache, must-revalidate");
            resp.setHeader("Pragma", "no-cache");
            resp.setDateHeader("Expires", 0);
            chain.doFilter(request, response);
            return;
        }
        if (Auth.isAdmin(req)) {
            resp.sendRedirect(ctx + "/admin-dashboard.html");
        } else if (Auth.isUser(req)) {
            resp.sendRedirect(ctx + "/user-dashboard.html");
        } else {
            resp.sendRedirect(ctx + "/login.html");
        }
    }
}
