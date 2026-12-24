package net.yura.shithead.client;

import net.yura.cardsengine.Card;
import net.yura.mobile.gui.Application;
import net.yura.mobile.gui.DesktopPane;
import net.yura.mobile.gui.components.Component;
import net.yura.mobile.gui.components.Panel;
import net.yura.mobile.util.RemoteTest;
import net.yura.shithead.common.AutoPlay;
import net.yura.shithead.common.CommandParser;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.ShitheadGame;
import net.yura.shithead.common.json.SerializerUtil;
import net.yura.shithead.uicomponents.CardImageManager;
import net.yura.shithead.uicomponents.CardLocation;
import net.yura.shithead.uicomponents.GameView;
import net.yura.shithead.uicomponents.UICard;
import org.junit.jupiter.api.Test;
import java.awt.EventQueue;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Vector;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameUIPlayTest {

    /**
     * if this fails, the game at the start, every mutation command and the game at the end are in the failure message
     * and in testOutput/GameUIPlayTest.txt, executing the commands on the start state replays the same game
     */
    @Test
    public void playGameToEnd() throws Exception {
        HeadlessRunner.runApplication(ShitHeadApplicationTest.TestApp.class);
        await().until(() -> RemoteTest.clickText("Single Player"));
        ShitHeadApplication app = (ShitHeadApplication) Application.getInstance();
        app.aiTurnDelay = 0;
        assertTrue(RemoteTest.clickText("Create"));
        ShitheadGame game = app.singlePlayerGame;
        Player me = game.getPlayer(ShitHeadApplication.SINGLE_PLAYER_NAME);
        GameView gameView = findGameView(DesktopPane.getDesktopPane().getSelectedFrame());
        String startState = SerializerUtil.toJSON(game, null);
        List<String> commands = new Vector<>(); // the AI turns are on another thread
        Logger commandLogger = Logger.getLogger(CommandParser.class.getName());
        Handler commandHandler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                commands.add(record.getMessage());
            }

            @Override
            public void flush() { }

            @Override
            public void close() { }
        };
        commandLogger.setLevel(Level.FINE);
        commandLogger.addHandler(commandHandler);
        try {
            // from here on all clicks and layouts must be on the UI thread, same as in the real app
            EventQueue.invokeAndWait(() -> assertTrue(RemoteTest.clickText("Ready")));

            for (int turn = 0; turn < 200; turn++) {
                await().until(() -> game.isFinished() || game.getCurrentPlayer() == me);
                if (game.isFinished()) {
                    break;
                }
                EventQueue.invokeAndWait(() -> {
                    gameView.doLayout();
                    for (int i = 0; i < 200; i++) {
                        gameView.animate();
                    }
                    UICard card = cardToClick(game, gameView, me);
                    gameView.processMouseEvent(DesktopPane.RELEASED, card.getX() + CardImageManager.cardWidth / 2, card.getY() + 1, null);
                    if (!gameView.getSelectedCards().isEmpty()) {
                        assertTrue(RemoteTest.clickText("Play"));
                    }
                });
            }
            assertTrue(game.isFinished(), "game not finished after 200 turns");
        }
        catch (AssertionError | Exception ex) {
            String log = "start state:\n" + startState + "\ncommands:\n" + String.join("\n", commands)
                    + "\nend state:\n" + SerializerUtil.toJSON(game, null) + "\n";
            File outputFolder = new File("testOutput");
            outputFolder.mkdir();
            Files.write(new File(outputFolder, "GameUIPlayTest.txt").toPath(), log.getBytes(StandardCharsets.UTF_8));
            throw new AssertionError(ex + "\n" + log, ex);
        }
        finally {
            commandLogger.removeHandler(commandHandler);
            commandLogger.setLevel(null);
        }

        // check the commands are all we need to replay the game
        ShitheadGame replay = SerializerUtil.fromJSON(startState);
        CommandParser parser = new CommandParser();
        for (String command : commands) {
            parser.execute(replay, command);
        }
        assertEquals(SerializerUtil.toJSON(game, null), SerializerUtil.toJSON(replay, null));
    }

    private static GameView findGameView(Component comp) {
        if (comp instanceof GameView) {
            return (GameView) comp;
        }
        if (comp instanceof Panel) {
            for (Component child : (List<Component>) ((Panel) comp).getComponents()) {
                GameView result = findGameView(child);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }

    private static UICard cardToClick(ShitheadGame game, GameView gameView, Player me) {
        List<UICard> myCards = gameView.getPlayerHand(me.getName()).getUiCards();
        if (me.getHand().isEmpty() && me.getUpcards().isEmpty()) {
            return myCards.get(0);
        }
        List<Card> best = AutoPlay.findBestVisibleCards(game);
        if (!best.isEmpty()) {
            return myCards.stream().filter(c -> best.get(0).equals(c.getCard())).findFirst().get();
        }
        CardLocation pile = game.getDeck().getCards().isEmpty() ? CardLocation.WASTE : CardLocation.DECK;
        return gameView.getDeckAndWasteCards().stream().filter(c -> c.getLocation() == pile).reduce((a, b) -> b).get();
    }
}
