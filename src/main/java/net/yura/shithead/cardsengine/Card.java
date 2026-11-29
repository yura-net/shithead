// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated to support jokers (a card with no rank and no suit) and any extra suits or ranks
package net.yura.shithead.cardsengine;

import java.util.HashMap;
import java.util.Map;

/**
 * There is only ever one instance of each card, e.g. only one Ace of Clubs and only one Black Joker,
 * so equals and hashCode are not overridden, a card is only ever equal to itself.
 * Cards are made the first time they are needed, so this works for any {@link Suit} or {@link Rank} subclass too.
 * This class is final and has no public constructor, so no other code can make extra instances of a card.
 */
public final class Card {

    private static final Map<String, Card> cards = new HashMap<>();

    /**
     * Jokers have no rank and no suit, there is a black and a red joker.
     */
    public static final Card BLACK_JOKER = createJoker();
    public static final Card RED_JOKER = createJoker();
    public static final Card[] JOKERS = {BLACK_JOKER, RED_JOKER};

    private final Rank rank;
    private final Suit suit;

    private Card(Rank r, Suit s) {
        suit = s;
        rank = r;
    }

    /**
     * Very rarely needed, most games should only use {@link #BLACK_JOKER} and {@link #RED_JOKER}.
     * Creates a new joker, for decks that have more than 2 different jokers.
     * Every call makes a new different joker, so keep the jokers you create, e.g. as constants.
     * Like all jokers, it has no rank and no suit, extra jokers are black.
     * Extra jokers are written as "JK" by {@link #toString()} and can not be read by {@link #valueOf(String)},
     * so if a game needs to save them, it needs to keep track of them itself.
     * @see Deck#Deck(int, Suit[], Rank[], Card[]) to make a deck with these jokers
     */
    public static Card createJoker() {
        return new Card(null, null);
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
            card = new Card(r, s);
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
     * @return the colour of the suit, or {@link Suit#RED} for the red joker and {@link Suit#BLACK} for all other jokers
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
        if (isJoker()) {
            return this == RED_JOKER ? "Red Joker" : this == BLACK_JOKER ? "Black Joker" : "Joker";
        }
        return rank + " of " + suit;
    }

    /**
     * @return 2 chars, the rank char then the suit char, e.g. "AS", or for jokers the joker char then 'J', e.g. "RJ"
     */
    @Override
    public String toString() {
        if (isJoker()) {
            return this == RED_JOKER ? "RJ" : this == BLACK_JOKER ? "BJ" : "JK";
        }
        return "" + rank.toChar() + suit.toChar();
    }
}
