package net.yura.cardsengine;

import org.junit.jupiter.api.Test;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.HashSet;
import java.util.Set;
import static org.junit.jupiter.api.Assertions.*;

class RankTest {

    @Test
    void testConstructorIsProtected() {
        for (Constructor<?> constructor : Rank.class.getDeclaredConstructors()) {
            assertTrue(Modifier.isProtected(constructor.getModifiers()), "Rank constructor should be protected so it can be extended: " + constructor);
        }
    }

    @Test
    void testThirteenRanks() {
        assertEquals(13, Rank.THIRTEEN_RANKS.length);
        for (int i = 0; i < 13; i++) {
            assertEquals(i + 1, Rank.THIRTEEN_RANKS[i].toInt());
        }
        assertEquals('A', Rank.ACE.toChar());
        assertEquals('X', Rank.TEN.toChar());
        assertEquals("Queen", Rank.QUEEN.toString());
    }

    @Test
    void testExtraRanks() {
        assertEquals(11, ExtraRank.ELEVEN.toInt());
        assertEquals(12, ExtraRank.TWELVE.toInt());
        assertEquals("Eleven", ExtraRank.ELEVEN.toString());
        assertNotEquals(Rank.JACK, ExtraRank.ELEVEN, "same number but a different rank");
        assertEquals(Rank.JACK.toInt(), ExtraRank.ELEVEN.toInt());
    }

    @Test
    void testForChar() {
        for (Rank rank : ExtraRank.ALL) {
            assertSame(rank, Rank.forChar(rank.toChar()));
        }
        assertNull(Rank.forChar('Z'));
        assertNull(Rank.forChar('R'));
    }

    @Test
    void testRanksAreUnique() {
        Set<Character> chars = new HashSet<>();
        Set<String> names = new HashSet<>();
        for (Rank rank : ExtraRank.ALL) {
            chars.add(rank.toChar());
            names.add(rank.toString());
        }
        assertEquals(ExtraRank.ALL.length, chars.size());
        assertEquals(ExtraRank.ALL.length, names.size());
    }

    @Test
    void testEqualsAndHashCode() {
        for (Rank a : ExtraRank.ALL) {
            for (Rank b : ExtraRank.ALL) {
                assertEquals(a == b, a.equals(b));
            }
            assertEquals(a.toChar(), a.hashCode());
            assertFalse(a.equals(null));
        }
    }

    @Test
    void testStandardRankValues() {
        // these must not change, as saved games use these chars
        String chars = "A23456789XJQK";
        String[] names = {"Ace", "Two", "Three", "Four", "Five", "Six", "Seven", "Eight", "Nine", "Ten", "Jack", "Queen", "King"};
        for (int i = 0; i < 13; i++) {
            assertEquals(chars.charAt(i), Rank.THIRTEEN_RANKS[i].toChar());
            assertEquals(i + 1, Rank.THIRTEEN_RANKS[i].toInt());
            assertEquals(names[i], Rank.THIRTEEN_RANKS[i].toString());
        }
    }

    @Test
    void testMethodsUsedByCardAreFinal() throws NoSuchMethodException {
        // so a subclass can not change the char or equality, which would break the one instance of each card rule
        for (String method : new String[] {"toChar", "toInt", "hashCode"}) {
            assertTrue(Modifier.isFinal(Rank.class.getMethod(method).getModifiers()), method + " should be final");
        }
        assertTrue(Modifier.isFinal(Rank.class.getMethod("equals", Object.class).getModifiers()), "equals should be final");
    }
}
