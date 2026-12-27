package net.yura.shithead.client;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.util.Hashtable;
import java.util.Locale;
import java.util.Map;
import java.util.ResourceBundle;
import java.util.Scanner;
import java.util.function.Consumer;
import java.util.jar.Attributes;
import java.util.jar.Manifest;
import java.util.logging.Level;
import java.util.logging.Logger;
import com.fasterxml.jackson.databind.ObjectMapper;
import net.yura.cardsengine.Rank;
import net.yura.grasshopper.SimpleBug;
import net.yura.lobby.client.PushLobbyClient;
import net.yura.lobby.mini.GameRenderer;
import net.yura.lobby.mini.MiniLobbyClient;
import net.yura.lobby.model.Game;
import net.yura.mobile.gui.ActionListener;
import net.yura.mobile.gui.Animation;
import net.yura.mobile.gui.Application;
import net.yura.mobile.gui.DesktopPane;
import net.yura.mobile.gui.Icon;
import net.yura.mobile.gui.border.BackgroundBorder;
import net.yura.mobile.gui.border.Border;
import net.yura.mobile.gui.border.EdgeToEdgeBorder;
import net.yura.mobile.gui.components.Button;
import net.yura.mobile.gui.components.ComboBox;
import net.yura.mobile.gui.components.Frame;
import net.yura.mobile.gui.components.Menu;
import net.yura.mobile.gui.components.OptionPane;
import net.yura.mobile.gui.components.Panel;
import net.yura.mobile.gui.components.ScrollPane;
import net.yura.mobile.gui.components.Spinner;
import net.yura.mobile.gui.components.TextComponent;
import net.yura.mobile.gui.components.Window;
import net.yura.mobile.gui.layout.XULLoader;
import net.yura.mobile.util.Option;
import net.yura.mobile.util.Properties;
import net.yura.shithead.common.AutoPlay;
import net.yura.shithead.common.CommandParser;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.ShitheadGame;
import net.yura.shithead.common.json.SerializerUtil;
import javax.microedition.lcdui.Image;

public class ShitHeadApplication extends Application implements ActionListener {

    private static final Logger logger = Logger.getLogger(ShitHeadApplication.class.getName());

    static final String SINGLE_PLAYER_NAME = "Player 1";
    static final String SINGLE_PLAYER_SETTINGS = "singleplayer.json";
    static final String MULTIPLAYER_SETTINGS = "multiplayer.json";

    static final Border background = new EdgeToEdgeBorder(new BackgroundBorder(createImageNoScale("/table.jpg")));
    final CommandParser parser = new CommandParser();

    private Properties properties;

    ShitheadGame singlePlayerGame;
    int aiTurnDelay = 2000;

    private MiniLobbyClient minilobby;
    Game pendingOpenGame;

    public ShitHeadApplication() {
        try {
            String product;
            if (Application.getPlatform() == Application.PLATFORM_IOS) {
                product = "iOS";
            } else if (Application.getPlatform() == Application.PLATFORM_ANDROID) {
                product = "Android";
            } else {
                product = "Desktop";
            }
            SimpleBug.initLogFile("Shithead-" + product, getVersionString(), Locale.getDefault().toString());
            logger.info("grasshopper loaded: " + product);
        }
        catch (Throwable th) {
            logger.log(Level.WARNING, "grasshopper not loaded", th);
        }
    }

    /**
     * create an image without doing any auto scaling
     * @see #createImage(String)
     */
    private static Image createImageNoScale(String name) {
        try (InputStream bannerStream = ShitHeadApplication.class.getResourceAsStream(name)) {
            return Image.createImage(bannerStream);
        }
        catch (IOException e) {
            throw new RuntimeException(e);
        }
    }

    @Override
    protected DesktopPane makeNewRootPane() {
        // app splash screen, same as back of card
        return new DesktopPane(this, 0xFFc1c1c1, "/back.png") {
            @Override
            protected void sizeChanged(int w, int h) {
                super.sizeChanged(w, h);
                // SwingME only shrinks maximized frames and popup menus to fit the screen, centered dialogs are just moved,
                // so when the on-screen keyboard opens the top and bottom of a tall dialog go off the screen
                for (Object window : getAllFrames()) {
                    if (window instanceof Frame && !((Frame) window).isMaximum() && ((Frame) window).getContentPane() instanceof ScrollPane) {
                        fitToScreen((Frame) window);
                    }
                }
            }
        };
    }

