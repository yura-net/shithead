package net.yura.shithead.server;

import net.yura.lobby.client.Connection;
import net.yura.lobby.client.LobbyClient;
import net.yura.lobby.client.LobbyCom;
import net.yura.lobby.model.Game;
import net.yura.lobby.model.GameType;
import net.yura.lobby.model.Player;
import net.yura.lobby.netty.Server;
import net.yura.shithead.common.AutoPlay;
import net.yura.shithead.common.CommandParser;
import net.yura.shithead.common.ShitheadGame;
import net.yura.shithead.common.json.SerializerUtil;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import org.mockito.invocation.Invocation;
import org.mockito.verification.VerificationWithTimeout;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.function.Predicate;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.mockingDetails;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

public class ServerTest {

    private static final String PLAYER_1_NAME = "test-normal";
    private static final String PLAYER_2_NAME = "test-guest";

    private static final VerificationWithTimeout TIMEOUT = timeout(1000);

    private static Server server;

    static class MockClient implements AutoCloseable {
        private String username;
        final Connection connection;
        final LobbyClient clientMock;
        ShitheadGame game;

        MockClient(String username, int type) {
            this.username = username;
            connection = new LobbyCom(username + "-uuid", "junit-test", "1.0");
            clientMock = Mockito.mock(LobbyClient.class);
            connection.addEventListener(clientMock);
            connection.connect("localhost", server.getPort());
            verify(clientMock, TIMEOUT).connected();
            verify(clientMock, TIMEOUT).setUsername(username, type);
        }

        public void close() {
            connection.disconnect();
        }

        public void setGame(Object gameObj) {
            System.out.println("Game for: " + username + " " + gameObj);
            assertNotNull(gameObj);
            game = SerializerUtil.fromJSON((String) gameObj);
        }

        public void mutateGame(Object mutation) {
            new CommandParser().execute(game, (String) mutation);
        }

        private void resignGame(int id) {
            connection.leaveGame(id);
        }
    }

    private static int lastGameId;
    private static MockClient mockClient1;
    private static MockClient mockClient2;

    @BeforeAll
    public static void setupServer() throws Exception {

        server = TestServer.startTestServer(0);

        mockClient1 = new MockClient(PLAYER_1_NAME, Player.PLAYER_NORMAL);
        mockClient2 = new MockClient(PLAYER_2_NAME, Player.PLAYER_GUEST);
    }

    @AfterAll
    public static void stopServer() {
        mockClient1.close();
        mockClient1 = null;
        mockClient2.close();
        mockClient2 = null;

        server.shutdown();
        server = null;
    }

    public int bothPlayersJoinGame() {

        // player 1 register for updates
        mockClient1.connection.getGameTypes();
        GameType shithead = getGameTypeFromServer(mockClient1.clientMock, TestServer.GAME_TYPE_NAME);
        mockClient1.connection.getGames(shithead);

        // player 1 create new game
        Game newGame = new Game("test game", null, 2, 100);
        newGame.setType(shithead);
        mockClient1.connection.createNewGame(newGame);

        // previous tests may still be sending updates for their games, so make sure we get the game we just created
        Game game = getGameFromServer(mockClient1.clientMock, g -> g.getId() > lastGameId);
        lastGameId = game.getId();
        System.out.println("Game: " + game);
        assertEquals(1, game.getNumOfPlayers());
        assertEquals(2, game.getMaxPlayers());

        // player 2 register for updates
        mockClient2.connection.getGameTypes();
        mockClient2.connection.getGames(getGameTypeFromServer(mockClient2.clientMock, TestServer.GAME_TYPE_NAME));
        getGameFromServer(mockClient2.clientMock);

        // player 2 joins the game
        mockClient2.connection.joinGame(game.getId(), null);
        int gameId = game.getId();
        game = getGameFromServer(mockClient2.clientMock, g -> g.getId() == gameId); // this will actually get called twice, once for joining, once for game asking for input
        System.out.println("Game started: " + game +" " + game.getNumOfPlayers() + "/" + game.getMaxPlayers());
        assertEquals(2, game.getNumOfPlayers());
        assertEquals(2, game.getMaxPlayers());

        mockClient1.connection.openGame(game.getId());
        Object gameObj1 = messageForGame(mockClient1.clientMock, game.getId());
        mockClient1.setGame(gameObj1);

        mockClient2.connection.openGame(game.getId());
        Object gameObj2 = messageForGame(mockClient2.clientMock, game.getId());
        mockClient2.setGame(gameObj2);

        return game.getId();
    }

    @Test
    public void test2PlayersJoinGame() {
        int id = bothPlayersJoinGame();

        readyPlayersForGame(id);
        playGame(id, 300);
        assertTrue(mockClient1.game.isFinished());
    }

