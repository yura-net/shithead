package net.yura.shithead.client;

import net.yura.cardsengine.Card;
import net.yura.mobile.gui.Application;
import net.yura.mobile.gui.DesktopPane;
import net.yura.mobile.util.RemoteTest;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.ShitheadGame;
import net.yura.shithead.common.json.SerializerUtil;
import net.yura.shithead.uicomponents.GameView;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.awt.EventQueue;
import java.io.File;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SinglePlayerSaveTest {

    /**
     * the app keeps the saved game in the home dir, so without this the test would overwrite your own saved game
     */
    @TempDir
    File tempHome;

    String userHome;

    @BeforeEach
    void setUserHome() {
        userHome = System.getProperty("user.home");
        System.setProperty("user.home", tempHome.getPath());
    }

    @AfterEach
    void restoreUserHome() {
        // stops any AI turns
        ((ShitHeadApplication) Application.getInstance()).singlePlayerGame = null;
        System.setProperty("user.home", userHome);
    }

    @Test
    void savedGameIsResumedWhenAppIsOpenedAgain() {
        ShitHeadApplication app = startNewGame();
        String saved = SerializerUtil.toJSON(app.singlePlayerGame, null);
        app.saveState();
        assertTrue(autoSave().exists());

        ShitHeadApplication reopened = openApp();
        await().until(() -> reopened.singlePlayerGame != null);

        assertEquals(saved, SerializerUtil.toJSON(reopened.singlePlayerGame, null));
        assertFalse(autoSave().exists());
        // the game is on screen and can be played
        await().until(() -> RemoteTest.clickText("Ready"));
        await().until(() -> reopened.singlePlayerGame.isPlaying());
    }

    /**
     * the AI only plays after we make a move, so if it is their turn when the game is resumed, something needs to start them
     */
    @Test
    void aiTakesTheirTurnWhenGameSavedOnAITurnIsResumed() {
        ShitHeadApplication app = startNewGame();
        ShitheadGame game = app.singlePlayerGame;
        Player me = game.getPlayer(ShitHeadApplication.SINGLE_PLAYER_NAME);
        game.playerReady(me);
        game.setCurrentPlayer(1); // the first AI player
        app.saveState();

        ShitHeadApplication reopened = openApp();
        reopened.aiTurnDelay = 0;

        await().until(() -> reopened.singlePlayerGame != null);
        await("the AI players to play until it is my turn").until(() -> me.getName().equals(reopened.singlePlayerGame.getCurrentPlayer().getName()));
    }

    @Test
    void nothingIsSavedOnceTheGameIsClosed() {
        ShitHeadApplication app = startNewGame();
        app.saveState();
        assertTrue(autoSave().exists());

        assertTrue(RemoteTest.clickText("Back"));
        assertNull(app.singlePlayerGame);
        app.saveState();
        assertFalse(autoSave().exists());
    }

    /**
     * once we have played all our cards we are no longer in the game, but the AI players carry on until there is a loser
     */
    @Test
    void aiPlayersFinishTheGameWithoutUsAndItIsNotSaved() throws Exception {
        ShitHeadApplication app = startNewGame();
        app.aiTurnDelay = 200; // slow enough that we can save before the AI players finish
        ShitheadGame game = app.singlePlayerGame;
        Player me = game.getPlayer(ShitHeadApplication.SINGLE_PLAYER_NAME);

        // the end of a game, we have 1 card left, and the AI players have 2 each
        game.getDeck().getCards().clear();
        setCards(me, "5C");
        setCards(game.getPlayers().get(1), "6C", "JC");
        setCards(game.getPlayers().get(2), "9C", "QC");
        game.playerReady(me);
        game.setCurrentPlayer(0);
        app.saveState();
        assertTrue(autoSave().exists());

        GameView gameView = GameUIPlayTest.findGameView(DesktopPane.getDesktopPane().getSelectedFrame());
        GameUIPlayTest.playMyTurn(game, gameView, me);

        // only the AI players are left, saving now removes the old save from when we were still playing
        assertFalse(game.getPlayers().contains(me));
        app.saveState();
        assertFalse(game.isFinished());
        assertFalse(autoSave().exists());

        // the screen still works without us in the game, and the AI players play to the end
        EventQueue.invokeAndWait(gameView::doLayout);
        await().until(game::isFinished);
        EventQueue.invokeAndWait(gameView::doLayout);
        assertTrue(RemoteTest.clickText("Back"));
        assertNull(app.singlePlayerGame);
    }

    private static void setCards(Player player, String... cards) {
        player.getDowncards().clear();
        player.getUpcards().clear();
        player.getHand().clear();
        for (String card : cards) {
            player.getHand().add(Card.valueOf(card));
        }
    }

    private File autoSave() {
        return new File(tempHome, ".shithead/auto.save");
    }

    private static ShitHeadApplication startNewGame() {
        ShitHeadApplication app = openApp();
        await().until(() -> RemoteTest.clickText("Single Player"));
        assertTrue(RemoteTest.clickText("Create"));
        return app;
    }

    private static ShitHeadApplication openApp() {
        HeadlessRunner.runApplication(ShitHeadApplicationTest.TestApp.class);
        return (ShitHeadApplication) Application.getInstance();
    }
}
