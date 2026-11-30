package net.yura.cardsengine;

/**
 * example of extending {@link Rank} to add the 11 and 12 used in 6 player 500 decks,
 * tests can also make more ranks with it, e.g. ranks that share chars
 *
 * @author Claude (Anthropic)
 */
public class ExtraRank extends Rank {

    public static final Rank ELEVEN = new ExtraRank("Eleven", 11, 'E');
    public static final Rank TWELVE = new ExtraRank("Twelve", 12, 'W');

    public static final Rank[] ALL = {ACE, TWO, THREE, FOUR, FIVE, SIX, SEVEN, EIGHT, NINE, TEN, ELEVEN, TWELVE, JACK, QUEEN, KING};

    public ExtraRank(String name, int number, char charv) {
        super(name, number, charv);
    }

    public ExtraRank(String name, char charv) {
        this(name, 1, charv);
    }
}
