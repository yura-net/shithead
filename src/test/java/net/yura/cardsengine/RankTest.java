package net.yura.cardsengine;

import org.junit.Test;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import static org.junit.Assert.*;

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
        assertThrows(IllegalArgumentException.class, () -> new CustomRank(null, 20, 'Y'));
        assertThrows(IllegalArgumentException.class, () -> new CustomRank("Blank", 20, '\t'));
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
        // including ranks with the same char or number
        Rank sameChar = new CustomRank("Another Ace", 1, 'A');
        for (Rank a : ExtraRank.ALL) {
            for (Rank b : ExtraRank.ALL) {
                assertEquals(a == b, a.equals(b));
            }
            assertFalse(a.equals(null));
            assertFalse(a.equals(sameChar));
            assertFalse(sameChar.equals(a));
        }
    }

    @Test
    public void testFaceValueIsNotASortOrder() {
        // eleven and twelve have the same face value as jack and queen, but are different ranks
        assertEquals("Eleven", ExtraRank.ELEVEN.toString());
        assertEquals(11, ExtraRank.ELEVEN.toInt());
        assertEquals(12, ExtraRank.TWELVE.toInt());
        assertEquals(Rank.JACK.toInt(), ExtraRank.ELEVEN.toInt());
        assertEquals(Rank.QUEEN.toInt(), ExtraRank.TWELVE.toInt());
        assertNotEquals(Rank.JACK, ExtraRank.ELEVEN);
        // so a game with ranks like these sorts with its own order, e.g. 6 player 500: 10, 11, 12, J, Q, K, A
    }
}