    protected void initialize(DesktopPane dp) {

        // this needs to be set right at the start BEFORE the animation thread starts
        // as soon as the animation thread starts, changes to this will not take effect
        Animation.FPS = 30;

        setupTheme(dp);
        MiniLobbyClient.loadThemeExtension();

        ResourceBundle bundle = ResourceBundle.getBundle("game_text");
        properties = new Properties() {
            @Override
            public String getProperty(String key) {
                return bundle.getString(key);
            }
        };

        openMainMenu();

        loadState();
    }

    /**
     * this method is needed so UI tests can setup any extra theme properties they need
     */
    protected void setupTheme(DesktopPane dp) {
        dp.setLookAndFeel(DesktopPane.getSystemLookAndFeelClassName());
    }

    private void openMainMenu() {
        logger.info("OPENING MENU");

        XULLoader loader = new XULLoader();
        try (InputStream stream = ShitHeadApplication.class.getResourceAsStream("/main_menu.xml")) {
            loader.load(new InputStreamReader(stream), this, properties);

            // setup banner image
            Button banner = (Button) loader.find("banner");
            banner.setMargin(0);
            int width = Math.min(DesktopPane.getDesktopPane().getWidth(), DesktopPane.getDesktopPane().getHeight());

            Icon img = new Icon(createImageNoScale("/banner.jpg"));
            GameRenderer.ScaledIcon icon = new GameRenderer.ScaledIcon(width, (int) ((width / (double)img.getIconWidth()) * img.getIconHeight()));
            icon.setIcon(img);
            banner.setIcon(icon);
        }
        catch (Exception ex) {
            logger.log(Level.WARNING, "failed to load banner", ex);
        }

        Frame frame = (Frame)loader.getRoot();

        frame.setBackground(0x00FFFFFF); // force override
        frame.setBorder(background);

        frame.setMaximum(true);
        frame.setVisible(true);
    }

    public void actionPerformed(String actionCommand) {
        if ("multiplayer".equals(actionCommand)) {
            openLobby();
        }
        else if ("singleplayer".equals(actionCommand)) {

            openNewGameScreen(properties, true, loader -> {
                Spinner players = (Spinner)loader.find("players");
                int numPlayers = (Integer)players.getValue();
                int numDecks = (Integer)((Spinner)loader.find(SerializerUtil.OPTION_NUM_DECKS)).getValue();
                Rank goLow = SerializerUtil.rankFromString(((Option)((ComboBox)loader.find(SerializerUtil.OPTION_GO_LOW)).getSelectedItem()).getKey());
                Rank invisible = SerializerUtil.rankFromString(((Option)((ComboBox)loader.find(SerializerUtil.OPTION_INVISIBLE)).getSelectedItem()).getKey());
                String reverse = ((Option)((ComboBox)loader.find(SerializerUtil.OPTION_REVERSE)).getSelectedItem()).getKey();
                createNewSinglePlayerGame(numPlayers, numDecks, goLow, invisible, reverse);
            });
        }
        else if ("about".equals(actionCommand)) {
            // TODO move about text to properties file
            DesktopPane dp = DesktopPane.getDesktopPane();
            OptionPane.showMessageDialog(null, new String[] {
                    "Version: " + getVersionString(),
                    "\u00a9 Copyright 2026 yura.net \ud83c\uddfa\ud83c\udde6",
                    "https://github.com/yura-net/shithead",
                    "license: GNU General Public License 3.0",
                    "Screen: " + System.getProperty("display.size") + " " + dp.getWidth() + " x " + dp.getHeight()},
                    properties.getProperty("about.title"), OptionPane.INFORMATION_MESSAGE);
        }
        else if ("banner".equals(actionCommand)) {
            Application.openURL("https://silverstreetgames.co.uk");
        }
        else if ("quit".equals(actionCommand)) {
            Application.exit();
        }
        else if (Frame.CMD_CLOSE.equals(actionCommand)) { // close the lobby
            Panel lobbyUI = minilobby.getRoot();
            Window frame = lobbyUI.getWindow();
            frame.setVisible(false);
            // to avoid warning in logs we should remove minilobby from any current parent
            frame.remove(lobbyUI);
            openMainMenu();
        }
        else {
            logger.info("unknown command: " + actionCommand);
        }
    }

