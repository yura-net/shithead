// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated so it can be extended to add extra ranks, e.g. 11 and 12 for 6 player 500
package net.yura.cardsengine;

/**
 * The 13 standard ranks are constants here, extra ranks can be added by extending this class, e.g.
 * <pre>
 * public class FiveHundredRank extends Rank {
 *     // these have the same face value as the jack and queen,
 *     // the game's own comparator sorts them between the ten and the jack
 *     public static final Rank ELEVEN = new FiveHundredRank("Eleven", 11, 'E');
 *     public static final Rank TWELVE = new FiveHundredRank("Twelve", 12, 'W');
 *     private FiveHundredRank(String name, int number, char charv) {
 *         super(name, number, charv);
 *     }
 * }
 * </pre>
 * Each rank is a constant, so ranks are only equal to themselves.
 * Chars only need to be different from the other ranks used by the same game,
 * see {@link Card#valueOf(String, Suit[], Rank[])}.
 */
public class Rank {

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
     * only create ranks as constants
     * @param number the face value of the rank, e.g. 11 for an eleven, see {@link #toInt()}
     * @param charv the char used for this rank in card strings, e.g. 'E' then "ES" is this rank of spades
     * @throws IllegalArgumentException if the name is null or the char is whitespace
     */
    protected Rank(String name, int number, char charv) {
        if (name == null || Character.isWhitespace(charv)) {
            throw new IllegalArgumentException("can not create rank " + name + " with char '" + charv + "'");
        }
        this.name = name;
        this.number = number;
        this.charv = charv;
    }

    public final char toChar() {
        return charv;
    }

    /**
     * @return the face value: the ace is 1, numbered cards are their number, the jack, queen and king are 11, 12 and 13.
     * This is not a sort order: games with their own order (e.g. aces high, or extra ranks like 11 and 12)
     * sort with their own comparator, and extra ranks may have the same face value as a standard rank.
     */
    public final int toInt() {
        return number;
    }

    @Override
    public String toString() {
        return name;
    }

    /**
     * each one is a constant, so it is only equal to itself, this is final so a subclass
     * can not make 2 different ones equal, which would make them share the same cards
     */
    @Override
    public final boolean equals(Object obj) {
        return this == obj;
    }

    @Override
    public final int hashCode() {
        return super.hashCode();
    }
}
