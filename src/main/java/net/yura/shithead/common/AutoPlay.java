package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Rank;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public class AutoPlay {

    /**
     * This method ONLY works for hand or UP cards
     */
    public static Card findBestVisibleCard(ShitheadGame game) {
        Player player = game.getCurrentPlayer();
        Card topCard = game.getTopCard();
        List<Card> source = !player.getHand().isEmpty() ? player.getHand() : player.getUpcards();

        Card bestCard = null;
        for (Card card : source) {
            if (game.isPlayable(card.getRank(), topCard) && (bestCard == null || getKeepValue(game, card) < getKeepValue(game, bestCard))) {
                bestCard = card;
            }
        }
        return bestCard;
    }

    /**
     * @return how much we want to keep this card for later, the card with the lowest value should be played first
     */
    private static int getKeepValue(ShitheadGame game, Card card) {
        Rank rank = card.getRank();
        // burns the pile, so those cards are out of the game, and gives us another turn
        if (rank == Rank.TEN) {
            return 18;
        }
        if (game.isTransparent(card)) {
            return 17;
        }
        if (rank == Rank.ACE) {
            return 16;
        }
        // do not start a pile with the go low card (e.g. 7) if we have another normal card to play.
        // starting with it is a slightly better move, as the next player often has to pick it up, but then they start a pile with it too,
        // so if everyone does this the same few cards go around forever, not doing it halves the number of games that never end
        if (rank == Rank.TWO || (rank.equals(game.getGoLow()) && game.getTopCard() == null)) {
            return 15;
        }
        return AcesHighCardComparator.getRankValue(rank);
    }

    public static List<Card> findBestVisibleCards(ShitheadGame game) {

        Player player = game.getCurrentPlayer();
        List<Card> source = !player.getHand().isEmpty() ? player.getHand() : player.getUpcards();
        List<Card> wastePile = game.getWastePile();

        // four of a kind burns the pile, the same as a ten
        if (!wastePile.isEmpty()) {
            Rank rank = wastePile.get(wastePile.size() - 1).getRank();
            List<Card> burnCards = getCardsWithRank(source, rank);
            int count = burnCards.size();
            for (int i = wastePile.size() - 1; i >= 0 && wastePile.get(i).getRank() == rank; i--) {
                count++;
            }
            if (!burnCards.isEmpty() && count >= 4) {
                return burnCards;
            }
        }

        Card bestCard = findBestVisibleCard(game);
        if (bestCard == null) {
            return Collections.emptyList();
        }

        Rank bestRank = bestCard.getRank();
        List<Card> cardsToPlay = getCardsWithRank(source, bestRank);
        Card topCard = game.getTopCard();

        // two/ten/ace (and invisible card and joker) are the best cards that go on all cards, we don't want to give them away if we have 2
        if ((bestRank != Rank.TWO && bestRank != Rank.TEN && bestRank != Rank.ACE && !game.isTransparent(bestCard)) ||
                // there is nothing else left to keep, so holding one back only wastes a turn
                cardsToPlay.size() == source.size() ||
                // if players answer an ace with 1 ace at a time, whoever runs out first picks them all up and it starts again,
                // so the same aces can go around forever, playing them all at once makes this happen a lot less
                (bestRank == Rank.ACE && topCard != null && topCard.getRank() == Rank.ACE)) {
            return cardsToPlay;
        }
        return Collections.singletonList(bestCard);
    }

    private static List<Card> getCardsWithRank(List<Card> cards, Rank rank) {
        return cards.stream().filter(card -> card.getRank() == rank).collect(Collectors.toList());
    }

    public static String getValidGameCommand(ShitheadGame game, String playerName) {
        if (game.isRearranging()) {
            Player player = game.getPlayer(playerName);
            if (player == null) {
                throw new IllegalArgumentException("Name not found: " + playerName);
            }
            return getRearrangingCommand(player);
        }
        return getValidGameCommand(game);
    }

    static String getRearrangingCommand(Player player) {
        List<Card> allCards = new ArrayList<>();
        allCards.addAll(player.getHand());
        allCards.addAll(player.getUpcards());
        allCards.sort(new AcesHighCardComparator());
        List<Card> newHand = new ArrayList<>(allCards.subList(0, 3));
        List<Card> newUpcards = new ArrayList<>(allCards.subList(3, 6));
        for (Card card : player.getHand()) {
            newHand.remove(card);
        }
        for (Card card : player.getUpcards()) {
            newUpcards.remove(card);
        }
        String playerName = CommandParser.encodePlayerName(player.getName());
        if (newHand.isEmpty() && newUpcards.isEmpty()) {
            return "ready " + playerName;
        }
        return "swap " + playerName + " " + newHand.get(0) + " " + newUpcards.get(0);
    }

    public static String getValidGameCommand(ShitheadGame game) {
        return getValidGameCommand(game, new HashMap<>());
    }

    /**
     * always making the best move can make players pass the same cards back and forth forever,
     * so each time we are back in the same position, this tries the next move
     * @param positions how many times we have been in each position, use the same map for every turn
     */
    public static String getValidGameCommand(ShitheadGame game, Map<String, Integer> positions) {
        Player player = game.getCurrentPlayer();
        if (player.getHand().isEmpty() && player.getUpcards().isEmpty()) {
            return "play down 0";
        }

        List<Card> cards = AutoPlay.findBestVisibleCards(game);

        if (!cards.isEmpty()) {
            List<List<Card>> moves = new ArrayList<>();
            moves.add(cards);
            (!player.getHand().isEmpty() ? player.getHand() : player.getUpcards()).stream()
                    .filter(card -> game.isPlayable(card.getRank(), game.getTopCard()))
                    .sorted(new AcesHighCardComparator()).map(Collections::singletonList).forEach(moves::add);
            if (!game.getWastePile().isEmpty()) {
                moves.add(Collections.emptyList()); // pick up, or try the deck
            }
            String position = player.getName() + player.getHand() + player.getUpcards() + game.getTopCard();
            cards = moves.get((positions.merge(position, 1, Integer::sum) - 1) % moves.size());
        }

        if (!cards.isEmpty()) {
            return "play " + (game.getCurrentPlayer().getHand().contains(cards.get(0)) ? "hand " : "up ") +
                    cards.stream().map(Object::toString).collect(Collectors.joining(" "));
        }

        if (!game.getDeck().getCards().isEmpty()) {
            return "play deck";
        }
        return "pickup";
    }
}
