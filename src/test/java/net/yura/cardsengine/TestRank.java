package net.yura.cardsengine;

/**
 * a custom rank for tests, any number of them can be made, so tests can make ranks that share chars
 */
public class TestRank extends Rank {

    public TestRank(String name, int number, char charv) {
        super(name, number, charv);
    }

    public TestRank(String name, char charv) {
        this(name, 1, charv);
    }
}
