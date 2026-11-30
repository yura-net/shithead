package net.yura.cardsengine;

import org.junit.Test;
import java.io.Serializable;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import static org.junit.Assert.*;

public class CardTest {

    private static final Card ACE_OF_SPADES = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
    private static final Card ACE_OF_CLUBS = Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS);
    private static final int ALL_CARDS = ExtraSuit.ALL.length * ExtraRank.ALL.length + 2;

    // another game that uses the same chars as ExtraSuit and ExtraRank for different suits and ranks
    private static final Suit WAVES = new OtherGameSuit("Waves", 5, 'W', 0xFF00FFFF);
    private static final Suit SPIRALS = new OtherGameSuit("Spirals", 6, 'S', Suit.BLACK);
    private static final Rank EMPEROR = new OtherGameRank("Emperor", 14, 'E');

    /**
     * reads any card made from the extra suits and ranks used by these tests
     */
    private static Card parse(String value) {
        return Card.valueOf(value, ExtraSuit.ALL, ExtraRank.ALL);
    }

    /**
     * every card of every suit and rank (including the extra suits and ranks) and the 2 jokers
     */
    private static List<Card> allCards() {
        List<Card> all = new ArrayList<>();
        for (Suit suit : ExtraSuit.ALL) {
            for (Rank rank : ExtraRank.ALL) {
                all.add(Card.getCardByRankSuit(rank, suit));
            }
        }
        all.addAll(Arrays.asList(Card.JOKERS));
        return all;
    }

    // ---------------- single instance ----------------

    @Test
    public void testOnlyPrivateConstructors() {
        for (Constructor<?> constructor : Card.class.getDeclaredConstructors()) {
            assertTrue("Card must not have a public constructor: " + constructor, Modifier.isPrivate(constructor.getModifiers()));
        }
    }

    @Test
    public void testNotSerializable() {
        // java serialization would create new instances when read back, breaking the one instance per card rule
        assertFalse(Serializable.class.isAssignableFrom(Card.class));
    }

    @Test
    public void testGetCardByRankSuitAlwaysReturnsSameInstance() {
        for (Suit suit : ExtraSuit.ALL) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                Card card = Card.getCardByRankSuit(rank, suit);
                assertNotNull(card);
                assertSame(rank + " of " + suit, card, Card.getCardByRankSuit(rank, suit));
            }
        }
    }

    @Test
    public void testValueOfReturnsSameInstanceAsGetCardByRankSuit() {
        for (Suit suit : ExtraSuit.ALL) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                Card card = Card.getCardByRankSuit(rank, suit);
                assertSame(card, parse("" + rank.toChar() + suit.toChar()));
                assertSame(card, parse(card.toString()));
            }
        }
        assertSame(Card.RED_JOKER, Card.valueOf("RJ"));
        assertSame(Card.BLACK_JOKER, Card.valueOf("BJ"));
    }

    @Test
    public void testAllCardsAreDifferentInstances() {
        List<Card> all = allCards();
        assertEquals(ALL_CARDS, all.size());
        for (int i = 0; i < all.size(); i++) {
            for (int j = 0; j < all.size(); j++) {
                if (i == j) {
                    assertSame(all.get(i), all.get(j));
                }
                else {
                    assertNotSame(all.get(i), all.get(j));
                }
            }
        }
    }

    @Test
    public void testJokersArray() {
        assertEquals(2, Card.JOKERS.length);
        assertSame(Card.BLACK_JOKER, Card.JOKERS[0]);
        assertSame(Card.RED_JOKER, Card.JOKERS[1]);
        assertNotSame(Card.BLACK_JOKER, Card.RED_JOKER);
    }

    @Test
    public void testSameInstancesFromManyThreads() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            Map<String, Card> seen = new ConcurrentHashMap<>();
            List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < 8; t++) {
                futures.add(executor.submit(() -> {
                    for (int i = 0; i < 100; i++) {
                        for (Card card : allCards()) {
                            Card fromString = parse(card.toString());
                            Card previous = seen.putIfAbsent(card.toString(), fromString);
                            if (previous != null && previous != fromString) {
                                throw new AssertionError("different instance for " + card);
                            }
                        }
                    }
                }));
            }
            for (Future<?> future : futures) {
                future.get();
            }
            assertEquals(ALL_CARDS, seen.size());
        }
        finally {
            executor.shutdown();
        }
    }

    // ---------------- rank, suit and joker ----------------

    @Test
    public void testRankAndSuit() {
        for (Suit suit : ExtraSuit.ALL) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                Card card = Card.getCardByRankSuit(rank, suit);
                assertSame(rank, card.getRank());
                assertSame(suit, card.getSuit());
                assertFalse(card.isJoker());
            }
        }
    }

    @Test
    public void testJokersHaveNoRankOrSuit() {
        for (Card joker : Card.JOKERS) {
            assertNull(joker.getRank());
            assertNull(joker.getSuit());
            assertTrue(joker.isJoker());
        }
    }

    @Test
    public void testIsRed() {
        for (Rank rank : Rank.THIRTEEN_RANKS) {
            assertTrue(Card.getCardByRankSuit(rank, Suit.HEARTS).isRed());
            assertTrue(Card.getCardByRankSuit(rank, Suit.DIAMONDS).isRed());
            assertFalse(Card.getCardByRankSuit(rank, Suit.SPADES).isRed());
            assertFalse(Card.getCardByRankSuit(rank, Suit.CLUBS).isRed());
        }
        for (Rank rank : Rank.THIRTEEN_RANKS) {
            for (Suit suit : ExtraSuit.ALL) {
                assertEquals(suit.isRed(), Card.getCardByRankSuit(rank, suit).isRed());
            }
        }
        assertTrue(Card.RED_JOKER.isRed());
        assertFalse(Card.BLACK_JOKER.isRed());
    }

    @Test
    public void testGetColor() {
        for (Rank rank : ExtraRank.ALL) {
            for (Suit suit : ExtraSuit.ALL) {
                assertEquals(suit.getColor(), Card.getCardByRankSuit(rank, suit).getColor());
            }
        }
        assertEquals(Suit.RED, Card.RED_JOKER.getColor());
        assertEquals(Suit.BLACK, Card.BLACK_JOKER.getColor());
        assertEquals(ExtraSuit.BLUE, parse("AW").getColor());
        assertFalse(parse("AW").isRed());
    }

    @Test
    public void testGetCardByRankSuitInvalid() {
        assertThrows(IllegalArgumentException.class, () -> Card.getCardByRankSuit(Rank.ACE, null));
        assertThrows(IllegalArgumentException.class, () -> Card.getCardByRankSuit(null, Suit.SPADES));
        // there are 2 jokers, so null/null can not choose one
        assertThrows(IllegalArgumentException.class, () -> Card.getCardByRankSuit(null, null));
    }

    // ---------------- equals and hashCode ----------------

    @Test
    public void testEqualsOnlyToItself() {
        List<Card> all = allCards();
        for (Card a : all) {
            for (Card b : all) {
                assertEquals(a + " equals " + b, a == b, a.equals(b));
            }
        }
    }

    @Test
    public void testEqualsWithOtherObjects() {
        for (Card card : allCards()) {
            assertNotEquals(null, card);
            assertFalse(card.equals(null));
            assertFalse(card.equals(card.toString()));
            assertFalse(card.equals(new Object()));
        }
    }

    @Test
    public void testEqualsAndHashCodeAreNotOverridden() throws NoSuchMethodException {
        // there is only one instance of each card, so the Object identity equals and hashCode are correct
        assertEquals(Object.class, Card.class.getMethod("equals", Object.class).getDeclaringClass());
        assertEquals(Object.class, Card.class.getMethod("hashCode").getDeclaringClass());
        for (Card card : allCards()) {
            assertEquals(card.hashCode(), card.hashCode());
            assertEquals(card.hashCode(), parse(card.toString()).hashCode());
        }
    }

    @Test
    public void testOnlyRankAndSuitFields() {
        // no extra state, a card is just a rank and a suit
        List<String> fields = new ArrayList<>();
        for (Field field : Card.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                assertTrue(field.getName() + " should be final", Modifier.isFinal(field.getModifiers()));
                fields.add(field.getName());
            }
        }
        assertEquals(Arrays.asList("rank", "suit"), fields);
    }

    @Test
    public void testHashSetAndHashMap() {
        Set<Card> set = new HashSet<>(allCards());
        assertEquals(ALL_CARDS, set.size());
        set.addAll(allCards());
        assertEquals(ALL_CARDS, set.size());
        for (Card card : allCards()) {
            assertTrue(set.contains(card));
        }

        Map<Card, Integer> counts = new HashMap<>();
        for (Card card : Arrays.asList(Card.RED_JOKER, Card.BLACK_JOKER, Card.RED_JOKER, ACE_OF_SPADES)) {
            counts.merge(card, 1, Integer::sum);
        }
        assertEquals(2, counts.get(Card.RED_JOKER).intValue());
        assertEquals(1, counts.get(Card.BLACK_JOKER).intValue());
        assertEquals(1, counts.get(ACE_OF_SPADES).intValue());
        assertNull(counts.get(ACE_OF_CLUBS));
    }

    @Test
    public void testListOperationsWithJokers() {
        List<Card> cards = new ArrayList<>(Arrays.asList(Card.BLACK_JOKER, ACE_OF_SPADES, Card.RED_JOKER, Card.BLACK_JOKER));
        assertTrue(cards.contains(ACE_OF_SPADES));
        assertFalse(cards.contains(ACE_OF_CLUBS));
        assertEquals(0, cards.indexOf(Card.BLACK_JOKER));
        assertEquals(3, cards.lastIndexOf(Card.BLACK_JOKER));
        assertEquals(2, cards.indexOf(Card.RED_JOKER));
        assertEquals(-1, cards.indexOf(ACE_OF_CLUBS));
        assertFalse(cards.remove(ACE_OF_CLUBS));
        assertTrue(cards.remove(ACE_OF_SPADES));
        assertTrue(cards.remove(Card.RED_JOKER));
        assertFalse(cards.remove(Card.RED_JOKER));
        assertEquals(Arrays.asList(Card.BLACK_JOKER, Card.BLACK_JOKER), cards);
        assertTrue(cards.removeAll(Arrays.asList(Card.BLACK_JOKER)));
        assertTrue(cards.isEmpty());
    }

    // ---------------- strings ----------------

    @Test
    public void testToString() {
        assertEquals("AS", ACE_OF_SPADES.toString());
        assertEquals("XH", Card.getCardByRankSuit(Rank.TEN, Suit.HEARTS).toString());
        assertEquals("2D", Card.getCardByRankSuit(Rank.TWO, Suit.DIAMONDS).toString());
        assertEquals("KC", Card.getCardByRankSuit(Rank.KING, Suit.CLUBS).toString());
        assertEquals("RJ", Card.RED_JOKER.toString());
        assertEquals("BJ", Card.BLACK_JOKER.toString());

        Set<String> strings = new HashSet<>();
        for (Card card : allCards()) {
            assertEquals(2, card.toString().length());
            strings.add(card.toString());
        }
        assertEquals("every card should have a different string", ALL_CARDS, strings.size());
    }

    @Test
    public void testToDisplayString() {
        assertEquals("Ace of Spades", ACE_OF_SPADES.toDisplayString());
        assertEquals("Ten of Hearts", Card.getCardByRankSuit(Rank.TEN, Suit.HEARTS).toDisplayString());
        assertEquals("Queen of Diamonds", Card.getCardByRankSuit(Rank.QUEEN, Suit.DIAMONDS).toDisplayString());
        assertEquals("Red Joker", Card.RED_JOKER.toDisplayString());
        assertEquals("Black Joker", Card.BLACK_JOKER.toDisplayString());

        Set<String> strings = new HashSet<>();
        for (Card card : allCards()) {
            strings.add(card.toDisplayString());
        }
        assertEquals(ALL_CARDS, strings.size());
    }

    @Test
    public void testValueOfRoundTripForAllCards() {
        for (Card card : allCards()) {
            assertSame(card, parse(card.toString()));
        }
    }

    @Test
    public void testValueOfInvalid() {
        for (String invalid : Arrays.asList(null, "", "A", "ASX", "RJX", "ZS", "AZ", "1S", "TS", "as", "rj", "JK", "  ")) {
            assertThrows("should not be a card: " + invalid, IllegalArgumentException.class, () -> Card.valueOf(invalid));
        }
    }

    @Test
    public void testJokerStringsDoNotClashWithNormalCards() {
        // R and B are not rank chars and J is not a suit char, so RJ and BJ can never be a normal card
        for (Rank rank : Rank.THIRTEEN_RANKS) {
            assertNotEquals('R', rank.toChar());
            assertNotEquals('B', rank.toChar());
        }
        for (Suit suit : ExtraSuit.ALL) {
            assertNotEquals('J', suit.toChar());
        }
        assertEquals("JS", Card.getCardByRankSuit(Rank.JACK, Suit.SPADES).toString());
    }

    @Test
    public void testExtraSuitCards() {
        Card aceOfStars = Card.getCardByRankSuit(Rank.ACE, ExtraSuit.STARS);
        assertSame(Rank.ACE, aceOfStars.getRank());
        assertSame(ExtraSuit.STARS, aceOfStars.getSuit());
        assertFalse(aceOfStars.isJoker());
        assertEquals("AT", aceOfStars.toString());
        assertEquals("Ace of Stars", aceOfStars.toDisplayString());
        assertSame(aceOfStars, parse("AT"));

        assertEquals("XW", Card.getCardByRankSuit(Rank.TEN, ExtraSuit.WHEELS).toString());
        assertEquals("JR", Card.getCardByRankSuit(Rank.JACK, ExtraSuit.RACKETS).toString());
        assertEquals("QO", Card.getCardByRankSuit(Rank.QUEEN, ExtraSuit.CROWNS).toString());
        assertEquals("KN", Card.getCardByRankSuit(Rank.KING, ExtraSuit.ANCHORS).toString());
        assertEquals("ES", Card.getCardByRankSuit(ExtraRank.ELEVEN, Suit.SPADES).toString());
        assertEquals("Twelve of Wheels", Card.getCardByRankSuit(ExtraRank.TWELVE, ExtraSuit.WHEELS).toDisplayString());
        assertSame(Card.getCardByRankSuit(ExtraRank.TWELVE, ExtraSuit.WHEELS), parse("WW"));

        // the jack of rackets is not the red joker
        assertNotSame(Card.RED_JOKER, parse("JR"));
        assertNotEquals(Card.RED_JOKER, parse("JR"));
        assertTrue(Card.getCardByRankSuit(Rank.KING, ExtraSuit.CROWNS).isRed());
        assertFalse(Card.getCardByRankSuit(Rank.KING, ExtraSuit.WHEELS).isRed());
    }

    @Test
    public void testStandardValueOfRoundTripForAllStandardCards() {
        // this is the one most games use, e.g. to save and load games
        for (Suit suit : Suit.FOUR_SUITS) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                Card card = Card.getCardByRankSuit(rank, suit);
                assertSame(card, Card.valueOf(card.toString()));
            }
        }
        for (Card joker : Card.JOKERS) {
            assertSame(joker, Card.valueOf(joker.toString()));
        }
    }

    @Test
    public void testStandardValueOfOnlyKnowsStandardCards() {
        for (String standard : Arrays.asList("AS", "XH", "KD", "2C", "RJ", "BJ")) {
            assertSame(parse(standard), Card.valueOf(standard));
        }
        // extra suits and ranks need the game to pass its suits and ranks
        for (String extra : Arrays.asList("AT", "AW", "ES", "WW")) {
            assertThrows(extra, IllegalArgumentException.class, () -> Card.valueOf(extra));
            assertNotNull(parse(extra));
        }
    }

    @Test
    public void testTwoGamesCanUseTheSameChars() {
        // both games use 'W' and 'E', and the other game has a suit that uses 'S', but they are different suits and ranks
        Card aceOfWheels = Card.getCardByRankSuit(Rank.ACE, ExtraSuit.WHEELS);
        Card aceOfWaves = Card.getCardByRankSuit(Rank.ACE, WAVES);
        assertNotSame(aceOfWheels, aceOfWaves);
        assertNotEquals(aceOfWheels, aceOfWaves);
        assertEquals("AW", aceOfWheels.toString());
        assertEquals("AW", aceOfWaves.toString());
        assertSame(WAVES, aceOfWaves.getSuit());
        assertNotSame(Card.getCardByRankSuit(EMPEROR, WAVES), Card.getCardByRankSuit(ExtraRank.ELEVEN, WAVES));
        assertNotEquals(ExtraSuit.WHEELS, WAVES);
        assertNotEquals(Suit.SPADES, SPIRALS);

        // each game reads its own cards
        Suit[] otherGameSuits = {WAVES, SPIRALS};
        Rank[] otherGameRanks = {Rank.ACE, Rank.KING, EMPEROR};
        assertSame(aceOfWaves, Card.valueOf("AW", otherGameSuits, otherGameRanks));
        assertSame(aceOfWheels, parse("AW"));
        assertSame(Card.getCardByRankSuit(EMPEROR, SPIRALS), Card.valueOf("ES", otherGameSuits, otherGameRanks));
        assertSame(Card.getCardByRankSuit(ExtraRank.ELEVEN, Suit.SPADES), parse("ES"));
        assertEquals("Emperor of Spirals", Card.valueOf("ES", otherGameSuits, otherGameRanks).toDisplayString());
        // and the standard cards are not changed
        assertSame(Suit.SPADES, Card.valueOf("AS").getSuit());
        assertThrows(IllegalArgumentException.class, () -> Card.valueOf("AH", otherGameSuits, otherGameRanks));
        assertSame(Card.RED_JOKER, Card.valueOf("RJ", otherGameSuits, otherGameRanks));
    }

    @Test
    public void testManySuitsWithTheSameChar() {
        // cards are found with a binary search on their chars, so many suits with the same char must still each get their own cards
        List<Suit> suits = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            suits.add(new OtherGameSuit("Same Char " + i, 200 + i, 'Q', Suit.BLACK));
        }
        List<Card> cards = new ArrayList<>();
        for (Suit suit : suits) {
            for (Rank rank : ExtraRank.ALL) {
                cards.add(Card.getCardByRankSuit(rank, suit));
            }
        }
        assertEquals("every card is a different instance", cards.size(), new HashSet<>(cards).size());
        int i = 0;
        for (Suit suit : suits) {
            for (Rank rank : ExtraRank.ALL) {
                Card card = Card.getCardByRankSuit(rank, suit);
                assertSame(cards.get(i++), card);
                assertSame(rank, card.getRank());
                assertSame(suit, card.getSuit());
            }
        }
    }

    @Test
    public void testValueOfChecksTheSuitsAndRanks() {
        // in one game every suit and every rank needs a different char
        assertThrows(IllegalArgumentException.class, () -> Card.valueOf("AS", new Suit[] {Suit.SPADES, SPIRALS}, Rank.THIRTEEN_RANKS));
        assertThrows(IllegalArgumentException.class, () -> Card.valueOf("AW", new Suit[] {ExtraSuit.WHEELS, WAVES}, Rank.THIRTEEN_RANKS));
        assertThrows(IllegalArgumentException.class, () -> Card.valueOf("ES", Suit.FOUR_SUITS, new Rank[] {ExtraRank.ELEVEN, EMPEROR}));
        // J is used by jokers, so no suit can use it
        Suit[] jesters = {new OtherGameSuit("Jesters", 7, 'J', Suit.BLACK)};
        assertThrows(IllegalArgumentException.class, () -> Card.valueOf("AJ", jesters, Rank.THIRTEEN_RANKS));
        assertThrows(IllegalArgumentException.class, () -> Card.valueOf("RJ", jesters, Rank.THIRTEEN_RANKS));
        // suits are sorted by their number, so in one game every suit needs a different number
        assertEquals(WAVES.toInt(), ExtraSuit.STARS.toInt());
        assertThrows(IllegalArgumentException.class, () -> Card.valueOf("AT", new Suit[] {WAVES, ExtraSuit.STARS}, Rank.THIRTEEN_RANKS));
        // ranks can have the same number, it is their face value
        assertSame(Card.getCardByRankSuit(EMPEROR, WAVES), Card.valueOf("EW", new Suit[] {WAVES}, new Rank[] {EMPEROR, new OtherGameRank("Another 14", 14, 'F')}));
        // null arrays are a programming mistake, like most java methods this throws a NullPointerException
        assertThrows(NullPointerException.class, () -> Card.valueOf("AS", null, Rank.THIRTEEN_RANKS));
        assertThrows(NullPointerException.class, () -> Card.valueOf("AS", Suit.FOUR_SUITS, null));
    }

    @Test
    public void testRankAndSuitMustHaveANameAndChar() {
        assertThrows(IllegalArgumentException.class, () -> new OtherGameSuit(null, 7, 'Y', Suit.BLACK));
        assertThrows(IllegalArgumentException.class, () -> new OtherGameSuit("Blank", 7, ' ', Suit.BLACK));
        assertThrows(IllegalArgumentException.class, () -> new OtherGameRank(null, 20, 'Y'));
        assertThrows(IllegalArgumentException.class, () -> new OtherGameRank("Blank", 20, '\t'));
    }

    @Test
    public void testDeckChecksTheSuitsAndRanks() {
        // mistakes are found when the deck is made, not later when a saved game is loaded
        Suit[] jesters = {new OtherGameSuit("Jesters", 7, 'J', Suit.BLACK)};
        assertThrows(IllegalArgumentException.class, () -> new Deck(1, jesters, Rank.THIRTEEN_RANKS));
        assertThrows(IllegalArgumentException.class, () -> new Deck(1, new Suit[] {Suit.SPADES, SPIRALS}, Rank.THIRTEEN_RANKS));
        assertThrows(IllegalArgumentException.class, () -> new Deck(1, Suit.FOUR_SUITS, new Rank[] {ExtraRank.ELEVEN, EMPEROR}));
        assertThrows(IllegalArgumentException.class, () -> new Deck(1, new Suit[] {WAVES, ExtraSuit.STARS}, Rank.THIRTEEN_RANKS));
        assertThrows(NullPointerException.class, () -> new Deck(1, null, Rank.THIRTEEN_RANKS));
        assertThrows(IllegalArgumentException.class, () -> new Deck(1, new Suit[] {Suit.SPADES, null}, Rank.THIRTEEN_RANKS));
        assertThrows(IllegalArgumentException.class, () -> Card.valueOf("AS", new Suit[] {Suit.SPADES, null}, Rank.THIRTEEN_RANKS));
        assertThrows(IllegalArgumentException.class, () -> Card.valueOf("AS", Suit.FOUR_SUITS, new Rank[] {null}));
        // each game is fine on its own
        assertEquals(26, new Deck(1, new Suit[] {WAVES, SPIRALS}, Rank.THIRTEEN_RANKS).getCards().size());
        assertEquals(15 * 15, new Deck(1, ExtraSuit.ALL, ExtraRank.ALL).getCards().size());
    }

    @Test
    public void testSubclassCanNotMakeTwoSuitsShareCards() {
        // even if a subclass wanted suits with the same char to be equal, it can not override equals or hashCode
        assertNotEquals(ExtraSuit.WHEELS, WAVES);
        assertNotEquals("different suits should normally have different hash codes", ExtraSuit.WHEELS.hashCode(), WAVES.hashCode());
        assertNotSame(Card.getCardByRankSuit(Rank.ACE, ExtraSuit.WHEELS), Card.getCardByRankSuit(Rank.ACE, WAVES));
    }

    @Test
    public void testCardIsFinal() {
        assertTrue("Card must be final so no subclass can make more instances", Modifier.isFinal(Card.class.getModifiers()));
    }

    @Test
    public void testOnlyTwoJokers() {
        // decks with more jokers have more than one of each
        assertEquals(Arrays.asList(Card.BLACK_JOKER, Card.RED_JOKER), Arrays.asList(Card.JOKERS));
        assertNotSame(Card.BLACK_JOKER, Card.RED_JOKER);
        // getCardByRankSuit can not make a card with no rank or suit
        assertThrows(IllegalArgumentException.class, () -> Card.getCardByRankSuit(null, null));
    }

    @Test
    public void testCardsCreatedAtTheSameTimeByManyThreads() throws Exception {
        // a new suit each time, so its cards do not exist yet and all the threads try to create the same new card at once
        int threads = 16;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            for (int round = 0; round < 200; round++) {
                final Suit suit = new OtherGameSuit("Concurrent " + round, 100 + round, 'Z', Suit.BLACK);
                final CountDownLatch start = new CountDownLatch(1);
                List<Future<Card>> futures = new ArrayList<>();
                for (int t = 0; t < threads; t++) {
                    futures.add(executor.submit(new Callable<Card>() {
                        @Override
                        public Card call() throws Exception {
                            start.await();
                            return Card.getCardByRankSuit(Rank.ACE, suit);
                        }
                    }));
                }
                start.countDown();
                Card first = futures.get(0).get();
                assertSame(suit, first.getSuit());
                for (Future<Card> future : futures) {
                    assertSame("all threads should get the same card", first, future.get());
                }
            }
        }
        finally {
            executor.shutdown();
        }
    }

    private static class OtherGameRank extends Rank {
        OtherGameRank(String name, int number, char charv) {
            super(name, number, charv);
        }
    }

    private static class OtherGameSuit extends Suit {
        OtherGameSuit(String name, int number, char charv, int color) {
            super(name, number, charv, color);
        }
    }
}
