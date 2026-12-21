package net.yura.shithead.client;

import net.yura.cardsengine.Card;
import net.yura.mobile.gui.Application;
import net.yura.mobile.gui.DesktopPane;
import net.yura.mobile.gui.components.Component;
import net.yura.mobile.gui.components.Panel;
import net.yura.mobile.util.RemoteTest;
import net.yura.shithead.common.AutoPlay;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.ShitheadGame;
import net.yura.shithead.common.json.SerializerUtil;
import net.yura.shithead.uicomponents.CardImageManager;
import net.yura.shithead.uicomponents.CardLocation;
import net.yura.shithead.uicomponents.GameView;
import net.yura.shithead.uicomponents.UICard;
import org.junit.jupiter.api.Test;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameUIPlayTest {

    /**
     * if this fails, the game from the start, each of our turns and the game at the end are in the failure message
     * and in testOutput/GameUIPlayTest.txt, the start state can be used to replay the same game
     */
    @Test
    public void playGameToEnd() throws IOException {
        HeadlessRunner.runApplication(ShitHeadApplicationTest.TestApp.class);
        await().until(() -> RemoteTest.clickText("Single Player"));
        ShitHeadApplication app = (ShitHeadApplication) Application.getInstance();
        app.aiTurnDelay = 0;
        assertTrue(RemoteTest.clickText("Create"));
        ShitheadGame game = app.singlePlayerGame;
        Player me = game.getPlayer(ShitHeadApplication.SINGLE_PLAYER_NAME);
        GameView gameView = findGameView(DesktopPane.getDesktopPane().getSelectedFrame());
        StringBuilder log = new StringBuilder("start state:\n").append(SerializerUtil.toJSON(game, null)).append("\nturns:\n");
        try {
            assertTrue(RemoteTest.clickText("Ready"));

            for (int turn = 0; turn < 200; turn++) {
                await().until(() -> game.isFinished() || game.getCurrentPlayer() == me);
                if (game.isFinished()) {
                    break;
                }
                gameView.doLayout();
                for (int i = 0; i < 200; i++) {
                    gameView.animate();
                }
                UICard card = cardToClick(game, gameView, me);
                log.append(turn).append(": hand=").append(me.getHand()).append(" upcards=").append(me.getUpcards())
                        .append(" downcards=").append(me.getDowncards().size()).append(" waste=").append(game.getWastePile())
                        .append(" deck=").append(game.getDeck().getCards().size())
                        .append(" click ").append(card.getCard()).append(" in ").append(card.getLocation());
                gameView.processMouseEvent(DesktopPane.RELEASED, card.getX() + CardImageManager.cardWidth / 2, card.getY() + 1, null);
                log.append(" selected=").append(gameView.getSelectedCards()).append('\n');
                if (!gameView.getSelectedCards().isEmpty()) {
                    assertTrue(RemoteTest.clickText("Play"));
                }
            }
            assertTrue(game.isFinished(), "game not finished after 200 turns");
        }
        catch (AssertionError | RuntimeException ex) {
            log.append("end state:\n").append(SerializerUtil.toJSON(game, null)).append('\n');
            File outputFolder = new File("testOutput");
            outputFolder.mkdir();
            Files.write(new File(outputFolder, "GameUIPlayTest.txt").toPath(), log.toString().getBytes(StandardCharsets.UTF_8));
            throw new AssertionError(ex.getMessage() + "\n" + log, ex);
        }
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
