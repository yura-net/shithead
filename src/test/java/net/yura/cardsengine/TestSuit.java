package net.yura.cardsengine;

/**
 * a custom suit for tests, any number of them can be made, so tests can make suits that share chars
 */
public class TestSuit extends Suit {

    public TestSuit(String name, int number, char charv, int color) {
        super(name, number, charv, color);
    }

    public TestSuit(String name, int number, char charv) {
        this(name, number, charv, BLACK);
    }
}
