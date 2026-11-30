// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
// Updated to support jokers
package net.yura.cardsengine;

import java.util.Vector;

/**
 * The visible and hidden cards of one player, e.g. in blackjack.
 * A hand only holds known cards, null cards are not supported.
 */
public class Hand {

    private final Deck deck;
    private final Vector<Card> visibleCards = new Vector<Card>();
    private final Vector<Card> hiddenCards = new Vector<Card>();

    public Hand(Deck deck) {
        this.deck = deck;
    }

    public Deck getDeck() {
        return deck;
    }

    public Card[] getVisibleCards() {
        return visibleCards.toArray(new Card[0]);
    }

    public Card[] getHiddenCards() {
        return hiddenCards.toArray(new Card[0]);
    }

    public Card dealHiddenCard() throws CardDeckEmptyException {
        return addHiddenCard(deck.dealCard());
    }

    public Card dealVisibleCard() throws CardDeckEmptyException {
        return addVisibleCard(deck.dealCard());
    }

    /**
     * @throws IllegalArgumentException if the card is null
     */
    public Card addHiddenCard(Card card) {
        if (card == null) {
            throw new IllegalArgumentException("a hand can not hold an unknown (null) card");
        }
        hiddenCards.addElement(card);
        return card;
    }

    /**
     * @throws IllegalArgumentException if the card is null
     */
    public Card addVisibleCard(Card card) {
        if (card == null) {
            throw new IllegalArgumentException("a hand can not hold an unknown (null) card");
        }
        visibleCards.addElement(card);
        return card;
    }

    public Card removeTopHiddenCard() {
        return hiddenCards.remove(hiddenCards.size() - 1);
    }

    public Card removeTopVisibleCard() {
        return visibleCards.remove(visibleCards.size() - 1);
    }

    @Override
    public String toString() {
        return "visible:" + visibleCards + (hiddenCards.isEmpty() ? "" : " hidden:" + hiddenCards);
    }

    /**
     * @param rank the rank to look for, or null to look for a joker
     */
    public boolean hiddenContains(Rank rank) {
        return searchForRank(hiddenCards, rank);
    }

    /**
     * @param rank the rank to look for, or null to look for a joker
     */
    public boolean visibleContains(Rank rank) {
        return searchForRank(visibleCards, rank);
    }

    private boolean searchForRank(Vector<Card> cards, Rank rank) {
        // a loop with an index, so no Iterator is made, as this may be called when painting
        for (int i = 0; i < cards.size(); i++) {
            Card card = cards.elementAt(i);
            if (rank == null ? card.getRank() == null : rank.equals(card.getRank())) {
                return true;
            }
        }
        return false;
    }
}
