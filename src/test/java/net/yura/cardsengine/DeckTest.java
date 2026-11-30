package net.yura.cardsengine;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import static org.junit.Assert.*;

public class DeckTest {

    private static Map<Card, Integer> countCards(List<Card> cards) {
        Map<Card, Integer> counts = new HashMap<>();
        for (Card card : cards) {
            counts.merge(card, 1, Integer::sum);
        }
        return counts;
    }

    private static List<Card> dealAll(Deck deck) throws CardDeckEmptyException {
        List<Card> dealt = new ArrayList<>();
        while (!deck.getCards().isEmpty()) {
            dealt.add(deck.dealCard());
        }
        return dealt;
    }

    /**
     * checks the deck has exactly these cards in this order: for each deck, the suits in order, the ranks in order inside each suit,
     * then the jokers alternating black and red, that every card can be read back, and a shuffled copy deals the same cards
     */
    private static void assertDeck(Deck deck, int decks, Suit[] suits, Rank[] ranks, int jokers) throws CardDeckEmptyException {
        List<Card> expected = new ArrayList<>();
        for (int d = 0; d < decks; d++) {
            for (Suit suit : suits) {
                for (Rank rank : ranks) {
                    expected.add(Card.getCardByRankSuit(rank, suit));
                }
            }
            for (int j = 0; j < jokers; j++) {
                expected.add(j % 2 == 0 ? Card.BLACK_JOKER : Card.RED_JOKER);
            }
        }
        assertEquals(expected, deck.getCards());
        for (Card card : deck.getCards()) {
            assertSame(card, Card.valueOf(card.toString(), suits, ranks));
        }
        Deck shuffled = new Deck(deck.getCards());
        shuffled.setRandom(new Random(5));
        shuffled.shuffle();
        assertEquals(countCards(expected), countCards(dealAll(shuffled)));
    }

    @Test
    public void testStandardDecks() throws CardDeckEmptyException {
        // one standard deck of 52 cards, with no jokers
        assertDeck(new Deck(), 1, Suit.FOUR_SUITS, Rank.THIRTEEN_RANKS, 0);
        for (int decks = 1; decks <= 8; decks++) {
            assertDeck(new Deck(decks), decks, Suit.FOUR_SUITS, Rank.THIRTEEN_RANKS, 0);
            for (int jokers = 0; jokers <= 4; jokers++) {
                assertDeck(new Deck(decks, jokers), decks, Suit.FOUR_SUITS, Rank.THIRTEEN_RANKS, jokers);
            }
        }
        // canasta uses 2 decks with 2 jokers each
        assertEquals(108, new Deck(2, 2).getCards().size());
        // sheng ji / tractor with 6 players uses 3 decks, so 6 jokers, 3 big (red) and 3 small (black)
        Map<Card, Integer> tractor = countCards(new Deck(3, 2).getCards());
        assertEquals(3, tractor.get(Card.RED_JOKER).intValue());
        assertEquals(3, tractor.get(Card.BLACK_JOKER).intValue());
        // jokers alternate black and red, e.g. a single deck sold with 4 jokers has 2 of each
        assertNull(countCards(new Deck(1, 1).getCards()).get(Card.RED_JOKER));
        assertEquals(2, countCards(new Deck(1, 4).getCards()).get(Card.RED_JOKER).intValue());
    }

