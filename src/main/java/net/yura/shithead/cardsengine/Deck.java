// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated to support jokers
package net.yura.shithead.cardsengine;

import net.yura.cardsengine.CardDeckEmptyException;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.Stack;
import java.util.Vector;

public class Deck {

    private Stack<Card> cards;
    private Random random;
    private final Map<Suit, Integer> suitColors = new HashMap<>();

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
        this(numberOfDecks, suits, ranks, standardJokers(jokersPerDeck));
    }

    /**
     * @param jokers the jokers to add to each deck, e.g. from {@link Card#createJoker(char, String, int)}
     */
    public Deck(int numberOfDecks, Suit[] suits, Rank[] ranks, Card[] jokers) {
        Vector<Card> oneDeck = new Vector<>();
        for (Suit suit : suits) {
            for (Rank rank : ranks) {
                oneDeck.addElement(Card.getCardByRankSuit(rank, suit));
            }
        }
        for (Card joker : jokers) {
            if (!joker.isJoker()) {
                throw new IllegalArgumentException("not a joker: " + joker);
            }
            oneDeck.addElement(joker);
        }
        cards = new Stack<>();
        for (int i = 0; i < numberOfDecks; i++) {
            cards.addAll(oneDeck);
        }
    }

    private static Card[] standardJokers(int count) {
        Card[] jokers = new Card[Math.max(0, count)];
        for (int i = 0; i < jokers.length; i++) {
            jokers[i] = Card.JOKERS[i % Card.JOKERS.length];
        }
        return jokers;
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
