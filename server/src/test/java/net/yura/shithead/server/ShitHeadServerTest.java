package net.yura.shithead.server;

import net.yura.lobby.server.ServerGameListener;
import net.yura.cardsengine.Card;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import net.yura.shithead.common.AutoPlay;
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

    private void assertPlayerCommandRejected(String command, boolean playing, Class<? extends RuntimeException> expected) {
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

        assertThrows(expected, () -> server.objectFromPlayer("player1", command));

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
        assertStartGameDeck("{\"numDecks\":\"2\",\"reverse\":\"8\"}", 104, 0);
        assertStartGameDeck("{\"reverse\":\"joker\"}", 54, 2);
        assertStartGameDeck("{\"numDecks\":\"3\",\"reverse\":\"joker\"}", 162, 6);
    }

    /**
     * the new game screen sends numbers and booleans in the options, not only strings
     */
    @Test
    public void testStartGameWithTypedOptions() {
        ShitHeadServer server = assertStartGameDeck("{\"numDecks\":2,\"sevenGoLow\":true,\"invisibleRank\":\"8\",\"reverse\":\"K\"}", 104, 0);
        assertTrue(server.game.isSevenGoLow());
        assertEquals(Rank.EIGHT, server.game.getInvisibleRank());
        assertEquals(Rank.KING, server.game.getReverseRank());
    }

    /**
     * starts a game with these options, and checks that after dealing, the cards still in the deck and with the players
     * are this many cards, with this many jokers (half red, half black) and every normal card once for each deck
     * @return the server, with the game started
     */
    private static ShitHeadServer assertStartGameDeck(String options, int totalCards, int jokers) {
        ShitHeadServer server = new ShitHeadServer();
        server.addServerGameListener(mock(ServerGameListener.class));
        server.setOptions(options);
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

    @Test
    public void testPlayerTimedOutIsResigned() {
        ShitHeadServer server = new ShitHeadServer();
        ServerGameListener listener = mock(ServerGameListener.class);
        server.addServerGameListener(listener);

        server.playerTimedOut("player1");

        verify(listener).resignPlayer("player1");
    }

    @Test
    public void testSaveAndLoadWhileRearranging() {
        ShitHeadServer server = startDefaultGame();
        server.objectFromPlayer("player2", "ready player2");

        ShitHeadServer loaded = saveAndLoad(server);

        assertTrue(loaded.game.isRearranging());
        assertEquals(1, loaded.game.getPlayersReady().size());
        loaded.objectFromPlayer("player1", "ready player1");
        loaded.objectFromPlayer("player3", "ready player3");
        assertTrue(loaded.game.isPlaying());
    }

    /**
     * after loading the same moves should give the same game, so all the rules and the direction of play need to be saved
     */
    @Test
    public void testSaveAndLoadWhilePlaying() {
        ShitHeadServer server = startDefaultGame();
        for (Player player : server.game.getPlayers()) {
            server.objectFromPlayer(player.getName(), "ready " + player.getName());
        }
        server.game.setReversed(true);

        ShitHeadServer loaded = saveAndLoad(server);

        for (int turn = 0; turn < 20; turn++) {
            String username = server.game.getCurrentPlayer().getName();
            String command = AutoPlay.getValidGameCommand(server.game);
            server.objectFromPlayer(username, command);
            loaded.objectFromPlayer(username, command);
            assertEquals(SerializerUtil.toJSON(server.game, null), SerializerUtil.toJSON(loaded.game, null));
        }
    }

    private static ShitHeadServer startDefaultGame() {
        ShitHeadServer server = new ShitHeadServer();
        server.addServerGameListener(mock(ServerGameListener.class));
        server.setOptions("{\"numDecks\":1,\"sevenGoLow\":true,\"invisibleRank\":\"8\",\"reverse\":\"K\"}");
        server.startGame(new String[] {"player1", "player2", "player3"});
        return server;
    }

    private static ShitHeadServer saveAndLoad(ShitHeadServer server) {
        ShitHeadServer loaded = new ShitHeadServer();
        loaded.addServerGameListener(mock(ServerGameListener.class));
        loaded.loadGame(server.saveGameState());
        assertEquals(SerializerUtil.toJSON(server.game, null), SerializerUtil.toJSON(loaded.game, null));
        return loaded;
    }
}
