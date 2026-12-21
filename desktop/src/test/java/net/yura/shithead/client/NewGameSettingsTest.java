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

        Properties properties = gameText();

        XULLoader first = ShitHeadApplication.openNewGameScreen(properties, false, loader -> { });
        first.find("players").setValue(4);
        first.find("numDecks").setValue(3);
        selectKey((ComboBox) first.find("TimeoutValue"), "300"); // 5 min
        ((Button) first.find("sevenGoLow")).setSelected(false);
        selectKey((ComboBox) first.find("invisibleRank"), "none");
        selectKey((ComboBox) first.find("reverse"), "joker");
        ((TextComponent) first.find("gamename")).setText("my game");
        ((Button) first.find("private")).setSelected(true);
        ((TextComponent) first.find("password")).setText("secret");

        ShitHeadApplication.saveSettings(first, ShitHeadApplication.MULTIPLAYER_SETTINGS);

        XULLoader second = ShitHeadApplication.openNewGameScreen(properties, false, loader -> { });
        assertEquals(4, second.find("players").getValue());
        assertEquals(3, second.find("numDecks").getValue());
        assertEquals("300", ((Option) ((ComboBox) second.find("TimeoutValue")).getSelectedItem()).getKey());
        assertFalse(((Button) second.find("sevenGoLow")).isSelected());
        assertEquals("none", ((Option) ((ComboBox) second.find("invisibleRank")).getSelectedItem()).getKey());
        assertEquals("joker", ((Option) ((ComboBox) second.find("reverse")).getSelectedItem()).getKey());
        assertEquals("my game", ((TextComponent) second.find("gamename")).getText());
        assertFalse(((Button) second.find("private")).isSelected());
        assertEquals("secret", ((TextComponent) second.find("password")).getText());

        // single player settings are kept separately
        XULLoader singlePlayer = ShitHeadApplication.openNewGameScreen(properties, true, loader -> { });
        assertEquals(3, singlePlayer.find("players").getValue());
        assertTrue(((Button) singlePlayer.find("sevenGoLow")).isSelected());

        // the saved number of players is used instead of the single player default
        singlePlayer.find("players").setValue(5);
        ShitHeadApplication.saveSettings(singlePlayer, ShitHeadApplication.SINGLE_PLAYER_SETTINGS);
        assertEquals(5, ShitHeadApplication.openNewGameScreen(properties, true, loader -> { }).find("players").getValue());
    }

    static Properties gameText() {
        ResourceBundle bundle = ResourceBundle.getBundle("game_text");
        return new Properties() {
            @Override
            public String getProperty(String key) {
                return bundle.getString(key);
            }
        };
    }

    private static void selectKey(ComboBox comboBox, String key) {
        for (Object item : comboBox.getItems()) {
            if (key.equals(((Option) item).getKey())) {
                comboBox.setSelectedItem(item);
                return;
            }
        }
        throw new IllegalArgumentException("no option " + key + " in " + comboBox.getName());
    }
}
