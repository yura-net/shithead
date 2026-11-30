package net.yura.cardsengine;

import org.junit.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.Vector;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import static org.junit.Assert.*;

/**
 * Tests for how cards are found and made, see {@link Card#getCard(Vector, Rank, Suit)}.
 * Cards are kept in a Vector sorted by rank char then suit char and found with a binary search,
 * when the search finds a card with the same chars it has to look at the cards next to it (left and right)
 * for the exact rank and suit, as 2 games can use the same chars.
 * Most tests use their own Vector and their own ranks and suits, so they do not depend on any other test.
 */
public class CardLookupTest {

    private static class TestRank extends Rank {
        TestRank(String name, char charv) {
            super(name, 1, charv);
        }
    }

    private static class TestSuit extends Suit {
        TestSuit(String name, int number, char charv) {
            super(name, number, charv, Suit.BLACK);
        }
    }

    private static int compare(Card a, Card b) {
        int diff = a.getRank().toChar() - b.getRank().toChar();
        return diff != 0 ? diff : a.getSuit().toChar() - b.getSuit().toChar();
    }

    private static void assertSorted(Vector<Card> cards) {
        for (int i = 1; i < cards.size(); i++) {
            assertTrue("not sorted at " + i + ": " + cards, compare(cards.get(i - 1), cards.get(i)) <= 0);
        }
    }

    /**
     * makes a card for a test rank and suit, using a Vector that is only used here, so it never goes in the real cache
     */
    private static Card make(Rank rank, Suit suit) {
        return Card.getCard(new Vector<Card>(), rank, suit);
    }

