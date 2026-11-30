// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated to support jokers
package net.yura.cardsengine;

import java.util.List;
import java.util.Random;
import java.util.Stack;
import java.util.Vector;

/**
 * A new deck is in order, so like a real deck, call {@link #shuffle()} before dealing.
 */
public class Deck {

    private final Stack<Card> cards = new Stack<Card>();
    private Random random;

    /**
     * one standard deck of 52 cards, with no jokers, in order, so call {@link #shuffle()} before dealing
     */
    public Deck() {
        this(1, 0);
    }

    /**
     * @param numberOfDecks how many standard 52 card decks to put together, this is not the number of cards,
     * e.g. 2 gives 104 cards
     * @throws IllegalArgumentException if numberOfDecks is less than 1, use {@link #Deck(List)} for an empty deck
     */
    public Deck(int numberOfDecks) {
        this(numberOfDecks, 0);
    }

    /**
     * Standard decks with jokers, e.g. {@code new Deck(2, 2)} is 2 decks with 2 jokers each, 108 cards, as used in canasta
     * @param numberOfDecks how many standard 52 card decks to put together, this is not the number of cards
     * @param jokersPerDeck how many jokers to add for each deck, normally 0 or 2, alternating black and red jokers
     * @throws IllegalArgumentException if numberOfDecks is less than 1 or jokersPerDeck is less than 0
     * @see #Deck(int, Suit[], Rank[], int)
     */
    public Deck(int numberOfDecks, int jokersPerDeck) {
        // the standard suits and ranks do not need checking
        addDecks(numberOfDecks, Suit.FOUR_SUITS, Rank.THIRTEEN_RANKS, jokersPerDeck);
    }

    /**
     * Decks with these suits and ranks, e.g. a stripped deck like euchre, or a deck with extra suits or ranks
     * @param numberOfDecks how many decks to put together, this is not the number of cards
     * @param suits all the suits used by the game, no 2 can have the same char or number, and none can use 'J'
     * @param ranks all the ranks used by the game, no 2 can have the same char
     * @throws IllegalArgumentException if the suits or ranks are not valid, or numberOfDecks is less than 1
     * @throws NullPointerException if suits or ranks is null
     * @see #Deck(int, Suit[], Rank[], int)
     */
    public Deck(int numberOfDecks, Suit[] suits, Rank[] ranks) {
        this(numberOfDecks, suits, ranks, 0);
    }

    /**
     * @param suits all the suits used by the game, no 2 can have the same char or number, and none can use 'J'
     * @param ranks all the ranks used by the game, no 2 can have the same char
     * @param jokersPerDeck how many jokers to add for each deck, alternating black and red jokers,
     * e.g. 2 gives a black and a red joker in each deck, and 4 gives 2 black and 2 red jokers in each deck
     * @throws IllegalArgumentException if the suits or ranks are not valid,
     * or numberOfDecks is less than 1 or jokersPerDeck is less than 0
     * @throws NullPointerException if suits or ranks is null
     */
    public Deck(int numberOfDecks, Suit[] suits, Rank[] ranks, int jokersPerDeck) {
        Card.checkSuitsAndRanks(suits, ranks);
        addDecks(numberOfDecks, suits, ranks, jokersPerDeck);
    }

    private void addDecks(int numberOfDecks, Suit[] suits, Rank[] ranks, int jokersPerDeck) {
        if (numberOfDecks < 1 || jokersPerDeck < 0) {
            throw new IllegalArgumentException("can not make " + numberOfDecks + " decks with " + jokersPerDeck + " jokers each");
        }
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
     * Makes a deck with these cards, e.g. to load a saved game, for a deck that is not every suit of every rank, or an empty deck.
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
     * @return the cards in this deck, the first card is the bottom of the deck and the last card is the top.
     * This is the deck's own list, not a copy, so changing it changes the deck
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

    /**
     * @return the top card, this can be null if the deck was made with unknown (null) cards
     * @throws CardDeckEmptyException if there are no cards left
     */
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
