// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated to support jokers
package net.yura.shithead.cardsengine;

import net.yura.cardsengine.CardDeckEmptyException;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import java.util.Random;
import java.util.Stack;
import java.util.Vector;

public class Deck {

    private Stack<Card> cards;
    private Random random;

    public Deck(int numberOfDecks) {
        this(numberOfDecks, 0);
    }

    /**
     * @param jokersPerDeck how many jokers to add for each deck, normally 0 or 2, alternating black and red jokers
     */
    public Deck(int numberOfDecks, int jokersPerDeck) {
        this(numberOfDecks, Suit.FOUR_SUITS, Rank.THIRTEEN_RANKS, jokersPerDeck);
    }

    public Deck(int numberOfDecks, Suit[] suits, Rank[] ranks) {
        this(numberOfDecks, suits, ranks, 0);
    }

    public Deck(int numberOfDecks, Suit[] suits, Rank[] ranks, int jokersPerDeck) {
        Vector<Card> oneDeck = new Vector<>();
        for (Suit suit : suits) {
            for (Rank rank : ranks) {
                oneDeck.addElement(Card.getCardByRankSuit(rank, suit));
            }
        }
        for (int i = 0; i < jokersPerDeck; i++) {
            oneDeck.addElement(Card.JOKERS[i % Card.JOKERS.length]);
        }
        cards = new Stack<>();
        for (int i = 0; i < numberOfDecks; i++) {
            cards.addAll(oneDeck);
        }
    }

    public Random getRandom() {
        return random;
    }

    public void setRandom(Random random) {
        this.random = random;
    }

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
