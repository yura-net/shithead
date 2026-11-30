package net.yura.cardsengine;

import org.junit.AfterClass;
import org.junit.BeforeClass;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.Timeout;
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
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import static org.junit.Assert.*;

/**
 * Tests for how cards are found and made, see {@link Card#getCard(Vector, Rank, Suit)}.
 * Cards are kept in a Vector sorted by rank char then suit char and found with a binary search,
 * when the search finds a card with the same chars it has to look at the cards next to it (left and right)
 * for the exact rank and suit, as 2 games can use the same chars.
 * Most tests use their own Vector and their own ranks and suits, so they do not depend on any other test.
 *
 * @author Claude (Anthropic)
 */
public class CardLookupTest {

    // a bug in the search can make it loop forever, this makes the test fail instead
    @Rule
    public final Timeout timeout = Timeout.seconds(60);

    private static final int THREADS = 16;
    private static ExecutorService executor;

    @BeforeClass
    public static void startThreads() {
        executor = Executors.newFixedThreadPool(THREADS);
    }

    @AfterClass
    public static void stopThreads() {
        executor.shutdownNow();
    }

    private interface ThreadTask<T> {
        T run(int thread) throws Exception;
    }

    /**
     * runs the task on all the threads, all starting at the same time
     * @return what each thread returned
     */
    private static <T> List<T> runAtTheSameTime(final ThreadTask<T> task) throws Exception {
        final CountDownLatch start = new CountDownLatch(1);
        List<Future<T>> futures = new ArrayList<>();
        for (int t = 0; t < THREADS; t++) {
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
            try {
                results.add(future.get(30, TimeUnit.SECONDS));
            }
            catch (ExecutionException ex) {
                // show the assertion that failed in the thread, not the ExecutionException
                if (ex.getCause() instanceof Error) {
                    throw (Error) ex.getCause();
                }
                throw ex;
            }
        }
        return results;
    }

    private static void assertSorted(Vector<Card> cards) {
        for (int i = 1; i < cards.size(); i++) {
            // the message is only made when it fails, as making it every time is slow for big Vectors
            if (Card.compare(cards.get(i - 1), cards.get(i).getRank(), cards.get(i).getSuit()) > 0) {
                fail("not sorted at " + i + ": " + cards.get(i - 1).toDisplayString() + " then " + cards.get(i).toDisplayString());
            }
        }
    }

    /**
     * checks looking up the rank and suit of the card finds this card, and not a different card with the same chars
     */
    private static void assertFound(Vector<Card> cards, Card card) {
        Card found = Card.getCard(cards, card.getRank(), card.getSuit());
        if (found != card) {
            fail("looked for " + card.toDisplayString() + " but found " + found.toDisplayString());
        }
    }

    /**
     * makes a card for a test rank and suit, using a Vector that is only used here, so it never goes in the real cache
     */
    private static Card make(Rank rank, Suit suit) {
        return Card.getCard(new Vector<Card>(), rank, suit);
    }

    /**
     * a Vector with some cards before, a group of cards that all have the same chars, then some cards after
     */
    private static Vector<Card> layout(int before, List<Card> group, int after) {
        Vector<Card> cards = new Vector<Card>();
        Suit suit = new ExtraSuit("Filler", 1, 'm');
        for (int i = 0; i < before; i++) {
            // lower rank chars than the group
            cards.add(make(new ExtraRank("Before " + i, (char) ('A' + i)), suit));
        }
        cards.addAll(group);
        for (int i = 0; i < after; i++) {
            // higher rank chars than the group
            cards.add(make(new ExtraRank("After " + i, (char) ('a' + i)), suit));
        }
        assertSorted(cards);
        return cards;
    }

