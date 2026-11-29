package net.yura.cardsengine;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import static org.junit.jupiter.api.Assertions.*;

class CardTest {

    private static final Card ACE_OF_SPADES = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);

    @Test
    void testJokerHasNoRankOrSuit() {
        assertNull(Card.JOKER.getRank());
        assertNull(Card.JOKER.getSuit());
        assertTrue(Card.JOKER.isJoker());
        assertFalse(ACE_OF_SPADES.isJoker());
    }

    @Test
    void testJokerEquals() {
        assertEquals(Card.JOKER, Card.JOKER);
        assertNotEquals(Card.JOKER, ACE_OF_SPADES);
        assertNotEquals(ACE_OF_SPADES, Card.JOKER);
        assertEquals(Card.JOKER.hashCode(), Card.JOKER.hashCode());
    }

    @Test
    void testListOperationsWithJoker() {
        List<Card> cards = new ArrayList<>(Arrays.asList(Card.JOKER, ACE_OF_SPADES, Card.JOKER));
        assertTrue(cards.contains(ACE_OF_SPADES));
        assertEquals(0, cards.indexOf(Card.JOKER));
        assertTrue(cards.remove(ACE_OF_SPADES));
        assertTrue(cards.remove(Card.JOKER));
        assertEquals(Arrays.asList(Card.JOKER), cards);
    }

    @Test
    void testToStringAndValueOf() {
        assertEquals("JK", Card.JOKER.toString());
        assertEquals("Joker", Card.JOKER.toDisplayString());
        assertSame(Card.JOKER, Card.valueOf("JK"));
        assertEquals("AS", ACE_OF_SPADES.toString());
        assertEquals("Ace of Spades", ACE_OF_SPADES.toDisplayString());
        assertSame(ACE_OF_SPADES, Card.valueOf("AS"));
        assertEquals("XH", Card.getCardByRankSuit(Rank.TEN, Suit.HEARTS).toString());
        assertThrows(IllegalArgumentException.class, () -> Card.valueOf("ZZ"));
    }

    @Test
    void testGetCardByRankSuit() {
        assertSame(Card.JOKER, Card.getCardByRankSuit(null, null));
        assertSame(ACE_OF_SPADES, Card.getCardByRankSuit(Rank.ACE, Suit.SPADES));
        assertThrows(IllegalArgumentException.class, () -> Card.getCardByRankSuit(Rank.ACE, null));
    }

    @Test
    void testDeckWithoutJokers() {
        Deck deck = new Deck(2);
        assertEquals(104, deck.getCards().size());
        assertFalse(deck.getCards().contains(Card.JOKER));
    }

    @Test
    void testDeckWithJokers() throws CardDeckEmptyException {
        Deck deck = new Deck(2, 2);
        assertEquals(108, deck.getCards().size());
        assertEquals(4, deck.getCards().stream().filter(Card::isJoker).count());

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
        Hand hand = new Hand(new Deck(1, new Suit[0], new Rank[0], 1));
        assertFalse(hand.visibleContains(null));
        hand.addVisibleCard(ACE_OF_SPADES);
        assertSame(Card.JOKER, hand.dealVisibleCard());
        assertTrue(hand.visibleContains(null));
        assertTrue(hand.visibleContains(Rank.ACE));
        assertFalse(hand.hiddenContains(null));
        assertEquals("visible:[AS, JK]", hand.toString());
        assertSame(Card.JOKER, hand.removeTopVisibleCard());
        assertFalse(hand.visibleContains(null));
    }
}
