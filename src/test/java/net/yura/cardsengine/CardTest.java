package net.yura.cardsengine;

import org.junit.Test;
import java.io.Serializable;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static org.junit.Assert.*;

public class CardTest {

    // another game that uses the same chars as ExtraSuit and ExtraRank for different suits and ranks
    private static final Suit WAVES = new TestSuit("Waves", 5, 'W', 0xFF00FFFF);
    private static final Suit SPIRALS = new TestSuit("Spirals", 6, 'S');
    private static final Rank EMPEROR = new TestRank("Emperor", 14, 'E');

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

    @Test
    public void testOnlyCardCanMakeCards() throws NoSuchMethodException {
        assertTrue("Card must be final so no subclass can make more instances", Modifier.isFinal(Card.class.getModifiers()));
        for (Constructor<?> constructor : Card.class.getDeclaredConstructors()) {
            assertTrue("Card must not have a public constructor: " + constructor, Modifier.isPrivate(constructor.getModifiers()));
        }
        // java serialization would create new instances when read back, breaking the one instance per card rule
        assertFalse(Serializable.class.isAssignableFrom(Card.class));
        // no extra state, a card is just a rank and a suit
        List<String> fields = new ArrayList<>();
        for (Field field : Card.class.getDeclaredFields()) {
            if (!Modifier.isStatic(field.getModifiers())) {
                assertTrue(field.getName() + " should be final", Modifier.isFinal(field.getModifiers()));
                fields.add(field.getName());
            }
        }
        assertEquals(Arrays.asList("rank", "suit"), fields);
        // there is only one instance of each card, so the Object identity equals and hashCode are correct
        assertEquals(Object.class, Card.class.getMethod("equals", Object.class).getDeclaringClass());
        assertEquals(Object.class, Card.class.getMethod("hashCode").getDeclaringClass());
    }

    @Test
    public void testEveryCard() {
        // every card of every suit and rank, including the extra ones
        for (Suit suit : ExtraSuit.ALL) {
            for (Rank rank : ExtraRank.ALL) {
                Card card = Card.getCardByRankSuit(rank, suit);
                assertSame(rank + " of " + suit, card, Card.getCardByRankSuit(rank, suit));
                assertSame(rank, card.getRank());
                assertSame(suit, card.getSuit());
                assertFalse(card.isJoker());
                assertEquals(suit.getColor(), card.getColor());
                assertEquals(suit.isRed(), card.isRed());
                assertSame(card, parse("" + rank.toChar() + suit.toChar()));
            }
        }
        // the same for the jokers too
        List<Card> all = allCards();
        Set<String> strings = new HashSet<>();
        Set<String> displayStrings = new HashSet<>();
        for (Card card : all) {
            assertSame(card, parse(card.toString()));
            assertEquals(2, card.toString().length());
            strings.add(card.toString());
            displayStrings.add(card.toDisplayString());
            assertFalse(card.equals(null));
            assertFalse(card.equals(card.toString()));
            assertFalse(card.equals(new Object()));
            for (Card other : all) {
                assertEquals(card + " equals " + other, card == other, card.equals(other));
            }
        }
        // every card is a different instance, with a different string and display string
        Set<Card> set = new HashSet<>(all);
        set.addAll(allCards());
        assertEquals(all.size(), set.size());
        assertTrue(set.containsAll(allCards()));
        assertEquals("every card should have a different string", all.size(), strings.size());
        assertEquals(all.size(), displayStrings.size());
    }

    @Test
    public void testJokers() {
        // decks with more jokers have more than one of each
        assertEquals(Arrays.asList(Card.BLACK_JOKER, Card.RED_JOKER), Arrays.asList(Card.JOKERS));
        assertNotSame(Card.BLACK_JOKER, Card.RED_JOKER);
        for (Card joker : Card.JOKERS) {
            assertNull(joker.getRank());
            assertNull(joker.getSuit());
            assertTrue(joker.isJoker());
        }
        assertTrue(Card.RED_JOKER.isRed());
        assertFalse(Card.BLACK_JOKER.isRed());
        assertEquals(Suit.RED, Card.RED_JOKER.getColor());
        assertEquals(Suit.BLACK, Card.BLACK_JOKER.getColor());
        assertEquals("RJ", Card.RED_JOKER.toString());
        assertEquals("BJ", Card.BLACK_JOKER.toString());
        assertEquals("Red Joker", Card.RED_JOKER.toDisplayString());
        assertEquals("Black Joker", Card.BLACK_JOKER.toDisplayString());
        // getCardByRankSuit can not make a card with no rank or suit
        assertThrows(IllegalArgumentException.class, () -> Card.getCardByRankSuit(null, null));
        assertThrows(IllegalArgumentException.class, () -> Card.getCardByRankSuit(Rank.ACE, null));
        assertThrows(IllegalArgumentException.class, () -> Card.getCardByRankSuit(null, Suit.SPADES));
    }

