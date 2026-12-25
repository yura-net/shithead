package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Deck;
import net.yura.shithead.common.json.SerializerUtil;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public class RuleCombinationsTest {

    private static final long SEED = 1;
    private static final String SPECTATOR = "spectator";

    /**
     * plays a full game for every combination of rules, number of decks and number of players on the new game screen
     */
    @Test
    public void testFullGameWithEveryCombinationOfRules() {
        int games = 0;
        int finished = 0;
        for (boolean sevenGoLow : new boolean[] {true, false}) {
            for (String invisible : new String[] {"none", "3", "4", "5", "8"}) {
                for (String reverse : new String[] {"none", "K", "joker", "8", "3"}) {
                    for (int numDecks = 1; numDecks <= 4; numDecks++) {
                        for (int numPlayers = 2; numPlayers <= 5; numPlayers++) {
                            games++;
                            if (playFullGame(sevenGoLow, invisible, reverse, numDecks, numPlayers)) {
                                finished++;
                            }
                        }
                    }
                }
            }
        }
        // in rare cases AutoPlay players can pass the same cards back and forth, so not every game has to finish
        assertTrue(finished >= games * 0.98, "only " + finished + " of " + games + " games finished");
    }

    /**
     * @return true if the game finished
     */
    private static boolean playFullGame(boolean sevenGoLow, String invisible, String reverse, int numDecks, int numPlayers) {
        String name = "sevenGoLow=" + sevenGoLow + " invisible=" + invisible + " reverse=" + reverse + " numDecks=" + numDecks + " numPlayers=" + numPlayers;
        Deck deck = ShitheadGame.newDeck(numDecks, reverse);
        deck.setRandom(new Random(SEED));
        ShitheadGame game = new ShitheadGame(numPlayers, deck);
        game.setSevenGoLow(sevenGoLow);
        game.setInvisibleRank(SerializerUtil.rankFromString(invisible));
        game.setReverseRank(SerializerUtil.rankFromString(reverse));
        game.deal();

        // what each player (and a spectator) can see, same as the clients in an online game
        Map<String, ShitheadGame> views = new LinkedHashMap<>();
        for (Player player : game.getPlayers()) {
            views.put(player.getName(), SerializerUtil.fromJSON(SerializerUtil.toJSON(game, player.getName())));
        }
        views.put(SPECTATOR, SerializerUtil.fromJSON(SerializerUtil.toJSON(game, SPECTATOR)));

        for (Player player : game.getPlayers()) {
            execute(game, views, player.getName(), "ready " + CommandParser.encodePlayerName(player.getName()));
        }

        int cardsInPlay = checkCards(game, numDecks, name);
        for (int turn = 0; turn < 1000 && !game.isFinished(); turn++) {
            execute(game, views, game.getCurrentPlayer().getName(), AutoPlay.getValidGameCommand(game));

            int cardsLeft = checkCards(game, numDecks, name);
            assertTrue(cardsLeft <= cardsInPlay, name);
            cardsInPlay = cardsLeft;
            // comparing json is slow, so do not do it every turn, once a view is wrong it does not recover
            if (turn % 20 == 0) {
                checkViews(game, views, name);
            }
        }
        checkViews(game, views, name);
        return game.isFinished();
    }

    /**
     * only the player making the move is told what cards they pick up from the deck
     */
    private static void execute(ShitheadGame game, Map<String, ShitheadGame> views, String playerName, String command) {
        CommandParser parser = new CommandParser();
        String mutation = CommandParser.getMutationCommand(game, command);
        parser.execute(game, mutation);
        views.forEach((viewer, view) -> parser.execute(view, command.startsWith("play hand ") && !viewer.equals(playerName) ? command : mutation));
    }

    private static void checkViews(ShitheadGame game, Map<String, ShitheadGame> views, String name) {
        views.forEach((viewer, view) -> assertEquals(SerializerUtil.toJSON(game, viewer), SerializerUtil.toJSON(view, viewer), name));
    }

    /**
     * checks no card is in the game more times than there are decks
     * @return the number of cards that have not been burned
     */
    private static int checkCards(ShitheadGame game, int numDecks, String name) {
        List<Card> cards = new ArrayList<>(game.getDeck().getCards());
        cards.addAll(game.getWastePile());
        for (Player player : game.getPlayers()) {
            cards.addAll(player.getHand());
            cards.addAll(player.getUpcards());
            cards.addAll(player.getDowncards());
        }
        for (Card card : new HashSet<>(cards)) {
            assertTrue(Collections.frequency(cards, card) <= numDecks, name + " too many " + card);
        }
        return cards.size();
    }
}
