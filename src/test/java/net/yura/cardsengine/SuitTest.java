package net.yura.cardsengine;

import org.junit.Test;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import static org.junit.Assert.*;

public class SuitTest {

    @Test
    public void testConstructorIsProtected() {
        for (Constructor<?> constructor : Suit.class.getDeclaredConstructors()) {
            assertTrue("Suit constructor should be protected so it can be extended: " + constructor, Modifier.isProtected(constructor.getModifiers()));
        }
    }

    @Test
    public void testFourSuits() {
        assertArrayEquals(new Suit[] {Suit.SPADES, Suit.HEARTS, Suit.DIAMONDS, Suit.CLUBS}, Suit.FOUR_SUITS);
        for (int i = 0; i < 4; i++) {
            assertEquals(i + 1, Suit.FOUR_SUITS[i].toInt());
        }
    }

    @Test
    public void testSuitsAreUnique() {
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
    public void testEqualsAndHashCode() {
        for (Suit a : ExtraSuit.ALL) {
            for (Suit b : ExtraSuit.ALL) {
                assertEquals(a == b, a.equals(b));
            }
            assertFalse(a.equals(null));
            assertFalse(a.equals(a.toString()));
        }
    }

    @Test
    public void testNamesAndColours() {
        assertEquals("Spades", Suit.SPADES.toString());
        assertEquals("Hearts", Suit.HEARTS.toString());
        assertEquals("Diamonds", Suit.DIAMONDS.toString());
        assertEquals("Clubs", Suit.CLUBS.toString());
        assertEquals("Wheels", ExtraSuit.WHEELS.toString());

        Set<Suit> red = new HashSet<>(Arrays.asList(Suit.HEARTS, Suit.DIAMONDS, ExtraSuit.CROWNS, ExtraSuit.FLAMES));
        for (Suit suit : ExtraSuit.ALL) {
            assertEquals(suit.toString(), red.contains(suit), suit.isRed());
            assertEquals(suit.toString(), red.contains(suit), suit.getColor() == Suit.RED);
        }
        // colours are 0xFFRRGGBB
        assertEquals(0xFF000000, Suit.SPADES.getColor());
        assertEquals(0xFFFF0000, Suit.HEARTS.getColor());
        for (Suit suit : ExtraSuit.ALL) {
            assertEquals(suit + " colour should have full alpha", 0xFF, suit.getColor() >>> 24);
        }
        assertEquals(Suit.BLACK, Suit.SPADES.getColor());
        assertEquals(Suit.RED, Suit.HEARTS.getColor());
        assertEquals(Suit.RED, Suit.DIAMONDS.getColor());
        assertEquals(Suit.BLACK, Suit.CLUBS.getColor());
        assertEquals(ExtraSuit.BLUE, ExtraSuit.WHEELS.getColor());
        assertEquals(ExtraSuit.YELLOW, ExtraSuit.STARS.getColor());
    }

    @Test
    public void testStandardSuitValues() {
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
    public void testMethodsUsedByCardAreFinal() throws NoSuchMethodException {
        // so a subclass can not change the char used in card strings or the colour
        for (String method : new String[] {"toChar", "toInt", "getColor", "isRed"}) {
            assertTrue(method + " should be final", Modifier.isFinal(Suit.class.getMethod(method).getModifiers()));
        }
        // each suit is a constant, so it is only equal to itself, and a subclass can not change that
        assertTrue("equals should be final", Modifier.isFinal(Suit.class.getMethod("equals", Object.class).getModifiers()));
        assertTrue("hashCode should be final", Modifier.isFinal(Suit.class.getMethod("hashCode").getModifiers()));
        assertFalse(Suit.class.getMethod("equals", Object.class).getDeclaringClass() == Object.class);
    }

    @Test
    public void testIsRedOnlyForExactlyRed() {
        assertTrue(new TestSuit("Red", 20, 'Y', Suit.RED).isRed());
        // a different red, or red with no alpha, is not red
        assertFalse(new TestSuit("Dark Red", 21, 'Y', 0xFFCC0000).isRed());
        assertFalse(new TestSuit("No Alpha Red", 22, 'Y', 0x00FF0000).isRed());
        assertFalse(new TestSuit("Pink", 23, 'Y', 0xFFFF00FF).isRed());
    }

    private static class TestSuit extends Suit {
        TestSuit(String name, int number, char charv, int color) {
            super(name, number, charv, color);
        }
    }
}
