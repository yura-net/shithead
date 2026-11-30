// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated so it can be extended to add extra ranks, e.g. 11 and 12 for 6 player 500
package net.yura.cardsengine;

import java.util.HashMap;
import java.util.Map;

/**
 * There is only ever one instance of each rank.
 * The 13 standard ranks are constants here, extra ranks can be added by extending this class, e.g.
 * <pre>
 * public class FiveHundredRank extends Rank {
 *     public static final Rank ELEVEN = new FiveHundredRank("Eleven", 11, 'E');
 *     public static final Rank TWELVE = new FiveHundredRank("Twelve", 12, 'W');
 *     private FiveHundredRank(String name, int number, char charv) {
 *         super(name, number, charv);
 *     }
 * }
 * </pre>
 */
public class Rank {

    private static final Map<Character, Rank> ranks = new HashMap<>();

    public static final Rank ACE = new Rank("Ace", 1, 'A');
    public static final Rank TWO = new Rank("Two", 2, '2');
    public static final Rank THREE = new Rank("Three", 3, '3');
    public static final Rank FOUR = new Rank("Four", 4, '4');
    public static final Rank FIVE = new Rank("Five", 5, '5');
    public static final Rank SIX = new Rank("Six", 6, '6');
    public static final Rank SEVEN = new Rank("Seven", 7, '7');
    public static final Rank EIGHT = new Rank("Eight", 8, '8');
    public static final Rank NINE = new Rank("Nine", 9, '9');
    public static final Rank TEN = new Rank("Ten", 10, 'X');
    public static final Rank JACK = new Rank("Jack", 11, 'J');
    public static final Rank QUEEN = new Rank("Queen", 12, 'Q');
    public static final Rank KING = new Rank("King", 13, 'K');

    public static final Rank[] THIRTEEN_RANKS = {ACE, TWO, THREE, FOUR, FIVE, SIX, SEVEN, EIGHT, NINE, TEN, JACK, QUEEN, KING};

    private final String name;
    private final int number;
    private final char charv;

    /**
     * only one rank can use each char, so only create ranks as constants
     * @param number the value of the rank, e.g. 11 for an eleven
     * @param charv the char used for this rank in card strings, e.g. 'E' then "ES" is this rank of spades
     * @throws IllegalArgumentException if a rank already uses this char, or the char can not be used
     */
    protected Rank(String name, int number, char charv) {
        if (name == null || Character.isWhitespace(charv)) {
            throw new IllegalArgumentException("can not create rank " + name + " with char '" + charv + "'");
        }
        this.name = name;
        this.number = number;
        this.charv = charv;
        synchronized (ranks) {
            if (ranks.containsKey(charv)) {
                throw new IllegalArgumentException("char '" + charv + "' is already used by rank " + ranks.get(charv));
            }
            ranks.put(charv, this);
        }
    }

    /**
     * ranks made by a subclass are only found after that class has been loaded
     * @return the rank for this char, or null if there is no rank with this char
     */
    public static Rank forChar(char charv) {
        synchronized (ranks) {
            return ranks.get(charv);
        }
    }

    public final char toChar() {
        return charv;
    }

    public final int toInt() {
        return number;
    }

    @Override
    public String toString() {
        return name;
    }

    @Override
    public final int hashCode() {
        return charv;
    }

    @Override
    public final boolean equals(Object obj) {
        return obj instanceof Rank && ((Rank) obj).charv == charv;
    }
}
