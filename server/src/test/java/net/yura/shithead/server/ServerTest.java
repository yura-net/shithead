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
import org.mockito.verification.VerificationWithTimeout;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.clearInvocations;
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
        final Set<Integer> leftGames = new HashSet<>();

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
            leftGames.add(id);
            connection.leaveGame(id);
        }
    }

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

    private Integer gameId;

    /**
     * leave the game so it does not count towards the players game limit in other tests
     */
    @AfterEach
    public void leaveGame() {
        if (gameId == null || mockClient1.game.isFinished()) {
            return;
        }
        for (MockClient client : new MockClient[] {mockClient1, mockClient2}) {
            if (!client.leftGames.contains(gameId)) {
                client.resignGame(gameId);
            }
        }
        // wait for the game over update, so it does not get picked up by the next test
        for (MockClient client : new MockClient[] {mockClient1, mockClient2}) {
            verify(client.clientMock, TIMEOUT.atLeastOnce()).addOrUpdateGame(argThat(game -> game.getId() == gameId && game.getNumOfPlayers() == 0));
            clearInvocations(client.clientMock);
        }
        gameId = null;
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

        // ignore late updates of games that ended in previous tests
        Game game = getGameFromServer(mockClient1.clientMock, g -> g.getNumOfPlayers() > 0);
        System.out.println("Game: " + game);
        assertEquals(1, game.getNumOfPlayers());
        assertEquals(2, game.getMaxPlayers());

        // player 2 register for updates
        mockClient2.connection.getGameTypes();
        mockClient2.connection.getGames(getGameTypeFromServer(mockClient2.clientMock, TestServer.GAME_TYPE_NAME));
        getGameFromServer(mockClient2.clientMock, g -> true);

        // player 2 joins the game
        mockClient2.connection.joinGame(game.getId(), null);
        int newGameId = game.getId();
        game = getGameFromServer(mockClient2.clientMock, g -> g.getId() == newGameId); // this will actually get called twice, once for joining, once for game asking for input
        System.out.println("Game started: " + game +" " + game.getNumOfPlayers() + "/" + game.getMaxPlayers());
        assertEquals(2, game.getNumOfPlayers());
        assertEquals(2, game.getMaxPlayers());

        mockClient1.connection.openGame(game.getId());
        Object gameObj1 = messageForGame(mockClient1.clientMock, game.getId());
        mockClient1.setGame(gameObj1);

        mockClient2.connection.openGame(game.getId());
        Object gameObj2 = messageForGame(mockClient2.clientMock, game.getId());
        mockClient2.setGame(gameObj2);

        gameId = game.getId();
        return gameId;
    }

    @Test
    public void testPlayerRenameIsRejectedOverLobbyConnection() {
        int id = bothPlayersJoinGame();
        readyPlayersForGame(id);
        MockClient sender = PLAYER_1_NAME.equals(mockClient1.game.getCurrentPlayer().getName()) ? mockClient1 : mockClient2;
        MockClient opponent = sender == mockClient1 ? mockClient2 : mockClient1;
        String renamed = opponent.username + "-Resigned";
        String command = "rename " + CommandParser.encodePlayerName(opponent.username) + " " + CommandParser.encodePlayerName(renamed);
        String before = SerializerUtil.toJSON(sender.game, "spectator");

        sender.connection.sendGameMessage(id, command);
        verify(sender.clientMock, TIMEOUT).error(contains("illegal command from player " + sender.username + ": clients are not allowed to send 'rename' commands"));
        verify(mockClient1.clientMock, never()).messageForGame(eq(id), any());
        verify(mockClient2.clientMock, never()).messageForGame(eq(id), any());
        clearInvocations(sender.clientMock);

        sender.connection.closeGame(id);
        sender.connection.openGame(id);
        ShitheadGame snapshot = SerializerUtil.fromJSON((String) messageForGame(sender.clientMock, id));
        assertEquals(before, SerializerUtil.toJSON(snapshot, "spectator"));
        assertNotNull(snapshot.getPlayer(opponent.username));
        assertNull(snapshot.getPlayer(renamed));

        // finish the game so it does not count towards the players game limit in other tests
        sender.resignGame(id);
    }

    @Test
    public void test2PlayersJoinGame() {
        int id = bothPlayersJoinGame();

        readyPlayersForGame(id);

        int maxTurns = 300;
        int turns = 0;
        while (!mockClient1.game.isFinished() || !mockClient2.game.isFinished()) {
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
            assertTrue(turns++ < maxTurns);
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

            if (PLAYER_1_NAME.equals(notReadyPlayer.getName())) {
                sendGameMessage(mockClient1, id, AutoPlay.getValidGameCommand(mockClient1.game, PLAYER_1_NAME));
            }
            else if (PLAYER_2_NAME.equals(notReadyPlayer.getName())) {
                sendGameMessage(mockClient2, id, AutoPlay.getValidGameCommand(mockClient2.game, PLAYER_2_NAME));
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
            // get the rename command from both players
            Object rename1 = messageForGame(mockClient1.clientMock, gameId);
            Object rename2 = messageForGame(mockClient2.clientMock, gameId);

            assertEquals("rename " + PLAYER_1_NAME + " new+name", rename1);
            assertEquals("rename " + PLAYER_1_NAME + " new+name", rename2);
        }
        finally {
            // now reset it
            server.getLobbyController().lobby.setNick(newName, "test-normal");
        }
    }


    @Test
    public void testPlayerResignsDuringSetupPhase() {
        int id = bothPlayersJoinGame();

        assertTrue(mockClient1.game.isRearranging());

        mockClient1.resignGame(id);

        applyGameMessages(id, 2);

        String resignedName = PLAYER_1_NAME + "-Resigned";
        assertNotNull(mockClient1.game.getPlayer(resignedName));
        assertTrue(mockClient1.game.isRearranging());
        boolean resignedPlayerReady = mockClient1.game.getPlayersReady().stream()
                .anyMatch(player -> resignedName.equals(player.getName()));
        assertTrue(resignedPlayerReady);
    }

    @Test
    public void testReadyPlayerResignsWhileOtherPlayerIsRearranging() {
        int id = bothPlayersJoinGame();

        sendGameMessage(mockClient1, id, "ready " + CommandParser.encodePlayerName(PLAYER_1_NAME));
        mockClient1.resignGame(id);
        applyNextGameMessage(id); // only the rename, player was already ready

        String resignedName = PLAYER_1_NAME + "-Resigned";
        assertEquals(2, mockClient1.game.getPlayers().size());
        assertTrue(mockClient1.game.getPlayersReady().contains(mockClient1.game.getPlayer(resignedName)));
        assertTrue(mockClient1.game.isRearranging());
        assertNull(mockClient1.game.getCurrentPlayer());

        sendGameMessage(mockClient2, id, "ready " + CommandParser.encodePlayerName(PLAYER_2_NAME));
        assertTrue(mockClient1.game.isPlaying());
        assertTrue(mockClient2.game.isPlaying());
        assertEquals(mockClient1.game.getCurrentPlayer().getName(), mockClient2.game.getCurrentPlayer().getName());
    }

    @Test
    public void testLastUnreadyPlayerResignsStartsGame() {
        int id = bothPlayersJoinGame();

        sendGameMessage(mockClient2, id, "ready " + CommandParser.encodePlayerName(PLAYER_2_NAME));
        mockClient1.resignGame(id);
        applyGameMessages(id, 2); // rename and ready

        assertEquals(2, mockClient1.game.getPlayers().size());
        assertTrue(mockClient1.game.isPlaying());
        assertTrue(mockClient2.game.isPlaying());
        assertNotNull(mockClient1.game.getCurrentPlayer());
        assertEquals(mockClient1.game.getCurrentPlayer().getName(), mockClient2.game.getCurrentPlayer().getName());
    }

    @Test
    public void testPlayerResignsDuringTheirTurn() {
        int id = bothPlayersJoinGame();
        readyPlayersForGame(id);

        String currentPlayer = mockClient1.game.getCurrentPlayer().getName();
        MockClient resigningClient = PLAYER_1_NAME.equals(currentPlayer) ? mockClient1 : mockClient2;

        resigningClient.resignGame(id);
        applyNextGameMessage(id);

        String resignedName = currentPlayer + "-Resigned";
        assertNotNull(mockClient1.game.getPlayer(resignedName));
        assertEquals(resignedName, mockClient1.game.getCurrentPlayer().getName());
        assertTrue(mockClient1.game.isPlaying());
    }

    @Test
    public void testPlayerResignsDuringOtherPlayersTurn() {
        int id = bothPlayersJoinGame();
        readyPlayersForGame(id);

        String currentPlayer = mockClient1.game.getCurrentPlayer().getName();
        MockClient resigningClient = PLAYER_1_NAME.equals(currentPlayer) ? mockClient2 : mockClient1;

        resigningClient.resignGame(id);
        applyNextGameMessage(id);

        String resignedName = resigningClient.username + "-Resigned";
        assertNotNull(mockClient1.game.getPlayer(resignedName));
        assertEquals(currentPlayer, mockClient1.game.getCurrentPlayer().getName());
        assertTrue(mockClient1.game.isPlaying());
    }


    private static GameType getGameTypeFromServer(LobbyClient mockClient, String name) {
        ArgumentCaptor<List<GameType>> gameTypeCaptor = ArgumentCaptor.forClass(List.class);
        verify(mockClient, TIMEOUT).addGameType(gameTypeCaptor.capture());
        clearInvocations(mockClient);
        List<GameType> gameTypes = gameTypeCaptor.getValue();
        System.out.println("Game Types: " + gameTypes);
        return gameTypes.stream().filter(gt -> name.equals(gt.getName())).findFirst().orElseThrow(() -> new RuntimeException("unable to find: " + name + " in " + gameTypes));
    }

    private static Game getGameFromServer(LobbyClient mockClient, Predicate<Game> filter) {
        verify(mockClient, TIMEOUT.atLeastOnce()).addOrUpdateGame(argThat(filter::test));
        ArgumentCaptor<Game> gameCaptor = ArgumentCaptor.forClass(Game.class);
        verify(mockClient, atLeastOnce()).addOrUpdateGame(gameCaptor.capture());
        clearInvocations(mockClient);
        return gameCaptor.getAllValues().stream().filter(filter).reduce((first, second) -> second).get();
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
