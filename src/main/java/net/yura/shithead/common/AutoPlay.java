package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Rank;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

public class AutoPlay {

    /**
     * This method ONLY works for hand or UP cards
     */
    public static Card findBestVisibleCard(ShitheadGame game) {
        Player player = game.getCurrentPlayer();
        Card topCard = game.getTopCard();
        List<Card> source = !player.getHand().isEmpty() ? player.getHand() : player.getUpcards();

        Card bestNormalCard = null;
        Card bestPriorityCard = null;

        for (Card card : source) {
            if (game.isPlayable(card.getRank(), topCard)) {
                if (card.getRank() == Rank.TWO || game.isTransparent(card)) {
                    if (bestPriorityCard == null || AcesHighCardComparator.getRankValue(card.getRank()) < AcesHighCardComparator.getRankValue(bestPriorityCard.getRank())) {
                        bestPriorityCard = card;
                    }
                } else {
                    if (bestNormalCard == null || AcesHighCardComparator.getRankValue(card.getRank()) < AcesHighCardComparator.getRankValue(bestNormalCard.getRank())) {
                        bestNormalCard = card;
                    }
                }
            }
        }

        return bestNormalCard != null ? bestNormalCard : bestPriorityCard;
    }

    public static List<Card> findBestVisibleCards(ShitheadGame game) {

        Card bestCard = findBestVisibleCard(game);

        if (bestCard == null) {
            return Collections.emptyList();
        }

        Player player = game.getCurrentPlayer();
        List<Card> source = !player.getHand().isEmpty() ? player.getHand() : player.getUpcards();

        // two/ten/ace (and invisible card and joker) are the best cards that go on all cards, we don't want to give them away if we have 2
        // unless there is nothing else left to keep, then holding one back only wastes a turn and can make players pass them back and forth forever
        if ((bestCard.getRank() != Rank.TWO && bestCard.getRank() != Rank.TEN && bestCard.getRank() != Rank.ACE && !game.isTransparent(bestCard)) ||
                source.stream().allMatch(card -> card.getRank() == bestCard.getRank())) {
            List<Card> cardsToPlay = new ArrayList<>();

            for (Card card : source) {
                if (card.getRank() == bestCard.getRank()) {
                    cardsToPlay.add(card);
                }
            }
            return cardsToPlay;
        }
        return Collections.singletonList(bestCard);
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

    /**
     * @return every different move the current player can make, starting with the best move, an empty list is to not play any visible cards
     */
    private static List<List<Card>> getMoves(ShitheadGame game, List<Card> bestMove) {
        Player player = game.getCurrentPlayer();
        List<Card> source = new ArrayList<>(!player.getHand().isEmpty() ? player.getHand() : player.getUpcards());
        source.sort(new AcesHighCardComparator());

        Set<List<Card>> moves = new LinkedHashSet<>();
        moves.add(bestMove);
        for (Card card : source) {
            if (game.isPlayable(card.getRank(), game.getTopCard())) {
                moves.add(Collections.singletonList(card));
                moves.add(source.stream().filter(c -> c.getRank() == card.getRank()).collect(Collectors.toList()));
            }
        }
        if (!game.getWastePile().isEmpty()) {
            moves.add(Collections.emptyList());
        }
        return new ArrayList<>(moves);
    }

    /**
     * this should only be called once for each turn, as the game remembers the position,
     * so that if we ever get back to the same position we try a different move
     */
    public static String getValidGameCommand(ShitheadGame game) {
        Player player = game.getCurrentPlayer();
        if (player.getHand().isEmpty() && player.getUpcards().isEmpty()) {
            return "play down 0";
        }

        List<Card> cards = AutoPlay.findBestVisibleCards(game);

        if (!cards.isEmpty()) {
            // always making the best move can make players pass the same cards back and forth forever,
            // so each time we are back in the same position, try the next move
            List<List<Card>> moves = getMoves(game, cards);
            cards = moves.get(game.countAutoPlayPosition() % moves.size());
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
