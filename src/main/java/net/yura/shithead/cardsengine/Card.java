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

    private static final Map<String, Card> cards = new HashMap<>();
    private static int nextId = 1;

    /**
     * Jokers have no rank and no suit, there is a black and a red joker.
     */
    public static final Card BLACK_JOKER = createJoker('B', "Black Joker", Suit.BLACK);
    public static final Card RED_JOKER = createJoker('R', "Red Joker", Suit.RED);
    public static final Card[] JOKERS = {BLACK_JOKER, RED_JOKER};

    private final Rank rank;
    private final Suit suit;
    private final int id;
    // only used by jokers
    private final char jokerChar;
    private final String jokerName;
    private final int jokerColor;

    private Card(Rank r, Suit s, char jokerChar, String jokerName, int jokerColor) {
        suit = s;
        rank = r;
        this.jokerChar = jokerChar;
        this.jokerName = jokerName;
        this.jokerColor = jokerColor;
        id = nextId++;
    }

    /**
     * Very rarely needed, most games should only use {@link #BLACK_JOKER} and {@link #RED_JOKER}.
     * Get or create an extra joker, for decks that have more than 2 different jokers,
     * calling this again with the same values returns the same joker.
     * @param charv the joker is written as this char followed by 'J', e.g. 'G' is "GJ" (B and R are used by the black and red joker)
     * @param color the colour as 0xRRGGBB
     * @throws IllegalArgumentException if a different joker already uses this char, or the char can not be used
     * @see Deck#Deck(int, Suit[], Rank[], Card[]) to make a deck with these jokers
     */
    public static synchronized Card createJoker(char charv, String name, int color) {
        if (name == null || Character.isWhitespace(charv)) {
            throw new IllegalArgumentException("can not create joker " + name + " with char '" + charv + "'");
        }
        String key = charv + "J";
        Card joker = cards.get(key);
        if (joker == null) {
            joker = new Card(null, null, charv, name, color);
            cards.put(key, joker);
        }
        else if (!name.equals(joker.jokerName) || color != joker.jokerColor) {
            throw new IllegalArgumentException("char '" + charv + "' is already used by " + joker.jokerName);
        }
        return joker;
    }

    /**
     * @param value a card string as returned by {@link #toString()}, e.g. "AS", "XH" or "RJ"/"BJ" for the red/black joker
     * @throws IllegalArgumentException if the string is not a valid card
     */
    public static Card valueOf(String value) {
        if (value == null || value.length() != 2) {
            throw new IllegalArgumentException("card string must be 2 characters long: " + value);
        }
        if (value.charAt(1) == 'J') {
            // no suit can use J, so this can only be a joker
            synchronized (Card.class) {
                Card joker = cards.get(value);
                if (joker == null) {
                    throw new IllegalArgumentException("unknown joker: " + value);
                }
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
            card = new Card(r, s, ' ', null, 0);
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
     * @return the colour of the suit, or the colour of the joker
     * @see Deck#getColor(Card) for the colour of the card in a deck that changed the suit colours
     */
    public int getColor() {
        return isJoker() ? jokerColor : suit.getColor();
    }

    /**
     * @return true for red suits and the red joker
     */
    public boolean isRed() {
        return getColor() == Suit.RED;
    }

    public String toDisplayString() {
        return isJoker() ? jokerName : rank + " of " + suit;
    }

    /**
     * as there is only ever one instance of each card, a card is only equal to itself
     */
    @Override
    public boolean equals(Object obj) {
        return obj == this;
    }

    /**
     * every card has a different hash code, 1 and 2 for the black and red jokers, then each card gets the next number when it is first made
     */
    @Override
    public int hashCode() {
        return id;
    }

    /**
     * @return 2 chars, the rank char then the suit char, e.g. "AS", or for jokers the joker char then 'J', e.g. "RJ"
     */
    @Override
    public String toString() {
        return isJoker() ? jokerChar + "J" : "" + rank.toChar() + suit.toChar();
    }
}
