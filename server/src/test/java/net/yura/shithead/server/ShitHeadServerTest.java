package net.yura.shithead.server;

import net.yura.lobby.server.LobbySession;
import net.yura.lobby.server.ServerGameListener;
import net.yura.cardsengine.Card;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.ShitheadGame;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.json.SerializerUtil;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.clearInvocations;
import static org.mockito.Mockito.verifyNoInteractions;

public class ShitHeadServerTest {

    @Test
    public void testActivePlayerCannotRenameAnyPlayer() {
        assertPlayerCommandRejected("rename player2 victim-Resigned", true, SecurityException.class);
        assertPlayerCommandRejected("rename player1 player1-Resigned", true, SecurityException.class);
    }

    @Test
    public void testRearrangingPlayerCannotRenameThemself() {
        assertPlayerCommandRejected("rename player1 player1-Resigned", false, SecurityException.class);
    }

    @Test
    public void testUnknownPlayerCommandIsRejectedWithoutMutation() {
        assertPlayerCommandRejected("unknown", true, IllegalArgumentException.class);
    }

    /**
     * picking up nothing would let a player skip their turn for free
     */
    @Test
    public void testPlayerCannotPickUpAnEmptyWastePile() {
        assertPlayerCommandRejected("pickup", true, IllegalStateException.class);
    }

    private void assertPlayerCommandRejected(String uiGameAction, boolean playing, Class<? extends RuntimeException> expected) {
        ShitHeadServer server = new ShitHeadServer();
        ServerGameListener listener = mock(ServerGameListener.class);
        server.addServerGameListener(listener);
        server.game = new ShitheadGame(Arrays.asList("player1", "player2"));
        server.game.deal();
        if (playing) {
            for (Player player : server.game.getPlayers()) {
                server.game.playerReady(player);
            }
            server.game.setCurrentPlayer(0);
        }
        String before = SerializerUtil.toJSON(server.game, null);
        clearInvocations(listener);

        assertThrows(expected, () -> server.objectFromPlayer("player1", uiGameAction));

        assertEquals(before, SerializerUtil.toJSON(server.game, null));
        verifyNoInteractions(listener);
    }

    @Test
    public void testPlayerResignsWithThreePlayers() {
        ShitHeadServer server = new ShitHeadServer();
        server.addServerGameListener(mock(ServerGameListener.class));

        server.game = new ShitheadGame(Arrays.asList("player1", "player2", "player3"));
        server.game.setCurrentPlayer(0);

        boolean result = server.playerResigns("player2");

        assertFalse(result);
        //assertEquals(2, server.game.getPlayers().size());
    }

    @Test
    public void testPlayerResignsWithTwoPlayers() {
        ShitHeadServer server = new ShitHeadServer();
        server.game = new ShitheadGame(Arrays.asList("player1", "player2"));
        server.game.setCurrentPlayer(0);

        ServerGameListener listener = mock(ServerGameListener.class);
        when(listener.gameFinished(any())).thenReturn(true);
        server.addServerGameListener(listener);

        boolean result1 = server.playerResigns("player1");
        assertFalse(result1);

        boolean result2 = server.playerResigns("player2");
        assertTrue(result2);
        //assertEquals(1, server.game.getPlayers().size());
    }

    @Test
    public void testCurrentPlayerIsNullBeforeGameStarts() {
        ShitHeadServer server = new ShitHeadServer();
        server.addServerGameListener(mock(ServerGameListener.class));

        server.game = new ShitheadGame(Arrays.asList("player1", "player2", "player3"));

        assertNull(server.game.getCurrentPlayer());
    }

    /**
     * the lobby calls playerTimedOut when a player has taken too long to play
     */
    @Test
    public void testPlayerWhoTimesOutIsResigned() {
        ShitHeadServer server = new ShitHeadServer();
        ServerGameListener listener = mock(ServerGameListener.class);
        server.addServerGameListener(listener);

        server.playerTimedOut("player1");

        verify(listener).resignPlayer("player1");
    }

