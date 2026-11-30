// Copied from the net.yura:playing-cards 1.0.0 library (LGPL 3.0)
// https://sourceforge.net/p/lobby/code/HEAD/tree/trunk/src_blackjack/net/yura/cardsengine/
package net.yura.cardsengine;

public class CardDeckEmptyException extends Exception {

    public CardDeckEmptyException() {
        super("Deck does not have any more cards");
    }
}