    private void playGame(int id, int maxTurns) {
        int turns = 0;
        while ((!mockClient1.game.isFinished() || !mockClient2.game.isFinished()) && turns++ < maxTurns) {
            assertEquals(mockClient1.game.isFinished(), mockClient2.game.isFinished());

            String whosTurn = mockClient1.game.getCurrentPlayer().getName();
            if (mockClient1.username.equals(whosTurn)) {
                sendGameMessage(mockClient1, id, AutoPlay.getValidGameCommand(mockClient1.game));
            }
            else if (mockClient2.username.equals(whosTurn)) {
                sendGameMessage(mockClient2, id, AutoPlay.getValidGameCommand(mockClient2.game));
            }
            else {
                throw new IllegalStateException("whos turn??? " + whosTurn);
            }
        }
    }

    private void readyPlayersForGame(int id) {
        int maxTurns = 50;
        int turns = 0;
        while (mockClient1.game.isRearranging() || mockClient2.game.isRearranging()) {
            assertEquals(mockClient1.game.isRearranging(), mockClient2.game.isRearranging());

            List<net.yura.shithead.common.Player> notReadyPlayers = new ArrayList<>(mockClient1.game.getPlayers());
            notReadyPlayers.removeAll(mockClient1.game.getPlayersReady());
            net.yura.shithead.common.Player notReadyPlayer = notReadyPlayers.get(0);

            if (mockClient1.username.equals(notReadyPlayer.getName())) {
                sendGameMessage(mockClient1, id, AutoPlay.getValidGameCommand(mockClient1.game, mockClient1.username));
            }
            else if (mockClient2.username.equals(notReadyPlayer.getName())) {
                sendGameMessage(mockClient2, id, AutoPlay.getValidGameCommand(mockClient2.game, mockClient2.username));
            }
            else {
                throw new IllegalStateException();
            }
            assertTrue(turns++ < maxTurns);
        }
    }

    @Test
    public void testMidGameLogin() {
        int gameId = bothPlayersJoinGame();

        // player 1 renames
        String newName = "new name";
        mockClient1.connection.setNick(newName);

        try {
            // no rename command is sent by the game, lobby sends a game update with the renamed player instead
            for (MockClient mockClient : Arrays.asList(mockClient1, mockClient2)) {
                verify(mockClient.clientMock, TIMEOUT.atLeastOnce()).addOrUpdateGame(argThat(game -> game.getId() == gameId && game.hasPlayer(newName) && !game.hasPlayer(PLAYER_1_NAME)));
                verify(mockClient.clientMock, never()).messageForGame(eq(gameId), any());
                clearInvocations(mockClient.clientMock);
                // same as what MiniLobbyShithead.playerRenamed -> GameUI.renamePlayer does
                mockClient.game.renamePlayer(PLAYER_1_NAME, newName);
            }
            mockClient1.username = newName;

            // the game on the server has also renamed the player, so the game can be played with the new name
            readyPlayersForGame(gameId);
            assertNotNull(mockClient1.game.getPlayer(newName));
            playGame(gameId, 20);
        }
        finally {
            // now reset it
            server.getLobbyController().lobby.setNick(newName, PLAYER_1_NAME);
            mockClient1.username = PLAYER_1_NAME;
        }
    }


    @Test
    public void testPlayerResignsDuringSetupPhase() {
        int id = bothPlayersJoinGame();

        assertTrue(mockClient1.game.isRearranging());

        mockClient1.resignGame(id);

        // the server marks the resigned player as ready
        playerRemovedFromGame(id, PLAYER_1_NAME, 1);

        String resignedName = PLAYER_1_NAME + ShitheadGame.RESIGNED_SUFFIX;
        assertNotNull(mockClient1.game.getPlayer(resignedName));
        assertTrue(mockClient1.game.isRearranging());
        boolean resignedPlayerReady = mockClient1.game.getPlayersReady().stream()
                .anyMatch(player -> resignedName.equals(player.getName()));
        assertTrue(resignedPlayerReady);
    }

    @Test
    public void testPlayerResignsDuringTheirTurn() {
        int id = bothPlayersJoinGame();
        readyPlayersForGame(id);

        String currentPlayer = mockClient1.game.getCurrentPlayer().getName();
        MockClient resigningClient = PLAYER_1_NAME.equals(currentPlayer) ? mockClient1 : mockClient2;

        resigningClient.resignGame(id);
        playerRemovedFromGame(id, currentPlayer, 0);

        String resignedName = currentPlayer + ShitheadGame.RESIGNED_SUFFIX;
        assertNotNull(mockClient1.game.getPlayer(resignedName));
        assertEquals(resignedName, mockClient1.game.getCurrentPlayer().getName());
        assertTrue(mockClient1.game.isPlaying());

        // the AI now takes the turn for the resigned player, and both clients can apply it to their game
        verify(mockClient1.clientMock, timeout(5000)).messageForGame(eq(id), any());
        applyNextGameMessage(id);
        assertEquals(mockClient1.game.getCurrentPlayer().getName(), mockClient2.game.getCurrentPlayer().getName());
        assertEquals(mockClient1.game.getWastePile(), mockClient2.game.getWastePile());
    }

