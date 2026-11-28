package com.jsp;

import java.io.IOException;
import java.io.InputStream;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.Properties;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;

/**
 * Real connection pool (HikariCP). Always use try-with-resources:
 * closing the Connection returns it to the pool.
 */
public final class DBConnection {

    private static final HikariDataSource DS;

    static {
        Properties p = new Properties();
        try (InputStream in = DBConnection.class.getClassLoader()
                .getResourceAsStream("db.properties")) {
            if (in != null) {
                p.load(in);
            }
        } catch (IOException e) {
            throw new ExceptionInInitializerError(e);
        }

        HikariConfig cfg = new HikariConfig();
        cfg.setJdbcUrl(pick("LMS_DB_URL", p, "db.url",
                "jdbc:mysql://localhost:3306/library_management_system_project"
                + "?useSSL=false&allowPublicKeyRetrieval=true&serverTimezone=Asia/Kolkata"));
        cfg.setUsername(pick("LMS_DB_USER", p, "db.user", "root"));
        cfg.setPassword(pick("LMS_DB_PASSWORD", p, "db.password", "Adhi@123"));
        cfg.setDriverClassName("com.mysql.cj.jdbc.Driver");
        cfg.setMaximumPoolSize(Integer.parseInt(p.getProperty("db.poolSize", "10")));
        cfg.setMinimumIdle(1);
        cfg.setPoolName("lms-pool");
        // Start even if MySQL is not up yet; getConnection() will report the error.
        cfg.setInitializationFailTimeout(-1);
        DS = new HikariDataSource(cfg);
    }

    private DBConnection() {
    }

    private static String pick(String env, Properties p, String key, String def) {
        String v = System.getenv(env);
        if (v != null && !v.isEmpty()) {
            return v;
        }
        return p.getProperty(key, def);
    }

    public static Connection getConnection() throws SQLException {
        return DS.getConnection();
    }

    public static void shutdown() {
        if (!DS.isClosed()) {
            DS.close();
        }
    }
}
