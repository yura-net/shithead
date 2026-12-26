package net.yura.shithead.client;

import net.yura.mobile.gui.DesktopPane;
import net.yura.mobile.gui.components.Button;
import net.yura.mobile.gui.components.ComboBox;
import net.yura.mobile.gui.components.TextComponent;
import net.yura.mobile.gui.layout.XULLoader;
import net.yura.mobile.util.Option;
import net.yura.mobile.util.Properties;
import net.yura.shithead.common.json.SerializerUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.io.File;
import java.util.Collections;
import java.util.HashMap;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.concurrent.TimeUnit;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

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
        Properties properties = startApplication();

        XULLoader first = ShitHeadApplication.openNewGameScreen(properties, false, loader -> { });
        first.find("players").setValue(4);
        first.find("numDecks").setValue(3);
        selectKey((ComboBox) first.find("TimeoutValue"), "300"); // 5 min
        selectKey((ComboBox) first.find("goLow"), "none");
        selectKey((ComboBox) first.find("invisible"), "none");
        selectKey((ComboBox) first.find("reverse"), "joker");
        ((TextComponent) first.find("gamename")).setText("my game");
        ((Button) first.find("private")).setSelected(true);
        ((TextComponent) first.find("password")).setText("secret");

        ShitHeadApplication.saveSettings(first, ShitHeadApplication.MULTIPLAYER_SETTINGS);

        XULLoader second = ShitHeadApplication.openNewGameScreen(properties, false, loader -> { });
        assertEquals(4, second.find("players").getValue());
        assertEquals(3, second.find("numDecks").getValue());
        assertEquals("300", ((Option) ((ComboBox) second.find("TimeoutValue")).getSelectedItem()).getKey());
        assertEquals("none", ((Option) ((ComboBox) second.find("goLow")).getSelectedItem()).getKey());
        assertEquals("none", ((Option) ((ComboBox) second.find("invisible")).getSelectedItem()).getKey());
        assertEquals("joker", ((Option) ((ComboBox) second.find("reverse")).getSelectedItem()).getKey());
        assertEquals("my game", ((TextComponent) second.find("gamename")).getText());
        assertFalse(((Button) second.find("private")).isSelected());
        assertEquals("secret", ((TextComponent) second.find("password")).getText());

        // single player settings are kept separately
        XULLoader singlePlayer = ShitHeadApplication.openNewGameScreen(properties, true, loader -> { });
        assertEquals(3, singlePlayer.find("players").getValue());
        assertEquals("7", ((Option) ((ComboBox) singlePlayer.find("goLow")).getSelectedItem()).getKey());

        // the saved number of players is used instead of the single player default
        singlePlayer.find("players").setValue(5);
        ShitHeadApplication.saveSettings(singlePlayer, ShitHeadApplication.SINGLE_PLAYER_SETTINGS);
        assertEquals(5, ShitHeadApplication.openNewGameScreen(properties, true, loader -> { }).find("players").getValue());
    }

    @Test
    void goLowAndInvisibleCanNotBeTheSameCard() {
        Properties properties = startApplication();

        XULLoader loader = ShitHeadApplication.openNewGameScreen(properties, true, l -> { });
        ComboBox goLow = (ComboBox) loader.find("goLow");
        ComboBox invisible = (ComboBox) loader.find("invisible");

        selectKey(goLow, "8");
        assertEquals("8", ((Option) goLow.getSelectedItem()).getKey());
        assertEquals("none", ((Option) invisible.getSelectedItem()).getKey());

        selectKey(invisible, "5");
        assertEquals("8", ((Option) goLow.getSelectedItem()).getKey());

        selectKey(invisible, "8");
        assertEquals("8", ((Option) invisible.getSelectedItem()).getKey());
        assertEquals("none", ((Option) goLow.getSelectedItem()).getKey());
    }

    @Test
    void startGameOptionsDoNotIncludeNone() {
        XULLoader loader = ShitHeadApplication.openNewGameScreen(startApplication(), false, l -> { });

        Map<String, String> expected = new HashMap<>();
        expected.put("numDecks", "1");
        expected.put("goLow", "7");
        expected.put("invisible", "8");
        expected.put("reverse", "K");
        assertEquals(expected, SerializerUtil.optionsFromJson(MiniLobbyShithead.getStartGameOptions(loader)));

        selectKey((ComboBox) loader.find("goLow"), "none");
        selectKey((ComboBox) loader.find("invisible"), "none");
        selectKey((ComboBox) loader.find("reverse"), "none");
        assertEquals(Collections.singletonMap("numDecks", "1"), SerializerUtil.optionsFromJson(MiniLobbyShithead.getStartGameOptions(loader)));
    }

    private static Properties startApplication() {
        HeadlessRunner.runApplication(ShitHeadApplicationTest.TestApp.class);
        await().atMost(5, TimeUnit.SECONDS).until(() -> !DesktopPane.getDesktopPane().getAllFrames().isEmpty());

        ResourceBundle bundle = ResourceBundle.getBundle("game_text");
        return new Properties() {
            @Override
            public String getProperty(String key) {
                return bundle.getString(key);
            }
        };
    }

    /**
     * open the dropdown and pick an option, same as the user would, so the action is fired
     */
    private static void selectKey(ComboBox comboBox, String key) {
        for (Object item : comboBox.getItems()) {
            if (key.equals(((Option) item).getKey())) {
                // TODO in Swing setSelectedItem fires the action, if SwingME did the same then only that line would be needed
                comboBox.fireActionPerformed();
                comboBox.setSelectedItem(item);
                comboBox.getList().fireActionPerformed();
                return;
            }
        }
        throw new IllegalArgumentException("no option " + key + " in " + comboBox.getName());
    }
}
