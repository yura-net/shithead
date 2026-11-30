// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated to support jokers
package net.yura.cardsengine;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Stack;
import java.util.Vector;

public class Deck {

    private final Stack<Card> cards = new Stack<Card>();
    private Random random;
    private final Map<Suit, Integer> suitColors = new HashMap<Suit, Integer>();

    public Deck(int numberOfDecks) {
        this(numberOfDecks, 0);
    }

    /**
     * @param jokersPerDeck how many jokers to add for each deck, normally 0 or 2, alternating black and red jokers
     * @see #Deck(int, Suit[], Rank[], int)
     */
    public Deck(int numberOfDecks, int jokersPerDeck) {
        this(numberOfDecks, Suit.FOUR_SUITS, Rank.THIRTEEN_RANKS, jokersPerDeck);
    }

    public Deck(int numberOfDecks, Suit[] suits, Rank[] ranks) {
        this(numberOfDecks, suits, ranks, 0);
    }

    /**
     * @param jokersPerDeck how many jokers to add for each deck, alternating black and red jokers,
     * e.g. 2 gives a black and a red joker in each deck, and 4 gives 2 black and 2 red jokers in each deck
     */
    public Deck(int numberOfDecks, Suit[] suits, Rank[] ranks, int jokersPerDeck) {
        Vector<Card> oneDeck = new Vector<Card>();
        for (Suit suit : suits) {
            for (Rank rank : ranks) {
                oneDeck.addElement(Card.getCardByRankSuit(rank, suit));
            }
        }
        for (int i = 0; i < jokersPerDeck; i++) {
            oneDeck.addElement(Card.JOKERS[i % Card.JOKERS.length]);
        }
        for (int i = 0; i < numberOfDecks; i++) {
            cards.addAll(oneDeck);
        }
    }

    /**
     * Makes a deck with these cards, e.g. to load a saved game or for a deck that is not every suit of every rank.
     * @param cards in the same order as {@link #getCards()}, the first card is the bottom of the deck and the last card is the top,
     * null can be used for a card that is not known, e.g. when a player can not see the cards in the deck
     */
    public Deck(List<Card> cards) {
        this.cards.addAll(cards);
    }

    public Random getRandom() {
        return random;
    }

    public void setRandom(Random random) {
        this.random = random;
    }

    /**
     * Change the colour of a suit in this deck only, e.g. a 4 colour deck with blue diamonds and green clubs.
     * This does not change the suit or the cards, as they are shared by all decks.
     * @param color the colour as 0xFFRRGGBB
     */
    public void setSuitColor(Suit suit, int color) {
        suitColors.put(suit, color);
    }

    /**
     * @return the colour of the card in this deck, this is the suit colour unless it was changed for this deck
     */
    public int getColor(Card card) {
        Integer color = card.isJoker() ? null : suitColors.get(card.getSuit());
        return color == null ? card.getColor() : color;
    }

    /**
     * @return the cards in this deck, the first card is the bottom of the deck and the last card is the top
     */
    public Vector<Card> getCards() {
        return cards;
    }

    public void shuffle() {
        Random rnd = random == null ? new Random() : random;
        for (int i = cards.size(); i > 1; i--) {
            swap(i - 1, rnd.nextInt(i));
        }
    }

    private void swap(int i, int j) {
        Card tmp = cards.elementAt(j);
        cards.setElementAt(cards.elementAt(i), j);
        cards.setElementAt(tmp, i);
    }

    public Card dealCard() throws CardDeckEmptyException {
        if (cards.empty()) {
            throw new CardDeckEmptyException();
        }
        return cards.pop();
    }

    @Override
    public String toString() {
        return "Deck:\n" + cards;
    }
}