    /**
     * the server can restart while players are still swapping cards, anyone who was ready should still be ready,
     * and the game should start once everyone else is ready too
     */
    @Test
    public void testGameCanStartAfterServerRestartWhileRearranging() {
        ShitHeadServer beforeRestart = newServer("{}");
        beforeRestart.addServerGameListener(mock(ServerGameListener.class));
        beforeRestart.startGame(new String[] {"player1", "player2"});
        beforeRestart.objectFromPlayer("player2", "ready player2");

        ShitHeadServer afterRestart = restartServer(beforeRestart);

        assertTrue(afterRestart.game.getPlayersReady().contains(afterRestart.game.getPlayer("player2")));
        assertFalse(afterRestart.game.getPlayersReady().contains(afterRestart.game.getPlayer("player1")));

        afterRestart.objectFromPlayer("player1", "ready player1");

        assertTrue(afterRestart.game.isPlaying());
        // the lobby is now waiting for the first player to play
        assertEquals(afterRestart.game.getCurrentPlayer().getName(), afterRestart.getWhosTurn());
    }

    /**
     * the lobby only times out a player if it knows it is their turn, without this the game is stuck if they never come back
     */
    @Test
    public void testLobbyIsToldWhoseTurnItIsAfterServerRestart() {
        ShitHeadServer beforeRestart = new ShitHeadServer();
        beforeRestart.game = new ShitheadGame(Arrays.asList("player1", "player2"));
        beforeRestart.game.deal();
        for (Player player : beforeRestart.game.getPlayers()) {
            beforeRestart.game.playerReady(player);
        }
        beforeRestart.game.setCurrentPlayer(1);

        ShitHeadServer afterRestart = restartServer(beforeRestart);

        assertEquals("player2", afterRestart.getWhosTurn());
    }

    /**
     * @return a new server that has loaded the game saved by the old one
     */
    private static ShitHeadServer restartServer(ShitHeadServer beforeRestart) {
        ShitHeadServer afterRestart = new ShitHeadServer();
        afterRestart.addServerGameListener(mock(ServerGameListener.class));
        afterRestart.loadGame(beforeRestart.saveGameState());
        return afterRestart;
    }

    /**
     * counts how many of each card there are, as with more than one deck the same card is in it more than once
     */
    private static Map<Card, Integer> countCards(List<Card> cards) {
        Map<Card, Integer> counts = new HashMap<>();
        for (Card card : cards) {
            counts.merge(card, 1, Integer::sum);
        }
        return counts;
    }

    @Test
    public void testStartGameUsesTheDeckFromTheOptions() {
        assertStartGameDeck("{}", 52, 0);
        assertStartGameDeck("{\"numDecks\":\"2\"}", 104, 0);
        assertStartGameDeck("{\"numDecks\":\"5\"}", 260, 0);
        assertStartGameDeck("{\"numDecks\":\"2\",\"reverse\":\"8\"}", 104, 0);
        assertStartGameDeck("{\"reverse\":\"joker\"}", 54, 2);
        assertStartGameDeck("{\"numDecks\":\"3\",\"reverse\":\"joker\"}", 162, 6);
    }

    /**
     * the new game screen sends numbers in the options, not only strings
     */
    @Test
    public void testStartGameWithTypedOptions() {
        ShitHeadServer server = assertStartGameDeck("{\"numDecks\":2,\"goLow\":\"7\",\"invisible\":\"8\",\"reverse\":\"K\"}", 104, 0);
        assertEquals(Rank.SEVEN, server.game.getGoLow());
        assertEquals(Rank.EIGHT, server.game.getInvisible());
        assertEquals(Rank.KING, server.game.getReverseRank());
    }

    @Test
    public void testOldClientIsOnlySupportedWithoutStartGameOptions() {
        String options = "{\"numDecks\":1,\"goLow\":\"7\",\"invisible\":\"8\",\"reverse\":\"K\"}";
        for (String app : Arrays.asList("AndroidShithead", "iOSShithead", "DesktopShithead")) {
            assertTrue(isSupportedClient(app, "1.0.0", null));
            assertTrue(isSupportedClient(app, "1.0.0", "blank")); // this is what 1.0.0 creates games with
            assertFalse(isSupportedClient(app, "1.0.0", options));
            assertTrue(isSupportedClient(app, "1.1.0", "blank"));
            assertTrue(isSupportedClient(app, "1.1.0", options));
        }
    }

