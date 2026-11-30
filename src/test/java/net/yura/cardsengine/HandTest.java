package net.yura.cardsengine;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Random;
import java.util.Set;
import static org.junit.Assert.*;

public class HandTest {

    private static final Card ACE_OF_SPADES = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
    private static final Card KING_OF_HEARTS = Card.getCardByRankSuit(Rank.KING, Suit.HEARTS);

    @Test
    public void testNewHandIsEmpty() {
        Deck deck = new Deck(1);
        Hand hand = new Hand(deck);
        assertSame(deck, hand.getDeck());
        assertEquals(0, hand.getVisibleCards().length);
        assertEquals(0, hand.getHiddenCards().length);
        assertEquals("visible:[]", hand.toString());
    }

    @Test
    public void testDealFromDeck() throws CardDeckEmptyException {
        Deck deck = new Deck(1, new Suit[] {Suit.SPADES}, new Rank[] {Rank.ACE}, 2);
        Hand hand = new Hand(deck);

        assertSame(Card.RED_JOKER, hand.dealVisibleCard());
        assertSame(Card.BLACK_JOKER, hand.dealHiddenCard());
        assertSame(ACE_OF_SPADES, hand.dealVisibleCard());
        assertTrue(deck.getCards().isEmpty());

        assertArrayEquals(new Card[] {Card.RED_JOKER, ACE_OF_SPADES}, hand.getVisibleCards());
        assertArrayEquals(new Card[] {Card.BLACK_JOKER}, hand.getHiddenCards());

        assertThrows(CardDeckEmptyException.class, hand::dealVisibleCard);
        assertThrows(CardDeckEmptyException.class, hand::dealHiddenCard);
        // a failed deal does not change the hand
        assertEquals(2, hand.getVisibleCards().length);
        assertEquals(1, hand.getHiddenCards().length);
    }

    @Test
    public void testAddCards() {
        Hand hand = new Hand(new Deck(new ArrayList<Card>()));
        assertSame(ACE_OF_SPADES, hand.addVisibleCard(ACE_OF_SPADES));
        assertSame(Card.RED_JOKER, hand.addVisibleCard(Card.RED_JOKER));
        assertSame(KING_OF_HEARTS, hand.addHiddenCard(KING_OF_HEARTS));
        // same card can be added more than once (multiple decks)
        assertSame(ACE_OF_SPADES, hand.addVisibleCard(ACE_OF_SPADES));

        assertArrayEquals(new Card[] {ACE_OF_SPADES, Card.RED_JOKER, ACE_OF_SPADES}, hand.getVisibleCards());
        assertArrayEquals(new Card[] {KING_OF_HEARTS}, hand.getHiddenCards());
        assertEquals("visible:[AS, RJ, AS] hidden:[KH]", hand.toString());
    }

    @Test
    public void testGetCardsReturnsCopy() {
        Hand hand = new Hand(new Deck(new ArrayList<Card>()));
        hand.addVisibleCard(ACE_OF_SPADES);
        hand.addHiddenCard(KING_OF_HEARTS);

        hand.getVisibleCards()[0] = Card.RED_JOKER;
        hand.getHiddenCards()[0] = Card.RED_JOKER;

        assertArrayEquals(new Card[] {ACE_OF_SPADES}, hand.getVisibleCards());
        assertArrayEquals(new Card[] {KING_OF_HEARTS}, hand.getHiddenCards());
    }

    @Test
    public void testRemoveTopCards() {
        Hand hand = new Hand(new Deck(new ArrayList<Card>()));
        hand.addVisibleCard(ACE_OF_SPADES);
        hand.addVisibleCard(Card.BLACK_JOKER);
        hand.addHiddenCard(KING_OF_HEARTS);
        hand.addHiddenCard(Card.RED_JOKER);

        assertSame(Card.BLACK_JOKER, hand.removeTopVisibleCard());
        assertSame(ACE_OF_SPADES, hand.removeTopVisibleCard());
        assertEquals(0, hand.getVisibleCards().length);

        assertSame(Card.RED_JOKER, hand.removeTopHiddenCard());
        assertSame(KING_OF_HEARTS, hand.removeTopHiddenCard());
        assertEquals(0, hand.getHiddenCards().length);
    }

