package net.yura.cardsengine;

import org.junit.Test;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import static org.junit.Assert.*;

/**
 * Tests for {@link Rank}: the standard ranks, and that a subclass can add ranks but not change how they behave.
 *
 * @author Claude (Anthropic)
 */
public class RankTest {

    @Test
    public void testCanBeExtendedButNotChanged() throws NoSuchMethodException {
        for (Constructor<?> constructor : Rank.class.getDeclaredConstructors()) {
            assertTrue("Rank constructor should be protected so it can be extended: " + constructor, Modifier.isProtected(constructor.getModifiers()));
        }
        // so a subclass can not change the char used in card strings,
        // and as each rank is a constant, it is only equal to itself, and a subclass can not change that
        for (String method : new String[] {"toChar", "toInt", "hashCode"}) {
            assertTrue(method + " should be final", Modifier.isFinal(Rank.class.getMethod(method).getModifiers()));
        }
        assertTrue("equals should be final", Modifier.isFinal(Rank.class.getMethod("equals", Object.class).getModifiers()));
        // a rank must have a name and a char
        assertThrows(IllegalArgumentException.class, () -> new ExtraRank(null, 20, 'Y'));
        assertThrows(IllegalArgumentException.class, () -> new ExtraRank("Blank", 20, '\t'));
    }

    @Test
    public void testStandardRanks() {
        // these must not change, as saved games use these chars
        String chars = "A23456789XJQK";
        String[] names = {"Ace", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Jack", "Queen", "King"};
        assertEquals(13, Rank.THIRTEEN_RANKS.length);
        for (int i = 0; i < 13; i++) {
            assertEquals(chars.charAt(i), Rank.THIRTEEN_RANKS[i].toChar());
            assertEquals(i + 1, Rank.THIRTEEN_RANKS[i].toInt());
            assertEquals(names[i], Rank.THIRTEEN_RANKS[i].toString());
        }
    }

    @Test
    public void testOnlyEqualToItself() {
        // including ranks with the same char or number, e.g. eleven and twelve have the same face value as jack and queen,
        // so a game with ranks like these sorts with its own order, e.g. 6 player 500: 10, 11, 12, J, Q, K, A
        Rank sameChar = new ExtraRank("Another Ace", 1, 'A');
        for (Rank a : ExtraRank.ALL) {
            for (Rank b : ExtraRank.ALL) {
                assertEquals(a == b, a.equals(b));
            }
            assertFalse(a.equals(null));
            assertFalse(a.equals(sameChar));
            assertFalse(sameChar.equals(a));
        }
    }
}
