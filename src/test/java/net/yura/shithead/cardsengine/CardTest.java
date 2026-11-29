package net.yura.shithead.cardsengine;

import org.junit.jupiter.api.Test;
import java.io.Serializable;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import static org.junit.jupiter.api.Assertions.*;

class CardTest {

    private static final Card ACE_OF_SPADES = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
    private static final Card ACE_OF_CLUBS = Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS);
    private static final int ALL_CARDS = ExtraSuit.ALL.length * ExtraRank.ALL.length + 2;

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
    void testOnlyPrivateConstructors() {
        for (Constructor<?> constructor : Card.class.getDeclaredConstructors()) {
            assertTrue(Modifier.isPrivate(constructor.getModifiers()), "Card must not have a public constructor: " + constructor);
        }
    }

    @Test
    void testNotSerializable() {
        // java serialization would create new instances when read back, breaking the one instance per card rule
        assertFalse(Serializable.class.isAssignableFrom(Card.class));
    }

    @Test
    void testGetCardByRankSuitAlwaysReturnsSameInstance() {
        for (Suit suit : ExtraSuit.ALL) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                Card card = Card.getCardByRankSuit(rank, suit);
                assertNotNull(card);
                assertSame(card, Card.getCardByRankSuit(rank, suit), rank + " of " + suit);
            }
        }
    }

    @Test
    void testValueOfReturnsSameInstanceAsGetCardByRankSuit() {
        for (Suit suit : ExtraSuit.ALL) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                Card card = Card.getCardByRankSuit(rank, suit);
                assertSame(card, Card.valueOf("" + rank.toChar() + suit.toChar()));
                assertSame(card, Card.valueOf(card.toString()));
            }
        }
        assertSame(Card.RED_JOKER, Card.valueOf("RJ"));
        assertSame(Card.BLACK_JOKER, Card.valueOf("BJ"));
    }

    @Test
    void testAllCardsAreDifferentInstances() {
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
    void testJokersArray() {
        assertEquals(2, Card.JOKERS.length);
        assertSame(Card.BLACK_JOKER, Card.JOKERS[0]);
        assertSame(Card.RED_JOKER, Card.JOKERS[1]);
        assertNotSame(Card.BLACK_JOKER, Card.RED_JOKER);
    }

    @Test
    void testSameInstancesFromManyThreads() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            Map<String, Card> seen = new ConcurrentHashMap<>();
            List<Future<?>> futures = new ArrayList<>();
            for (int t = 0; t < 8; t++) {
                futures.add(executor.submit(() -> {
                    for (int i = 0; i < 100; i++) {
                        for (Card card : allCards()) {
                            Card fromString = Card.valueOf(card.toString());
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
    void testRankAndSuit() {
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
    void testJokersHaveNoRankOrSuit() {
        for (Card joker : Card.JOKERS) {
            assertNull(joker.getRank());
            assertNull(joker.getSuit());
            assertTrue(joker.isJoker());
        }
    }

    @Test
    void testIsRed() {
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
    void testGetColor() {
        for (Rank rank : ExtraRank.ALL) {
            for (Suit suit : ExtraSuit.ALL) {
                assertEquals(suit.getColor(), Card.getCardByRankSuit(rank, suit).getColor());
            }
        }
        assertEquals(Suit.RED, Card.RED_JOKER.getColor());
        assertEquals(Suit.BLACK, Card.BLACK_JOKER.getColor());
        assertEquals(ExtraSuit.BLUE, Card.valueOf("AW").getColor());
        assertFalse(Card.valueOf("AW").isRed());
    }

    @Test
    void testGetCardByRankSuitInvalid() {
        assertThrows(IllegalArgumentException.class, () -> Card.getCardByRankSuit(Rank.ACE, null));
        assertThrows(IllegalArgumentException.class, () -> Card.getCardByRankSuit(null, Suit.SPADES));
        // there are 2 jokers, so null/null can not choose one
        assertThrows(IllegalArgumentException.class, () -> Card.getCardByRankSuit(null, null));
    }

    // ---------------- equals and hashCode ----------------

    @Test
    void testEqualsOnlyToItself() {
        List<Card> all = allCards();
        for (Card a : all) {
            for (Card b : all) {
                assertEquals(a == b, a.equals(b), a + " equals " + b);
            }
        }
    }

    @Test
    void testEqualsWithOtherObjects() {
        for (Card card : allCards()) {
            assertNotEquals(null, card);
            assertFalse(card.equals(null));
            assertFalse(card.equals(card.toString()));
            assertFalse(card.equals(new Object()));
        }
        // the card from the lib is a different class, even if it has the same rank and suit
        assertFalse(ACE_OF_SPADES.equals(net.yura.cardsengine.Card.getCardByRankSuit(net.yura.cardsengine.Rank.ACE, net.yura.cardsengine.Suit.SPADES)));
    }

    @Test
    void testHashCodeIsConsistentAndUnique() {
        Set<Integer> hashCodes = new HashSet<>();
        for (Card card : allCards()) {
            assertEquals(card.hashCode(), card.hashCode());
            hashCodes.add(card.hashCode());
        }
        assertEquals(ALL_CARDS, hashCodes.size(), "every card should have a different hash code");
        assertEquals(1, Card.BLACK_JOKER.hashCode());
        assertEquals(2, Card.RED_JOKER.hashCode());
    }

    @Test
    void testHashSetAndHashMap() {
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
    void testListOperationsWithJokers() {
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
    void testToString() {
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
        assertEquals(ALL_CARDS, strings.size(), "every card should have a different string");
    }

    @Test
    void testToDisplayString() {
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
    void testValueOfRoundTripForAllCards() {
        for (Card card : allCards()) {
            assertSame(card, Card.valueOf(card.toString()));
        }
    }

    @Test
    void testValueOfInvalid() {
        for (String invalid : Arrays.asList(null, "", "A", "ASX", "RJX", "ZS", "AZ", "1S", "TS", "as", "rj", "JK", "  ")) {
            assertThrows(IllegalArgumentException.class, () -> Card.valueOf(invalid), "should not be a card: " + invalid);
        }
    }

    @Test
    void testJokerStringsDoNotClashWithNormalCards() {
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
    void testExtraSuitCards() {
        Card aceOfStars = Card.getCardByRankSuit(Rank.ACE, ExtraSuit.STARS);
        assertSame(Rank.ACE, aceOfStars.getRank());
        assertSame(ExtraSuit.STARS, aceOfStars.getSuit());
        assertFalse(aceOfStars.isJoker());
        assertEquals("AT", aceOfStars.toString());
        assertEquals("Ace of Stars", aceOfStars.toDisplayString());
        assertSame(aceOfStars, Card.valueOf("AT"));

        assertEquals("XW", Card.getCardByRankSuit(Rank.TEN, ExtraSuit.WHEELS).toString());
        assertEquals("JR", Card.getCardByRankSuit(Rank.JACK, ExtraSuit.RACKETS).toString());
        assertEquals("QO", Card.getCardByRankSuit(Rank.QUEEN, ExtraSuit.CROWNS).toString());
        assertEquals("KN", Card.getCardByRankSuit(Rank.KING, ExtraSuit.ANCHORS).toString());
        assertEquals("ES", Card.getCardByRankSuit(ExtraRank.ELEVEN, Suit.SPADES).toString());
        assertEquals("Twelve of Wheels", Card.getCardByRankSuit(ExtraRank.TWELVE, ExtraSuit.WHEELS).toDisplayString());
        assertSame(Card.getCardByRankSuit(ExtraRank.TWELVE, ExtraSuit.WHEELS), Card.valueOf("WW"));

        // the jack of rackets is not the red joker
        assertNotSame(Card.RED_JOKER, Card.valueOf("JR"));
        assertNotEquals(Card.RED_JOKER, Card.valueOf("JR"));
        assertTrue(Card.getCardByRankSuit(Rank.KING, ExtraSuit.CROWNS).isRed());
        assertFalse(Card.getCardByRankSuit(Rank.KING, ExtraSuit.WHEELS).isRed());
    }

    @Test
    void testCanNotReuseChars() {
        // chars must be unique, so card strings always mean one card
        assertThrows(IllegalArgumentException.class, () -> new ExtraRank2("Another Ace", 1, 'A'));
        assertThrows(IllegalArgumentException.class, () -> new ExtraSuit2("Another Spades", 1, 'S', Suit.BLACK));
        assertThrows(IllegalArgumentException.class, () -> new ExtraSuit2("Another Stars", 5, 'T', Suit.BLACK));
        // J is used by jokers
        assertThrows(IllegalArgumentException.class, () -> new ExtraSuit2("Jesters", 10, 'J', Suit.BLACK));
        assertThrows(IllegalArgumentException.class, () -> new ExtraSuit2("Blank", 10, ' ', Suit.BLACK));
        assertThrows(IllegalArgumentException.class, () -> new ExtraSuit2(null, 10, 'Z', Suit.BLACK));
        assertThrows(IllegalArgumentException.class, () -> new ExtraRank2(null, 20, 'Z'));
        // failed ones are not added
        assertNull(Suit.forChar('J'));
        assertNull(Suit.forChar('Z'));
        assertNull(Rank.forChar('Z'));
        assertSame(Suit.SPADES, Suit.forChar('S'));
        assertSame(Rank.ACE, Rank.forChar('A'));
    }

    @Test
    void testCardIsFinal() {
        assertTrue(Modifier.isFinal(Card.class.getModifiers()), "Card must be final so no subclass can make more instances");
    }

    // ---------------- extra jokers ----------------

    private static final Card GREEN_JOKER = Card.createJoker('G', "Green Joker", 0x008000);
    private static final Card BLUE_JOKER = Card.createJoker('U', "Blue Joker", 0x0000FF);

    @Test
    void testStandardJokersAreCreatedTheSameWay() {
        assertSame(Card.BLACK_JOKER, Card.createJoker('B', "Black Joker", Suit.BLACK));
        assertSame(Card.RED_JOKER, Card.createJoker('R', "Red Joker", Suit.RED));
    }

    @Test
    void testExtraJokers() {
        for (Card joker : Arrays.asList(GREEN_JOKER, BLUE_JOKER)) {
            assertTrue(joker.isJoker());
            assertNull(joker.getRank());
            assertNull(joker.getSuit());
            assertFalse(joker.isRed());
            assertSame(joker, Card.valueOf(joker.toString()));
        }
        assertEquals("GJ", GREEN_JOKER.toString());
        assertEquals("UJ", BLUE_JOKER.toString());
        assertEquals("Green Joker", GREEN_JOKER.toDisplayString());
        assertEquals(0x008000, GREEN_JOKER.getColor());
        assertEquals(0x0000FF, BLUE_JOKER.getColor());
        // the standard jokers are not changed
        assertEquals(2, Card.JOKERS.length);
    }

    @Test
    void testExtraJokersAreSingleInstances() {
        assertSame(GREEN_JOKER, Card.createJoker('G', "Green Joker", 0x008000));
        assertSame(GREEN_JOKER, Card.valueOf("GJ"));
        assertNotSame(GREEN_JOKER, BLUE_JOKER);
        assertNotEquals(GREEN_JOKER, BLUE_JOKER);
        assertNotEquals(GREEN_JOKER, Card.RED_JOKER);
        assertEquals(GREEN_JOKER, GREEN_JOKER);

        Set<Integer> hashCodes = new HashSet<>();
        for (Card card : allCards()) {
            hashCodes.add(card.hashCode());
        }
        assertFalse(hashCodes.contains(GREEN_JOKER.hashCode()), "extra jokers get their own hash code");
        assertNotEquals(GREEN_JOKER.hashCode(), BLUE_JOKER.hashCode());
    }

    @Test
    void testCreateJokerInvalid() {
        // a different joker can not reuse a char
        assertThrows(IllegalArgumentException.class, () -> Card.createJoker('R', "Another Red Joker", Suit.RED));
        assertThrows(IllegalArgumentException.class, () -> Card.createJoker('G', "Green Joker", 0x00FF00));
        assertThrows(IllegalArgumentException.class, () -> Card.createJoker(' ', "Blank Joker", Suit.BLACK));
        assertThrows(IllegalArgumentException.class, () -> Card.createJoker('Z', null, Suit.BLACK));
        assertThrows(IllegalArgumentException.class, () -> Card.valueOf("ZJ"));
    }

    @Test
    void testJokerCharsCanBeTheSameAsRankChars() {
        // jokers end with J and no suit can be J, so 'A' can be used for a joker without clashing with any ace
        Card aJoker = Card.createJoker('A', "Ace Joker", Suit.BLACK);
        assertSame(aJoker, Card.valueOf("AJ"));
        assertNotSame(aJoker, Card.valueOf("AS"));
        assertTrue(aJoker.isJoker());
    }

    private static class ExtraRank2 extends Rank {
        ExtraRank2(String name, int number, char charv) {
            super(name, number, charv);
        }
    }

    private static class ExtraSuit2 extends Suit {
        ExtraSuit2(String name, int number, char charv, int color) {
            super(name, number, charv, color);
        }
    }
}
