package net.yura.shithead.cardsengine;

/**
 * example of extending {@link Rank} to add the 11 and 12 used in 6 player 500 decks
 */
public class ExtraRank extends Rank {

    public static final Rank ELEVEN = new ExtraRank("Eleven", 11, 'E');
    public static final Rank TWELVE = new ExtraRank("Twelve", 12, 'W');

    public static final Rank[] ALL = {ACE, TWO, THREE, FOUR, FIVE, SIX, SEVEN, EIGHT, NINE, TEN, ELEVEN, TWELVE, JACK, QUEEN, KING};

    private ExtraRank(String name, int number, char charv) {
        super(name, number, charv);
    }
}
