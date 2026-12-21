package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Rank;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;
import java.util.concurrent.ThreadLocalRandom;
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

    public static String getValidGameCommand(ShitheadGame game) {
        Player player = game.getCurrentPlayer();
        if (player.getHand().isEmpty() && player.getUpcards().isEmpty()) {
            return "play down 0";
        }

        List<Card> cards = AutoPlay.findBestVisibleCards(game);

        // once the deck is empty, always making the best move can make players pass the same cards back and forth forever,
        // so every now and then make a random move instead
        if (!cards.isEmpty() && game.getDeck().getCards().isEmpty()) {
            Random deckRandom = game.getDeck().getRandom();
            Random random = deckRandom == null ? ThreadLocalRandom.current() : deckRandom;
            if (random.nextInt(10) == 0) {
                List<Card> source = !player.getHand().isEmpty() ? player.getHand() : player.getUpcards();
                List<Card> playable = source.stream().filter(card -> game.isPlayable(card.getRank(), game.getTopCard())).collect(Collectors.toList());
                int move = random.nextInt(playable.size() + (game.getWastePile().isEmpty() ? 0 : 1));
                if (move == playable.size()) {
                    return "pickup";
                }
                cards = Collections.singletonList(playable.get(move));
            }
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
