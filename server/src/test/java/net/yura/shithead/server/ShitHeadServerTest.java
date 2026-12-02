package net.yura.shithead.server;

import net.yura.lobby.model.Game;
import net.yura.lobby.server.ServerGameListener;
import net.yura.cardsengine.Card;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.ShitheadGame;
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
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class ShitHeadServerTest {

    @Test
    public void testPlayerResignsWithThreePlayers() {
        ShitHeadServer server = new ShitHeadServer();
        server.addServerGameListener(mock(ServerGameListener.class));

        server.game = new ShitheadGame(Arrays.asList("player1", "player2", "player3"));
        server.game.setCurrentPlayer(0);

        boolean result = server.playerResigns("player2", false);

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

        boolean result1 = server.playerResigns("player1", false);
        assertFalse(result1);

        boolean result2 = server.playerResigns("player2", false);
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
     * starts a game with these options, and checks that after dealing, the cards still in the deck and with the players
     * are this many cards, with this many jokers (half red, half black) and every normal card once for each deck
     */
    private static void assertStartGameDeck(String options, int totalCards, int jokers) {
        ShitHeadServer server = new ShitHeadServer();
        server.addServerGameListener(mock(ServerGameListener.class));
        server.setGameDetails(new Game("test game", options, 3, 60));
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
    }
}
