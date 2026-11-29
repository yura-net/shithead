// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated to support jokers (a card with no rank and no suit) and any extra suits or ranks
package net.yura.shithead.cardsengine;

import java.util.HashMap;
import java.util.Map;

/**
 * There is only ever one instance of each card, e.g. only one Ace of Clubs and only one Black Joker.
 * Cards are made the first time they are needed, so this works for any {@link Suit} or {@link Rank} subclass too.
 * This class is final and has no public constructor, so no other code can make extra instances of a card.
 */
public final class Card {

    /**
     * Jokers have no rank and no suit, there is a black and a red joker.
     */
    public static final Card BLACK_JOKER = new Card(null, null, 1);
    public static final Card RED_JOKER = new Card(null, null, 2);
    public static final Card[] JOKERS = {BLACK_JOKER, RED_JOKER};

    private static final Map<String, Card> cards = new HashMap<>();

    private final Rank rank;
    private final Suit suit;
    private final int id;

    private Card(Rank r, Suit s, int id) {
        suit = s;
        rank = r;
        this.id = id;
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
        Rank rank = Rank.forChar(value.charAt(0));
        Suit suit = Suit.forChar(value.charAt(1));
        if (rank == null || suit == null) {
            throw new IllegalArgumentException("unknown card: " + value);
        }
        return getCardByRankSuit(rank, suit);
    }

    /**
     * jokers can not be got with this method as they have no rank or suit, use {@link #RED_JOKER} or {@link #BLACK_JOKER}
     */
    public static synchronized Card getCardByRankSuit(Rank r, Suit s) {
        if (r == null || s == null) {
            throw new IllegalArgumentException("unknown card with " + r + " and " + s);
        }
        String key = "" + r.toChar() + s.toChar();
        Card card = cards.get(key);
        if (card == null) {
            card = new Card(r, s, cards.size() + JOKERS.length + 1);
            cards.put(key, card);
        }
        return card;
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
     * @see Deck#getColor(Card) for the colour of the card in a deck that changed the suit colours
     */
    public int getColor() {
        return isJoker() ? (this == RED_JOKER ? Suit.RED : Suit.BLACK) : suit.getColor();
    }

    /**
     * @return true for red suits and the red joker
     */
    public boolean isRed() {
        return getColor() == Suit.RED;
    }

    public String toDisplayString() {
        return isJoker() ? (this == RED_JOKER ? "Red Joker" : "Black Joker") : rank + " of " + suit;
    }

    /**
     * as there is only ever one instance of each card, a card is only equal to itself
     */
    @Override
    public boolean equals(Object obj) {
        return obj == this;
    }

    /**
     * every card has a different hash code, 1 and 2 for the jokers, then each card gets the next number when it is first made
     */
    @Override
    public int hashCode() {
        return id;
    }

    @Override
    public String toString() {
        return isJoker() ? (this == RED_JOKER ? "RJ" : "BJ") : "" + rank.toChar() + suit.toChar();
    }
}