    private static String getVersionString() {
        String versionName = System.getProperty("versionName");
        String versionCode = System.getProperty("versionCode");

        if (versionName == null) {
            try (InputStream stream = Application.getResourceAsStream("/META-INF/MANIFEST.MF")) {
                Manifest manifest = new Manifest(stream);
                Attributes attributes = manifest.getMainAttributes();
                versionName = attributes.getValue("versionName");
                versionCode = attributes.getValue("versionCode");
            }
            catch (IOException ex) {
                logger.log(Level.WARNING, "failed to read version from manifest", ex);
            }
        }

        return versionName + " (Build: " + versionCode+")";
    }

    private void openLobby() {
        if (minilobby == null) {
            minilobby = new MiniLobbyClient(new MiniLobbyShithead(properties));
            minilobby.addCloseListener(this);
        }
        minilobby.connect(MiniLobbyClient.LOBBY_SERVER);

        // TODO we dont know whos frame this is, what if its a game frame OVER the main menu frame??
        // TODO or an about dialog????
        // TODO or a new game dialog even????

        Frame frame = (Frame)DesktopPane.getDesktopPane().getSelectedFrame();
        frame.setContentPane(minilobby.getRoot());
        frame.revalidate();
        frame.repaint();
    }

    /**
     * @param reverse the reverse card option, "joker", a rank e.g. "8", or "none"
     */
    private void createNewSinglePlayerGame(int numPlayers, int numDecks, Rank goLow, Rank invisible, String reverse) {

        ShitheadGame singlePlayerGame = new ShitheadGame(numPlayers, ShitheadGame.newDeck(numDecks, reverse));
        singlePlayerGame.setGoLow(goLow);
        singlePlayerGame.setInvisible(invisible);
        singlePlayerGame.setReverseRank(SerializerUtil.rankFromString(reverse));
        singlePlayerGame.deal();

        // TODO maybe we want to use AutoPlay for this also?
        Player me = singlePlayerGame.getPlayer(SINGLE_PLAYER_NAME);
        for (Player player : singlePlayerGame.getPlayers()) {
            if (me != player) {
                singlePlayerGame.playerReady(player);
            }
        }

        openSinglePlayerGame(singlePlayerGame);
    }

    private void openSinglePlayerGame(ShitheadGame game) {
        this.singlePlayerGame = game;

        final GameUI gameUI = new GameUI(properties, singlePlayerGame, new ActionListener() {
            @Override
            public void actionPerformed(String actionCommand) {
                parser.parse(singlePlayerGame, actionCommand);
                // TODO ideally we would call GameView.layoutCards() directly as when we use revalidate it may or not get called
                DesktopPane.getDesktopPane().getSelectedFrame().revalidate();
                DesktopPane.getDesktopPane().getSelectedFrame().repaint();

                doAITurn();
            }
        });
        gameUI.setMyUsername(SINGLE_PLAYER_NAME);
        gameUI.closeActionListener = new ActionListener() {
            @Override
            public void actionPerformed(String actionCommand) {
                singlePlayerGame = null;
            }
        };

        if (game.isPlaying() && !SINGLE_PLAYER_NAME.equals(game.getCurrentPlayer().getName())) {
            doAITurn();
        }
    }

    private void doAITurn() {
        ShitheadGame game = singlePlayerGame;
        Player me = game.getPlayer(SINGLE_PLAYER_NAME);
        new Thread() {
            @Override
            public void run() {
                while (singlePlayerGame != null && !game.isFinished() && game.isPlaying() && game.getCurrentPlayer() != me) {
                    try {
                        Thread.sleep(aiTurnDelay);
                    } catch (InterruptedException e) {
                        break;
                    }
                    parser.parse(game, AutoPlay.getValidGameCommand(game));
                    DesktopPane.getDesktopPane().getSelectedFrame().revalidate();
                    DesktopPane.getDesktopPane().getSelectedFrame().repaint();
                }
            }
        }.start();
    }

