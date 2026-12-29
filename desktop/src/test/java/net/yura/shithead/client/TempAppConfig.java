package net.yura.shithead.client;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import java.io.File;

/**
 * gives each test its own empty app config folder, with no saved game, last used settings or lobby login,
 * otherwise tests would depend on what is already there, and overwrite the config of whoever is running them
 */
abstract class TempAppConfig {

    @TempDir
    File tempHome;

    private String userHome;

    @BeforeEach
    void useTempAppConfig() {
        // the app config is kept in the user home
        userHome = System.getProperty("user.home");
        System.setProperty("user.home", tempHome.getPath());
    }

    @AfterEach
    void restoreAppConfig() {
        System.setProperty("user.home", userHome);
    }
}
