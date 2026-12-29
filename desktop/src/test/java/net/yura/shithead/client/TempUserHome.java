package net.yura.shithead.client;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.io.TempDir;
import java.io.File;

/**
 * the app keeps the saved game and the last used settings in the home dir, so without this the tests would overwrite your own
 */
abstract class TempUserHome {

    @TempDir
    File tempHome;

    private String userHome;

    @BeforeEach
    void setUserHome() {
        userHome = System.getProperty("user.home");
        System.setProperty("user.home", tempHome.getPath());
    }

    @AfterEach
    void restoreUserHome() {
        System.setProperty("user.home", userHome);
    }
}
