package net.yura.shithead.client;

import net.yura.lobby.model.Game;
import net.yura.mobile.gui.DesktopPane;
import net.yura.mobile.gui.components.Button;
import net.yura.mobile.gui.components.ComboBox;
import net.yura.mobile.gui.components.Frame;
import net.yura.mobile.gui.components.ScrollPane;
import net.yura.mobile.gui.components.TextComponent;
import net.yura.mobile.gui.layout.XULLoader;
import net.yura.mobile.util.Option;
import net.yura.mobile.util.Properties;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.awt.Component;
import java.io.File;
import java.util.Hashtable;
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
    Component screen;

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
    void newGameScreenScrollsWhenScreenIsHorizontal() {
        Properties properties = startApplication();
        resizeScreen(560, 320);

        Frame dialog = (Frame) ShitHeadApplication.openNewGameScreen(properties, false, l -> { }).getRoot();
        ScrollPane scrollPane = (ScrollPane) dialog.getContentPane();

        await().atMost(5, TimeUnit.SECONDS).until(() -> isInside(scrollPane, 0, 320)
                && scrollPane.getView().getHeight() > scrollPane.getHeight());
    }

    @Test
    void newGameScreenShrinksWhenKeyboardOpens() {
        XULLoader loader = ShitHeadApplication.openNewGameScreen(startApplication(), false, l -> { });
        Frame dialog = (Frame) loader.getRoot();
        ScrollPane scrollPane = (ScrollPane) dialog.getContentPane();
        int fullHeight = dialog.getHeight();

        for (String name : new String[] {"gamename", "password"}) {
            TextComponent textField = (TextComponent) loader.find(name);
            textField.setFocusable(true);
            textField.requestFocusInWindow();

            resizeScreen(320, 300); // on-screen keyboard opens
            await().atMost(5, TimeUnit.SECONDS).until(() -> isInside(scrollPane, 0, 300)
                    && isInside(textField, scrollPane.getYOnScreen(), scrollPane.getHeight()));

            resizeScreen(320, 560); // on-screen keyboard closes
            await().atMost(5, TimeUnit.SECONDS).until(() -> dialog.getHeight() == fullHeight);
        }
    }

    @Test
    void startGameOptionsDoNotIncludeDefaults() {
        assertEquals("{}", getStartGameOptions(1, "none", "none", "none"));

        assertEquals("{\"numDecks\":2}", getStartGameOptions(2, "none", "none", "none"));
        assertEquals("{\"goLow\":\"7\"}", getStartGameOptions(1, "7", "none", "none"));
        assertEquals("{\"invisible\":\"8\"}", getStartGameOptions(1, "none", "8", "none"));
        assertEquals("{\"reverse\":\"joker\"}", getStartGameOptions(1, "none", "none", "joker"));
    }

    @Test
    void gameDescriptionIncludesUnrecognisedOptionsAsIs() {
        MiniLobbyShithead lobbyGame = new MiniLobbyShithead(startApplication());

        assertEquals("", lobbyGame.getGameDescription(new Game("test game", "{}", 2, 60)));
        assertEquals("2 Decks, 7 Go Low, 8 Invisible, K Reverse", lobbyGame.getGameDescription(
                new Game("test game", "{\"numDecks\":2,\"goLow\":\"7\",\"invisible\":\"8\",\"reverse\":\"K\"}", 2, 60)));
        assertEquals("Joker Go Low, Joker Invisible", lobbyGame.getGameDescription(
                new Game("test game", "{\"goLow\":\"joker\",\"invisible\":\"joker\"}", 2, 60)));
        assertEquals("7 Go Low, Joker Reverse, wildThing=K, invisible=ghost", lobbyGame.getGameDescription(
                new Game("test game", "{\"wildThing\":\"K\",\"goLow\":\"7\",\"invisible\":\"ghost\",\"reverse\":\"joker\"}", 2, 60)));
    }

    /**
     * creates the same data as the form on the new game screen returns
     */
    private static String getStartGameOptions(int numDecks, String goLow, String invisible, String reverse) {
        Hashtable<String, Object> formData = new Hashtable<>();
        formData.put("gamename", "test game");
        formData.put("players", 2);
        formData.put("numDecks", numDecks);
        formData.put("TimeoutValue", "60");
        formData.put("goLow", goLow);
        formData.put("invisible", invisible);
        formData.put("reverse", reverse);
        formData.put("private", false);
        formData.put("password", "");
        return MiniLobbyShithead.getStartGameOptions(formData);
    }

    private static boolean isInside(net.yura.mobile.gui.components.Component component, int y, int height) {
        return component.getHeight() > 0 && component.getYOnScreen() >= y && component.getYOnScreen() + component.getHeight() <= y + height;
    }

    private void resizeScreen(int width, int height) {
        screen.setSize(width, height);
        screen.repaint();
        await().atMost(5, TimeUnit.SECONDS).until(() -> DesktopPane.getDesktopPane().getHeight() == height);
    }

    private Properties startApplication() {
        screen = HeadlessRunner.runApplication(ShitHeadApplicationTest.TestApp.class);
        await().atMost(5, TimeUnit.SECONDS).until(() -> !DesktopPane.getDesktopPane().getAllFrames().isEmpty());
        return gameText();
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
