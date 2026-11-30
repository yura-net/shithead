// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated so it can be extended to add extra suits, e.g. for 5 or 6 suit decks
package net.yura.cardsengine;

/**
 * The 4 standard suits are constants here, extra suits can be added by extending this class, e.g.
 * <pre>
 * public class SextetSuit extends Suit {
 *     public static final Suit WHEELS = new SextetSuit("Wheels", 5, 'W', 0xFF0000FF);
 *     public static final Suit RACKETS = new SextetSuit("Rackets", 6, 'R', 0xFF0000FF);
 *     public static final Suit[] SIX_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS, WHEELS, RACKETS};
 *     private SextetSuit(String name, int number, char charv, int color) {
 *         super(name, number, charv, color);
 *     }
 * }
 * </pre>
 * Each suit has its own colour, so decks can have any number of colours.
 * Each suit is a constant, so suits are only equal to themselves.
 * Chars only need to be different from the other suits used by the same game,
 * see {@link Card#valueOf(String, Suit[], Rank[])}.
 */
public class Suit {

    public static final int BLACK = 0xFF000000;
    public static final int RED = 0xFFFF0000;

    public static final Suit SPADES = new Suit("Spades", 1, 'S', BLACK);
    public static final Suit HEARTS = new Suit("Hearts", 2, 'H', RED);
    public static final Suit DIAMONDS = new Suit("Diamonds", 3, 'D', RED);
    public static final Suit CLUBS = new Suit("Clubs", 4, 'C', BLACK);

    public static final Suit[] FOUR_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS};

    private final String name;
    private final int number;
    private final char charv;
    private final int color;

    /**
     * only create suits as constants
     * @param number used for sorting, the standard suits are 1 to 4, see {@link #toInt()}
     * @param charv the char used for this suit in card strings, e.g. 'W' then "AW" is the ace of this suit,
     * this can not be 'J' as jokers are written as "RJ" and "BJ"
     * @param color the colour as 0xFFRRGGBB, e.g. {@link #RED}, {@link #BLACK} or 0xFF0000FF for blue
     * @throws IllegalArgumentException if the name is null or the char is whitespace
     */
    protected Suit(String name, int number, char charv, int color) {
        if (name == null || Character.isWhitespace(charv)) {
            throw new IllegalArgumentException("can not create suit " + name + " with char '" + charv + "'");
        }
        this.name = name;
        this.number = number;
        this.charv = charv;
        this.color = color;
    }

    /**
     * @return the colour of this suit as 0xFFRRGGBB
     */
    public final int getColor() {
        return color;
    }

    /**
     * @return true only if the colour is exactly {@link #RED},
     * so a custom suit that counts as red in a game's rules should use {@link #RED} as its colour
     */
    public final boolean isRed() {
        return color == RED;
    }

    public final char toChar() {
        return charv;
    }

    /**
     * @return a number for sorting the suits of a game, 1 to 4 for the standard suits,
     * custom suits must use a number that is different from the other suits used by the same game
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
