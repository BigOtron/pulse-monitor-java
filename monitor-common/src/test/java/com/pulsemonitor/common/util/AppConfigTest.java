package com.pulsemonitor.common.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.Properties;
import org.junit.jupiter.api.Test;

class AppConfigTest {

    @Test
    void acceptsBothArgumentStyles() {
        Properties values = new Properties();
        AppConfig.applyArguments(values, new String[] {"--name", "laptop-A", "--server.port=9191", "--print"});
        assertEquals("laptop-A", values.getProperty("name"));
        assertEquals("9191", values.getProperty("server.port"));
        assertEquals("true", values.getProperty("print"));
    }

    @Test
    void argumentsWinOverDefaults() {
        Properties values = new Properties();
        values.setProperty("server.port", "9090");
        AppConfig.applyArguments(values, new String[] {"--server.port", "1234"});
        assertEquals("1234", values.getProperty("server.port"));
    }

    @Test
    void rejectsArgumentsWithoutDashes() {
        assertThrows(IllegalArgumentException.class,
                () -> AppConfig.applyArguments(new Properties(), new String[] {"laptop-A"}));
    }

    @Test
    void reportsMissingAndBadNumbers() {
        AppConfig config = AppConfig.init(new String[] {"--port", "abc"});
        assertThrows(IllegalArgumentException.class, () -> config.getString("missing"));
        assertThrows(IllegalArgumentException.class, () -> config.getInt("port"));
    }
}
