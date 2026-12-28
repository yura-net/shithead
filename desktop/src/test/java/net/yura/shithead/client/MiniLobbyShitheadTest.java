package net.yura.shithead.client;

import net.yura.cardsengine.Rank;
import net.yura.lobby.client.Connection;
import net.yura.lobby.client.LobbyClient;
import net.yura.lobby.client.LobbyCom;
import net.yura.lobby.mini.MiniLobbyClient;
import net.yura.lobby.model.Game;
import net.yura.lobby.model.GameType;
import net.yura.lobby.netty.Server;
import net.yura.mobile.gui.DesktopPane;
import net.yura.mobile.gui.components.Menu;
import net.yura.mobile.gui.components.Window;
import net.yura.mobile.util.RemoteTest;
import net.yura.shithead.common.ShitheadGame;
import net.yura.shithead.server.TestServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.mockito.ArgumentCaptor;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStream;
import java.util.List;
import java.util.Properties;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

/**
 * tests the online client with a real server, and another player using only a lobby connection
 */
class MiniLobbyShitheadTest {

    // users that MemoryDatabase always has
    private static final String ME = "test-normal";
    private static final String OPPONENT = "test-guest";

    @TempDir
    File tempHome;

    private String userHome;
    private Server server;
    private MiniLobbyShithead lobbyGame;
    private MiniLobbyClient lobby;
    private Connection opponent;
    private LobbyClient opponentClient;

    @BeforeEach
    void connectBothPlayers() throws Exception {
        userHome = System.getProperty("user.home");
        System.setProperty("user.home", tempHome.getPath());
        Properties lobbySettings = new Properties();
        lobbySettings.setProperty("uuid", ME + "-uuid");
        try (OutputStream out = new FileOutputStream(new File(tempHome, ".lobby"))) {
            lobbySettings.store(out, null);
        }

        HeadlessRunner.runApplication(ShitHeadApplicationTest.TestApp.class);
        await().until(() -> !DesktopPane.getDesktopPane().getAllFrames().isEmpty());

        server = TestServer.startTestServer(0);
        lobbyGame = new MiniLobbyShithead(NewGameSettingsTest.gameText());
        lobby = new MiniLobbyClient(lobbyGame);
        lobby.mycom.connect("localhost", server.getPort());
        await().until(() -> ME.equals(lobby.whoAmI()));

        opponentClient = mock(LobbyClient.class);
        opponent = new LobbyCom(OPPONENT + "-uuid", "junit-test", "1.0");
        opponent.addEventListener(opponentClient);
        opponent.connect("localhost", server.getPort());
        verify(opponentClient, timeout(5000)).setUsername(eq(OPPONENT), anyInt());
        opponent.getGameTypes();
        ArgumentCaptor<List<GameType>> gameTypes = ArgumentCaptor.forClass(List.class);
        verify(opponentClient, timeout(5000)).addGameType(gameTypes.capture());
        opponent.getGames(gameTypes.getValue().stream().filter(type -> TestServer.GAME_TYPE_NAME.equals(type.getName())).findFirst().get());
    }

    @AfterEach
    void disconnect() {
        // same order as they are set up, so as much as possible is cleaned up if the setup fails
        System.setProperty("user.home", userHome);
        server.shutdown();
        lobby.destroy();
        opponent.disconnect();
    }

    /**
     * creates a game with the default settings of the new game screen
     */
    private Game createGame() {
        lobbyGame.openGameSetup(null); // the lobby sets the game type
        assertTrue(RemoteTest.clickText("Create"));

        ArgumentCaptor<Game> game = ArgumentCaptor.forClass(Game.class);
        verify(opponentClient, timeout(5000).atLeastOnce()).addOrUpdateGame(game.capture());
        return game.getValue();
    }

    /**
     * the opponent joins the game and we open it
     */
    private ShitheadGame startGame(Game game) {
        opponent.joinGame(game.getId(), null);
        await().until(() -> lobby.findGame(game.getId()) != null && lobby.findGame(game.getId()).getNumOfPlayers() == 2);
        lobby.openGame(lobby.findGame(game.getId()));
        // the menu has chat and resign, resign is the last thing to be added when opening a game
        await().until(() -> lobbyGame.openGameUI != null && lobbyGame.openGameUI.getMenu().getItemCount() == 2);
        return lobbyGame.openGameUI.game;
    }

    /**
     * the settings go from the new game screen, to the server, and then come back in the game that is opened
     */
    @Test
    void newGameIsPlayedWithTheDefaultSettings() {
        Game game = createGame();
        assertEquals(ME + "'s game", game.getName());
        assertEquals(2, game.getMaxPlayers());
        assertEquals(60, game.getTimeout());

        ShitheadGame onlineGame = startGame(game);
        assertEquals(Rank.SEVEN, onlineGame.getGoLow());
        assertEquals(Rank.EIGHT, onlineGame.getInvisible());
        assertEquals(Rank.KING, onlineGame.getReverseRank());
    }

    /**
     * the button only sends a command, our game changes when the server sends it back, or sends what the opponent did
     */
    @Test
    void commandsAreSentToAndReceivedFromTheServer() {
        Game game = createGame();
        ShitheadGame onlineGame = startGame(game);

        assertTrue(RemoteTest.clickText("Ready"));
        await().until(() -> onlineGame.getPlayersReady().contains(onlineGame.getPlayer(ME)));

        opponent.sendGameMessage(game.getId(), "ready " + OPPONENT);
        await().until(onlineGame::isPlaying);
    }

    @Test
    void resignButtonIsRemovedAfterResigning() {
        startGame(createGame());
        Menu menu = lobbyGame.openGameUI.getMenu();
        menu.fireActionPerformed(); // open the menu
        await().until(() -> RemoteTest.clickText("Resign"));

        await().until(() -> menu.getItemCount() == 1); // only chat is left
    }

    @Test
    void gameIsClosedWhenDisconnected() {
        startGame(createGame());
        Window gameWindow = lobbyGame.openGameUI.getMenu().getWindow();
        assertTrue(gameWindow.isVisible());

        server.killAllClients();
        await().until(() -> lobbyGame.openGameUI == null);
        assertFalse(gameWindow.isVisible());
    }

    /**
     * the lobby thinks a game is open as soon as we ask for it, so we can be disconnected before the server has sent it
     */
    @Test
    void disconnectingBeforeGameHasLoadedDoesNotCrash() {
        assertNull(lobbyGame.openGameUI);
        lobbyGame.disconnected();
    }
}