    @Test
    public void testUnknownCardsAreNotAllowed() {
        Hand hand = new Hand(new Deck(Arrays.asList((Card) null)));
        // the mistake is found when the unknown card is added, not later
        assertThrows(IllegalArgumentException.class, hand::dealHiddenCard);
        assertThrows(IllegalArgumentException.class, () -> hand.addVisibleCard(null));
        assertThrows(IllegalArgumentException.class, () -> hand.addHiddenCard(null));
        assertEquals(0, hand.getVisibleCards().length);
        assertEquals(0, hand.getHiddenCards().length);
    }

    @Test
    public void testRemoveFromEmptyHand() {
        Hand hand = new Hand(new Deck(new ArrayList<Card>()));
        assertThrows(IndexOutOfBoundsException.class, hand::removeTopVisibleCard);
        assertThrows(IndexOutOfBoundsException.class, hand::removeTopHiddenCard);
    }

    @Test
    public void testContainsRank() {
        Hand hand = new Hand(new Deck(new ArrayList<Card>()));
        for (Rank rank : Rank.THIRTEEN_RANKS) {
            assertFalse(hand.visibleContains(rank));
            assertFalse(hand.hiddenContains(rank));
        }
        assertFalse(hand.visibleContains(null));
        assertFalse(hand.hiddenContains(null));

        hand.addVisibleCard(ACE_OF_SPADES);
        hand.addHiddenCard(KING_OF_HEARTS);

        assertTrue(hand.visibleContains(Rank.ACE));
        assertFalse(hand.visibleContains(Rank.KING));
        assertTrue(hand.hiddenContains(Rank.KING));
        assertFalse(hand.hiddenContains(Rank.ACE));
        // no jokers yet, null rank means joker
        assertFalse(hand.visibleContains(null));
        assertFalse(hand.hiddenContains(null));
    }

    @Test
    public void testContainsJoker() {
        Hand hand = new Hand(new Deck(new ArrayList<Card>()));
        hand.addVisibleCard(ACE_OF_SPADES);
        hand.addVisibleCard(Card.RED_JOKER);
        hand.addHiddenCard(Card.BLACK_JOKER);

        assertTrue(hand.visibleContains(null));
        assertTrue(hand.hiddenContains(null));
        // the ace of spades is visible, but the joker does not match any rank
        assertTrue(hand.visibleContains(Rank.ACE));
        for (Rank rank : Rank.THIRTEEN_RANKS) {
            assertEquals(rank.toString(), rank == Rank.ACE, hand.visibleContains(rank));
            assertFalse(hand.hiddenContains(rank));
        }

        hand.removeTopVisibleCard();
        assertFalse(hand.visibleContains(null));

        // a hand with only jokers does not contain any rank
        Hand jokers = new Hand(new Deck(new ArrayList<Card>()));
        jokers.addVisibleCard(Card.RED_JOKER);
        jokers.addVisibleCard(Card.BLACK_JOKER);
        for (Rank rank : ExtraRank.ALL) {
            assertFalse(rank.toString(), jokers.visibleContains(rank));
        }
        assertTrue(jokers.visibleContains(null));
    }

    @Test
    public void testHandsShareADeck() throws CardDeckEmptyException {
        Deck deck = new Deck(1);
        deck.setRandom(new Random(7));
        deck.shuffle();
        Hand[] hands = {new Hand(deck), new Hand(deck), new Hand(deck), new Hand(deck)};
        for (int i = 0; i < 13; i++) {
            for (Hand hand : hands) {
                hand.dealVisibleCard();
            }
        }
        assertTrue(deck.getCards().isEmpty());
        Set<Card> all = new HashSet<>();
        for (Hand hand : hands) {
            assertEquals(13, hand.getVisibleCards().length);
            all.addAll(Arrays.asList(hand.getVisibleCards()));
        }
        assertEquals("every card dealt exactly once", 52, all.size());
    }
}
