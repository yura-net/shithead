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
import java.util.concurrent.Callable;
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

    private interface ThreadTask<T> {
        T run(int thread) throws Exception;
    }

    /**
     * runs the task on many threads, all starting at the same time
     * @return what each thread returned
     */
    private static <T> List<T> runAtTheSameTime(int threads, final ThreadTask<T> task) throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        try {
            final CountDownLatch start = new CountDownLatch(1);
            List<Future<T>> futures = new ArrayList<>();
            for (int t = 0; t < threads; t++) {
                final int thread = t;
                futures.add(executor.submit(new Callable<T>() {
                    @Override
                    public T call() throws Exception {
                        start.await();
                        return task.run(thread);
                    }
                }));
            }
            start.countDown();
            List<T> results = new ArrayList<>();
            for (Future<T> future : futures) {
                results.add(future.get());
            }
            return results;
        }
        finally {
            executor.shutdown();
        }
    }

    // ---------------- simple cases ----------------

    @Test
    public void testAddAndFindKeepsTheCardsSorted() {
        Vector<Card> cards = new Vector<Card>();
        Rank a = new TestRank("A", 'A');
        Rank b = new TestRank("B", 'B');
        Suit x = new TestSuit("X", 1, 'X');
        Suit y = new TestSuit("Y", 2, 'Y');
        Card by = Card.getCard(cards, b, y);
        assertEquals(1, cards.size());
        assertSame(b, by.getRank());
        assertSame(y, by.getSuit());
        // finding it again does not make another card
        assertSame(by, Card.getCard(cards, b, y));
        assertEquals(1, cards.size());
        // sorted by rank char then suit char, even when added in the opposite order
        Card bx = Card.getCard(cards, b, x);
        Card ay = Card.getCard(cards, a, y);
        Card ax = Card.getCard(cards, a, x);
        assertEquals(Arrays.asList(ax, ay, bx, by), cards);
        // added at the start and the end
        Card first = Card.getCard(cards, new TestRank("0", '0'), x);
        Card last = Card.getCard(cards, new TestRank("Z", 'Z'), x);
        assertEquals(Arrays.asList(first, ax, ay, bx, by, last), cards);
    }

    @Test
    public void testSameRankCharOrSameSuitCharIsADifferentCard() {
        // ranks and suits with the same char, and with different chars, every mix is a different card
        Vector<Card> cards = new Vector<Card>();
        List<Rank> ranks = Arrays.<Rank>asList(new TestRank("R1", 'R'), new TestRank("R2", 'R'), new TestRank("Q", 'Q'));
        List<Suit> suits = Arrays.<Suit>asList(new TestSuit("S1", 1, 'S'), new TestSuit("S2", 2, 'S'), new TestSuit("T", 3, 'T'));
        List<Card> made = new ArrayList<>();
        for (Rank rank : ranks) {
            for (Suit suit : suits) {
                made.add(Card.getCard(cards, rank, suit));
            }
        }
        assertEquals(9, new HashSet<>(made).size());
        int i = 0;
        for (Rank rank : ranks) {
            for (Suit suit : suits) {
                assertSame(made.get(i++), Card.getCard(cards, rank, suit));
            }
        }
        assertEquals(9, cards.size());
        assertSorted(cards);
    }

    @Test
    public void testExtremeChars() {
        // the lowest and highest chars that can be used, so the compare can not overflow or get the sign wrong
        char[] chars = {(char) 0x0001, '0', 'A', 'z', (char) 0x007F, (char) 0x00FF, (char) 0x7FFF, (char) 0x8000, (char) 0xFFFE, (char) 0xFFFF};
        Vector<Card> cards = new Vector<Card>();
        List<Rank> ranks = new ArrayList<>();
        List<Suit> suits = new ArrayList<>();
        List<int[]> pairs = new ArrayList<>();
        for (int i = 0; i < chars.length; i++) {
            ranks.add(new TestRank("Rank " + i, chars[i]));
            suits.add(new TestSuit("Suit " + i, i, chars[i]));
            for (int j = 0; j < chars.length; j++) {
                pairs.add(new int[] {i, j});
            }
        }
        // add them in a random order
        Collections.shuffle(pairs, new Random(7));
        List<Card> made = new ArrayList<>();
        for (int[] pair : pairs) {
            made.add(Card.getCard(cards, ranks.get(pair[0]), suits.get(pair[1])));
            assertSorted(cards);
        }
        for (int i = 0; i < pairs.size(); i++) {
            assertSame(made.get(i), Card.getCard(cards, ranks.get(pairs.get(i)[0]), suits.get(pairs.get(i)[1])));
        }
        assertEquals(chars.length * chars.length, cards.size());
        // the first card has the lowest chars and the last card has the highest chars
        assertEquals(0x0001, cards.firstElement().getRank().toChar());
        assertEquals(0x0001, cards.firstElement().getSuit().toChar());
        assertEquals(0xFFFF, cards.lastElement().getRank().toChar());
        assertEquals(0xFFFF, cards.lastElement().getSuit().toChar());
    }

    // ---------------- cards with the same chars, the left and right neighbours ----------------

    @Test
    public void testGroupsOfCardsWithTheSameChars() {
        // every size of group, with every number of cards before and after it (including none), so the search lands on every
        // position in the group, and has to look left, right, or finds the card straight away,
        // then a new card with the same chars is added, so the search finds the group but not the card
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
                        assertSame("size=" + size + " before=" + before + " after=" + after + " index=" + index + " mid=" + mid,
                                card, Card.getCard(cards, rank, card.getSuit()));
                        assertEquals("finding a card must not change the cards", copy, cards);
                    }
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
        // make sure the test really did need to look both left and right of where the search landed
        assertTrue("found left " + foundLeft, foundLeft > 100);
        assertTrue("found right " + foundRight, foundRight > 100);
        assertTrue("found at mid " + foundAtMid, foundAtMid > 100);
    }

    @Test
    public void testGroupsNextToEachOther() {
        // groups for 'B', 'C' and 'D' made in a mixed up order, so the look left and right must stop at the end of its own group,
        // then cards for 'A' and 'E' must go before and after them, and new cards for each group must go in their own group
        Vector<Card> cards = new Vector<Card>();
        List<Rank> ranks = Arrays.<Rank>asList(new TestRank("B", 'B'), new TestRank("C", 'C'), new TestRank("D", 'D'));
        Map<Rank, Map<Suit, Card>> made = new IdentityHashMap<>();
        for (int i = 0; i < 4; i++) {
            Suit suit = new TestSuit("Same " + i, i, 'm');
            for (Rank rank : ranks) {
                made.computeIfAbsent(rank, k -> new IdentityHashMap<>()).put(suit, Card.getCard(cards, rank, suit));
            }
        }
        Suit suit = new TestSuit("Suit", 1, 'm');
        Card a = Card.getCard(cards, new TestRank("A", 'A'), suit);
        Card e = Card.getCard(cards, new TestRank("E", 'E'), suit);
        for (Rank rank : ranks) {
            made.get(rank).put(suit, Card.getCard(cards, rank, suit));
        }
        assertEquals(17, cards.size());
        assertSorted(cards);
        assertSame(a, cards.firstElement());
        assertSame(e, cards.lastElement());
        for (int r = 0; r < ranks.size(); r++) {
            for (Map.Entry<Suit, Card> entry : made.get(ranks.get(r)).entrySet()) {
                int index = cards.indexOf(entry.getValue());
                assertTrue("each group of 5 cards is in its own place", index >= 1 + r * 5 && index < 1 + (r + 1) * 5);
                assertSame(entry.getValue(), Card.getCard(cards, ranks.get(r), entry.getKey()));
            }
        }
        assertEquals(17, cards.size());
    }

    // ---------------- how many cards are looked at ----------------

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
        // a group of cards with the same chars at different places in 1000 other cards, finding one of the group
        // should look at the binary search, plus at most the group and the 1 card past each end of it
        Rank rank = new TestRank("Rank", (char) 0x4100);
        Suit filler = new TestSuit("Filler", 1, 'S');
        for (int groupSize : new int[] {5, 300}) {
            for (int position = 0; position <= 1000; position += 100) {
                CountingVector cards = new CountingVector();
                for (int i = 0; i < 1000; i++) {
                    // chars below the group, then above it, so the group is at this position
                    cards.add(make(new TestRank("Rank " + i, (char) (i < position ? 0x3400 + i : 0x5000 + i)), filler));
                }
                List<Card> group = sameCharsGroup(rank, groupSize);
                cards.addAll(position, group);
                assertSorted(cards);
                for (Card card : group) {
                    cards.reads = 0;
                    assertSame(card, Card.getCard(cards, rank, card.getSuit()));
                    assertTrue("position " + position + " looked at " + cards.reads + " cards", cards.reads <= log2(cards.size()) + groupSize + 2);
                }
                // a new card with the same chars, the look left and right goes over the whole group and must then stop
                cards.reads = 0;
                int size = cards.size();
                Card newCard = Card.getCard(cards, rank, new TestSuit("New", 999, 'm'));
                assertTrue("position " + position + " looked at " + cards.reads + " cards to add a card", cards.reads <= log2(size) + groupSize + 2);
                assertEquals(size + 1, cards.size());
                assertSorted(cards);
                int index = cards.indexOf(newCard);
                assertTrue("new card should be with the group", index >= position && index <= position + groupSize);
            }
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
                Card previous = expected.computeIfAbsent(rank, k -> new IdentityHashMap<>()).putIfAbsent(suit, card);
                if (previous == null) {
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

    // ---------------- the real cache ----------------

    @Test
    public void testCustomCardsWithTheStandardCharsInTheRealCache() {
        // another game uses the same chars as the standard ranks and suits, the standard cards must not change
        Card aceOfSpades = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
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
        // and the fakes are still found too
        for (Card fake : fakes) {
            assertSame(fake, Card.getCardByRankSuit(fake.getRank(), fake.getSuit()));
        }
    }

    @Test
    public void testManyThreadsMakingTheSameNewCard() throws Exception {
        // a new suit each time, so its card does not exist yet and all the threads try to make the same new card at once
        for (int round = 0; round < 200; round++) {
            final Suit suit = new TestSuit("Concurrent " + round, 100 + round, 'Z');
            List<Card> cards = runAtTheSameTime(16, thread -> Card.getCardByRankSuit(Rank.ACE, suit));
            assertSame(suit, cards.get(0).getSuit());
            for (Card card : cards) {
                assertSame("all threads should get the same card", cards.get(0), card);
            }
        }
    }

    @Test
    public void testManyThreadsWithSharedChars() throws Exception {
        // ranks and suits that share chars, looked up by many threads at the same time in random orders
        final List<Rank> ranks = new ArrayList<>();
        final List<Suit> suits = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            ranks.add(new TestRank("Threads Rank " + i, (char) (0x4E00 + i % 2)));
            suits.add(new TestSuit("Threads Suit " + i, i, (char) (0x4E00 + i % 3)));
        }
        List<Card[][]> results = runAtTheSameTime(12, thread -> {
            Random random = new Random(thread);
            Card[][] seen = new Card[ranks.size()][suits.size()];
            for (int i = 0; i < 5000; i++) {
                int r = random.nextInt(ranks.size());
                int s = random.nextInt(suits.size());
                Card card = Card.getCardByRankSuit(ranks.get(r), suits.get(s));
                if (card.getRank() != ranks.get(r) || card.getSuit() != suits.get(s) || (seen[r][s] != null && seen[r][s] != card)) {
                    throw new AssertionError("wrong card or a different instance for " + card.toDisplayString());
                }
                seen[r][s] = card;
            }
            return seen;
        });
        Set<Card> distinct = new HashSet<>();
        for (int r = 0; r < ranks.size(); r++) {
            for (int s = 0; s < suits.size(); s++) {
                Card card = Card.getCardByRankSuit(ranks.get(r), suits.get(s));
                for (Card[][] seen : results) {
                    assertTrue("every thread should get the same card", seen[r][s] == null || seen[r][s] == card);
                }
                distinct.add(card);
            }
        }
        assertEquals("every rank and suit has its own card", ranks.size() * suits.size(), distinct.size());
    }

    @Test
    public void testManyThreadsAddingNewCardsAtTheSameTime() throws Exception {
        // half the threads add lots of new cards with shared chars at the same time, while the other half look up standard cards,
        // so cards are inserted all over the real cache while it is being searched
        final List<Rank> ranks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ranks.add(new TestRank("Storm Rank " + i, (char) (0x5000 + i % 3)));
        }
        final List<Card> standard = new Deck().getCards();
        List<Card[][]> results = runAtTheSameTime(16, thread -> {
            if (thread % 2 == 1) {
                for (int i = 0; i < 2000; i++) {
                    for (Card card : standard) {
                        if (Card.getCardByRankSuit(card.getRank(), card.getSuit()) != card) {
                            throw new AssertionError("standard card changed: " + card);
                        }
                    }
                }
                return null;
            }
            List<Suit> suits = new ArrayList<>();
            List<int[]> order = new ArrayList<>();
            for (int s = 0; s < 20; s++) {
                suits.add(new TestSuit("Storm Suit " + thread + " " + s, s, (char) (0x5000 + s % 2)));
                for (int r = 0; r < ranks.size(); r++) {
                    order.add(new int[] {r, s});
                }
            }
            Collections.shuffle(order, new Random(thread));
            Card[][] made = new Card[ranks.size()][suits.size()];
            for (int[] pair : order) {
                Card card = Card.getCardByRankSuit(ranks.get(pair[0]), suits.get(pair[1]));
                if (card.getRank() != ranks.get(pair[0]) || card.getSuit() != suits.get(pair[1])) {
                    throw new AssertionError("wrong card " + card.toDisplayString());
                }
                made[pair[0]][pair[1]] = card;
            }
            return made;
        });
        Set<Card> all = new HashSet<>();
        for (Card[][] made : results) {
            if (made != null) {
                for (int r = 0; r < ranks.size(); r++) {
                    for (Card card : made[r]) {
                        assertSame(ranks.get(r), card.getRank());
                        assertSame("found again after the storm", card, Card.getCardByRankSuit(card.getRank(), card.getSuit()));
                        all.add(card);
                    }
                }
            }
        }
        assertEquals("every new card is a different card", 8 * ranks.size() * 20, all.size());
    }
}
