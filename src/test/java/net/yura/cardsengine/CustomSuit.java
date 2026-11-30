package net.yura.cardsengine;

/**
 * a custom suit for tests, any number of them can be made, so tests can make suits that share chars
 */
public class CustomSuit extends Suit {

    public CustomSuit(String name, int number, char charv, int color) {
        super(name, number, charv, color);
    }

    public CustomSuit(String name, int number, char charv) {
        this(name, number, charv, BLACK);
    }
}