    /**
     * opens the new game screen
     * @param singlePlayer true for a single player game, false for a multiplayer game, each keeps its own settings
     */
    public static XULLoader openNewGameScreen(Properties properties, boolean singlePlayer, Consumer<XULLoader> actionListener) {
        final XULLoader gameSetupLoader = new XULLoader();
        String settingsName = singlePlayer ? SINGLE_PLAYER_SETTINGS : MULTIPLAYER_SETTINGS;
        try (InputStreamReader reader = new InputStreamReader(ShitHeadApplication.class.getResourceAsStream("/game_setup.xml"))) {
            gameSetupLoader.load(reader, actionCommand -> {
                if ("create".equals(actionCommand)) {
                    saveSettings(gameSetupLoader, settingsName);
                    actionListener.accept(gameSetupLoader);
                }
                else if ("private".equals(actionCommand)) {
                    boolean pvt = ((Button)gameSetupLoader.find("private")).isSelected();
                    gameSetupLoader.find("password").setFocusable(pvt);
                    if (pvt) {
                        gameSetupLoader.find("password").requestFocusInWindow();
                    }
                }
                else if (SerializerUtil.OPTION_GO_LOW.equals(actionCommand)) {
                    resetIfSame(gameSetupLoader, SerializerUtil.OPTION_GO_LOW, SerializerUtil.OPTION_INVISIBLE);
                }
                else if (SerializerUtil.OPTION_INVISIBLE.equals(actionCommand)) {
                    resetIfSame(gameSetupLoader, SerializerUtil.OPTION_INVISIBLE, SerializerUtil.OPTION_GO_LOW);
                }

                if ("create".equals(actionCommand) || "back".equals(actionCommand)) {
                    ((Frame) gameSetupLoader.getRoot()).setVisible(false);
                }
            }, properties);

            ((TextComponent)gameSetupLoader.find("password")).setTitle(properties.getProperty("newgame.password"));

            if (singlePlayer) {
                gameSetupLoader.find("gamenameLabel").setVisible(false);
                gameSetupLoader.find("gamename").setVisible(false);
                gameSetupLoader.find("onlineSeparator").setVisible(false);
                gameSetupLoader.find("timeoutLabel").setVisible(false);
                gameSetupLoader.find("TimeoutValue").setVisible(false);
                gameSetupLoader.find("private").setVisible(false);
                gameSetupLoader.find("password").setVisible(false);
                gameSetupLoader.find("players").setValue(3);
            }

            loadSettings(gameSetupLoader, settingsName);

            Frame dialog = (Frame)gameSetupLoader.getRoot();
            fitToScreen(dialog);
            dialog.setVisible(true);
        }
        catch (Exception ex) {
            throw new RuntimeException(ex);
        }
        return gameSetupLoader;
    }

    private static void fitToScreen(Frame dialog) {
        // do not use pack() here, it makes the dialog as tall as its content, even if that is taller than the screen,
        // so when the phone is horizontal the top and bottom are cut off and there is nothing to scroll.
        // setupSize does a pack() and then shrinks the dialog to fit the screen, so the content can scroll
        Menu.setupSize(dialog);
        dialog.setLocationRelativeTo(null);
    }

    /**
     * go low and invisible can not be the same card, so when one is changed to the card of the other, the other goes back to none
     */
    private static void resetIfSame(XULLoader gameSetupLoader, String changed, String other) {
        ComboBox otherComboBox = (ComboBox)gameSetupLoader.find(other);
        String key = ((Option)((ComboBox)gameSetupLoader.find(changed)).getSelectedItem()).getKey();
        if (key.equals(((Option)otherComboBox.getSelectedItem()).getKey())) {
            otherComboBox.setSelectedIndex(0); // none
        }
    }