    @Test
    public void testOtherDecks() throws CardDeckEmptyException {
        // piquet, 32 cards, 7 to ace
        Rank[] piquet = {Rank.SEVEN, Rank.EIGHT, Rank.NINE, Rank.TEN, Rank.JACK, Rank.QUEEN, Rank.KING, Rank.ACE};
        assertDeck(new Deck(1, Suit.FOUR_SUITS, piquet), 1, Suit.FOUR_SUITS, piquet, 0);
        // pinochle, 2 copies of 9 to ace, 48 cards
        Rank[] pinochle = {Rank.NINE, Rank.TEN, Rank.JACK, Rank.QUEEN, Rank.KING, Rank.ACE};
        assertDeck(new Deck(2, Suit.FOUR_SUITS, pinochle), 2, Suit.FOUR_SUITS, pinochle, 0);
        // custom suits and ranks with jokers, and a deck of only jokers
        Suit[] hearts = {Suit.HEARTS};
        Rank[] aceKing = {Rank.ACE, Rank.KING};
        assertDeck(new Deck(1, hearts, aceKing, 2), 1, hearts, aceKing, 2);
        assertDeck(new Deck(2, new Suit[0], new Rank[0], 2), 2, new Suit[0], new Rank[0], 2);
        // Stardeck, 65 cards
        assertDeck(new Deck(1, ExtraSuit.FIVE_SUITS, Rank.THIRTEEN_RANKS), 1, ExtraSuit.FIVE_SUITS, Rank.THIRTEEN_RANKS, 0);
        // Sextet and Empire, 78 cards each, plus 2 jokers
        assertDeck(new Deck(1, ExtraSuit.SEXTET_SUITS, Rank.THIRTEEN_RANKS, 2), 1, ExtraSuit.SEXTET_SUITS, Rank.THIRTEEN_RANKS, 2);
        assertDeck(new Deck(1, ExtraSuit.EMPIRE_SUITS, Rank.THIRTEEN_RANKS, 2), 1, ExtraSuit.EMPIRE_SUITS, Rank.THIRTEEN_RANKS, 2);
        assertDeck(new Deck(1, ExtraSuit.RAINBOW_SUITS, Rank.THIRTEEN_RANKS), 1, ExtraSuit.RAINBOW_SUITS, Rank.THIRTEEN_RANKS, 0);
        // 6 player 500 uses 11s and 12s
        assertDeck(new Deck(1, Suit.FOUR_SUITS, ExtraRank.ALL, 1), 1, Suit.FOUR_SUITS, ExtraRank.ALL, 1);
        assertDeck(new Deck(2, ExtraSuit.ALL, ExtraRank.ALL, 2), 2, ExtraSuit.ALL, ExtraRank.ALL, 2);
    }

    @Test
    public void testInvalidCounts() {
        // a mistake in the game, e.g. a wrong option, is found when the deck is made
        assertThrows(IllegalArgumentException.class, () -> new Deck(0));
        assertThrows(IllegalArgumentException.class, () -> new Deck(-1));
        assertThrows(IllegalArgumentException.class, () -> new Deck(0, 2));
        assertThrows(IllegalArgumentException.class, () -> new Deck(1, -2));
        assertThrows(IllegalArgumentException.class, () -> new Deck(0, Suit.FOUR_SUITS, Rank.THIRTEEN_RANKS));
        assertThrows(IllegalArgumentException.class, () -> new Deck(1, Suit.FOUR_SUITS, Rank.THIRTEEN_RANKS, -1));
    }

    @Test
    public void testDealing() throws CardDeckEmptyException {
        Deck deck = new Deck(1, 2);
        List<Card> before = new ArrayList<>(deck.getCards());
        // the top of the deck is the end of the list
        assertSame(before.get(53), deck.dealCard());
        assertSame(before.get(52), deck.dealCard());
        assertSame(before.get(51), deck.dealCard());
        assertEquals(before.subList(0, 51), deck.getCards());
        assertEquals(51, dealAll(deck).size());
        CardDeckEmptyException ex = assertThrows(CardDeckEmptyException.class, deck::dealCard);
        assertNotNull(ex.getMessage());
        // still empty and still throws
        assertThrows(CardDeckEmptyException.class, deck::dealCard);
        // getCards is the deck's own list, so changing it changes the deck
        deck.getCards().add(Card.RED_JOKER);
        deck.getCards().add(Card.getCardByRankSuit(Rank.ACE, Suit.SPADES));
        assertSame(Card.getCardByRankSuit(Rank.ACE, Suit.SPADES), deck.dealCard());
        assertSame(Card.RED_JOKER, deck.dealCard());
        assertEquals("Deck:\n[XC, BJ, RJ]", new Deck(1, new Suit[] {Suit.CLUBS}, new Rank[] {Rank.TEN}, 2).toString());
    }