    /**
     * 1 deck and no special rules is the only game 1.0.0 knows how to play, so it can join even if a newer client created it
     */
    @Test
    public void testOldClientCanJoinGameWithDefaultOptions() {
        // this is what 1.1.0 sends for 1 deck and all the rules set to none, see NewGameSettingsTest
        assertTrue(isSupportedClient("AndroidShithead", "1.0.0", "{}"));

        for (String options : Arrays.asList(
                "{\"numDecks\":2}",
                "{\"goLow\":\"7\"}",
                "{\"invisible\":\"8\"}",
                "{\"reverse\":\"K\"}",
                "{\"reverse\":\"joker\"}")) {
            assertFalse(isSupportedClient("AndroidShithead", "1.0.0", options), options);
        }
    }

    @Test
    public void testUnsupportedStartGameOptionsAreRejected() {
        for (String options : Arrays.asList(
                "{\"sevenGoLow\":true}",
                "{\"goLow\":\"foo\"}",
                "{\"goLow\":\"none\"}",
                "{\"goLow\":\"joker\"}",
                "{\"invisible\":\"10\"}",
                "{\"reverse\":\"foo\"}",
                "{\"numDecks\":0}",
                "{\"numDecks\":\"foo\"}",
                "{\"goLow\":\"8\",\"invisible\":\"8\"}",
                "not json")) {
            assertThrows(IllegalArgumentException.class, () -> newServer(options).startGame(new String[] {"player1", "player2"}), options);
        }
    }

    /**
     * the lobby calls isSupportedClient before creating a game, clients can not show a game with bad json in the list of games
     */
    @Test
    public void testGameWithBadJsonCanNotBeCreated() {
        assertThrows(IllegalArgumentException.class, () -> isSupportedClient("AndroidShithead", "1.0.0", "not json"));
        assertThrows(IllegalArgumentException.class, () -> isSupportedClient("AndroidShithead", "1.1.0", "not json"));
    }

    private static ShitHeadServer newServer(String options) {
        ShitHeadServer server = new ShitHeadServer();
        server.setOptions(options);
        return server;
    }

    private static boolean isSupportedClient(String appName, String appVersion, String options) {
        ShitHeadServer server = newServer(options);
        LobbySession session = new LobbySession();
        session.setClientInfo(appName + " " + appVersion, null, null);
        return server.isSupportedClient(session);
    }

    /**
     * starts a game with these options, and checks that after dealing, the cards still in the deck and with the players
     * are this many cards, with this many jokers (half red, half black) and every normal card once for each deck
     * @return the server, with the game started
     */
    private static ShitHeadServer assertStartGameDeck(String options, int totalCards, int jokers) {
        ShitHeadServer server = newServer(options);
        server.addServerGameListener(mock(ServerGameListener.class));
        server.startGame(new String[] {"player1", "player2", "player3"});

        List<Card> cards = new ArrayList<>(server.game.getDeck().getCards());
        for (Player player : server.game.getPlayers()) {
            assertEquals(9, player.getNoCards(), options);
            cards.addAll(player.getHand());
            cards.addAll(player.getUpcards());
            cards.addAll(player.getDowncards());
        }
        assertEquals(totalCards, cards.size(), options);

        Map<Card, Integer> counts = countCards(cards);
        assertEquals(jokers / 2, counts.getOrDefault(Card.RED_JOKER, 0).intValue(), options);
        assertEquals(jokers / 2, counts.getOrDefault(Card.BLACK_JOKER, 0).intValue(), options);
        int decks = (totalCards - jokers) / 52;
        for (Suit suit : Suit.FOUR_SUITS) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                assertEquals(decks, counts.getOrDefault(Card.getCardByRankSuit(rank, suit), 0).intValue(), options + " " + rank + " " + suit);
            }
        }
        return server;
    }
}
