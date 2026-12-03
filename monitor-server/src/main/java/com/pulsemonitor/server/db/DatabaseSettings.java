package com.pulsemonitor.server.db;

import com.pulsemonitor.common.util.AppConfig;

/** Where the database is and how to sign in. */
public record DatabaseSettings(String url, String user, String password, int poolSize) {

    public static DatabaseSettings from(AppConfig config) {
        return new DatabaseSettings(config.getString("db.url"), config.getString("db.user"),
                config.getString("db.password"), config.getInt("db.pool.size"));
    }

    /** Leaves out the password, so it never ends up in a log file. */
    @Override
    public String toString() {
        return "DatabaseSettings[url=" + url + ", user=" + user + "]";
    }
}
