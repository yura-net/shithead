package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import net.yura.shithead.common.json.SerializerUtil;
import java.util.ArrayList;
import java.util.Collections;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DeckPlayValidationTest {

    @Test
    void mismatchedDeckCardLeavesFullGameStateUnchanged() {
        ShitheadGame game = new ShitheadGame(2);
        game.deal();
        for (Player player : game.getPlayers()) {
            game.playerReady(player);
        }
        Card actual = Card.getCardByRankSuit(Rank.SEVEN, Suit.SPADES);
        Card requested = Card.getCardByRankSuit(Rank.EIGHT, Suit.HEARTS);
        game.getDeck().getCards().set(game.getDeck().getCards().size() - 1, actual);
        game.setWastePile(new ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.SIX, Suit.CLUBS))));
        String before = SerializerUtil.toJSON(game, null);

        assertThrows(IllegalArgumentException.class, () -> game.playCardFromDeck(requested));

        assertEquals(before, SerializerUtil.toJSON(game, null));
    }

    @Test
    void hiddenDeckPlaceholderAcceptsRevealedCard() {
        ShitheadGame game = new ShitheadGame(2);
        game.getDeck().getCards().clear();
        game.getDeck().getCards().add(null);
        for (Player player : game.getPlayers()) {
            game.playerReady(player);
        }
        Player next = game.getPlayers().get(1);
        Card revealed = Card.getCardByRankSuit(Rank.EIGHT, Suit.HEARTS);

        game.playCardFromDeck(revealed);

        assertTrue(game.getDeck().getCards().isEmpty());
        assertEquals(Collections.singletonList(revealed), game.getWastePile());
        assertSame(next, game.getCurrentPlayer());
    }

    @Test
    void emptyDeckStillRejectsWithoutChangingState() {
        ShitheadGame game = new ShitheadGame(2);
        game.getDeck().getCards().clear();
        for (Player player : game.getPlayers()) {
            game.playerReady(player);
        }
        String before = SerializerUtil.toJSON(game, null);

        assertThrows(IllegalStateException.class,
                () -> game.playCardFromDeck(Card.getCardByRankSuit(Rank.EIGHT, Suit.HEARTS)));

        assertEquals(before, SerializerUtil.toJSON(game, null));
    }
}
