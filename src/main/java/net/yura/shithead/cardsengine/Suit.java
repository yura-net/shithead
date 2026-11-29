// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated so it can be extended to add extra suits, e.g. for 5 or 6 suit decks
package net.yura.shithead.cardsengine;

import java.util.HashMap;
import java.util.Map;

/**
 * There is only ever one instance of each suit.
 * The 4 standard suits are constants here, extra suits can be added by extending this class, e.g.
 * <pre>
 * public class SextetSuit extends Suit {
 *     public static final Suit WHEELS = new SextetSuit("Wheels", 5, 'W', false);
 *     public static final Suit RACKETS = new SextetSuit("Rackets", 6, 'R', false);
 *     public static final Suit[] SIX_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS, WHEELS, RACKETS};
 *     private SextetSuit(String name, int number, char charv, boolean red) {
 *         super(name, number, charv, red);
 *     }
 * }
 * </pre>
 */
public class Suit {

    private static final Map<Character, Suit> suits = new HashMap<>();

    public static final Suit SPADES = new Suit("Spades", 1, 'S', false);
    public static final Suit HEARTS = new Suit("Hearts", 2, 'H', true);
    public static final Suit DIAMONDS = new Suit("Diamonds", 3, 'D', true);
    public static final Suit CLUBS = new Suit("Clubs", 4, 'C', false);

    public static final Suit[] FOUR_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS};

    private final String name;
    private final int number;
    private final char charv;
    private final boolean red;

    /**
     * only one suit can use each char, so only create suits as constants
     * @param number used for sorting, the standard suits are 1 to 4
     * @param charv the char used for this suit in card strings, e.g. 'W' then "AW" is the ace of this suit
     * @throws IllegalArgumentException if a suit already uses this char, or the char can not be used
     */
    protected Suit(String name, int number, char charv, boolean red) {
        if (name == null || Character.isWhitespace(charv) || charv == 'J') {
            // J is not allowed as jokers are written as "RJ" and "BJ"
            throw new IllegalArgumentException("can not create suit " + name + " with char '" + charv + "'");
        }
        this.name = name;
        this.number = number;
        this.charv = charv;
        this.red = red;
        synchronized (suits) {
            if (suits.containsKey(charv)) {
                throw new IllegalArgumentException("char '" + charv + "' is already used by suit " + suits.get(charv));
            }
            suits.put(charv, this);
        }
    }

    /**
     * suits made by a subclass are only found after that class has been loaded
     * @return the suit for this char, or null if there is no suit with this char
     */
    public static Suit forChar(char charv) {
        synchronized (suits) {
            return suits.get(charv);
        }
    }

    public boolean isRed() {
        return red;
    }

    public char toChar() {
        return charv;
    }

    /**
     * @return 1 to 4 for the standard suits
     */
    public int toInt() {
        return number;
    }

    @Override
    public String toString() {
        return name;
    }

    @Override
    public int hashCode() {
        return charv;
    }

    @Override
    public boolean equals(Object obj) {
        return obj instanceof Suit && ((Suit) obj).charv == charv;
    }
}