    @Test
    public void testStrings() {
        assertEquals("AS", Card.getCardByRankSuit(Rank.ACE, Suit.SPADES).toString());
        assertEquals("XH", Card.getCardByRankSuit(Rank.TEN, Suit.HEARTS).toString());
        assertEquals("2D", Card.getCardByRankSuit(Rank.TWO, Suit.DIAMONDS).toString());
        assertEquals("KC", Card.getCardByRankSuit(Rank.KING, Suit.CLUBS).toString());
        assertEquals("Ace of Spades", Card.getCardByRankSuit(Rank.ACE, Suit.SPADES).toDisplayString());
        assertEquals("Ten of Hearts", Card.getCardByRankSuit(Rank.TEN, Suit.HEARTS).toDisplayString());
        assertEquals("Queen of Diamonds", Card.getCardByRankSuit(Rank.QUEEN, Suit.DIAMONDS).toDisplayString());
        // extra suits and ranks
        assertEquals("AT", Card.getCardByRankSuit(Rank.ACE, ExtraSuit.STARS).toString());
        assertEquals("Ace of Stars", Card.getCardByRankSuit(Rank.ACE, ExtraSuit.STARS).toDisplayString());
        assertEquals("XW", Card.getCardByRankSuit(Rank.TEN, ExtraSuit.WHEELS).toString());
        assertEquals("QO", Card.getCardByRankSuit(Rank.QUEEN, ExtraSuit.CROWNS).toString());
        assertEquals("KN", Card.getCardByRankSuit(Rank.KING, ExtraSuit.ANCHORS).toString());
        assertEquals("ES", Card.getCardByRankSuit(ExtraRank.ELEVEN, Suit.SPADES).toString());
        assertEquals("Twelve of Wheels", Card.getCardByRankSuit(ExtraRank.TWELVE, ExtraSuit.WHEELS).toDisplayString());
        assertTrue(Card.getCardByRankSuit(Rank.KING, ExtraSuit.CROWNS).isRed());
        assertEquals(ExtraSuit.BLUE, parse("AW").getColor());
        assertFalse(parse("AW").isRed());
        // R and B are not rank chars and J is not a suit char, so RJ and BJ can never be a normal card
        for (Rank rank : Rank.THIRTEEN_RANKS) {
            assertNotEquals('R', rank.toChar());
            assertNotEquals('B', rank.toChar());
        }
        for (Suit suit : ExtraSuit.ALL) {
            assertNotEquals('J', suit.toChar());
        }
        assertEquals("JS", Card.getCardByRankSuit(Rank.JACK, Suit.SPADES).toString());
        // the jack of rackets is not the red joker
        assertEquals("JR", Card.getCardByRankSuit(Rank.JACK, ExtraSuit.RACKETS).toString());
        assertNotSame(Card.RED_JOKER, parse("JR"));
    }