    @Test
    public void testDeckFromList() throws CardDeckEmptyException {
        Card ace = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
        Card king = Card.getCardByRankSuit(Rank.KING, Suit.HEARTS);
        List<Card> list = new ArrayList<>(Arrays.asList(ace, king, Card.RED_JOKER));
        Deck deck = new Deck(list);
        assertEquals(list, deck.getCards());
        // the deck has its own copy of the list
        list.clear();
        assertEquals(3, deck.getCards().size());
        // the last card is the top of the deck
        assertSame(Card.RED_JOKER, deck.dealCard());
        assertSame(king, deck.dealCard());
        assertSame(ace, deck.dealCard());
        assertThrows(CardDeckEmptyException.class, deck::dealCard);
        // an empty deck
        Deck empty = new Deck(new ArrayList<Card>());
        assertTrue(empty.getCards().isEmpty());
        assertThrows(CardDeckEmptyException.class, empty::dealCard);
        // a player who can not see the cards in the deck only knows how many there are
        Deck unknown = new Deck(Arrays.asList((Card) null, null, null));
        assertEquals(3, unknown.getCards().size());
        assertNull(unknown.dealCard());
        // a saved deck can be loaded again from its cards
        Deck saved = new Deck(2, 2);
        saved.setRandom(new Random(3));
        saved.shuffle();
        assertEquals(saved.getCards(), new Deck(saved.getCards()).getCards());
        // 500 for 4 players: 4 to ace in red suits, 5 to ace in black suits, and 1 joker, 43 cards
        List<Card> cards = new ArrayList<>();
        for (Suit suit : Suit.FOUR_SUITS) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                if (rank == Rank.ACE || rank.toInt() >= (suit.isRed() ? 4 : 5)) {
                    cards.add(Card.getCardByRankSuit(rank, suit));
                }
            }
        }
        cards.add(Card.BLACK_JOKER);
        Deck fiveHundred = new Deck(cards);
        assertEquals(43, fiveHundred.getCards().size());
        assertTrue(fiveHundred.getCards().contains(Card.getCardByRankSuit(Rank.FOUR, Suit.HEARTS)));
        assertFalse(fiveHundred.getCards().contains(Card.getCardByRankSuit(Rank.FOUR, Suit.SPADES)));
    }

    // ---------------- shuffling ----------------

    @Test
    public void testShuffle() {
        Deck deck = new Deck(2, 2);
        Map<Card, Integer> before = countCards(deck.getCards());
        List<Card> order = new ArrayList<>(deck.getCards());
        assertNull(deck.getRandom());
        deck.shuffle();
        assertNull("shuffle should not set a random", deck.getRandom());
        assertEquals(before, countCards(deck.getCards()));
        assertNotEquals("a shuffled deck should not be in the same order (1 in 10^150 chance)", order, deck.getCards());

        // the same seed gives the same order, a different seed gives a different order
        Deck deck1 = new Deck(1, 2);
        deck1.setRandom(new Random(42));
        deck1.shuffle();
        Deck deck2 = new Deck(1, 2);
        Random random = new Random(42);
        deck2.setRandom(random);
        assertSame(random, deck2.getRandom());
        deck2.shuffle();
        assertEquals(deck1.getCards(), deck2.getCards());
        Deck deck3 = new Deck(1, 2);
        deck3.setRandom(new Random(43));
        deck3.shuffle();
        assertNotEquals(deck1.getCards(), deck3.getCards());

        // empty and single card decks
        Deck empty = new Deck(new ArrayList<Card>());
        empty.shuffle();
        assertTrue(empty.getCards().isEmpty());
        Deck single = new Deck(1, new Suit[0], new Rank[0], 1);
        single.shuffle();
        assertEquals(Arrays.asList(Card.BLACK_JOKER), single.getCards());
    }

    @Test
    public void testShuffleIsUniform() {
        // shuffle 3 cards many times, all 6 orders should come up about the same number of times
        Random random = new Random(1234);
        Map<List<Card>, Integer> orders = new HashMap<>();
        int shuffles = 60000;
        for (int i = 0; i < shuffles; i++) {
            Deck deck = new Deck(1, new Suit[] {Suit.SPADES}, new Rank[] {Rank.ACE, Rank.TWO, Rank.THREE});
            deck.setRandom(random);
            deck.shuffle();
            orders.merge(new ArrayList<>(deck.getCards()), 1, Integer::sum);
        }
        assertEquals(6, orders.size());
        for (int count : orders.values()) {
            assertEquals("orders " + orders, shuffles / 6.0, count, shuffles / 6.0 * 0.05);
        }
    }

    @Test
    public void testShuffleEveryCardCanEndUpEverywhere() {
        // over many shuffles every card should be seen in every position, including the top and bottom
        int size = 54;
        boolean[][] seen = new boolean[size][size];
        Random random = new Random(99);
        List<Card> original = new Deck(1, 2).getCards();
        for (int i = 0; i < 3000; i++) {
            Deck deck = new Deck(1, 2);
            deck.setRandom(random);
            deck.shuffle();
            for (int pos = 0; pos < size; pos++) {
                seen[original.indexOf(deck.getCards().get(pos))][pos] = true;
            }
        }
        for (int card = 0; card < size; card++) {
            for (int pos = 0; pos < size; pos++) {
                assertTrue(original.get(card) + " never seen at position " + pos, seen[card][pos]);
            }
        }
    }

    // ---------------- colours ----------------

    /**
     * checks every card of each suit has the expected colour, and the number of cards of each colour
     * @param suitColors pairs of suit and colour
     */
    private static void assertSuitColors(Deck deck, Object... suitColors) {
        Map<Suit, Integer> expected = new HashMap<>();
        Map<Integer, Integer> expectedPerColor = new HashMap<>();
        for (int i = 0; i < suitColors.length; i += 2) {
            expected.put((Suit) suitColors[i], (Integer) suitColors[i + 1]);
            expectedPerColor.merge((Integer) suitColors[i + 1], 13, Integer::sum);
        }
        Map<Integer, Integer> cardsPerColor = new HashMap<>();
        for (Card card : deck.getCards()) {
            assertEquals(card.toDisplayString(), expected.get(card.getSuit()).intValue(), card.getColor());
            cardsPerColor.merge(card.getColor(), 1, Integer::sum);
        }
        assertEquals(expectedPerColor, cardsPerColor);
    }

    @Test
    public void testTwoColorDecks() {
        assertSuitColors(new Deck(), Suit.SPADES, Suit.BLACK, Suit.HEARTS, Suit.RED, Suit.DIAMONDS, Suit.RED, Suit.CLUBS, Suit.BLACK);
        // Empire: crowns are red and anchors are black
        assertSuitColors(new Deck(1, ExtraSuit.EMPIRE_SUITS, Rank.THIRTEEN_RANKS), Suit.SPADES, Suit.BLACK, Suit.HEARTS, Suit.RED,
                Suit.DIAMONDS, Suit.RED, Suit.CLUBS, Suit.BLACK, ExtraSuit.CROWNS, Suit.RED, ExtraSuit.ANCHORS, Suit.BLACK);
    }

    @Test
    public void testSixSuitDeckWithThreeColors() {
        // Sextet: black spades and clubs, red hearts and diamonds, blue wheels and rackets, 26 cards of each colour
        assertSuitColors(new Deck(1, ExtraSuit.SEXTET_SUITS, Rank.THIRTEEN_RANKS), Suit.SPADES, Suit.BLACK, Suit.CLUBS, Suit.BLACK,
                Suit.HEARTS, Suit.RED, Suit.DIAMONDS, Suit.RED, ExtraSuit.WHEELS, ExtraSuit.BLUE, ExtraSuit.RACKETS, ExtraSuit.BLUE);
        // the colour is the same from the card, so no deck is needed to know it
        assertEquals(ExtraSuit.BLUE, Card.valueOf("QW", ExtraSuit.ALL, Rank.THIRTEEN_RANKS).getColor());
        assertEquals(Suit.RED, Card.valueOf("QH").getColor());
        assertEquals(Suit.BLACK, Card.valueOf("QS").getColor());
    }

    @Test
    public void testSixSuitDeckWithSixColors() {
        // 6 custom suits that each have their own colour, nothing needs to be set on the deck
        Deck deck = new Deck(1, ExtraSuit.RAINBOW_SUITS, Rank.THIRTEEN_RANKS);
        assertSuitColors(deck, ExtraSuit.MOONS, ExtraSuit.BLUE, ExtraSuit.PLANETS, ExtraSuit.PURPLE, ExtraSuit.LEAVES, ExtraSuit.GREEN,
                ExtraSuit.FLAMES, Suit.RED, ExtraSuit.GEMS, ExtraSuit.MAGENTA, ExtraSuit.SUNS, ExtraSuit.YELLOW);
        assertEquals("Ace of Gems", Card.valueOf("AG", ExtraSuit.ALL, Rank.THIRTEEN_RANKS).toDisplayString());
        // only flames are red
        assertEquals(13, deck.getCards().stream().filter(Card::isRed).count());
    }
}
