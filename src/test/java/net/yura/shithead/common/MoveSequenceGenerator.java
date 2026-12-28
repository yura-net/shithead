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

        List<String> uiGameActions = new ArrayList<>();
        for (Player player : game.getPlayers()) {
            String uiGameAction = "ready " + CommandParser.encodePlayerName(player.getName());
            CommandParserTest.executeUiGameAction(game, uiGameAction);
            uiGameActions.add(uiGameAction);
        }

        while (!game.isFinished()) {
            String uiGameAction = AutoPlay.getValidUiGameAction(game);

            System.out.println("playing: " + uiGameAction);

            uiGameActions.add(uiGameAction);
            CommandParserTest.executeUiGameAction(game, uiGameAction);
        }

        try (BufferedWriter writer = new BufferedWriter(new FileWriter("src/test/resources/hardcoded-game-sequence.txt"))) {
            for (String uiGameAction : uiGameActions) {
                writer.write(uiGameAction);
                writer.newLine();
            }
        }
    }
}
