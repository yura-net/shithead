package net.yura.cardsengine;

import org.junit.Test;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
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
        // a suit must have a name and a char
        assertThrows(IllegalArgumentException.class, () -> new CustomSuit(null, 7, 'Y'));
        assertThrows(IllegalArgumentException.class, () -> new CustomSuit("Blank", 7, ' '));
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
    public void testOnlyEqualToItself() {
        // including suits with the same char or number
        Suit sameCharAndNumber = new CustomSuit("Another Spades", 1, 'S');
        for (Suit a : ExtraSuit.ALL) {
            for (Suit b : ExtraSuit.ALL) {
                assertEquals(a == b, a.equals(b));
            }
            assertFalse(a.equals(null));
            assertFalse(a.equals(sameCharAndNumber));
            assertFalse(sameCharAndNumber.equals(a));
        }
    }

    @Test
    public void testColors() {
        assertEquals("Wheels", ExtraSuit.WHEELS.toString());
        assertEquals(ExtraSuit.BLUE, ExtraSuit.WHEELS.getColor());
        assertFalse(ExtraSuit.WHEELS.isRed());
        assertTrue(ExtraSuit.CROWNS.isRed());
        assertTrue(new CustomSuit("Red", 20, 'Y', Suit.RED).isRed());
        // a different red, or red with no alpha, is not red
        assertFalse(new CustomSuit("Dark Red", 21, 'Y', 0xFFCC0000).isRed());
        assertFalse(new CustomSuit("No Alpha Red", 22, 'Y', 0x00FF0000).isRed());
        assertFalse(new CustomSuit("Pink", 23, 'Y', 0xFFFF00FF).isRed());
    }
}
