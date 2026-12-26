package net.yura.shithead.uicomponents;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import net.yura.shithead.common.ShitheadGame;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class UICardTest {

    private static ShitheadGame newGame(Rank goLowRank, Rank invisibleRank, String reverse) {
        ShitheadGame game = new ShitheadGame(2, ShitheadGame.newDeck(1, reverse));
        game.setGoLowRank(goLowRank);
        game.setInvisibleRank(invisibleRank);
        game.setReverseRank(reverse == null ? null : Rank.THIRTEEN_RANKS[Integer.parseInt(reverse) - 1]);
        return game;
    }

    private static String label(Rank rank, ShitheadGame game) {
        return UICard.getLabel(Card.getCardByRankSuit(rank, Suit.SPADES), game);
    }

    @Test
    void testReverseRankIsLabelled() {
        ShitheadGame game = newGame(null, null, "8");
        assertEquals("Reverse", label(Rank.EIGHT, game));
        assertNull(label(Rank.THREE, game));
    }

    @Test
    void testJokerIsLabelledReverse() {
        ShitheadGame game = new ShitheadGame(2, ShitheadGame.newDeck(1, ShitheadGame.REVERSE_JOKER));
        assertEquals("Reverse", UICard.getLabel(Card.BLACK_JOKER, game));
        assertEquals("Reverse", UICard.getLabel(Card.RED_JOKER, game));
    }

    @Test
    void testNoNormalCardIsLabelledReverseWithoutAReverseRank() {
        ShitheadGame game = newGame(null, null, null);
        for (Rank rank : Rank.THIRTEEN_RANKS) {
            if (rank != Rank.TWO && rank != Rank.TEN) {
                assertNull(label(rank, game), rank.toString());
            }
        }
    }

    @Test
    void testReverseTrumpsInvisibleForTheSameRank() {
        ShitheadGame game = newGame(null, Rank.EIGHT, "8");
        assertEquals("Reverse", label(Rank.EIGHT, game));
    }

    @Test
    void testInvisibleTrumpsGoLowForTheSameRank() {
        assertEquals("Invisible", label(Rank.EIGHT, newGame(Rank.EIGHT, Rank.EIGHT, null)));
        assertEquals("Go Low", label(Rank.EIGHT, newGame(Rank.EIGHT, null, null)));
    }

    @Test
    void testOtherRuleLabels() {
        ShitheadGame game = newGame(Rank.SEVEN, Rank.THREE, "8");
        assertEquals("Burn", label(Rank.TEN, game));
        assertEquals("Reset", label(Rank.TWO, game));
        assertEquals("Go Low", label(Rank.SEVEN, game));
        assertEquals("Invisible", label(Rank.THREE, game));
        assertEquals("Reverse", label(Rank.EIGHT, game));
        assertNull(label(Rank.SEVEN, newGame(null, null, null)));
    }
}
