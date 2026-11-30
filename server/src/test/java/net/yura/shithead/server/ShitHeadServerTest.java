package net.yura.shithead.server;

import net.yura.lobby.server.ServerGameListener;
import net.yura.cardsengine.Card;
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
        // the options a game was made with, and the number of decks and reverse option they should give
        String[][] games = {{"{}", "1", null}, {"{\"numDecks\":\"2\"}", "2", null}, {"{\"numDecks\":\"2\",\"reverse\":\"8\"}", "2", "8"},
                {"{\"reverse\":\"joker\"}", "1", "joker"}, {"{\"numDecks\":\"3\",\"reverse\":\"joker\"}", "3", "joker"}};
        for (String[] game : games) {
            ShitHeadServer server = new ShitHeadServer();
            server.addServerGameListener(mock(ServerGameListener.class));
            server.setOptions(game[0]);
            server.startGame(new String[] {"player1", "player2", "player3"});

            // after dealing every card is either still in the deck or with a player
            List<Card> cards = new ArrayList<>(server.game.getDeck().getCards());
            for (Player player : server.game.getPlayers()) {
                assertEquals(9, player.getNoCards(), game[0]);
                cards.addAll(player.getHand());
                cards.addAll(player.getUpcards());
                cards.addAll(player.getDowncards());
            }
            Map<Card, Integer> expected = countCards(ShitheadGame.newDeck(Integer.parseInt(game[1]), game[2]).getCards());
            assertEquals(expected, countCards(cards), game[0]);
        }
    }
}
