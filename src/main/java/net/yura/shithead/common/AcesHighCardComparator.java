package net.yura.shithead.common;

import net.yura.shithead.cardsengine.Card;
import net.yura.shithead.cardsengine.Rank;
import java.util.Comparator;

public class AcesHighCardComparator implements Comparator<Card> {

    /**
     * @param rank the rank or null for a joker
     * @return the value of the rank, where ace is 14 and joker is 15
     */
    public static int getRankValue(Rank rank) {
        if (rank == null) { // Joker
            return 15;
        }
        int rankValue = rank.toInt();
        if (rankValue == 1) { // Ace
            return 14;
        }
        return rankValue;
    }

    @Override
    public int compare(Card c1, Card c2) {
        int rank1 = getRankValue(c1.getRank());
        int rank2 = getRankValue(c2.getRank());

        int rankComparison = Integer.compare(rank1, rank2);
        if (rankComparison != 0) {
            return rankComparison;
        }
        else if (c1.isJoker()) {
            return Boolean.compare(c1.isRed(), c2.isRed());
        }
        else {
            return Integer.compare(c1.getSuit().toInt(), c2.getSuit().toInt());
        }
    }
}
