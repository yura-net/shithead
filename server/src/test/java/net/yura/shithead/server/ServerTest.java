package net.yura.shithead.server;

import net.yura.cardsengine.Rank;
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
import java.util.Arrays;
import java.util.Collection;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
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

    private static MockClient mockClient1;
    private static MockClient mockClient2;
    private static MockClient moderator;

    @BeforeAll
    public static void setupServer() throws Exception {

        server = TestServer.startTestServer(0);

        mockClient1 = new MockClient(PLAYER_1_NAME, Player.PLAYER_NORMAL);
        mockClient2 = new MockClient(PLAYER_2_NAME, Player.PLAYER_GUEST);
        moderator = new MockClient("test-mod", Player.PLAYER_MODERATOR);
    }

    @AfterAll
    public static void stopServer() {
        mockClient1.close();
        mockClient1 = null;
        mockClient2.close();
        mockClient2 = null;
        moderator.close();
        moderator = null;

        server.shutdown();
        server = null;
    }

    private int gameId;

    @AfterEach
    public void deleteGame() {
        // delete the game so games do not pile up between tests and hit the lobby max games per player limit
        // a moderator deletes it as players leaving at the same time can corrupt messages, as MemoryDatabase shares one Game object between threads
        moderator.connection.delGame(gameId);
        verify(mockClient1.clientMock, TIMEOUT).removeGame(gameId);
        verify(mockClient2.clientMock, TIMEOUT).removeGame(gameId);
        clearInvocations(mockClient1.clientMock, mockClient2.clientMock);
    }

    public int bothPlayersJoinGame() {
        return playersJoinGame(null, Arrays.asList(mockClient1, mockClient2));
    }

    private int playersJoinGame(String options, List<MockClient> clients) {
        MockClient creator = clients.get(0);

        // player 1 register for updates
        creator.connection.getGameTypes();
        GameType shithead = getGameTypeFromServer(creator.clientMock, TestServer.GAME_TYPE_NAME);
        creator.connection.getGames(shithead);

        // player 1 create new game
        Game newGame = new Game("test game", options, clients.size(), 100);
        newGame.setType(shithead);
        creator.connection.createNewGame(newGame);

        Game game = getGameFromServer(creator.clientMock);
        System.out.println("Game: " + game);
        assertEquals(1, game.getNumOfPlayers());
        assertEquals(clients.size(), game.getMaxPlayers());
        gameId = game.getId();

        // the creator (client 0) is already in the game, so only the other clients need to join
        for (int i = 1; i < clients.size(); i++) {
            LobbyClient clientMock = clients.get(i).clientMock;

            // register for updates
            clients.get(i).connection.getGameTypes();
            clients.get(i).connection.getGames(getGameTypeFromServer(clientMock, TestServer.GAME_TYPE_NAME));
            getGameFromServer(clientMock);

            // join the game
            clients.get(i).connection.joinGame(gameId, null);
            game = getGameFromServer(clientMock); // this will actually get called twice, once for joining, once for game asking for input
            System.out.println("Game joined: " + game +" " + game.getNumOfPlayers() + "/" + game.getMaxPlayers());
            assertEquals(i + 1, game.getNumOfPlayers());
            assertEquals(clients.size(), game.getMaxPlayers());
        }

        for (MockClient client : clients) {
            client.connection.openGame(gameId);
            client.setGame(messageForGame(client.clientMock, gameId));
        }
        return gameId;
    }

    /**
     * each client keeps its own copy of the game, and only updates it with the moves the server sends,
     * so after playing for a while every client should still have the same game as the server
     */
    @Test
    public void test3PlayersPlayGameWithDefaultRules() {
        // the reverse rule only makes a difference with more than 2 players
        List<MockClient> clients = Arrays.asList(mockClient1, mockClient2, moderator);
        int id = playersJoinGame("{\"numDecks\":1,\"goLow\":\"7\",\"invisible\":\"8\",\"reverse\":\"K\"}", clients);
        assertEquals(Rank.SEVEN, mockClient1.game.getGoLow());
        assertEquals(Rank.EIGHT, mockClient1.game.getInvisible());
        assertEquals(Rank.KING, mockClient1.game.getReverseRank());

        for (MockClient client : clients) {
            sendGameMessage(client, id, "ready " + CommandParser.encodePlayerName(client.username), clients);
        }

        // enough turns to use up the deck, but not enough to finish the game
        for (int turn = 0; turn < 40; turn++) {
            String whosTurn = mockClient1.game.getCurrentPlayer().getName();
            MockClient client = clients.stream().filter(c -> c.username.equals(whosTurn)).findFirst().get();
            sendGameMessage(client, id, AutoPlay.getValidGameCommand(client.game), clients);
        }

        for (MockClient client : clients) {
            String clientGame = SerializerUtil.toJSON(client.game, client.username);
            // opening the game again gets a new copy from the server
            client.connection.closeGame(id);
            client.connection.openGame(id);
            client.setGame(messageForGame(client.clientMock, id));
            assertEquals(SerializerUtil.toJSON(client.game, client.username), clientGame);
        }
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
        applyNextGameMessage(id); // only the rename, as the player is already ready

        sendGameMessage(mockClient2, id, "ready " + CommandParser.encodePlayerName(PLAYER_2_NAME));
        assertTrue(mockClient1.game.isPlaying());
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

    private static Game getGameFromServer(LobbyClient mockClient) {
        ArgumentCaptor<Game> gameCaptor = ArgumentCaptor.forClass(Game.class);
        verify(mockClient, TIMEOUT.atLeastOnce()).addOrUpdateGame(gameCaptor.capture());
        clearInvocations(mockClient);
        return gameCaptor.getValue();
    }

    private void sendGameMessage(MockClient mockClient, int id, String command) {
        sendGameMessage(mockClient, id, command, Arrays.asList(mockClient1, mockClient2));
    }

    /**
     * @param clientsToUpdate all the clients in the game, they each apply the move the server sends back to their own copy of the game
     */
    private static void sendGameMessage(MockClient sender, int id, String command, Collection<MockClient> clientsToUpdate) {
        sender.connection.sendGameMessage(id, command);
        for (MockClient client : clientsToUpdate) {
            client.mutateGame(messageForGame(client.clientMock, id));
        }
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
