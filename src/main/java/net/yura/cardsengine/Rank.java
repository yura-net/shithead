// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
package net.yura.cardsengine;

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

    private Rank(String name, int number, char charv) {
        this.name = name;
        this.number = number;
        this.charv = charv;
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
        return obj instanceof Rank && ((Rank) obj).charv == charv;
    }
}
