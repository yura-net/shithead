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
import net.yura.shithead.uicomponents.CardImageManager;
import net.yura.shithead.uicomponents.CardLocation;
import net.yura.shithead.uicomponents.GameView;
import net.yura.shithead.uicomponents.UICard;
import org.junit.jupiter.api.Test;
import java.util.List;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameUIPlayTest {

    @Test
    public void playGameToEnd() {
        HeadlessRunner.runApplication(ShitHeadApplicationTest.TestApp.class);
        await().ignoreExceptions().until(() -> RemoteTest.clickText(DesktopPane.getDesktopPane().getSelectedFrame(), "Single Player"));
        ShitHeadApplication app = (ShitHeadApplication) Application.getInstance();
        app.aiTurnDelay = 0;
        assertTrue(RemoteTest.clickText(DesktopPane.getDesktopPane().getSelectedFrame(), "Create"));
        ShitheadGame game = app.singlePlayerGame;
        Player me = game.getPlayer(ShitHeadApplication.SINGLE_PLAYER_NAME);
        GameView gameView = findGameView(DesktopPane.getDesktopPane().getSelectedFrame());
        assertTrue(RemoteTest.clickText(gameView, "Ready"));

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
            gameView.processMouseEvent(DesktopPane.RELEASED, card.getX() + CardImageManager.cardWidth / 2, card.getY() + 1, null);
            if (!gameView.getSelectedCards().isEmpty()) {
                assertTrue(RemoteTest.clickText(gameView, "Play"));
            }
        }
        assertTrue(game.isFinished());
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
