package net.yura.shithead.common;

import net.yura.cardsengine.Deck;
import net.yura.shithead.common.json.SerializerUtil;
import org.junit.jupiter.api.Test;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

public class CommandParserIntegrationTest {

    @Test
    public void testHardcoded2PlayerGame() throws Exception {
        ShitheadGame game = new ShitheadGame(2);
        Deck deck = game.getDeck();
        deck.setRandom(new Random(123)); // Fixed seed for predictable game
        game.deal();

        List<String> commands = Files.readAllLines(Paths.get(getClass().getResource("/hardcoded-game-sequence.txt").toURI()));

        for (String uiGameAction : commands) {
            if (game.isFinished()) {
                fail("command not needed: " + uiGameAction);
            }
            CommandParserTest.executeUiGameAction(game, uiGameAction);
        }

        assertTrue(game.isFinished(), "Game should be finished After the hardcoded sequence of moves.");
        assertEquals(1, game.getPlayers().size(), "There should be only one player left.");

        Player loser = game.getPlayers().get(0);
        assertEquals("[7H, 9H, 9C, 5D, 5C, 6H, JH, KD, KS, KC, AH]", loser.getHand().toString());
        assertEquals("[]", loser.getUpcards().toString());
        assertEquals("[AD, 2D]", loser.getDowncards().toString());
    }

    @Test
    public void testHardcoded2DeckGame() throws Exception {
        ShitheadGame game = new ShitheadGame(6, new Deck(2));
        Deck deck = game.getDeck();
        deck.setRandom(new Random(123)); // Fixed seed for predictable game
        game.deal();

        List<String> commands = Files.readAllLines(Paths.get(getClass().getResource("/2decks-game-sequence.txt").toURI()));

        for (String uiGameAction : commands) {
            if (game.isFinished()) {
                fail("command not needed: " + uiGameAction);
            }
            CommandParserTest.executeUiGameAction(game, uiGameAction);
        }

        assertTrue(game.isFinished(), "Game should be finished After the hardcoded sequence of moves.");
        assertEquals(1, game.getPlayers().size(), "There should be only one player left.");

        Player loser = game.getPlayers().get(0);
        assertEquals("[QS, QS, QC]", loser.getHand().toString());
        assertEquals("[3S]", loser.getUpcards().toString());
        assertEquals("[7D, KC, KH]", loser.getDowncards().toString());
    }

    @Test
    public void testSpectatorGame() throws Exception {
        // Setup a game to a certain point
        CommandParser parser = new CommandParser();
        ShitheadGame game = new ShitheadGame(2);
        Deck deck = game.getDeck();
        deck.setRandom(new Random(123)); // Fixed seed
        game.deal();

        String[] setupCommands = {
            "ready Player+1", "ready Player+2",
            "play hand 7D", "play hand 2C", "play hand QS", "play hand KC", "pickup", "play hand JC"
        };

        for (String uiGameAction : setupCommands) {
            CommandParserTest.executeUiGameAction(game, uiGameAction);
        }

        // Serialize from a spectator's POV
        String spectatorJson = net.yura.shithead.common.json.SerializerUtil.toJSON(game, "spectator");

        // Deserialize back
        ShitheadGame spectatorGame = net.yura.shithead.common.json.SerializerUtil.fromJSON(spectatorJson);

        // Continue the game with the spectator's view
        String[] subsequentCommands = {
            "play hand 2C", "play hand 8C", "play hand 9S", "pickup", "play hand 7C", "play hand 7S"
        };

        for (String uiGameAction : subsequentCommands) {
            String mutationCommand = CommandParser.getMutationCommand(game, uiGameAction);
            parser.execute(game, mutationCommand); // at each step we need to also update the full game

            parser.execute(spectatorGame, mutationCommand);
        }

        String json1 = SerializerUtil.toJSON(game, "spectator");
        String json2 = SerializerUtil.toJSON(spectatorGame, "spectator");

        assertEquals(json1, json2);

        assertEquals("Player 1", spectatorGame.getCurrentPlayer().getName());
    }
}
