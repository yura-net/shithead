package net.yura.shithead.cardsengine;

import net.yura.cardsengine.CardDeckEmptyException;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CardTest {

    private static final Card ACE_OF_SPADES = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);

    @Test
    void testJokersHaveNoRankOrSuit() {
        for (Card joker : Card.JOKERS) {
            assertNull(joker.getRank());
            assertNull(joker.getSuit());
            assertTrue(joker.isJoker());
        }
        assertFalse(ACE_OF_SPADES.isJoker());
    }

    @Test
    void testIsRed() {
        assertTrue(Card.RED_JOKER.isRed());
        assertFalse(Card.BLACK_JOKER.isRed());
        assertTrue(Card.getCardByRankSuit(Rank.ACE, Suit.HEARTS).isRed());
        assertFalse(ACE_OF_SPADES.isRed());
    }

    @Test
    void testJokerEquals() {
        assertEquals(Card.RED_JOKER, Card.RED_JOKER);
        assertEquals(Card.BLACK_JOKER, Card.BLACK_JOKER);
        assertNotEquals(Card.RED_JOKER, Card.BLACK_JOKER);
        assertNotEquals(Card.BLACK_JOKER, Card.RED_JOKER);
        assertNotEquals(Card.RED_JOKER, ACE_OF_SPADES);
        assertNotEquals(ACE_OF_SPADES, Card.BLACK_JOKER);
        assertNotEquals(Card.RED_JOKER.hashCode(), Card.BLACK_JOKER.hashCode());
    }

    @Test
    void testListOperationsWithJokers() {
        List<Card> cards = new ArrayList<>(Arrays.asList(Card.BLACK_JOKER, ACE_OF_SPADES, Card.RED_JOKER));
        assertTrue(cards.contains(ACE_OF_SPADES));
        assertEquals(0, cards.indexOf(Card.BLACK_JOKER));
        assertEquals(2, cards.indexOf(Card.RED_JOKER));
        assertTrue(cards.remove(ACE_OF_SPADES));
        assertTrue(cards.remove(Card.RED_JOKER));
        assertFalse(cards.remove(Card.RED_JOKER));
        assertEquals(Arrays.asList(Card.BLACK_JOKER), cards);
    }

    @Test
    void testToStringAndValueOf() {
        assertEquals("RJ", Card.RED_JOKER.toString());
        assertEquals("BJ", Card.BLACK_JOKER.toString());
        assertEquals("Red Joker", Card.RED_JOKER.toDisplayString());
        assertEquals("Black Joker", Card.BLACK_JOKER.toDisplayString());
        assertSame(Card.RED_JOKER, Card.valueOf("RJ"));
        assertSame(Card.BLACK_JOKER, Card.valueOf("BJ"));
        assertEquals("AS", ACE_OF_SPADES.toString());
        assertEquals("Ace of Spades", ACE_OF_SPADES.toDisplayString());
        assertSame(ACE_OF_SPADES, Card.valueOf("AS"));
        assertEquals("XH", Card.getCardByRankSuit(Rank.TEN, Suit.HEARTS).toString());
        assertThrows(IllegalArgumentException.class, () -> Card.valueOf("ZZ"));
    }

    @Test
    void testGetCardByRankSuit() {
        assertSame(ACE_OF_SPADES, Card.getCardByRankSuit(Rank.ACE, Suit.SPADES));
        assertThrows(IllegalArgumentException.class, () -> Card.getCardByRankSuit(Rank.ACE, null));
        assertThrows(IllegalArgumentException.class, () -> Card.getCardByRankSuit(null, null));
    }

    @Test
    void testDeckWithoutJokers() {
        Deck deck = new Deck(2);
        assertEquals(104, deck.getCards().size());
        assertTrue(deck.getCards().stream().noneMatch(Card::isJoker));
    }

    @Test
    void testDeckWithJokers() throws CardDeckEmptyException {
        Deck deck = new Deck(2, 2);
        assertEquals(108, deck.getCards().size());
        assertEquals(2, deck.getCards().stream().filter(Card.RED_JOKER::equals).count());
        assertEquals(2, deck.getCards().stream().filter(Card.BLACK_JOKER::equals).count());

        deck.shuffle();
        int jokers = 0;
        for (int i = 0; i < 108; i++) {
            if (deck.dealCard().isJoker()) {
                jokers++;
            }
        }
        assertEquals(4, jokers);
        assertThrows(CardDeckEmptyException.class, deck::dealCard);
    }

    @Test
    void testHandContainsJoker() throws CardDeckEmptyException {
        Hand hand = new Hand(new Deck(1, new Suit[0], new Rank[0], 2));
        assertFalse(hand.visibleContains(null));
        hand.addVisibleCard(ACE_OF_SPADES);
        assertSame(Card.RED_JOKER, hand.dealVisibleCard());
        assertTrue(hand.visibleContains(null));
        assertTrue(hand.visibleContains(Rank.ACE));
        assertSame(Card.BLACK_JOKER, hand.dealHiddenCard());
        assertTrue(hand.hiddenContains(null));
        assertEquals("visible:[AS, RJ] hidden:[BJ]", hand.toString());
        assertSame(Card.RED_JOKER, hand.removeTopVisibleCard());
        assertFalse(hand.visibleContains(null));
    }
}
