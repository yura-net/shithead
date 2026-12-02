package net.yura.shithead.uicomponents;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Deck;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import net.yura.shithead.common.ShitheadGame;
import org.junit.jupiter.api.Test;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UICardTest {

    private static ShitheadGame newGame(boolean sevenGoLow, Rank invisibleRank, String reverse) {
        ShitheadGame game = new ShitheadGame(2, ShitheadGame.newDeck(1, reverse));
        game.setSevenGoLow(sevenGoLow);
        game.setInvisibleRank(invisibleRank);
        game.setReverseRank(reverse == null ? null : Rank.THIRTEEN_RANKS[Integer.parseInt(reverse) - 1]);
        return game;
    }

    private static List<String> labels(Rank rank, ShitheadGame game) {
        return UICard.getLabels(Card.getCardByRankSuit(rank, Suit.SPADES), game);
    }

    @Test
    void testReverseRankIsLabelled() {
        ShitheadGame game = newGame(false, null, "8");
        assertEquals(Collections.singletonList("Reverse"), labels(Rank.EIGHT, game));
        assertEquals(Collections.emptyList(), labels(Rank.THREE, game));
    }

    @Test
    void testJokerIsLabelledReverse() {
        ShitheadGame game = new ShitheadGame(2, ShitheadGame.newDeck(1, ShitheadGame.REVERSE_JOKER));
        assertEquals(Collections.singletonList("Reverse"), UICard.getLabels(Card.BLACK_JOKER, game));
        assertEquals(Collections.singletonList("Reverse"), UICard.getLabels(Card.RED_JOKER, game));
    }

    @Test
    void testNoNormalCardIsLabelledReverseWithoutAReverseRank() {
        ShitheadGame game = newGame(false, null, null);
        for (Rank rank : Rank.THIRTEEN_RANKS) {
            if (rank != Rank.TWO && rank != Rank.TEN) {
                assertEquals(Collections.emptyList(), labels(rank, game), rank.toString());
            }
        }
    }

    @Test
    void testSameRankInvisibleAndReverseGetsBothLabels() {
        ShitheadGame game = newGame(false, Rank.EIGHT, "8");
        assertEquals(Arrays.asList("Invisible", "Reverse"), labels(Rank.EIGHT, game));
    }

    @Test
    void testOtherRuleLabels() {
        ShitheadGame game = newGame(true, Rank.THREE, "8");
        assertEquals(Collections.singletonList("Burn"), labels(Rank.TEN, game));
        assertEquals(Collections.singletonList("Reset"), labels(Rank.TWO, game));
        assertEquals(Collections.singletonList("Go Low"), labels(Rank.SEVEN, game));
        assertEquals(Collections.singletonList("Invisible"), labels(Rank.THREE, game));
        assertEquals(Collections.singletonList("Reverse"), labels(Rank.EIGHT, game));
        assertEquals(Collections.emptyList(), labels(Rank.SEVEN, newGame(false, null, null)));
    }

    @Test
    void testNoGameOnlyShowsTheAlwaysOnRules() {
        assertEquals(Collections.singletonList("Burn"), labels(Rank.TEN, null));
        assertEquals(Collections.emptyList(), labels(Rank.EIGHT, null));
        assertEquals(Collections.emptyList(), UICard.getLabels(Card.RED_JOKER, null));
    }
}
