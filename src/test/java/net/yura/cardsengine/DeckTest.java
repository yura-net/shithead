package net.yura.cardsengine;

import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class DeckTest {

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

    // ---------------- deck contents ----------------

    @Test
    void testStandardDeck() {
        Deck deck = new Deck(1);
        assertEquals(52, deck.getCards().size());
        assertEquals(52, new HashSet<>(deck.getCards()).size(), "a single deck has no duplicates");
        for (Suit suit : Suit.FOUR_SUITS) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                assertTrue(deck.getCards().contains(Card.getCardByRankSuit(rank, suit)));
            }
        }
        assertTrue(deck.getCards().stream().noneMatch(Card::isJoker));
    }

    @Test
    void testDeckCardsAreTheSingleInstances() {
        Deck deck = new Deck(3, 2);
        for (Card card : deck.getCards()) {
            if (card.isJoker()) {
                assertTrue(card == Card.RED_JOKER || card == Card.BLACK_JOKER);
            }
            else {
                assertSame(Card.getCardByRankSuit(card.getRank(), card.getSuit()), card);
            }
        }
    }

    @Test
    void testMultipleDecks() {
        for (int decks = 1; decks <= 8; decks++) {
            Deck deck = new Deck(decks);
            assertEquals(52 * decks, deck.getCards().size());
            Map<Card, Integer> counts = countCards(deck.getCards());
            assertEquals(52, counts.size());
            for (int count : counts.values()) {
                assertEquals(decks, count);
            }
        }
    }

    @Test
    void testZeroDecksIsEmpty() {
        assertTrue(new Deck(0).getCards().isEmpty());
        assertTrue(new Deck(0, 2).getCards().isEmpty());
        assertThrows(CardDeckEmptyException.class, () -> new Deck(0).dealCard());
    }

    @Test
    void testDeckWithTwoJokers() {
        Deck deck = new Deck(1, 2);
        assertEquals(54, deck.getCards().size());
        Map<Card, Integer> counts = countCards(deck.getCards());
        assertEquals(54, counts.size());
        assertEquals(1, counts.get(Card.RED_JOKER).intValue());
        assertEquals(1, counts.get(Card.BLACK_JOKER).intValue());
    }

    @Test
    void testCanastaDeck() {
        // canasta uses 2 decks with 2 jokers each
        Deck deck = new Deck(2, 2);
        assertEquals(108, deck.getCards().size());
        Map<Card, Integer> counts = countCards(deck.getCards());
        assertEquals(54, counts.size());
        for (int count : counts.values()) {
            assertEquals(2, count);
        }
    }

    @Test
    void testJokersAlternateBlackAndRed() {
        Deck one = new Deck(1, 1);
        assertEquals(53, one.getCards().size());
        assertEquals(1, countCards(one.getCards()).get(Card.BLACK_JOKER).intValue());
        assertNull(countCards(one.getCards()).get(Card.RED_JOKER));

        Deck three = new Deck(1, 3);
        assertEquals(2, countCards(three.getCards()).get(Card.BLACK_JOKER).intValue());
        assertEquals(1, countCards(three.getCards()).get(Card.RED_JOKER).intValue());

        Deck four = new Deck(1, 4);
        assertEquals(2, countCards(four.getCards()).get(Card.BLACK_JOKER).intValue());
        assertEquals(2, countCards(four.getCards()).get(Card.RED_JOKER).intValue());
    }

    @Test
    void testNegativeCountsAreEmpty() {
        assertTrue(new Deck(-1).getCards().isEmpty());
        assertEquals(52, new Deck(1, -2).getCards().size());
    }

    @Test
    void testPiquetDeck() {
        // 32 card deck, 7 to ace
        Rank[] ranks = {Rank.SEVEN, Rank.EIGHT, Rank.NINE, Rank.TEN, Rank.JACK, Rank.QUEEN, Rank.KING, Rank.ACE};
        Deck deck = new Deck(1, Suit.FOUR_SUITS, ranks);
        assertEquals(32, deck.getCards().size());
        assertEquals(32, new HashSet<>(deck.getCards()).size());
        assertFalse(deck.getCards().contains(Card.getCardByRankSuit(Rank.SIX, Suit.SPADES)));
        assertTrue(deck.getCards().contains(Card.getCardByRankSuit(Rank.SEVEN, Suit.SPADES)));
    }

    @Test
    void testPinochleDeck() {
        // 2 copies of 9 to ace, 48 cards
        Rank[] ranks = {Rank.NINE, Rank.TEN, Rank.JACK, Rank.QUEEN, Rank.KING, Rank.ACE};
        Deck deck = new Deck(2, Suit.FOUR_SUITS, ranks);
        assertEquals(48, deck.getCards().size());
        Map<Card, Integer> counts = countCards(deck.getCards());
        assertEquals(24, counts.size());
        for (int count : counts.values()) {
            assertEquals(2, count);
        }
    }

    @Test
    void testCustomSuitsAndRanksWithJokers() {
        Deck deck = new Deck(1, new Suit[] {Suit.HEARTS}, new Rank[] {Rank.ACE, Rank.KING}, 2);
        assertEquals(Arrays.asList(Card.getCardByRankSuit(Rank.ACE, Suit.HEARTS), Card.getCardByRankSuit(Rank.KING, Suit.HEARTS),
                Card.BLACK_JOKER, Card.RED_JOKER), deck.getCards());
    }

    @Test
    void testJokerOnlyDeck() {
        Deck deck = new Deck(2, new Suit[0], new Rank[0], 2);
        assertEquals(Arrays.asList(Card.BLACK_JOKER, Card.RED_JOKER, Card.BLACK_JOKER, Card.RED_JOKER), deck.getCards());
    }

    @Test
    void testUnshuffledOrder() {
        Deck deck = new Deck(1, 2);
        List<Card> cards = deck.getCards();
        // suits in order, then ranks in order inside each suit, then the jokers
        int i = 0;
        for (Suit suit : Suit.FOUR_SUITS) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                assertSame(Card.getCardByRankSuit(rank, suit), cards.get(i++));
            }
        }
        assertSame(Card.BLACK_JOKER, cards.get(i++));
        assertSame(Card.RED_JOKER, cards.get(i));
    }

    // ---------------- dealing ----------------

    @Test
    void testDealCardsFromTheTop() throws CardDeckEmptyException {
        Deck deck = new Deck(1, 2);
        List<Card> before = new ArrayList<>(deck.getCards());
        // the top of the deck is the end of the list
        assertSame(before.get(53), deck.dealCard());
        assertSame(before.get(52), deck.dealCard());
        assertSame(before.get(51), deck.dealCard());
        assertEquals(51, deck.getCards().size());
        assertEquals(before.subList(0, 51), deck.getCards());
    }

    @Test
    void testDealAllThenEmpty() throws CardDeckEmptyException {
        Deck deck = new Deck(2, 2);
        List<Card> before = new ArrayList<>(deck.getCards());
        List<Card> dealt = dealAll(deck);
        assertEquals(108, dealt.size());
        assertEquals(countCards(before), countCards(dealt));
        assertTrue(deck.getCards().isEmpty());
        CardDeckEmptyException ex = assertThrows(CardDeckEmptyException.class, deck::dealCard);
        assertNotNull(ex.getMessage());
        // still empty and still throws
        assertThrows(CardDeckEmptyException.class, deck::dealCard);
    }

    @Test
    void testGetCardsIsLive() throws CardDeckEmptyException {
        Deck deck = new Deck(0);
        deck.getCards().add(Card.RED_JOKER);
        deck.getCards().add(Card.getCardByRankSuit(Rank.ACE, Suit.SPADES));
        assertSame(Card.getCardByRankSuit(Rank.ACE, Suit.SPADES), deck.dealCard());
        assertSame(Card.RED_JOKER, deck.dealCard());
    }

    // ---------------- shuffling ----------------

    @Test
    void testShuffleKeepsTheSameCards() {
        Deck deck = new Deck(2, 2);
        Map<Card, Integer> before = countCards(deck.getCards());
        List<Card> order = new ArrayList<>(deck.getCards());
        deck.shuffle();
        assertEquals(108, deck.getCards().size());
        assertEquals(before, countCards(deck.getCards()));
        assertNotEquals(order, deck.getCards(), "a shuffled deck should not be in the same order (1 in 10^150 chance)");
    }

    @Test
    void testShuffleWithSameSeedGivesSameOrder() {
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
    }

    @Test
    void testShuffleWithoutRandomSet() {
        Deck deck = new Deck(1);
        assertNull(deck.getRandom());
        deck.shuffle();
        assertEquals(52, new HashSet<>(deck.getCards()).size());
        assertNull(deck.getRandom(), "shuffle should not set a random");
    }

    @Test
    void testShuffleEmptyAndSingleCardDecks() {
        Deck empty = new Deck(0);
        empty.shuffle();
        assertTrue(empty.getCards().isEmpty());

        Deck single = new Deck(1, new Suit[0], new Rank[0], 1);
        single.shuffle();
        assertEquals(Arrays.asList(Card.BLACK_JOKER), single.getCards());
    }

    @Test
    void testShuffleIsUniform() {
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
            assertEquals(shuffles / 6.0, count, shuffles / 6.0 * 0.05, "orders " + orders);
        }
    }

    @Test
    void testShuffleEveryCardCanEndUpEverywhere() {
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
                assertTrue(seen[card][pos], original.get(card) + " never seen at position " + pos);
            }
        }
    }

    @Test
    void testToString() {
        Deck deck = new Deck(1, new Suit[] {Suit.CLUBS}, new Rank[] {Rank.TEN}, 2);
        assertEquals("Deck:\n[XC, BJ, RJ]", deck.toString());
    }

    @Test
    void testFiveSuitDeck() {
        // Stardeck, 65 cards
        Deck deck = new Deck(1, ExtraSuit.FIVE_SUITS, Rank.THIRTEEN_RANKS);
        assertEquals(65, deck.getCards().size());
        assertEquals(65, new HashSet<>(deck.getCards()).size());
        for (Rank rank : Rank.THIRTEEN_RANKS) {
            assertTrue(deck.getCards().contains(Card.getCardByRankSuit(rank, ExtraSuit.STARS)));
        }
    }

    @Test
    void testSixSuitDecks() throws CardDeckEmptyException {
        // Sextet and Empire, 78 cards each, plus 2 jokers
        for (Suit[] suits : new Suit[][] {ExtraSuit.SEXTET_SUITS, ExtraSuit.EMPIRE_SUITS}) {
            Deck deck = new Deck(1, suits, Rank.THIRTEEN_RANKS, 2);
            assertEquals(80, deck.getCards().size());
            Map<Card, Integer> counts = countCards(deck.getCards());
            assertEquals(80, counts.size());
            for (Card card : deck.getCards()) {
                if (!card.isJoker()) {
                    assertSame(Card.getCardByRankSuit(card.getRank(), card.getSuit()), card);
                    assertSame(card, Card.valueOf(card.toString(), ExtraSuit.ALL, Rank.THIRTEEN_RANKS));
                }
            }
            deck.setRandom(new Random(5));
            deck.shuffle();
            assertEquals(counts, countCards(dealAll(deck)));
        }
    }

    @Test
    void testExtraRanksDeck() {
        // 6 player 500 uses 11s and 12s
        Deck deck = new Deck(1, Suit.FOUR_SUITS, ExtraRank.ALL, 1);
        assertEquals(61, deck.getCards().size());
        assertTrue(deck.getCards().contains(Card.getCardByRankSuit(ExtraRank.ELEVEN, Suit.HEARTS)));
        assertTrue(deck.getCards().contains(Card.getCardByRankSuit(ExtraRank.TWELVE, Suit.CLUBS)));
    }

    @Test
    void testAllExtraSuitsAndRanksDeck() {
        Deck deck = new Deck(2, ExtraSuit.ALL, ExtraRank.ALL, 2);
        assertEquals(2 * (ExtraSuit.ALL.length * ExtraRank.ALL.length + 2), deck.getCards().size());
        for (int count : countCards(deck.getCards()).values()) {
            assertEquals(2, count);
        }
    }

    private static Set<Integer> colors(Deck deck) {
        Set<Integer> colors = new HashSet<>();
        for (Card card : deck.getCards()) {
            colors.add(deck.getColor(card));
        }
        return colors;
    }

    @Test
    void testStandardDeckColors() {
        Deck deck = new Deck(1, 2);
        assertEquals(new HashSet<>(Arrays.asList(Suit.RED, Suit.BLACK)), colors(deck));
        for (Card card : deck.getCards()) {
            assertEquals(card.getColor(), deck.getColor(card));
        }
    }

    @Test
    void testTwoColorSixSuitDeck() {
        // Empire: crowns are red and anchors are black
        assertEquals(new HashSet<>(Arrays.asList(Suit.RED, Suit.BLACK)), colors(new Deck(1, ExtraSuit.EMPIRE_SUITS, Rank.THIRTEEN_RANKS)));
    }

    /**
     * checks every card of each suit is the expected colour in this deck,
     * and that there are 13 cards of each suit and so 13 cards for each suit colour
     */
    private static void assertSuitColors(Deck deck, Map<Suit, Integer> expected) {
        Map<Integer, Integer> cardsPerColor = new HashMap<>();
        for (Card card : deck.getCards()) {
            if (!card.isJoker()) {
                assertEquals(expected.get(card.getSuit()).intValue(), deck.getColor(card), card.toDisplayString());
                cardsPerColor.merge(deck.getColor(card), 1, Integer::sum);
            }
        }
        Map<Integer, Integer> expectedPerColor = new HashMap<>();
        for (int color : expected.values()) {
            expectedPerColor.merge(color, 13, Integer::sum);
        }
        assertEquals(expectedPerColor, cardsPerColor);
    }

    @Test
    void testSixSuitDeckWithThreeColors() {
        // Sextet: black spades and clubs, red hearts and diamonds, blue wheels and rackets
        Deck deck = new Deck(1, ExtraSuit.SEXTET_SUITS, Rank.THIRTEEN_RANKS);
        assertEquals(78, deck.getCards().size());
        assertEquals(new HashSet<>(Arrays.asList(Suit.BLACK, Suit.RED, ExtraSuit.BLUE)), colors(deck));

        Map<Suit, Integer> expected = new HashMap<>();
        expected.put(Suit.SPADES, Suit.BLACK);
        expected.put(Suit.CLUBS, Suit.BLACK);
        expected.put(Suit.HEARTS, Suit.RED);
        expected.put(Suit.DIAMONDS, Suit.RED);
        expected.put(ExtraSuit.WHEELS, ExtraSuit.BLUE);
        expected.put(ExtraSuit.RACKETS, ExtraSuit.BLUE);
        assertSuitColors(deck, expected);
        // 26 cards of each colour
        assertEquals(26, deck.getCards().stream().filter(c -> deck.getColor(c) == Suit.BLACK).count());
        assertEquals(26, deck.getCards().stream().filter(c -> deck.getColor(c) == Suit.RED).count());
        assertEquals(26, deck.getCards().stream().filter(c -> deck.getColor(c) == ExtraSuit.BLUE).count());

        // the colour is the same from the card, so no deck is needed to know it
        assertEquals(ExtraSuit.BLUE, Card.valueOf("QW", ExtraSuit.ALL, Rank.THIRTEEN_RANKS).getColor());
        assertEquals(Suit.RED, Card.valueOf("QH").getColor());
        assertEquals(Suit.BLACK, Card.valueOf("QS").getColor());
    }

    @Test
    void testSixSuitDeckWithSixColors() {
        // 6 custom suits that each have their own colour, nothing needs to be set on the deck
        Deck deck = new Deck(1, ExtraSuit.RAINBOW_SUITS, Rank.THIRTEEN_RANKS);
        assertEquals(78, deck.getCards().size());
        assertEquals(78, new HashSet<>(deck.getCards()).size());
        assertEquals(new HashSet<>(Arrays.asList(ExtraSuit.BLUE, ExtraSuit.PURPLE, ExtraSuit.GREEN, Suit.RED, ExtraSuit.MAGENTA, ExtraSuit.YELLOW)), colors(deck));

        Map<Suit, Integer> expected = new HashMap<>();
        expected.put(ExtraSuit.MOONS, ExtraSuit.BLUE);
        expected.put(ExtraSuit.PLANETS, ExtraSuit.PURPLE);
        expected.put(ExtraSuit.LEAVES, ExtraSuit.GREEN);
        expected.put(ExtraSuit.FLAMES, Suit.RED);
        expected.put(ExtraSuit.GEMS, ExtraSuit.MAGENTA);
        expected.put(ExtraSuit.SUNS, ExtraSuit.YELLOW);
        assertSuitColors(deck, expected);

        for (Card card : deck.getCards()) {
            assertEquals(card.getColor(), deck.getColor(card));
            assertSame(card, Card.valueOf(card.toString(), ExtraSuit.ALL, Rank.THIRTEEN_RANKS));
        }
        assertEquals("Ace of Gems", Card.valueOf("AG", ExtraSuit.ALL, Rank.THIRTEEN_RANKS).toDisplayString());
        assertEquals(ExtraSuit.MAGENTA, Card.valueOf("AG", ExtraSuit.ALL, Rank.THIRTEEN_RANKS).getColor());
        // only flames are red
        assertEquals(13, deck.getCards().stream().filter(Card::isRed).count());
    }

    @Test
    void testSixSuitDeckWithSixColorsSetOnTheDeck() {
        // the same 6 colours, but using the Sextet suits and changing their colours for this deck only
        Deck deck = new Deck(1, ExtraSuit.SEXTET_SUITS, Rank.THIRTEEN_RANKS, 2);
        deck.setSuitColor(Suit.SPADES, ExtraSuit.BLUE);
        deck.setSuitColor(ExtraSuit.RACKETS, ExtraSuit.PURPLE);
        deck.setSuitColor(Suit.CLUBS, ExtraSuit.GREEN);
        deck.setSuitColor(ExtraSuit.WHEELS, ExtraSuit.MAGENTA);
        deck.setSuitColor(Suit.DIAMONDS, ExtraSuit.YELLOW);
        // hearts are already red

        Map<Suit, Integer> expected = new HashMap<>();
        expected.put(Suit.SPADES, ExtraSuit.BLUE);
        expected.put(ExtraSuit.RACKETS, ExtraSuit.PURPLE);
        expected.put(Suit.CLUBS, ExtraSuit.GREEN);
        expected.put(Suit.HEARTS, Suit.RED);
        expected.put(ExtraSuit.WHEELS, ExtraSuit.MAGENTA);
        expected.put(Suit.DIAMONDS, ExtraSuit.YELLOW);
        assertSuitColors(deck, expected);

        // jokers keep their colours
        assertEquals(Suit.RED, deck.getColor(Card.RED_JOKER));
        assertEquals(Suit.BLACK, deck.getColor(Card.BLACK_JOKER));

        // only this deck is changed, not the suit, the card or other decks
        assertEquals(Suit.BLACK, Suit.CLUBS.getColor());
        assertEquals(Suit.BLACK, Card.getCardByRankSuit(Rank.KING, Suit.CLUBS).getColor());
        assertEquals(Suit.BLACK, new Deck(1).getColor(Card.getCardByRankSuit(Rank.KING, Suit.CLUBS)));
        assertEquals(ExtraSuit.BLUE, new Deck(1, ExtraSuit.SEXTET_SUITS, Rank.THIRTEEN_RANKS).getColor(Card.valueOf("KR", ExtraSuit.ALL, Rank.THIRTEEN_RANKS)));
    }

    @Test
    void testFourColorDeck() {
        // standard 52 cards, but diamonds are blue and clubs are green
        Deck deck = new Deck(1);
        deck.setSuitColor(Suit.DIAMONDS, ExtraSuit.BLUE);
        deck.setSuitColor(Suit.CLUBS, ExtraSuit.GREEN);
        assertEquals(new HashSet<>(Arrays.asList(Suit.RED, Suit.BLACK, ExtraSuit.BLUE, ExtraSuit.GREEN)), colors(deck));
    }

    @Test
    void testTractorDeckWithSixJokers() {
        // sheng ji / tractor with 6 players uses 3 decks, so 6 jokers, 3 big (red) and 3 small (black)
        Deck deck = new Deck(3, 2);
        assertEquals(162, deck.getCards().size());
        Map<Card, Integer> counts = countCards(deck.getCards());
        assertEquals(3, counts.get(Card.RED_JOKER).intValue());
        assertEquals(3, counts.get(Card.BLACK_JOKER).intValue());
    }

    @Test
    void testFourJokersInOneDeck() {
        // e.g. a single deck sold with 4 jokers
        Deck deck = new Deck(1, 4);
        assertEquals(56, deck.getCards().size());
        assertEquals(2, countCards(deck.getCards()).get(Card.RED_JOKER).intValue());
        assertEquals(2, countCards(deck.getCards()).get(Card.BLACK_JOKER).intValue());
        assertEquals(4, deck.getCards().stream().filter(Card::isJoker).count());
    }


    @Test
    void testDeckFromList() throws CardDeckEmptyException {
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
        assertTrue(new Deck(new ArrayList<Card>()).getCards().isEmpty());
    }

    @Test
    void testDeckFromListIsTheSameAsGetCards() {
        // a saved deck can be loaded again from its cards
        Deck deck = new Deck(2, 2);
        deck.setRandom(new Random(3));
        deck.shuffle();
        assertEquals(deck.getCards(), new Deck(deck.getCards()).getCards());
    }

    @Test
    void testDeckFromListWithUnknownCards() throws CardDeckEmptyException {
        // a player who can not see the cards in the deck only knows how many there are
        Deck deck = new Deck(Arrays.asList((Card) null, null, null));
        assertEquals(3, deck.getCards().size());
        assertNull(deck.dealCard());
    }

    @Test
    void testDeckThatIsNotEverySuitOfEveryRank() {
        // 500 for 4 players: 4 to ace in red suits, 5 to ace in black suits, and 1 joker, 43 cards
        List<Card> cards = new ArrayList<>();
        for (Suit suit : Suit.FOUR_SUITS) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                int lowest = suit.isRed() ? 4 : 5;
                if (rank == Rank.ACE || rank.toInt() >= lowest) {
                    cards.add(Card.getCardByRankSuit(rank, suit));
                }
            }
        }
        cards.add(Card.BLACK_JOKER);
        Deck deck = new Deck(cards);
        assertEquals(43, deck.getCards().size());
        assertTrue(deck.getCards().contains(Card.getCardByRankSuit(Rank.FOUR, Suit.HEARTS)));
        assertFalse(deck.getCards().contains(Card.getCardByRankSuit(Rank.FOUR, Suit.SPADES)));
    }
}