    @Test
    public void testPlayerResignsDuringOtherPlayersTurn() {
        int id = bothPlayersJoinGame();
        readyPlayersForGame(id);

        String currentPlayer = mockClient1.game.getCurrentPlayer().getName();
        MockClient resigningClient = PLAYER_1_NAME.equals(currentPlayer) ? mockClient2 : mockClient1;

        resigningClient.resignGame(id);
        playerRemovedFromGame(id, resigningClient.username, 0);

        String resignedName = resigningClient.username + ShitheadGame.RESIGNED_SUFFIX;
        assertNotNull(mockClient1.game.getPlayer(resignedName));
        assertEquals(currentPlayer, mockClient1.game.getCurrentPlayer().getName());
        assertTrue(mockClient1.game.isPlaying());
    }


    /**
     * the server does not send any game message when a player resigns, but lobby sends a game update with the player removed,
     * and this MUST arrive before any game messages that follow the resign, as those may already use the new resigned name
     */
    private void playerRemovedFromGame(int id, String name, int expectedGameMessages) {
        for (MockClient mockClient : Arrays.asList(mockClient1, mockClient2)) {
            verify(mockClient.clientMock, TIMEOUT.atLeastOnce()).addOrUpdateGame(argThat(game -> game.getId() == id && !game.hasPlayer(name)));
            if (expectedGameMessages > 0) {
                verify(mockClient.clientMock, TIMEOUT.times(expectedGameMessages)).messageForGame(eq(id), any());
            }

            List<Invocation> invocations = new ArrayList<>(mockingDetails(mockClient.clientMock).getInvocations());
            int playerRemovedIndex = -1;
            int firstGameMessageIndex = Integer.MAX_VALUE;
            for (int i = invocations.size() - 1; i >= 0; i--) {
                Invocation invocation = invocations.get(i);
                String method = invocation.getMethod().getName();
                if ("addOrUpdateGame".equals(method)) {
                    Game game = invocation.getArgument(0);
                    if (game.getId() == id && !game.hasPlayer(name)) {
                        playerRemovedIndex = i;
                    }
                }
                else if ("messageForGame".equals(method) && Integer.valueOf(id).equals(invocation.getArgument(0))) {
                    firstGameMessageIndex = i;
                }
            }
            assertTrue(playerRemovedIndex >= 0 && playerRemovedIndex < firstGameMessageIndex, "player removed game update must come before game messages " + invocations);

            // same as what MiniLobbyShithead.playerRemoved -> GameUI.renamePlayer does
            mockClient.game.renamePlayer(name, name + ShitheadGame.RESIGNED_SUFFIX);
        }
        if (expectedGameMessages > 0) {
            applyGameMessages(id, expectedGameMessages);
        }
    }

    private static GameType getGameTypeFromServer(LobbyClient mockClient, String name) {
        ArgumentCaptor<List<GameType>> gameTypeCaptor = ArgumentCaptor.forClass(List.class);
        verify(mockClient, TIMEOUT).addGameType(gameTypeCaptor.capture());
        clearInvocations(mockClient);
        List<GameType> gameTypes = gameTypeCaptor.getValue();
        System.out.println("Game Types: " + gameTypes);
        return gameTypes.stream().filter(gt -> name.equals(gt.getName())).findFirst().orElseThrow(() -> new RuntimeException("unable to find: " + name + " in " + gameTypes));
    }

    private static Game getGameFromServer(LobbyClient mockClient) {
        return getGameFromServer(mockClient, game -> true);
    }

    private static Game getGameFromServer(LobbyClient mockClient, Predicate<Game> filter) {
        verify(mockClient, TIMEOUT.atLeastOnce()).addOrUpdateGame(argThat(filter::test));
        ArgumentCaptor<Game> gameCaptor = ArgumentCaptor.forClass(Game.class);
        verify(mockClient, atLeastOnce()).addOrUpdateGame(gameCaptor.capture());
        clearInvocations(mockClient);
        List<Game> games = gameCaptor.getAllValues().stream().filter(filter).collect(Collectors.toList());
        return games.get(games.size() - 1);
    }

    private void sendGameMessage(MockClient mockClient, int id, String command) {
        mockClient.connection.sendGameMessage(id, command);
        applyNextGameMessage(id);
    }

    private void applyNextGameMessage(int id) {
        applyGameMessages(id, 1);
    }

    private void applyGameMessages(int id, int expectedCount) {
        List<Object> mutations1 = messageForGame(mockClient1.clientMock, id, expectedCount);
        List<Object> mutations2 = messageForGame(mockClient2.clientMock, id, expectedCount);

        for (int i = 0; i < expectedCount; i++) {
            mockClient1.mutateGame(mutations1.get(i));
            mockClient2.mutateGame(mutations2.get(i));
        }
    }

    private static Object messageForGame(LobbyClient mockClient, int id) {
        return messageForGame(mockClient, id, 1).get(0);
    }

    private static List<Object> messageForGame(LobbyClient mockClient, int id, int expectedCount) {
        ArgumentCaptor<Object> gameCaptor = ArgumentCaptor.forClass(Object.class);
        verify(mockClient, TIMEOUT.times(expectedCount)).messageForGame(eq(id), gameCaptor.capture());
        clearInvocations(mockClient);
        return gameCaptor.getAllValues();
    }
}
