package net.yura.cardsengine;

/**
 * a custom rank for tests, any number of them can be made, so tests can make ranks that share chars
 */
public class CustomRank extends Rank {

    public CustomRank(String name, int number, char charv) {
        super(name, number, charv);
    }

    public CustomRank(String name, char charv) {
        this(name, 1, charv);
    }
}