    private static List<Card> sameCharsGroup(Rank rank, int size) {
        List<Card> group = new ArrayList<>();
        for (int i = 0; i < size; i++) {
            group.add(make(rank, new ExtraSuit("Same " + i, 10 + i, 'm')));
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

        @Override
        public synchronized Card get(int index) {
            reads++;
            return super.get(index);
        }
    }

    /**
     * @return the number of bits in n, which is floor(log2(n)) + 1, the most cards a binary search over n cards looks at
     */
    private static int bitLength(int n) {
        return 32 - Integer.numberOfLeadingZeros(n);
    }

    // ---------------- simple cases ----------------

    @Test
    public void testAddAndFindKeepsTheCardsSorted() {
        Vector<Card> cards = new Vector<Card>();
        Rank a = new ExtraRank("A", 'A');
        Rank b = new ExtraRank("B", 'B');
        Suit x = new ExtraSuit("X", 1, 'X');
        Suit y = new ExtraSuit("Y", 2, 'Y');
        Card by = Card.getCard(cards, b, y);
        assertEquals(1, cards.size());
        assertSame(b, by.getRank());
        assertSame(y, by.getSuit());
        // finding it again does not make another card
        assertFound(cards, by);
        assertEquals(1, cards.size());
        // sorted by rank char then suit char, even when added in the opposite order
        Card bx = Card.getCard(cards, b, x);
        Card ay = Card.getCard(cards, a, y);
        Card ax = Card.getCard(cards, a, x);
        assertEquals(Arrays.asList(ax, ay, bx, by), cards);
        // added at the start and the end
        Card first = Card.getCard(cards, new ExtraRank("0", '0'), x);
        Card last = Card.getCard(cards, new ExtraRank("Z", 'Z'), x);
        assertEquals(Arrays.asList(first, ax, ay, bx, by, last), cards);
    }

    @Test
    public void testExtremeChars() {
        // the lowest and highest chars, so the compare can not overflow or get the sign wrong
        char[] chars = {(char) 0x0000, '0', 'A', 'z', (char) 0x007F, (char) 0x00FF, (char) 0x7FFF, (char) 0x8000, (char) 0xFFFE, (char) 0xFFFF};
        Vector<Card> cards = new Vector<Card>();
        List<Rank> ranks = new ArrayList<>();
        List<Suit> suits = new ArrayList<>();
        List<int[]> pairs = new ArrayList<>();
        for (int i = 0; i < chars.length; i++) {
            ranks.add(new ExtraRank("Rank " + i, chars[i]));
            suits.add(new ExtraSuit("Suit " + i, i, chars[i]));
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
        for (Card card : made) {
            assertFound(cards, card);
        }
        assertEquals(chars.length * chars.length, cards.size());
        // the first card has the lowest chars and the last card has the highest chars
        assertEquals(0x0000, cards.firstElement().getRank().toChar());
        assertEquals(0x0000, cards.firstElement().getSuit().toChar());
        assertEquals(0xFFFF, cards.lastElement().getRank().toChar());
        assertEquals(0xFFFF, cards.lastElement().getSuit().toChar());
    }

    // ---------------- cards with the same chars, the left and right neighbours ----------------

    @Test
    public void testGroupsOfCardsWithTheSameChars() {
        // every size of group, with every number of cards before and after it (including none), so the search lands on every
        // position in the group, and has to look left, right, or finds the card straight away,
        // then a new card with the same chars is added, so the search finds the group but not the card
        Rank rank = new ExtraRank("Rank", 'M');
        for (int size = 1; size <= 9; size++) {
            for (int before = 0; before <= 6; before++) {
                for (int after = 0; after <= 6; after++) {
                    try {
                        assertGroup(rank, size, before, after);
                    }
                    catch (AssertionError ex) {
                        throw new AssertionError("group of " + size + " with " + before + " cards before and " + after + " after: " + ex.getMessage(), ex);
                    }
                }
            }
        }
    }

    /**
     * a group of cards with the same chars, every card in it is found, and a new card with the same chars is added to it
     */
    private static void assertGroup(Rank rank, int size, int before, int after) {
        List<Card> group = sameCharsGroup(rank, size);
        Vector<Card> cards = layout(before, group, after);
        List<Card> copy = new ArrayList<>(cards);
        for (Card card : group) {
            assertFound(cards, card);
        }
        assertEquals("finding a card must not change the cards", copy, cards);
        Suit newSuit = new ExtraSuit("New", 99, 'm');
        Card newCard = Card.getCard(cards, rank, newSuit);
        assertSame(rank, newCard.getRank());
        assertSame(newSuit, newCard.getSuit());
        assertEquals(before + size + 1 + after, cards.size());
        assertSorted(cards);
        int index = cards.indexOf(newCard);
        assertTrue("new card should be with the group", index >= before && index <= before + size);
        // the new card and all the old ones are still found, and nothing else is added
        assertFound(cards, newCard);
        for (Card card : group) {
            assertFound(cards, card);
        }
        assertEquals(before + size + 1 + after, cards.size());
    }

    @Test
    public void testGroupsNextToEachOther() {
        // groups for 'B', 'C' and 'D' made in a mixed up order, so the look left and right must stop at the end of its own group,
        // then cards for 'A' and 'E' must go before and after them, and new cards for each group must go in their own group
        Vector<Card> cards = new Vector<Card>();
        List<Rank> ranks = Arrays.<Rank>asList(new ExtraRank("B", 'B'), new ExtraRank("C", 'C'), new ExtraRank("D", 'D'));
        Map<Rank, List<Card>> made = new IdentityHashMap<>();
        for (int i = 0; i < 4; i++) {
            Suit suit = new ExtraSuit("Same " + i, i, 'm');
            for (Rank rank : ranks) {
                made.computeIfAbsent(rank, k -> new ArrayList<>()).add(Card.getCard(cards, rank, suit));
            }
        }
        Suit suit = new ExtraSuit("Suit", 1, 'm');
        Card a = Card.getCard(cards, new ExtraRank("A", 'A'), suit);
        Card e = Card.getCard(cards, new ExtraRank("E", 'E'), suit);
        for (Rank rank : ranks) {
            made.get(rank).add(Card.getCard(cards, rank, suit));
        }
        assertEquals(17, cards.size());
        assertSorted(cards);
        assertSame(a, cards.firstElement());
        assertSame(e, cards.lastElement());
        for (int r = 0; r < ranks.size(); r++) {
            for (Card card : made.get(ranks.get(r))) {
                int index = cards.indexOf(card);
                assertTrue("each group of 5 cards is in its own place", index >= 1 + r * 5 && index < 1 + (r + 1) * 5);
                assertFound(cards, card);
            }
        }
        assertEquals(17, cards.size());
    }

    // ---------------- how many cards are looked at ----------------

    @Test
    public void testOnlyLooksAtAFewCards() {
        // 1000 cards with different chars, finding any of them should only look at about log2(1000) = 10 cards
        CountingVector cards = new CountingVector();
        Suit suit = new ExtraSuit("Suit", 1, 'S');
        for (int i = 0; i < 1000; i++) {
            Card.getCard(cards, new ExtraRank("Rank " + i, (char) (0x4000 + i)), suit);
        }
        for (Card card : new ArrayList<>(cards)) {
            cards.reads = 0;
            assertFound(cards, card);
            // the binary search, plus the card it finds is looked at again by the look left and right
            assertTrue("looked at " + cards.reads + " cards", cards.reads <= bitLength(1000) + 2);
        }
        // a card that is not there yet
        cards.reads = 0;
        Card.getCard(cards, new ExtraRank("New", (char) 0x4800), suit);
        assertTrue("looked at " + cards.reads + " cards", cards.reads <= bitLength(1000) + 1);
    }

    @Test
    public void testLookLeftAndRightStopsAtTheEndOfTheSameChars() {
        // a group of cards with the same chars at different places in 1000 other cards, next to the group are cards with
        // the same rank char but lower and higher suit chars, finding one of the group should look at the binary search,
        // plus at most the group and the 1 card past each end of it, not the cards next to it with the same rank char
        char rankChar = (char) 0x4100;
        Rank rank = new ExtraRank("Rank", rankChar);
        Suit filler = new ExtraSuit("Filler", 1, 'S');
        int neighbours = 20;
        for (int groupSize : new int[] {5, 300}) {
            for (int position = 0; position <= 1000; position += 100) {
                CountingVector cards = new CountingVector();
                for (int i = 0; i < 1000; i++) {
                    // rank chars below the group, then above it, so the group is at this position
                    cards.add(make(new ExtraRank("Rank " + i, (char) (i < position ? 0x3400 + i : 0x5000 + i)), filler));
                }
                List<Card> group = sameCharsGroup(rank, groupSize);
                List<Card> block = new ArrayList<>();
                for (int i = 0; i < neighbours; i++) {
                    block.add(make(new ExtraRank("Low " + i, rankChar), new ExtraSuit("Low " + i, i, (char) ('A' + i))));
                }
                block.addAll(group);
                for (int i = 0; i < neighbours; i++) {
                    block.add(make(new ExtraRank("High " + i, rankChar), new ExtraSuit("High " + i, i, (char) ('n' + i))));
                }
                cards.addAll(position, block);
                assertSorted(cards);
                for (Card card : group) {
                    cards.reads = 0;
                    assertFound(cards, card);
                    assertTrue("position " + position + " looked at " + cards.reads + " cards", cards.reads <= bitLength(cards.size()) + groupSize + 2);
                }
                // a new card with the same chars, the look left and right goes over the whole group and must then stop
                cards.reads = 0;
                int size = cards.size();
                Card newCard = Card.getCard(cards, rank, new ExtraSuit("New", 999, 'm'));
                assertTrue("position " + position + " looked at " + cards.reads + " cards to add a card", cards.reads <= bitLength(size) + groupSize + 2);
                assertEquals(size + 1, cards.size());
                assertSorted(cards);
                int index = cards.indexOf(newCard);
                assertTrue("new card should be with the group", index >= position + neighbours && index <= position + neighbours + groupSize);
            }
        }
    }

    // ---------------- random ----------------

    @Test
    public void testRandomLookupsAgainstAReferenceMap() {
        // many ranks and suits, with lots of shared chars, looked up in a random order many times,
        // checked against a simple map that is known to be right
        for (long seed = 0; seed < 20; seed++) {
            try {
                assertRandomLookups(new Random(seed));
            }
            catch (AssertionError ex) {
                throw new AssertionError("seed " + seed + ": " + ex.getMessage(), ex);
            }
        }
    }

    private static void assertRandomLookups(Random random) {
        List<Rank> ranks = new ArrayList<>();
        List<Suit> suits = new ArrayList<>();
        for (int i = 0; i < 12; i++) {
            // only a few different chars, so many ranks and suits share chars
            ranks.add(new ExtraRank("Rank " + i, (char) ('A' + random.nextInt(4))));
            suits.add(new ExtraSuit("Suit " + i, i, (char) ('a' + random.nextInt(4))));
        }
        Vector<Card> cards = new Vector<Card>();
        Map<Rank, Map<Suit, Card>> expected = new IdentityHashMap<>();
        for (int i = 0; i < 3000; i++) {
            Rank rank = ranks.get(random.nextInt(ranks.size()));
            Suit suit = suits.get(random.nextInt(suits.size()));
            int sizeBefore = cards.size();
            Card card = Card.getCard(cards, rank, suit);
            assertSame(rank, card.getRank());
            assertSame(suit, card.getSuit());
            Card previous = expected.computeIfAbsent(rank, k -> new IdentityHashMap<>()).putIfAbsent(suit, card);
            if (previous == null) {
                assertEquals("a new card should be added once", sizeBefore + 1, cards.size());
                assertSorted(cards);
            }
            else {
                assertSame("lookup " + i, previous, card);
                assertEquals("finding a card must not add one", sizeBefore, cards.size());
            }
        }
        assertEquals("no card is in the Vector twice", cards.size(), new HashSet<>(cards).size());
    }

    // ---------------- the real cache ----------------

    @Test
    public void testCustomCardsWithTheStandardCharsInTheRealCache() {
        // another game uses the same chars as the standard ranks and suits, the standard cards must not change
        Card aceOfSpades = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
        List<Rank> ranks = new ArrayList<>();
        List<Suit> suits = new ArrayList<>();
        for (Rank rank : Rank.THIRTEEN_RANKS) {
            ranks.add(new ExtraRank("Fake " + rank, rank.toChar()));
        }
        for (Suit suit : Suit.FOUR_SUITS) {
            suits.add(new ExtraSuit("Fake " + suit, suit.toInt(), suit.toChar()));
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
            final Suit suit = new ExtraSuit("Concurrent " + round, 100 + round, 'Z');
            List<Card> cards = runAtTheSameTime(thread -> Card.getCardByRankSuit(Rank.ACE, suit));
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
            ranks.add(new ExtraRank("Threads Rank " + i, (char) (0x4E00 + i % 2)));
            suits.add(new ExtraSuit("Threads Suit " + i, i, (char) (0x4E00 + i % 3)));
        }
        List<Card[][]> results = runAtTheSameTime(thread -> {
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
        // the new rank chars '0' and '1' sort before all the standard cards, so every new card moves the standard cards
        // in the real cache while they are being searched for
        final List<Rank> ranks = new ArrayList<>();
        for (int i = 0; i < 10; i++) {
            ranks.add(new ExtraRank("Storm Rank " + i, (char) ('0' + i % 2)));
        }
        final int suitsPerThread = 20;
        final List<Card> standard = new Deck().getCards();
        List<Card[][]> results = runAtTheSameTime(thread -> {
            if (thread % 2 == 1) {
                for (int i = 0; i < 2000; i++) {
                    for (Card card : standard) {
                        if (Card.getCardByRankSuit(card.getRank(), card.getSuit()) != card) {
                            throw new AssertionError("standard card changed: " + card.toDisplayString());
                        }
                    }
                }
                return null;
            }
            List<Suit> suits = new ArrayList<>();
            List<int[]> order = new ArrayList<>();
            for (int s = 0; s < suitsPerThread; s++) {
                suits.add(new ExtraSuit("Storm Suit " + thread + " " + s, s, (char) (0x5000 + s % 2)));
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
                for (Card[] cards : made) {
                    for (Card card : cards) {
                        assertSame("found again after the storm", card, Card.getCardByRankSuit(card.getRank(), card.getSuit()));
                        all.add(card);
                    }
                }
            }
        }
        assertEquals("every new card is a different card", (THREADS / 2) * ranks.size() * suitsPerThread, all.size());
    }
}
