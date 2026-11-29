package net.yura.shithead.cardsengine;

/**
 * example of extending {@link Suit} to add the extra suits used by 5 and 6 suit decks
 */
public class ExtraSuit extends Suit {

    public static final Suit STARS = new ExtraSuit("Stars", 5, 'T', false);
    public static final Suit WHEELS = new ExtraSuit("Wheels", 6, 'W', false);
    public static final Suit RACKETS = new ExtraSuit("Rackets", 7, 'R', false);
    public static final Suit CROWNS = new ExtraSuit("Crowns", 8, 'O', true);
    public static final Suit ANCHORS = new ExtraSuit("Anchors", 9, 'N', false);

    /** Stardeck */
    public static final Suit[] FIVE_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS, STARS};
    /** Sextet */
    public static final Suit[] SEXTET_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS, WHEELS, RACKETS};
    /** Empire */
    public static final Suit[] EMPIRE_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS, CROWNS, ANCHORS};

    public static final Suit[] ALL = {SPADES, HEARTS, DIAMONDS, CLUBS, STARS, WHEELS, RACKETS, CROWNS, ANCHORS};

    private ExtraSuit(String name, int number, char charv, boolean red) {
        super(name, number, charv, red);
    }
}
