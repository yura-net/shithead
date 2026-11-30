package net.yura.cardsengine;

import org.junit.Test;
import java.lang.reflect.Constructor;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import static org.junit.Assert.*;

public class RankTest {

    @Test
    public void testConstructorIsProtected() {
        for (Constructor<?> constructor : Rank.class.getDeclaredConstructors()) {
            assertTrue("Rank constructor should be protected so it can be extended: " + constructor, Modifier.isProtected(constructor.getModifiers()));
        }
    }

    @Test
    public void testThirteenRanks() {
        assertEquals(13, Rank.THIRTEEN_RANKS.length);
        for (int i = 0; i < 13; i++) {
            assertEquals(i + 1, Rank.THIRTEEN_RANKS[i].toInt());
        }
        assertEquals('A', Rank.ACE.toChar());
        assertEquals('X', Rank.TEN.toChar());
        assertEquals("Queen", Rank.QUEEN.toString());
    }

    @Test
    public void testExtraRanks() {
        assertEquals(11, ExtraRank.ELEVEN.toInt());
        assertEquals(12, ExtraRank.TWELVE.toInt());
        assertEquals("Eleven", ExtraRank.ELEVEN.toString());
        assertNotEquals("same number but a different rank", Rank.JACK, ExtraRank.ELEVEN);
        assertEquals(Rank.JACK.toInt(), ExtraRank.ELEVEN.toInt());
    }

    @Test
    public void testRanksAreUnique() {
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
    public void testEqualsAndHashCode() {
        for (Rank a : ExtraRank.ALL) {
            for (Rank b : ExtraRank.ALL) {
                assertEquals(a == b, a.equals(b));
            }
            assertFalse(a.equals(null));
        }
    }

    @Test
    public void testStandardRankValues() {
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
    public void testMethodsUsedByCardAreFinal() throws NoSuchMethodException {
        // so a subclass can not change the char used in card strings
        for (String method : new String[] {"toChar", "toInt"}) {
            assertTrue(method + " should be final", Modifier.isFinal(Rank.class.getMethod(method).getModifiers()));
        }
        // each rank is a constant, so it is only equal to itself, and a subclass can not change that
        assertTrue("equals should be final", Modifier.isFinal(Rank.class.getMethod("equals", Object.class).getModifiers()));
        assertTrue("hashCode should be final", Modifier.isFinal(Rank.class.getMethod("hashCode").getModifiers()));
        assertFalse(Rank.class.getMethod("equals", Object.class).getDeclaringClass() == Object.class);
    }

    @Test
    public void testFaceValueIsNotASortOrder() {
        // eleven and twelve have the same face value as jack and queen
        assertEquals(Rank.JACK.toInt(), ExtraRank.ELEVEN.toInt());
        assertEquals(Rank.QUEEN.toInt(), ExtraRank.TWELVE.toInt());

        // a game sorts with its own order, e.g. 6 player 500: 10, 11, 12, J, Q, K, A
        final List<Rank> order = Arrays.asList(Rank.TEN, ExtraRank.ELEVEN, ExtraRank.TWELVE, Rank.JACK, Rank.QUEEN, Rank.KING, Rank.ACE);
        List<Rank> ranks = new ArrayList<>(Arrays.asList(Rank.ACE, Rank.JACK, ExtraRank.TWELVE, Rank.TEN, Rank.KING, ExtraRank.ELEVEN, Rank.QUEEN));
        ranks.sort(Comparator.comparingInt(order::indexOf));
        assertEquals(order, ranks);

        // sorting by face value can not tell them apart
        List<Rank> byFaceValue = new ArrayList<>(Arrays.asList(Rank.JACK, ExtraRank.ELEVEN));
        byFaceValue.sort(Comparator.comparingInt(Rank::toInt));
        assertEquals(0, Integer.compare(byFaceValue.get(0).toInt(), byFaceValue.get(1).toInt()));
    }
}
