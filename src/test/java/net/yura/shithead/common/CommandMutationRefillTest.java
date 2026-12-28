package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.assertEquals;

class CommandMutationRefillTest {

    @Test
    void largeHandDoesNotRevealUndrawnCards() {
        assertEquals("play hand 5H", mutation("5H 5S 5D 5C KH", "6H 7S 8D", "play hand 5H"));
    }

    @Test
    void handAboveThreeRevealsOnlyPartialRefill() {
        assertEquals("play hand 5H 5S pickup 8D", mutation("5H 5S 5D 5C", "6H 7S 8D", "play hand 5H 5S"));
    }

    @Test
    void playingWholeHandRevealsFullRefill() {
        assertEquals("play hand 5H 5S 5D pickup 6H 7S 8D", mutation("5H 5S 5D", "6H 7S 8D", "play hand 5H 5S 5D"));
    }

    @Test
    void refillIsLimitedByRemainingDeck() {
        assertEquals("play hand 5H 5S 5D pickup 6H", mutation("5H 5S 5D", "6H", "play hand 5H 5S 5D"));
    }

    private static String mutation(String hand, String deck, String uiGameAction) {
        ShitheadGame game = new ShitheadGame(2);
        game.getPlayers().get(0).getHand().addAll(cards(hand));
        game.getDeck().getCards().clear();
        game.getDeck().getCards().addAll(cards(deck));
        game.getPlayers().forEach(game::playerReady);
        return CommandParser.getMutationCommand(game, uiGameAction);
    }

    private static List<Card> cards(String cards) {
        return Arrays.stream(cards.split(" ")).map(Card::valueOf).collect(Collectors.toList());
    }
}
