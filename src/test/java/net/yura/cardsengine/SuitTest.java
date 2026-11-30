package net.yura.cardsengine;

import org.junit.jupiter.api.Test;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class SuitTest {

    @Test
    void testConstructorIsProtected() {
        for (Constructor<?> constructor : Suit.class.getDeclaredConstructors()) {
            assertTrue(Modifier.isProtected(constructor.getModifiers()), "Suit constructor should be protected so it can be extended: " + constructor);
        }
    }

    @Test
    void testFourSuits() {
        assertArrayEquals(new Suit[] {Suit.SPADES, Suit.HEARTS, Suit.DIAMONDS, Suit.CLUBS}, Suit.FOUR_SUITS);
        for (int i = 0; i < 4; i++) {
            assertEquals(i + 1, Suit.FOUR_SUITS[i].toInt());
        }
    }

    @Test
    void testForChar() {
        for (Suit suit : ExtraSuit.ALL) {
            assertSame(suit, Suit.forChar(suit.toChar()));
        }
        assertNull(Suit.forChar('Z'));
        assertNull(Suit.forChar('J'));
    }

    @Test
    void testSuitsAreUnique() {
        Set<Character> chars = new HashSet<>();
        Set<Integer> numbers = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (Suit suit : ExtraSuit.ALL) {
            chars.add(suit.toChar());
            numbers.add(suit.toInt());
            names.add(suit.toString());
        }
        assertEquals(ExtraSuit.ALL.length, chars.size());
        assertEquals(ExtraSuit.ALL.length, numbers.size());
        assertEquals(ExtraSuit.ALL.length, names.size());
    }

    @Test
    void testEqualsAndHashCode() {
        for (Suit a : ExtraSuit.ALL) {
            for (Suit b : ExtraSuit.ALL) {
                assertEquals(a == b, a.equals(b));
            }
            assertEquals(a.toChar(), a.hashCode());
            assertFalse(a.equals(null));
            assertFalse(a.equals(a.toString()));
        }
    }

    @Test
    void testNamesAndColours() {
        assertEquals("Spades", Suit.SPADES.toString());
        assertEquals("Hearts", Suit.HEARTS.toString());
        assertEquals("Diamonds", Suit.DIAMONDS.toString());
        assertEquals("Clubs", Suit.CLUBS.toString());
        assertEquals("Wheels", ExtraSuit.WHEELS.toString());

        Set<Suit> red = new HashSet<>(Arrays.asList(Suit.HEARTS, Suit.DIAMONDS, ExtraSuit.CROWNS, ExtraSuit.FLAMES));
        for (Suit suit : ExtraSuit.ALL) {
            assertEquals(red.contains(suit), suit.isRed(), suit.toString());
            assertEquals(red.contains(suit), suit.getColor() == Suit.RED, suit.toString());
        }
        // colours are 0xFFRRGGBB
        assertEquals(0xFF000000, Suit.SPADES.getColor());
        assertEquals(0xFFFF0000, Suit.HEARTS.getColor());
        for (Suit suit : ExtraSuit.ALL) {
            assertEquals(0xFF, suit.getColor() >>> 24, suit + " colour should have full alpha");
        }
        assertEquals(Suit.BLACK, Suit.SPADES.getColor());
        assertEquals(Suit.RED, Suit.HEARTS.getColor());
        assertEquals(Suit.RED, Suit.DIAMONDS.getColor());
        assertEquals(Suit.BLACK, Suit.CLUBS.getColor());
        assertEquals(ExtraSuit.BLUE, ExtraSuit.WHEELS.getColor());
        assertEquals(ExtraSuit.YELLOW, ExtraSuit.STARS.getColor());
    }

    @Test
    void testStandardSuitValues() {
        // these must not change, as saved games use these chars
        String chars = "SHDC";
        String[] names = {"Spades", "Hearts", "Diamonds", "Clubs"};
        boolean[] red = {false, true, true, false};
        for (int i = 0; i < 4; i++) {
            assertEquals(chars.charAt(i), Suit.FOUR_SUITS[i].toChar());
            assertEquals(i + 1, Suit.FOUR_SUITS[i].toInt());
            assertEquals(names[i], Suit.FOUR_SUITS[i].toString());
            assertEquals(red[i], Suit.FOUR_SUITS[i].isRed());
        }
    }

    @Test
    void testMethodsUsedByCardAreFinal() throws NoSuchMethodException {
        // so a subclass can not change the char, colour or equality, which would break the one instance of each card rule
        for (String method : new String[] {"toChar", "toInt", "getColor", "isRed", "hashCode"}) {
            assertTrue(Modifier.isFinal(Suit.class.getMethod(method).getModifiers()), method + " should be final");
        }
        assertTrue(Modifier.isFinal(Suit.class.getMethod("equals", Object.class).getModifiers()), "equals should be final");
    }
}
