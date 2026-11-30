package net.yura.cardsengine;

/**
 * example of extending {@link Suit} to add the extra suits used by 5 and 6 suit decks,
 * tests can also make more suits with it, e.g. suits that share chars
 *
 * @author Claude (Anthropic)
 */
public class ExtraSuit extends Suit {

    public static final int BLUE = 0xFF0000FF;
    public static final int GREEN = 0xFF008000;
    public static final int YELLOW = 0xFFFFFF00;
    public static final int PURPLE = 0xFF800080;
    public static final int MAGENTA = 0xFFFF00FF;

    public static final Suit STARS = new ExtraSuit("Stars", 5, 'T', YELLOW);
    public static final Suit WHEELS = new ExtraSuit("Wheels", 6, 'W', BLUE);
    public static final Suit RACKETS = new ExtraSuit("Rackets", 7, 'R', BLUE);
    public static final Suit CROWNS = new ExtraSuit("Crowns", 8, 'O', RED);
    public static final Suit ANCHORS = new ExtraSuit("Anchors", 9, 'N', BLACK);

    // a 6 suit deck with no standard suits, where every suit is a different colour
    public static final Suit MOONS = new ExtraSuit("Moons", 10, 'M', BLUE);
    public static final Suit PLANETS = new ExtraSuit("Planets", 11, 'P', PURPLE);
    public static final Suit LEAVES = new ExtraSuit("Leaves", 12, 'L', GREEN);
    public static final Suit FLAMES = new ExtraSuit("Flames", 13, 'F', RED);
    public static final Suit GEMS = new ExtraSuit("Gems", 14, 'G', MAGENTA);
    public static final Suit SUNS = new ExtraSuit("Suns", 15, 'U', YELLOW);

    /** Stardeck */
    public static final Suit[] FIVE_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS, STARS};
    /** Sextet, 3 colours: red, black and blue */
    public static final Suit[] SEXTET_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS, WHEELS, RACKETS};
    /** Empire, 2 colours: red and black */
    public static final Suit[] EMPIRE_SUITS = {SPADES, HEARTS, DIAMONDS, CLUBS, CROWNS, ANCHORS};
    /** 6 colours: blue, purple, green, red, magenta and yellow */
    public static final Suit[] RAINBOW_SUITS = {MOONS, PLANETS, LEAVES, FLAMES, GEMS, SUNS};

    public static final Suit[] ALL = {SPADES, HEARTS, DIAMONDS, CLUBS, STARS, WHEELS, RACKETS, CROWNS, ANCHORS,
            MOONS, PLANETS, LEAVES, FLAMES, GEMS, SUNS};

    public ExtraSuit(String name, int number, char charv, int color) {
        super(name, number, charv, color);
    }

    public ExtraSuit(String name, int number, char charv) {
        this(name, number, charv, BLACK);
    }
}
