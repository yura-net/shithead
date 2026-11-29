// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated to support jokers, a joker is a card with no rank and no suit
package net.yura.cardsengine;

import java.util.Vector;

public class Card {

    /**
     * A joker has no rank and no suit, all jokers are the same card.
     */
    public static final Card JOKER = new Card(null, null);

    private static final String JOKER_STRING = "JK";

    private static final Vector<Card> cards = new Vector<>();

    static {
        for (Suit suit : Suit.FOUR_SUITS) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                cards.addElement(new Card(rank, suit));
            }
        }
    }

    private final Rank rank;
    private final Suit suit;

    private Card(Rank r, Suit s) {
        suit = s;
        rank = r;
    }

    /**
     * @param value a card string as returned by {@link #toString()}, e.g. "AS", "XH" or "JK" for a joker
     */
    public static Card valueOf(String value) {
        if (JOKER_STRING.equals(value)) {
            return JOKER;
        }
        char r = value.charAt(0);
        char s = value.charAt(1);
        Rank rank = null;
        Suit suit = null;
        for (Rank rank1 : Rank.THIRTEEN_RANKS) {
            if (rank1.toChar() == r) {
                rank = rank1;
                break;
            }
        }
        for (Suit suit1 : Suit.FOUR_SUITS) {
            if (suit1.toChar() == s) {
                suit = suit1;
                break;
            }
        }
        if (rank == null || suit == null) {
            throw new IllegalArgumentException(value);
        }
        return getCardByRankSuit(rank, suit);
    }

    /**
     * @return the card with this rank and suit, or the {@link #JOKER} if both rank and suit are null
     */
    public static Card getCardByRankSuit(Rank r, Suit s) {
        if (r == null && s == null) {
            return JOKER;
        }
        for (Card card : cards) {
            if (card.getRank().equals(r) && card.getSuit().equals(s)) {
                return card;
            }
        }
        throw new IllegalArgumentException("unknown card with " + r + " and " + s);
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

    public String toDisplayString() {
        return isJoker() ? "Joker" : rank + " of " + suit;
    }

    @Override
    public boolean equals(Object obj) {
        if (obj instanceof Card) {
            Card card = (Card) obj;
            return equals(card.rank, rank) && equals(card.suit, suit);
        }
        return false;
    }

    private static boolean equals(Object a, Object b) {
        return a == null ? b == null : a.equals(b);
    }

    @Override
    public int hashCode() {
        return isJoker() ? 0 : rank.hashCode() + 31 * suit.hashCode();
    }

    @Override
    public String toString() {
        return isJoker() ? JOKER_STRING : "" + rank.toChar() + suit.toChar();
    }
}
