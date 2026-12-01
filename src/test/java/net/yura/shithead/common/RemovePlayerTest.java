package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RemovePlayerTest {

    @Test
    void removingReadyPlayerStillWaitsForUnreadyPlayers() {
        ShitheadGame game = new ShitheadGame(3);
        Player departing = game.getPlayers().get(0);
        Player ready = game.getPlayers().get(1);
        Player unready = game.getPlayers().get(2);
        game.playerReady(departing);
        game.playerReady(ready);

        game.removePlayer(departing.getName());

        assertFalse(game.getPlayersReady().contains(departing));
        assertTrue(game.isRearranging());
        assertFalse(game.isPlaying());
        assertNull(game.getCurrentPlayer());
        game.playerReady(unready);
        assertTrue(game.isPlaying());
        assertSame(ready, game.getCurrentPlayer());
    }

    @Test
    void removingLastUnreadyPlayerChoosesLowestStartingUpcard() {
        ShitheadGame game = new ShitheadGame(3);
        Player departing = game.getPlayers().get(0);
        Player first = game.getPlayers().get(1);
        Player lowest = game.getPlayers().get(2);
        first.getUpcards().add(Card.getCardByRankSuit(Rank.KING, Suit.HEARTS));
        lowest.getUpcards().add(Card.getCardByRankSuit(Rank.THREE, Suit.SPADES));
        game.playerReady(first);
        game.playerReady(lowest);

        game.removePlayer(departing.getName());

        assertTrue(game.isPlaying());
        assertSame(lowest, game.getCurrentPlayer());
    }

    @Test
    void removingEarlierPlayerPreservesActiveTurn() {
        ShitheadGame game = new ShitheadGame(3);
        Player departing = game.getPlayers().get(0);
        Player current = game.getPlayers().get(2);
        for (Player player : game.getPlayers()) {
            game.playerReady(player);
        }
        game.setCurrentPlayer(2);

        game.removePlayer(departing.getName());

        assertTrue(game.isPlaying());
        assertSame(current, game.getCurrentPlayer());
        assertFalse(game.getPlayersReady().contains(departing));
    }

    @Test
    void removingCurrentLastPlayerWrapsToNextPlayer() {
        ShitheadGame game = new ShitheadGame(3);
        Player next = game.getPlayers().get(0);
        Player departing = game.getPlayers().get(2);
        for (Player player : game.getPlayers()) {
            game.playerReady(player);
        }
        game.setCurrentPlayer(2);

        game.removePlayer(departing.getName());

        assertTrue(game.isPlaying());
        assertSame(next, game.getCurrentPlayer());
    }
}
