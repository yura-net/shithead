// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated to support jokers (a card with no rank and no suit) and any extra suits or ranks
// This library must only use Java 1.5 language features and APIs
package net.yura.cardsengine;

import java.util.Vector;

/**
 * There is only ever one instance of each card, e.g. only one Ace of Clubs and only one Black Joker,
 * so equals and hashCode are not overridden, a card is only ever equal to itself.
 * Cards are made the first time they are needed, so this works for any {@link Suit} or {@link Rank} subclass too.
 * This class is final and has no public constructor, so no other code can make extra instances of a card.
 * In games that use more than one deck, the copies of a card are the same instance, e.g. both Aces of Spades,
 * so a game that needs to know which copy a card is (e.g. decks with different backs) needs to keep track of that itself.
 */
public final class Card {

    // sorted by rank char then suit char, so a card can be found with a binary search without creating any objects
    private static final Vector<Card> cards = new Vector<Card>();

    /**
     * Jokers have no rank and no suit, there is a black and a red joker.
     * Decks can have more than 2 jokers by having more than one of each, see {@link Deck#Deck(int, Suit[], Rank[], int)}
     */
    public static final Card BLACK_JOKER = new Card(null, null);
    public static final Card RED_JOKER = new Card(null, null);
    public static final Card[] JOKERS = {BLACK_JOKER, RED_JOKER};

    private final Rank rank;
    private final Suit suit;

    private Card(Rank r, Suit s) {
        suit = s;
        rank = r;
    }

    /**
     * Only for the standard 52 cards and the 2 jokers, for games with extra suits or ranks use {@link #valueOf(String, Suit[], Rank[])}
     * @param value a card string as returned by {@link #toString()}, e.g. "AS", "XH" or "RJ"/"BJ" for the red/black joker
     * @throws IllegalArgumentException if the string is not a valid card
     */
    public static Card valueOf(String value) {
        // the standard suits and ranks do not need checking
        return find(value, Suit.FOUR_SUITS, Rank.THIRTEEN_RANKS);
    }

    /**
     * For games with extra suits or ranks, e.g. {@code Card.valueOf("AW", SextetSuit.SIX_SUITS, Rank.THIRTEEN_RANKS)}
     * @param value a card string as returned by {@link #toString()}, or "RJ"/"BJ" for the red/black joker
     * @param suits all the suits used by the game, no 2 can have the same char or number, and none can use 'J'
     * @param ranks all the ranks used by the game, no 2 can have the same char
     * @throws IllegalArgumentException if the string is not a valid card, or the suits or ranks are not valid
     * @throws NullPointerException if suits or ranks is null
     */
    public static Card valueOf(String value, Suit[] suits, Rank[] ranks) {
        checkSuitsAndRanks(suits, ranks);
        return find(value, suits, ranks);
    }

    private static Card find(String value, Suit[] suits, Rank[] ranks) {
        if (value == null || value.length() != 2) {
            throw new IllegalArgumentException("card string must be 2 characters long: " + value);
        }
        for (Card joker : JOKERS) {
            if (joker.toString().equals(value)) {
                return joker;
            }
        }
        for (Rank rank : ranks) {
            if (rank.toChar() == value.charAt(0)) {
                for (Suit suit : suits) {
                    if (suit.toChar() == value.charAt(1)) {
                        return getCardByRankSuit(rank, suit);
                    }
                }
            }
        }
        throw new IllegalArgumentException("unknown card: " + value);
    }

    /**
     * checks the suits and ranks of a game can be used to write and read cards as strings, and sorted
     * @throws IllegalArgumentException if 2 suits use the same char or number, 2 ranks use the same char,
     * a suit uses 'J', or one of the suits or ranks in the arrays is null
     * @throws NullPointerException if suits or ranks is null
     */
    static void checkSuitsAndRanks(Suit[] suits, Rank[] ranks) {
        for (int i = 0; i < suits.length; i++) {
            if (suits[i] == null) {
                throw new IllegalArgumentException("suit " + i + " is null");
            }
            if (suits[i].toChar() == 'J') {
                throw new IllegalArgumentException("suit " + suits[i] + " can not use 'J' as jokers are written as \"RJ\" and \"BJ\"");
            }
            for (int j = 0; j < i; j++) {
                if (suits[i].toChar() == suits[j].toChar()) {
                    throw new IllegalArgumentException("suits " + suits[i] + " and " + suits[j] + " use the same char");
                }
                if (suits[i].toInt() == suits[j].toInt()) {
                    throw new IllegalArgumentException("suits " + suits[i] + " and " + suits[j] + " use the same number");
                }
            }
        }
        for (int i = 0; i < ranks.length; i++) {
            if (ranks[i] == null) {
                throw new IllegalArgumentException("rank " + i + " is null");
            }
            for (int j = 0; j < i; j++) {
                if (ranks[i].toChar() == ranks[j].toChar()) {
                    throw new IllegalArgumentException("ranks " + ranks[i] + " and " + ranks[j] + " use the same char");
                }
            }
        }
    }