    /**
     * the same steps as the binary search in Card.getCard, to find where the search first finds a card with the same chars
     * @return the index of the first card with the same chars that the search looks at, or -1 if there is none
     */
    private static int firstMatchingMid(Vector<Card> cards, Card target) {
        int low = 0;
        int high = cards.size() - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            int diff = compare(cards.get(mid), target);
            if (diff < 0) {
                low = mid + 1;
            }
            else if (diff > 0) {
                high = mid - 1;
            }
            else {
                return mid;
            }
        }
        return -1;
    }

    // ---------------- simple cases ----------------

    @Test
    public void testEmpty() {
        Vector<Card> cards = new Vector<Card>();
        Rank rank = new TestRank("Rank", 'A');
        Suit suit = new TestSuit("Suit", 1, 'S');
        Card card = Card.getCard(cards, rank, suit);
        assertEquals(1, cards.size());
        assertSame(rank, card.getRank());
        assertSame(suit, card.getSuit());
        // finding it again does not make another card
        assertSame(card, Card.getCard(cards, rank, suit));
        assertEquals(1, cards.size());
    }

    @Test
    public void testSortedByRankCharThenSuitChar() {
        Vector<Card> cards = new Vector<Card>();
        Rank a = new TestRank("A", 'A');
        Rank b = new TestRank("B", 'B');
        Suit x = new TestSuit("X", 1, 'X');
        Suit y = new TestSuit("Y", 2, 'Y');
        // added in the opposite order
        Card by = Card.getCard(cards, b, y);
        Card bx = Card.getCard(cards, b, x);
        Card ay = Card.getCard(cards, a, y);
        Card ax = Card.getCard(cards, a, x);
        assertEquals(Arrays.asList(ax, ay, bx, by), cards);
    }

    @Test
    public void testAddFirstAndLast() {
        Vector<Card> cards = new Vector<Card>();
        Suit suit = new TestSuit("Suit", 1, 'S');
        Card middle = Card.getCard(cards, new TestRank("M", 'M'), suit);
        Card first = Card.getCard(cards, new TestRank("A", 'A'), suit);
        Card last = Card.getCard(cards, new TestRank("Z", 'Z'), suit);
        assertEquals(Arrays.asList(first, middle, last), cards);
    }

    @Test
    public void testSameRankCharOrSameSuitCharIsADifferentCard() {
        Vector<Card> cards = new Vector<Card>();
        Rank rank = new TestRank("Rank", 'R');
        Rank otherRank = new TestRank("Other Rank", 'Q');
        Suit suit = new TestSuit("Suit", 1, 'S');
        Suit otherSuit = new TestSuit("Other Suit", 2, 'T');
        Card rs = Card.getCard(cards, rank, suit);
        Card rt = Card.getCard(cards, rank, otherSuit);
        Card qs = Card.getCard(cards, otherRank, suit);
        Card qt = Card.getCard(cards, otherRank, otherSuit);
        assertEquals(4, new HashSet<>(Arrays.asList(rs, rt, qs, qt)).size());
        assertSame(rs, Card.getCard(cards, rank, suit));
        assertSame(rt, Card.getCard(cards, rank, otherSuit));
        assertSame(qs, Card.getCard(cards, otherRank, suit));
        assertSame(qt, Card.getCard(cards, otherRank, otherSuit));
        assertEquals(4, cards.size());
        assertSorted(cards);
    }

    @Test
    public void testSameRankSameSuitCharButDifferentSuit() {
        // same rank, and suits with the same char, are still different cards
        Vector<Card> cards = new Vector<Card>();
        Rank rank = new TestRank("Rank", 'R');
        Suit suit1 = new TestSuit("Suit 1", 1, 'S');
        Suit suit2 = new TestSuit("Suit 2", 2, 'S');
        Card c1 = Card.getCard(cards, rank, suit1);
        Card c2 = Card.getCard(cards, rank, suit2);
        assertNotSame(c1, c2);
        assertSame(c1, Card.getCard(cards, rank, suit1));
        assertSame(c2, Card.getCard(cards, rank, suit2));
        assertEquals(2, cards.size());
    }

    @Test
    public void testSameSuitSameRankCharButDifferentRank() {
        Vector<Card> cards = new Vector<Card>();
        Rank rank1 = new TestRank("Rank 1", 'R');
        Rank rank2 = new TestRank("Rank 2", 'R');
        Suit suit = new TestSuit("Suit", 1, 'S');
        Card c1 = Card.getCard(cards, rank1, suit);
        Card c2 = Card.getCard(cards, rank2, suit);
        assertNotSame(c1, c2);
        assertSame(c1, Card.getCard(cards, rank1, suit));
        assertSame(c2, Card.getCard(cards, rank2, suit));
        assertEquals(2, cards.size());
    }

    @Test
    public void testExtremeChars() {
        // the lowest and highest chars that can be used, so the compare can not overflow or get the sign wrong
        char[] chars = {'\u0001', '0', 'A', 'z', '\u007F', 'ÿ', '翿', '耀', '￾', '￿'};
        Vector<Card> cards = new Vector<Card>();
        List<Card> made = new ArrayList<>();
        List<Rank> ranks = new ArrayList<>();
        List<Suit> suits = new ArrayList<>();
        for (char c : chars) {
            ranks.add(new TestRank("Rank " + (int) c, c));
            suits.add(new TestSuit("Suit " + (int) c, c, c));
        }
        // add them in a random order
        List<int[]> pairs = new ArrayList<>();
        for (int r = 0; r < chars.length; r++) {
            for (int s = 0; s < chars.length; s++) {
                pairs.add(new int[] {r, s});
            }
        }
        Collections.shuffle(pairs, new Random(7));
        for (int[] pair : pairs) {
            made.add(Card.getCard(cards, ranks.get(pair[0]), suits.get(pair[1])));
            assertSorted(cards);
        }
        assertEquals(chars.length * chars.length, cards.size());
        for (int i = 0; i < pairs.size(); i++) {
            int[] pair = pairs.get(i);
            assertSame(made.get(i), Card.getCard(cards, ranks.get(pair[0]), suits.get(pair[1])));
        }
        assertEquals(chars.length * chars.length, cards.size());
        // the first card has the lowest chars and the last card has the highest chars
        assertEquals('\u0001', cards.firstElement().getRank().toChar());
        assertEquals('\u0001', cards.firstElement().getSuit().toChar());
        assertEquals('￿', cards.lastElement().getRank().toChar());
        assertEquals('￿', cards.lastElement().getSuit().toChar());
    }

    // ---------------- cards with the same chars, the left and right neighbours ----------------

    /**
     * a Vector with some cards before, a group of cards that all have the same chars, then some cards after
     */
    private static Vector<Card> layout(int before, List<Card> group, int after) {
        Vector<Card> cards = new Vector<Card>();
        Suit suit = new TestSuit("Filler", 1, 'm');
        for (int i = 0; i < before; i++) {
            // lower rank chars than the group
            cards.add(make(new TestRank("Before " + i, (char) ('A' + i)), suit));
        }
        cards.addAll(group);
        for (int i = 0; i < after; i++) {
            // higher rank chars than the group
            cards.add(make(new TestRank("After " + i, (char) ('a' + i)), suit));
        }
        assertSorted(cards);
        return cards;
    }

    private static List<Card> sameCharsGroup(Rank rank, int size) {
        List<Card> group = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            group.add(make(rank, new TestSuit("Same " + i, 10 + i, 'm')));
        }
        return group;
    }

    @Test
    public void testFindsEveryCardInAGroupWithTheSameChars() {
        // every size of group, with every number of cards before and after it, so the search lands on every
        // position in the group, and has to look left, right, or finds the card straight away
        Rank rank = new TestRank("Rank", 'M');
        int foundLeft = 0;
        int foundRight = 0;
        int foundAtMid = 0;
        for (int size = 1; size <= 9; size++) {
            for (int before = 0; before <= 6; before++) {
                for (int after = 0; after <= 6; after++) {
                    List<Card> group = sameCharsGroup(rank, size);
                    Vector<Card> cards = layout(before, group, after);
                    List<Card> copy = new ArrayList<>(cards);
                    for (Card card : group) {
                        int index = cards.indexOf(card);
                        int mid = firstMatchingMid(cards, card);
                        assertTrue("search should land in the group", mid >= before && mid < before + size);
                        if (index < mid) {
                            foundLeft++;
                        }
                        else if (index > mid) {
                            foundRight++;
                        }
                        else {
                            foundAtMid++;
                        }
                        assertSame("size=" + size + " before=" + before + " after=" + after + " index=" + index + " mid=" + mid, card, Card.getCard(cards, rank, card.getSuit()));
                        assertEquals("finding a card must not change the cards", copy, cards);
                    }
                }
            }
        }
        // make sure the test really did need to look both left and right of where the search landed
        assertTrue("found left " + foundLeft, foundLeft > 100);
        assertTrue("found right " + foundRight, foundRight > 100);
        assertTrue("found at mid " + foundAtMid, foundAtMid > 100);
    }

    @Test
    public void testFindsCardsWithTheSameCharsAtTheStartAndEnd() {
        // the left look must stop at index 0, and the right look must stop at the last card
        Rank rank = new TestRank("Rank", 'M');
        for (int size = 1; size <= 9; size++) {
            List<Card> onlyGroup = sameCharsGroup(rank, size);
            Vector<Card> cards = layout(0, onlyGroup, 0);
            for (Card card : onlyGroup) {
                assertSame(card, Card.getCard(cards, rank, card.getSuit()));
            }
            assertEquals(size, cards.size());
        }
    }

    @Test
    public void testAddsANewCardWithTheSameCharsAsAGroup() {
        // a new suit with the same char, so the search finds the group, does not find this card, and adds it in the group
        Rank rank = new TestRank("Rank", 'M');
        for (int size = 1; size <= 9; size++) {
            for (int before = 0; before <= 6; before++) {
                for (int after = 0; after <= 6; after++) {
                    List<Card> group = sameCharsGroup(rank, size);
                    Vector<Card> cards = layout(before, group, after);
                    Suit newSuit = new TestSuit("New", 99, 'm');
                    Card newCard = Card.getCard(cards, rank, newSuit);
                    assertSame(rank, newCard.getRank());
                    assertSame(newSuit, newCard.getSuit());
                    assertEquals(before + size + 1 + after, cards.size());
                    assertSorted(cards);
                    int index = cards.indexOf(newCard);
                    assertTrue("new card should be with the group", index >= before && index <= before + size);
                    // the new card and all the old ones are still found, and nothing else is added
                    assertSame(newCard, Card.getCard(cards, rank, newSuit));
                    for (Card card : group) {
                        assertSame(card, Card.getCard(cards, rank, card.getSuit()));
                    }
                    assertEquals(before + size + 1 + after, cards.size());
                }
            }
        }
    }

    @Test
    public void testGroupsNextToEachOther() {
        // groups with chars next to each other, the look left and right must stop at the end of its own group
        Vector<Card> cards = new Vector<Card>();
        List<Rank> ranks = Arrays.<Rank>asList(new TestRank("L", 'L'), new TestRank("M", 'M'), new TestRank("N", 'N'));
        List<Suit> suits = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            suits.add(new TestSuit("Same " + i, i, 'm'));
        }
        Map<Rank, Map<Suit, Card>> made = new IdentityHashMap<>();
        for (Suit suit : suits) {
            for (Rank rank : ranks) {
                made.computeIfAbsent(rank, k -> new IdentityHashMap<>()).put(suit, Card.getCard(cards, rank, suit));
            }
        }
        assertEquals(18, cards.size());
        assertSorted(cards);
        for (Rank rank : ranks) {
            for (Suit suit : suits) {
                assertSame(made.get(rank).get(suit), Card.getCard(cards, rank, suit));
            }
        }
        assertEquals(18, cards.size());
    }

    // ---------------- how many cards are looked at ----------------

    /**
     * counts how many cards are looked at, to check the search is a binary search,
     * and the look left and right stops at the end of the cards with the same chars
     */
    private static class CountingVector extends Vector<Card> {
        int reads;

        @Override
        public synchronized Card elementAt(int index) {
            reads++;
            return super.elementAt(index);
        }
    }

    private static int log2(int n) {
        return 32 - Integer.numberOfLeadingZeros(n);
    }

    @Test
    public void testOnlyLooksAtAFewCards() {
        // 1000 cards with different chars, finding any of them should only look at about log2(1000) = 10 cards
        CountingVector cards = new CountingVector();
        Suit suit = new TestSuit("Suit", 1, 'S');
        List<Rank> ranks = new ArrayList<>();
        for (int i = 0; i < 1000; i++) {
            Rank rank = new TestRank("Rank " + i, (char) (0x4000 + i));
            ranks.add(rank);
            Card.getCard(cards, rank, suit);
        }
        for (Rank rank : ranks) {
            cards.reads = 0;
            Card.getCard(cards, rank, suit);
            // the binary search, plus the card it finds is looked at again by the look left and right
            assertTrue("looked at " + cards.reads + " cards", cards.reads <= log2(1000) + 2);
        }
        // a card that is not there yet
        cards.reads = 0;
        Card.getCard(cards, new TestRank("New", (char) 0x4800), suit);
        assertTrue("looked at " + cards.reads + " cards", cards.reads <= log2(1000) + 1);
    }

    @Test
    public void testLookLeftAndRightStopsAtTheEndOfTheSameChars() {
        // a group of 5 cards with the same chars in the middle of 1000 other cards, finding one of the group
        // should look at the binary search, plus at most the group and the 1 card past each end of it
        Rank rank = new TestRank("Rank", (char) 0x4100);
        for (int position = 0; position <= 1000; position += 100) {
            CountingVector cards = new CountingVector();
            Suit filler = new TestSuit("Filler", 1, 'S');
            for (int i = 0; i < 1000; i++) {
                // chars below the group, then above it, so the group is at this position
                char c = (char) (i < position ? 0x3400 + i : 0x5000 + i);
                cards.add(make(new TestRank("Rank " + i, c), filler));
            }
            List<Card> group = sameCharsGroup(rank, 5);
            cards.addAll(position, group);
            assertSorted(cards);
            for (Card card : group) {
                cards.reads = 0;
                assertSame(card, Card.getCard(cards, rank, card.getSuit()));
                assertTrue("position " + position + " looked at " + cards.reads + " cards", cards.reads <= log2(cards.size()) + group.size() + 2);
            }
            // a new card with the same chars, the look left and right goes over the whole group and must then stop
            cards.reads = 0;
            int size = cards.size();
            Card.getCard(cards, rank, new TestSuit("New", 99, 'm'));
            assertEquals(size + 1, cards.size());
            assertTrue("position " + position + " looked at " + cards.reads + " cards to add a card", cards.reads <= log2(size) + group.size() + 2);
        }
    }

    // ---------------- random ----------------

    @Test
    public void testRandomLookupsAgainstAReferenceMap() {
        // many ranks and suits, with lots of shared chars, looked up in a random order many times,
        // checked against a simple map that is known to be right
        for (long seed = 0; seed < 20; seed++) {
            Random random = new Random(seed);
            List<Rank> ranks = new ArrayList<>();
            List<Suit> suits = new ArrayList<>();
            for (int i = 0; i < 12; i++) {
                // only a few different chars, so many ranks and suits share chars
                ranks.add(new TestRank("Rank " + i, (char) ('A' + random.nextInt(4))));
                suits.add(new TestSuit("Suit " + i, i, (char) ('a' + random.nextInt(4))));
            }
            Vector<Card> cards = new Vector<Card>();
            Map<Rank, Map<Suit, Card>> expected = new IdentityHashMap<>();
            int distinct = 0;
            for (int i = 0; i < 3000; i++) {
                Rank rank = ranks.get(random.nextInt(ranks.size()));
                Suit suit = suits.get(random.nextInt(suits.size()));
                int sizeBefore = cards.size();
                Card card = Card.getCard(cards, rank, suit);
                assertSame(rank, card.getRank());
                assertSame(suit, card.getSuit());
                Map<Suit, Card> bySuit = expected.computeIfAbsent(rank, k -> new IdentityHashMap<>());
                Card previous = bySuit.get(suit);
                if (previous == null) {
                    bySuit.put(suit, card);
                    distinct++;
                    assertEquals("a new card should be added once", sizeBefore + 1, cards.size());
                    assertSorted(cards);
                }
                else {
                    assertSame("seed " + seed + " lookup " + i, previous, card);
                    assertEquals("finding a card must not add one", sizeBefore, cards.size());
                }
            }
            assertEquals(distinct, cards.size());
            assertEquals("no card is in the Vector twice", distinct, new HashSet<>(cards).size());
        }
    }

    // ---------------- the real cache, with many threads ----------------

    @Test
    public void testManyThreadsWithSharedCharsInTheRealCache() throws Exception {
        // the public method, with ranks and suits that share chars, looked up by many threads at the same time in random orders
        final List<Rank> ranks = new ArrayList<>();
        final List<Suit> suits = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            ranks.add(new TestRank("Threads Rank " + i, (char) ('一' + i % 2)));
            suits.add(new TestSuit("Threads Suit " + i, i, (char) ('一' + i % 3)));
        }
        int threads = 12;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            final CountDownLatch start = new CountDownLatch(1);
            List<Future<Card[][]>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final long seed = t;
                futures.add(executor.submit(() -> {
                    start.await();
                    Random random = new Random(seed);
                    Card[][] seen = new Card[ranks.size()][suits.size()];
                    for (int i = 0; i < 5000; i++) {
                        int r = random.nextInt(ranks.size());
                        int s = random.nextInt(suits.size());
                        Card card = Card.getCardByRankSuit(ranks.get(r), suits.get(s));
                        if (card.getRank() != ranks.get(r) || card.getSuit() != suits.get(s)) {
                            throw new AssertionError("wrong card " + card.toDisplayString());
                        }
                        if (seen[r][s] == null) {
                            seen[r][s] = card;
                        }
                        else if (seen[r][s] != card) {
                            throw new AssertionError("different instance for " + card.toDisplayString());
                        }
                    }
                    return seen;
                }));
            }
            start.countDown();
            Card[][] all = new Card[ranks.size()][suits.size()];
            for (Future<Card[][]> future : futures) {
                Card[][] seen = future.get();
                for (int r = 0; r < ranks.size(); r++) {
                    for (int s = 0; s < suits.size(); s++) {
                        if (seen[r][s] != null) {
                            if (all[r][s] == null) {
                                all[r][s] = seen[r][s];
                            }
                            assertSame("every thread should get the same card", all[r][s], seen[r][s]);
                        }
                    }
                }
            }
            Set<Card> distinct = new HashSet<>();
            for (int r = 0; r < ranks.size(); r++) {
                for (int s = 0; s < suits.size(); s++) {
                    assertSame(all[r][s], Card.getCardByRankSuit(ranks.get(r), suits.get(s)));
                    distinct.add(all[r][s]);
                }
            }
            assertEquals("every rank and suit has its own card", ranks.size() * suits.size(), distinct.size());
        }
        finally {
            executor.shutdown();
        }
    }

    // ---------------- more ways to try and break it ----------------

    @Test
    public void testCustomCardsWithTheStandardCharsInTheRealCache() {
        // another game uses the same chars as the standard ranks and suits, the standard cards must not change
        Card aceOfSpades = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
        Card kingOfHearts = Card.getCardByRankSuit(Rank.KING, Suit.HEARTS);
        List<Rank> ranks = new ArrayList<>();
        List<Suit> suits = new ArrayList<>();
        for (Rank rank : Rank.THIRTEEN_RANKS) {
            ranks.add(new TestRank("Fake " + rank, rank.toChar()));
        }
        for (Suit suit : Suit.FOUR_SUITS) {
            suits.add(new TestSuit("Fake " + suit, suit.toInt(), suit.toChar()));
        }
        Set<Card> fakes = new HashSet<>();
        // fake ranks with real suits, real ranks with fake suits, and fake with fake
        for (int r = 0; r < 13; r++) {
            for (int s = 0; s < 4; s++) {
                fakes.add(Card.getCardByRankSuit(ranks.get(r), Suit.FOUR_SUITS[s]));
                fakes.add(Card.getCardByRankSuit(Rank.THIRTEEN_RANKS[r], suits.get(s)));
                fakes.add(Card.getCardByRankSuit(ranks.get(r), suits.get(s)));
            }
        }
        assertEquals("every fake card is a different card", 3 * 52, fakes.size());
        for (Suit suit : Suit.FOUR_SUITS) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                Card card = Card.getCardByRankSuit(rank, suit);
                assertFalse("a standard card was mixed up with a fake one: " + card.toDisplayString(), fakes.contains(card));
                assertSame(rank, card.getRank());
                assertSame(suit, card.getSuit());
                assertSame(card, Card.valueOf(card.toString()));
            }
        }
        assertSame(aceOfSpades, Card.valueOf("AS"));
        assertSame(kingOfHearts, Card.valueOf("KH"));
        // and the fakes are still found too
        for (Card fake : fakes) {
            assertSame(fake, Card.getCardByRankSuit(fake.getRank(), fake.getSuit()));
        }
    }

    @Test
    public void testManyThreadsAddingNewCardsAtTheSameTime() throws Exception {
        // every thread adds lots of new cards with shared chars at the same time, while other threads look up standard cards,
        // so cards are inserted all over the real cache while it is being searched
        final int threads = 8;
        final List<Rank> ranks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ranks.add(new TestRank("Storm Rank " + i, (char) ('\u5000' + i % 3)));
        }
        final List<List<Suit>> suitsPerThread = new ArrayList<>();
        for (int t = 0; t < threads; t++) {
            List<Suit> suits = new ArrayList<>();
            for (int i = 0; i < 20; i++) {
                suits.add(new TestSuit("Storm Suit " + t + " " + i, i, (char) ('\u5000' + i % 2)));
            }
            suitsPerThread.add(suits);
        }
        final Map<String, Card> standard = new java.util.HashMap<>();
        for (Suit suit : Suit.FOUR_SUITS) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                Card card = Card.getCardByRankSuit(rank, suit);
                standard.put(card.toString(), card);
            }
        }
        ExecutorService executor = Executors.newFixedThreadPool(threads * 2);
        try {
            final CountDownLatch start = new CountDownLatch(1);
            List<Future<Card[][]>> adders = new ArrayList<>();
            List<Future<?>> readers = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final List<Suit> suits = suitsPerThread.get(t);
                final long seed = t;
                adders.add(executor.submit(() -> {
                    start.await();
                    Card[][] made = new Card[ranks.size()][suits.size()];
                    List<int[]> order = new ArrayList<>();
                    for (int r = 0; r < ranks.size(); r++) {
                        for (int s = 0; s < suits.size(); s++) {
                            order.add(new int[] {r, s});
                        }
                    }
                    Collections.shuffle(order, new Random(seed));
                    for (int[] pair : order) {
                        made[pair[0]][pair[1]] = Card.getCardByRankSuit(ranks.get(pair[0]), suits.get(pair[1]));
                    }
                    return made;
                }));
                readers.add(executor.submit(() -> {
                    start.await();
                    for (int i = 0; i < 2000; i++) {
                        for (Card card : standard.values()) {
                            if (Card.getCardByRankSuit(card.getRank(), card.getSuit()) != card) {
                                throw new AssertionError("standard card changed: " + card);
                            }
                        }
                    }
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> reader : readers) {
                reader.get();
            }
            Set<Card> all = new HashSet<>();
            for (int t = 0; t < threads; t++) {
                Card[][] made = adders.get(t).get();
                List<Suit> suits = suitsPerThread.get(t);
                for (int r = 0; r < ranks.size(); r++) {
                    for (int s = 0; s < suits.size(); s++) {
                        Card card = made[r][s];
                        assertSame(ranks.get(r), card.getRank());
                        assertSame(suits.get(s), card.getSuit());
                        assertSame("found again after the storm", card, Card.getCardByRankSuit(ranks.get(r), suits.get(s)));
                        all.add(card);
                    }
                }
            }
            assertEquals("every new card is a different card", threads * ranks.size() * 20, all.size());
        }
        finally {
            executor.shutdown();
        }
    }

    @Test
    public void testAVeryLargeGroupWithTheSameChars() {
        // 300 suits with the same char, the look left and right must find every card, and still stop at the group ends
        Rank rank = new TestRank("Rank", 'M');
        List<Card> group = sameCharsGroup(rank, 300);
        CountingVector cards = new CountingVector();
        cards.addAll(layout(5, new ArrayList<Card>(), 5));
        cards.addAll(5, group);
        assertSorted(cards);
        for (Card card : group) {
            cards.reads = 0;
            assertSame(card, Card.getCard(cards, rank, card.getSuit()));
            assertTrue("looked at " + cards.reads + " cards", cards.reads <= log2(cards.size()) + group.size() + 2);
        }
        assertEquals(310, cards.size());
        // and a new one is added in the group
        Card newCard = Card.getCard(cards, rank, new TestSuit("New", 999, 'm'));
        assertEquals(311, cards.size());
        assertSorted(cards);
        int index = cards.indexOf(newCard);
        assertTrue(index >= 5 && index <= 305);
    }

    @Test
    public void testAddingBetweenGroupsWithNextChars() {
        // groups for 'B' and 'D', then cards for 'A', 'C' and 'E' must go before, between and after them,
        // and cards for 'B' and 'D' with new suits must go in their own group
        Vector<Card> cards = new Vector<Card>();
        Rank b = new TestRank("B", 'B');
        Rank d = new TestRank("D", 'D');
        List<Card> bGroup = sameCharsGroup(b, 4);
        List<Card> dGroup = sameCharsGroup(d, 4);
        cards.addAll(bGroup);
        cards.addAll(dGroup);
        assertSorted(cards);
        Suit suit = new TestSuit("Suit", 1, 'm');
        Card a = Card.getCard(cards, new TestRank("A", 'A'), suit);
        Card c = Card.getCard(cards, new TestRank("C", 'C'), suit);
        Card e = Card.getCard(cards, new TestRank("E", 'E'), suit);
        Card newB = Card.getCard(cards, b, new TestSuit("New B", 50, 'm'));
        Card newD = Card.getCard(cards, d, new TestSuit("New D", 51, 'm'));
        assertSorted(cards);
        assertEquals(13, cards.size());
        assertSame(a, cards.firstElement());
        assertSame(e, cards.lastElement());
        assertEquals("C goes between the 5 B cards and the 5 D cards", 6, cards.indexOf(c));
        assertTrue(cards.indexOf(newB) >= 1 && cards.indexOf(newB) <= 5);
        assertTrue(cards.indexOf(newD) >= 7 && cards.indexOf(newD) <= 11);
        for (Card card : bGroup) {
            assertSame(card, Card.getCard(cards, b, card.getSuit()));
        }
        for (Card card : dGroup) {
            assertSame(card, Card.getCard(cards, d, card.getSuit()));
        }
        assertEquals(13, cards.size());
    }
}
