package net.yura.shithead.cardsengine;

/**
 * example of extending {@link Suit} to add the extra suits used by 5 and 6 suit decks
 */
public class ExtraSuit extends Suit {

    public static final int BLUE = 0x0000FF;
    public static final int GREEN = 0x008000;
    public static final int YELLOW = 0xFFD700;
    public static final int PURPLE = 0x800080;

    public static final Suit STARS = new ExtraSuit("Stars", 5, 'T', YELLOW);
    public static final Suit WHEELS = new ExtraSuit("Wheels", 6, 'W', BLUE);
    public static final Suit RACKETS = new ExtraSuit("Rackets", 7, 'R', BLUE);
    public static final Suit CROWNS = new ExtraSuit("Crowns", 8, 'O', RED);
    public static final Suit ANCHORS = new ExtraSuit("Anchors", 9, 'N', BLACK);

    /** Stardeck */
    public static final Suit[] FIVE_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS, STARS};
    /** Sextet, 3 colours: red, black and blue */
    public static final Suit[] SEXTET_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS, WHEELS, RACKETS};
    /** Empire, 2 colours: red and black */
    public static final Suit[] EMPIRE_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS, CROWNS, ANCHORS};

    public static final Suit[] ALL = {SPADES, HEARTS, DIAMONDS, CLUBS, STARS, WHEELS, RACKETS, CROWNS, ANCHORS};

    private ExtraSuit(String name, int number, char charv, int color) {
        super(name, number, charv, color);
    }
}
