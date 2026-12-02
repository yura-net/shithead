package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import net.yura.shithead.common.json.SerializerUtil;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CommandMutationRefillTest {

    @Test
    void largeHandDoesNotRevealUndrawnCards() {
        assertRefill(5, 1, 3, 0);
    }

    @Test
    void handAboveThreeRevealsOnlyPartialRefill() {
        assertRefill(4, 2, 3, 1);
    }

    @Test
    void playingWholeHandRevealsFullRefill() {
        assertRefill(3, 3, 3, 3);
    }

    @Test
    void refillIsLimitedByRemainingDeck() {
        assertRefill(3, 3, 1, 1);
    }

    private void assertRefill(int handSize, int playedCount, int deckSize, int refillCount) {
        ShitheadGame game = new ShitheadGame(2);
        Player player = game.getPlayers().get(0);
        List<Card> hand = Arrays.asList("5H", "5S", "5D", "5C", "KH").stream()
                .map(SerializerUtil::cardFromString).collect(Collectors.toList());
        player.getHand().addAll(hand.subList(0, handSize));
        List<Card> deck = game.getDeck().getCards();
        deck.clear();
        Arrays.asList("6H", "7S", "8D").stream().limit(deckSize)
                .map(SerializerUtil::cardFromString).forEach(deck::add);
        List<Card> expectedRefill = new ArrayList<>(deck.subList(deckSize - refillCount, deckSize));
        for (Player participant : game.getPlayers()) {
            game.playerReady(participant);
        }
        String command = "play hand " + hand.subList(0, playedCount).stream()
                .map(Object::toString).collect(Collectors.joining(" "));
        String expectedMutation = command;
        if (refillCount > 0) {
            expectedMutation += " pickup " + expectedRefill.stream().map(Object::toString).collect(Collectors.joining(" "));
        }

        String mutation = CommandParser.getMutationCommand(game, command);

        assertEquals(expectedMutation, mutation);
        new CommandParser().execute(game, mutation);
        assertEquals(deckSize - refillCount, deck.size());
        assertEquals(handSize - playedCount + refillCount, player.getHand().size());
        assertTrue(player.getHand().containsAll(expectedRefill));
    }
}
