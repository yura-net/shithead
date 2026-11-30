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
    public void testCanBeExtendedButNotChanged() throws NoSuchMethodException {
        for (Constructor<?> constructor : Suit.class.getDeclaredConstructors()) {
            assertTrue("Suit constructor should be protected so it can be extended: " + constructor, Modifier.isProtected(constructor.getModifiers()));
        }
        // so a subclass can not change the char used in card strings or the colour,
        // and as each suit is a constant, it is only equal to itself, and a subclass can not change that
        for (String method : new String[] {"toChar", "toInt", "getColor", "isRed", "hashCode"}) {
            assertTrue(method + " should be final", Modifier.isFinal(Suit.class.getMethod(method).getModifiers()));
        }
        assertTrue("equals should be final", Modifier.isFinal(Suit.class.getMethod("equals", Object.class).getModifiers()));
        assertFalse(Suit.class.getMethod("equals", Object.class).getDeclaringClass() == Object.class);
        // a suit must have a name and a char
        assertThrows(IllegalArgumentException.class, () -> new TestSuit(null, 7, 'Y'));
        assertThrows(IllegalArgumentException.class, () -> new TestSuit("Blank", 7, ' '));
    }

    @Test
    public void testStandardSuits() {
        assertArrayEquals(new Suit[] {Suit.SPADES, Suit.HEARTS, Suit.DIAMONDS, Suit.CLUBS}, Suit.FOUR_SUITS);
        // these must not change, as saved games use these chars
        String chars = "SHDC";
        String[] names = {"Spades", "Hearts", "Diamonds", "Clubs"};
        int[] colors = {0xFF000000, 0xFFFF0000, 0xFFFF0000, 0xFF000000};
        boolean[] red = {false, true, true, false};
        for (int i = 0; i < 4; i++) {
            assertEquals(chars.charAt(i), Suit.FOUR_SUITS[i].toChar());
            assertEquals(i + 1, Suit.FOUR_SUITS[i].toInt());
            assertEquals(names[i], Suit.FOUR_SUITS[i].toString());
            assertEquals(colors[i], Suit.FOUR_SUITS[i].getColor());
            assertEquals(red[i], Suit.FOUR_SUITS[i].isRed());
        }
        // colours are 0xFFRRGGBB
        assertEquals(0xFF000000, Suit.BLACK);
        assertEquals(0xFFFF0000, Suit.RED);
    }

    @Test
    public void testEverySuitIsDifferent() {
        Set<Character> chars = new HashSet<>();
        Set<Integer> numbers = new HashSet<>();
        Set<String> names = new HashSet<>();
        Set<Suit> red = new HashSet<>(Arrays.asList(Suit.HEARTS, Suit.DIAMONDS, ExtraSuit.CROWNS, ExtraSuit.FLAMES));
        for (Suit a : ExtraSuit.ALL) {
            chars.add(a.toChar());
            numbers.add(a.toInt());
            names.add(a.toString());
            for (Suit b : ExtraSuit.ALL) {
                assertEquals(a == b, a.equals(b));
            }
            assertFalse(a.equals(null));
            assertFalse(a.equals(a.toString()));
            assertEquals(a.toString(), red.contains(a), a.isRed());
            assertEquals(a.toString(), red.contains(a), a.getColor() == Suit.RED);
            assertEquals(a + " colour should have full alpha", 0xFF, a.getColor() >>> 24);
        }
        assertEquals(ExtraSuit.ALL.length, chars.size());
        assertEquals(ExtraSuit.ALL.length, numbers.size());
        assertEquals(ExtraSuit.ALL.length, names.size());
        assertEquals("Wheels", ExtraSuit.WHEELS.toString());
        assertEquals(ExtraSuit.BLUE, ExtraSuit.WHEELS.getColor());
        assertEquals(ExtraSuit.YELLOW, ExtraSuit.STARS.getColor());
    }

    @Test
    public void testIsRedOnlyForExactlyRed() {
        assertTrue(new TestSuit("Red", 20, 'Y', Suit.RED).isRed());
        // a different red, or red with no alpha, is not red
        assertFalse(new TestSuit("Dark Red", 21, 'Y', 0xFFCC0000).isRed());
        assertFalse(new TestSuit("No Alpha Red", 22, 'Y', 0x00FF0000).isRed());
        assertFalse(new TestSuit("Pink", 23, 'Y', 0xFFFF00FF).isRed());
    }
}
