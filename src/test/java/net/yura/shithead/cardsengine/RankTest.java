package net.yura.shithead.cardsengine;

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
        assertFalse(Rank.ACE.equals(net.yura.cardsengine.Rank.ACE));
    }

    @Test
    void testSameAsLibForStandardRanks() {
        // so game files written with the lib Rank still read the same
        for (int i = 0; i < 13; i++) {
            assertEquals(net.yura.cardsengine.Rank.THIRTEEN_RANKS[i].toChar(), Rank.THIRTEEN_RANKS[i].toChar());
            assertEquals(net.yura.cardsengine.Rank.THIRTEEN_RANKS[i].toInt(), Rank.THIRTEEN_RANKS[i].toInt());
            assertEquals(net.yura.cardsengine.Rank.THIRTEEN_RANKS[i].toString(), Rank.THIRTEEN_RANKS[i].toString());
        }
    }
}
