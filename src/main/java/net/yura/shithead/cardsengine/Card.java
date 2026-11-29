// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated to support jokers, a joker is a card with no rank and no suit
package net.yura.shithead.cardsengine;

import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import java.util.Vector;

public class Card {

    /**
     * Jokers have no rank and no suit, there is a black and a red joker.
     */
    public static final Card BLACK_JOKER = new Card(null, null);
    public static final Card RED_JOKER = new Card(null, null);
    public static final Card[] JOKERS = {BLACK_JOKER, RED_JOKER};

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
     * @param value a card string as returned by {@link #toString()}, e.g. "AS", "XH" or "RJ"/"BJ" for the red/black joker
     * @throws IllegalArgumentException if the string is not a valid card
     */
    public static Card valueOf(String value) {
        if (value == null || value.length() != 2) {
            throw new IllegalArgumentException("card string must be 2 characters long: " + value);
        }
        for (Card joker : JOKERS) {
            if (joker.toString().equals(value)) {
                return joker;
            }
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
     * jokers can not be got with this method as they have no rank or suit, use {@link #RED_JOKER} or {@link #BLACK_JOKER}
     */
    public static Card getCardByRankSuit(Rank r, Suit s) {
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

    /**
     * @return true for hearts, diamonds and the red joker
     */
    public boolean isRed() {
        return isJoker() ? this == RED_JOKER : suit.isRed();
    }

    public String toDisplayString() {
        return isJoker() ? (this == RED_JOKER ? "Red Joker" : "Black Joker") : rank + " of " + suit;
    }

    /**
     * jokers are only equal to themselves, as both jokers have no rank or suit
     */
    @Override
    public boolean equals(Object obj) {
        if (obj == this) {
            return true;
        }
        if (obj instanceof Card && !isJoker()) {
            Card card = (Card) obj;
            return rank.equals(card.rank) && suit.equals(card.suit);
        }
        return false;
    }

    /**
     * every card has a different hash code, 1 to 52 for normal cards, 53 and 54 for the jokers
     */
    @Override
    public int hashCode() {
        return isJoker() ? (this == BLACK_JOKER ? 53 : 54) : (suit.toInt() - 1) * 13 + rank.toInt();
    }

    @Override
    public String toString() {
        return isJoker() ? (this == RED_JOKER ? "RJ" : "BJ") : "" + rank.toChar() + suit.toChar();
    }
}