    /**
     * jokers can not be got with this method as they have no rank or suit, use {@link #RED_JOKER} or {@link #BLACK_JOKER}
     */
    public static Card getCardByRankSuit(Rank r, Suit s) {
        synchronized (cards) {
            return getCard(cards, r, s);
        }
    }

    /**
     * finds the card in the sorted cards, or makes it and adds it where it keeps the cards sorted.
     * Only package private so it can be tested with other Vectors, the caller must hold the lock on the cards,
     * never call it with any other Vector outside of tests, as that would make more than one instance of a card.
     * @param cards sorted by rank char then suit char
     * @throws IllegalArgumentException if the rank or suit is null, so this can never make another joker
     */
    static Card getCard(Vector<Card> cards, Rank r, Suit s) {
        if (r == null || s == null) {
            throw new IllegalArgumentException("unknown card with " + r + " and " + s);
        }
        int low = 0;
        int high = cards.size() - 1;
        while (low <= high) {
            int mid = (low + high) >>> 1;
            int diff = compare(cards.elementAt(mid), r, s);
            if (diff < 0) {
                low = mid + 1;
            }
            else if (diff > 0) {
                high = mid - 1;
            }
            else {
                // same chars, 2 games can use the same chars, so look for this rank and suit next to it
                for (int i = mid; i >= 0; i--) {
                    Card card = cards.elementAt(i);
                    if (compare(card, r, s) != 0) {
                        break;
                    }
                    if (card.rank == r && card.suit == s) {
                        return card;
                    }
                }
                for (int i = mid + 1; i < cards.size(); i++) {
                    Card card = cards.elementAt(i);
                    if (compare(card, r, s) != 0) {
                        break;
                    }
                    if (card.rank == r && card.suit == s) {
                        return card;
                    }
                }
                low = mid;
                break;
            }
        }
        // not made yet, add it where it keeps the cards sorted
        Card card = new Card(r, s);
        cards.insertElementAt(card, low);
        return card;
    }

    /**
     * compares a card with a rank and suit, by rank char then suit char, the order the cards are sorted in
     */
    static int compare(Card card, Rank r, Suit s) {
        int diff = card.rank.toChar() - r.toChar();
        return diff != 0 ? diff : card.suit.toChar() - s.toChar();
    }

    /**
     * @return the rank or null if this card is a joker
     */
    public Rank getRank() {
        return rank;
    }

    /**
     * @return the suit or null if this card is a joker
     */
    public Suit getSuit() {
        return suit;
    }

    public boolean isJoker() {
        return rank == null && suit == null;
    }

    /**
     * @return the colour of the suit, or {@link Suit#RED} or {@link Suit#BLACK} for the jokers
     */
    public int getColor() {
        return isJoker() ? (this == RED_JOKER ? Suit.RED : Suit.BLACK) : suit.getColor();
    }

    /**
     * @return true for the red joker and for suits whose colour is exactly {@link Suit#RED}, see {@link Suit#isRed()}
     */
    public boolean isRed() {
        return getColor() == Suit.RED;
    }

    public String toDisplayString() {
        if (isJoker()) {
            return this == RED_JOKER ? "Red Joker" : "Black Joker";
        }
        return rank + " of " + suit;
    }

    /**
     * @return 2 chars, the rank char then the suit char, e.g. "AS", or "RJ" and "BJ" for the red and black joker
     */
    @Override
    public String toString() {
        if (isJoker()) {
            return this == RED_JOKER ? "RJ" : "BJ";
        }
        return "" + rank.toChar() + suit.toChar();
    }
}