    @Test
    public void testValueOf() {
        // the standard valueOf is the one most games use, e.g. to save and load games
        for (Suit suit : Suit.FOUR_SUITS) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                Card card = Card.getCardByRankSuit(rank, suit);
                assertSame(card, Card.valueOf(card.toString()));
            }
        }
        for (Card joker : Card.JOKERS) {
            assertSame(joker, Card.valueOf(joker.toString()));
        }
        // extra suits and ranks need the game to pass its suits and ranks
        for (String extra : Arrays.asList("AT", "AW", "ES", "WW")) {
            assertThrows(extra, IllegalArgumentException.class, () -> Card.valueOf(extra));
            assertNotNull(parse(extra));
        }
        assertSame(Card.getCardByRankSuit(ExtraRank.TWELVE, ExtraSuit.WHEELS), parse("WW"));
        for (String invalid : Arrays.asList(null, "", "A", "ASX", "RJX", "ZS", "AZ", "1S", "TS", "as", "rj", "JK", "  ")) {
            assertThrows("should not be a card: " + invalid, IllegalArgumentException.class, () -> Card.valueOf(invalid));
        }
    }

    @Test
    public void testTwoGamesCanUseTheSameChars() {
        // both games use 'W' and 'E', and the other game has a suit that uses 'S', but they are different suits and ranks
        Card aceOfWheels = Card.getCardByRankSuit(Rank.ACE, ExtraSuit.WHEELS);
        Card aceOfWaves = Card.getCardByRankSuit(Rank.ACE, WAVES);
        assertNotSame(aceOfWheels, aceOfWaves);
        assertEquals("AW", aceOfWheels.toString());
        assertEquals("AW", aceOfWaves.toString());
        assertSame(WAVES, aceOfWaves.getSuit());
        assertNotSame(Card.getCardByRankSuit(EMPEROR, WAVES), Card.getCardByRankSuit(ExtraRank.ELEVEN, WAVES));
        // even if a subclass wanted suits with the same char to be equal, it can not override equals or hashCode
        assertNotEquals(ExtraSuit.WHEELS, WAVES);
        assertNotEquals("different suits should normally have different hash codes", ExtraSuit.WHEELS.hashCode(), WAVES.hashCode());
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

    /**
     * the suits and ranks of a game are checked both when reading a card and when making a deck,
     * the value is a card that would be found if the check was not there
     */
    private static void assertRejected(Class<? extends Throwable> type, String value, Suit[] suits, Rank[] ranks) {
        assertThrows(value, type, () -> Card.valueOf(value, suits, ranks));
        assertThrows(value, type, () -> new Deck(1, suits, ranks));
    }

    @Test
    public void testSuitsAndRanksOfAGameAreChecked() {
        // mistakes are found when the deck is made or a card is read, in one game every suit and rank needs a different char
        assertRejected(IllegalArgumentException.class, "AS", new Suit[] {Suit.SPADES, SPIRALS}, Rank.THIRTEEN_RANKS);
        assertRejected(IllegalArgumentException.class, "AW", new Suit[] {ExtraSuit.WHEELS, WAVES}, Rank.THIRTEEN_RANKS);
        assertRejected(IllegalArgumentException.class, "ES", Suit.FOUR_SUITS, new Rank[] {ExtraRank.ELEVEN, EMPEROR});
        // J is used by jokers, so no suit can use it
        assertRejected(IllegalArgumentException.class, "AJ", new Suit[] {new TestSuit("Jesters", 7, 'J')}, Rank.THIRTEEN_RANKS);
        // suits are sorted by their number, so in one game every suit needs a different number
        assertEquals(WAVES.toInt(), ExtraSuit.STARS.toInt());
        assertRejected(IllegalArgumentException.class, "AT", new Suit[] {WAVES, ExtraSuit.STARS}, Rank.THIRTEEN_RANKS);
        // a null in the arrays is not valid, null arrays are a programming mistake and throw a NullPointerException
        assertRejected(IllegalArgumentException.class, "AS", new Suit[] {Suit.SPADES, null}, Rank.THIRTEEN_RANKS);
        assertRejected(IllegalArgumentException.class, "AS", Suit.FOUR_SUITS, new Rank[] {null});
        assertRejected(NullPointerException.class, "AS", null, Rank.THIRTEEN_RANKS);
        assertRejected(NullPointerException.class, "AS", Suit.FOUR_SUITS, null);
        // ranks can have the same number, it is their face value
        Rank[] sameNumbers = {EMPEROR, new TestRank("Another 14", 14, 'F')};
        assertSame(Card.getCardByRankSuit(EMPEROR, WAVES), Card.valueOf("EW", new Suit[] {WAVES}, sameNumbers));
        assertEquals(2, new Deck(1, new Suit[] {WAVES}, sameNumbers).getCards().size());
        // each game is fine on its own
        assertEquals(26, new Deck(1, new Suit[] {WAVES, SPIRALS}, Rank.THIRTEEN_RANKS).getCards().size());
    }
}
