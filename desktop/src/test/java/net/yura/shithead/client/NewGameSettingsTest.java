package net.yura.shithead.client;

import net.yura.mobile.gui.DesktopPane;
import net.yura.mobile.gui.components.Button;
import net.yura.mobile.gui.components.ComboBox;
import net.yura.mobile.gui.components.TextComponent;
import net.yura.mobile.gui.layout.XULLoader;
import net.yura.mobile.util.Option;
import net.yura.mobile.util.Properties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ResourceBundle;
import java.util.concurrent.TimeUnit;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NewGameSettingsTest {

    @TempDir
    File tempHome;

    String userHome;

    @BeforeEach
    void setUserHome() {
        userHome = System.getProperty("user.home");
        System.setProperty("user.home", tempHome.getPath());
    }

    @AfterEach
    void restoreUserHome() {
        System.setProperty("user.home", userHome);
    }

    @Test
    void savedSettingsAreLoadedIntoNextNewGameScreen() throws Exception {
        HeadlessRunner.runApplication(ShitHeadApplicationTest.TestApp.class);
        await().atMost(5, TimeUnit.SECONDS).until(() -> !DesktopPane.getDesktopPane().getAllFrames().isEmpty());

        ResourceBundle bundle = ResourceBundle.getBundle("game_text");
        Properties properties = new Properties() {
            @Override
            public String getProperty(String key) {
                return bundle.getString(key);
            }
        };

        XULLoader first = ShitHeadApplication.createNewGameScreen(properties, ShitHeadApplication.MULTIPLAYER_SETTINGS, loader -> { });
        first.find("players").setValue(4);
        first.find("numDecks").setValue(3);
        ((ComboBox) first.find("TimeoutValue")).setSelectedIndex(4); // 5 min
        ((Button) first.find("sevenGoLow")).setSelected(false);
        ((ComboBox) first.find("invisibleRank")).setSelectedIndex(0); // none
        ((ComboBox) first.find("reverse")).setSelectedIndex(1); // joker
        ((TextComponent) first.find("gamename")).setText("my game");
        ((Button) first.find("private")).setSelected(true);
        ((TextComponent) first.find("password")).setText("secret");

        ShitHeadApplication.saveSettings(first, ShitHeadApplication.MULTIPLAYER_SETTINGS);

        String json = new String(Files.readAllBytes(new File(tempHome, ".shithead/" + ShitHeadApplication.MULTIPLAYER_SETTINGS).toPath()), StandardCharsets.UTF_8);
        assertFalse(json.contains("secret"), json);
        assertFalse(json.contains("my game"), json);

        XULLoader second = ShitHeadApplication.createNewGameScreen(properties, ShitHeadApplication.MULTIPLAYER_SETTINGS, loader -> { });
        assertEquals(4, second.find("players").getValue());
        assertEquals(3, second.find("numDecks").getValue());
        assertEquals("300", ((Option) ((ComboBox) second.find("TimeoutValue")).getSelectedItem()).getKey());
        assertFalse(((Button) second.find("sevenGoLow")).isSelected());
        assertEquals("none", ((Option) ((ComboBox) second.find("invisibleRank")).getSelectedItem()).getKey());
        assertEquals("joker", ((Option) ((ComboBox) second.find("reverse")).getSelectedItem()).getKey());
        assertFalse(((Button) second.find("private")).isSelected());
        assertEquals("", ((TextComponent) second.find("password")).getText());

        // single player settings are kept separately
        XULLoader singlePlayer = ShitHeadApplication.createNewGameScreen(properties, ShitHeadApplication.SINGLE_PLAYER_SETTINGS, loader -> { });
        assertEquals(2, singlePlayer.find("players").getValue());
        assertTrue(((Button) singlePlayer.find("sevenGoLow")).isSelected());
    }
}
