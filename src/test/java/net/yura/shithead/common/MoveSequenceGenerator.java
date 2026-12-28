package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Deck;
import java.io.BufferedWriter;
import java.io.FileWriter;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

public class MoveSequenceGenerator {

    public static void main(String[] args) throws Exception {
        new MoveSequenceGenerator().generateMoveSequence();
    }

    public void generateMoveSequence() throws IOException {
        ShitheadGame game = new ShitheadGame(2);
        Deck deck = game.getDeck();
        deck.setRandom(new Random(123)); // Same seed as in the test
        game.deal();

        List<String> uiActions = new ArrayList<>();
        for (Player player : game.getPlayers()) {
            String uiAction = "ready " + CommandParser.encodePlayerName(player.getName());
            CommandParserTest.executeUiAction(game, uiAction);
            uiActions.add(uiAction);
        }

        while (!game.isFinished()) {
            String uiAction = AutoPlay.getValidGameCommand(game);

            System.out.println("playing: " + uiAction);

            uiActions.add(uiAction);
            CommandParserTest.executeUiAction(game, uiAction);
        }

        try (BufferedWriter writer = new BufferedWriter(new FileWriter("src/test/resources/hardcoded-game-sequence.txt"))) {
            for (String uiAction : uiActions) {
                writer.write(uiAction);
                writer.newLine();
            }
        }
    }
}
