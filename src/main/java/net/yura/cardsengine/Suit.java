// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
package net.yura.cardsengine;

public class Suit {

    public static final Suit SPADES = new Suit("Spades", 1, 'S', false);
    public static final Suit HEARTS = new Suit("Hearts", 2, 'H', true);
    public static final Suit DIAMONDS = new Suit("Diamonds", 3, 'D', true);
    public static final Suit CLUBS = new Suit("Clubs", 4, 'C', false);

    public static final Suit[] FOUR_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS};

    private final String name;
    private final int number;
    private final char charv;
    private final boolean red;

    private Suit(String name, int number, char charv, boolean red) {
        this.name = name;
        this.number = number;
        this.charv = charv;
        this.red = red;
    }

    public boolean isRed() {
        return red;
    }

    public char toChar() {
        return charv;
    }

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