    static void saveSettings(XULLoader gameSetupLoader, String settingsName) {
        Hashtable formData = gameSetupLoader.getFormData();
        // each new game starts as not private
        formData.remove("private");
        try {
            new ObjectMapper().writeValue(new File(getGameDir(), settingsName), formData);
        }
        catch (Exception ex) {
            logger.log(Level.WARNING, "failed to save settings " + settingsName, ex);
        }
    }

    private static void loadSettings(XULLoader gameSetupLoader, String settingsName) {
        File settings = new File(getGameDir(), settingsName);
        if (settings.exists()) {
            try {
                gameSetupLoader.setFormData(new ObjectMapper().readValue(settings, Hashtable.class));
            }
            catch (Exception ex) {
                logger.log(Level.WARNING, "failed to load settings " + settingsName + ", using the defaults", ex);
            }
        }
    }

    public void saveState() {
        File autoSave = new File(getGameDir(), "auto.save");
        if (singlePlayerGame != null && singlePlayerGame.getPlayer(SINGLE_PLAYER_NAME) != null) {
            String json = SerializerUtil.toJSON(singlePlayerGame, null);
            try (FileWriter out = new FileWriter(autoSave)) { // TODO should use StandardCharsets.UTF_8
                out.write(json);
            }
            catch (Exception ex) {
                logger.log(Level.WARNING, "failed to save game state", ex);
            }
        }
        else {
            // if we do not have a game open, make sure this file does not exist
            autoSave.delete();
        }
    }

    private void loadState() {
        try {
            if (pendingOpenGame != null) {
                openLobby();
            }
            else {
                File autoSave = new File(getGameDir(), "auto.save");
                if (autoSave.exists()) {
                    String json;
                    try (Scanner scanner = new Scanner(autoSave, "UTF-8")) {
                        json = scanner.useDelimiter("\\A").next();
                    }
                    autoSave.delete();
                    openSinglePlayerGame(SerializerUtil.fromJSON(json));
                }
            }
        }
        catch (Exception ex) {
            logger.log(Level.WARNING, "failed to load game state, giving up", ex);
        }
    }

    private static File getGameDir() {
        File userHome = new File( System.getProperty("user.home") );
        File gameDir = new File(userHome, ".shithead");
        if (!gameDir.isDirectory() && !gameDir.mkdirs()) {
            throw new RuntimeException("can not create dir " + gameDir);
        }
        return gameDir;
    }





    public void pushNotificationsToken(String system, String token) {
        logger.info("Push Token " + system + " " + token);

        // we only request the token once we have connected
        MiniLobbyClient lobby = minilobby;

        // if the user has closed the lobby by the time we get the token we have nothing we can do
        if (lobby != null) {
            if (Application.getPlatform() == Application.PLATFORM_IOS) {

                lobby.setPushToken(system, token, null);
            }
            else if (Application.getPlatform() == Application.PLATFORM_ANDROID) {
                lobby.setPushToken(system, token, () -> {
                    try {
                        Application.getInstance().platformRequest("notify://setRegisteredOnServer/" + token);
                    } catch (Exception e) {
                        logger.log(Level.WARNING, "failed to tell android the push token is registered", e);
                    }
                });
            }
        }
    }

    /**
     * this may be called at ANY point after this Application Object is created (including before {@link #initialize(DesktopPane)}), so we need to handle that
     */
    public void openNotification(Map params) {

        String gameId = (String)params.get(PushLobbyClient.GAME_ID);
        String options = (String)params.get(PushLobbyClient.OPTIONS);

        if (gameId != null) {
            Game game = new Game();
            game.setId(Integer.parseInt(gameId));
            game.setOptions(options);

            if (minilobby != null && minilobby.getRoot().isShowing()) {
                if (minilobby.whoAmI() != null) {
                    minilobby.openGame(game);
                }
                else {
                    pendingOpenGame = game;
                    logger.info("lobby open but we are not logged in yet");
                }
            }
            else {
                pendingOpenGame = game;
                // if we already have menu UI open, then we can try open the lobby
                // if we have a single player game open then we do nothing
                if (singlePlayerGame == null && DesktopPane.getDesktopPane().getSelectedFrame() != null) {
                    openLobby();
                }
            }
        }
        else {
            logger.info("opened from notification, but no game info " + params);
        }
    }
}
