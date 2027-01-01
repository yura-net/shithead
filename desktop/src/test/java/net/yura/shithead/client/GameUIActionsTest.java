package net.yura.shithead.client;

import net.yura.cardsengine.Card;
import net.yura.mobile.gui.DesktopPane;
import net.yura.mobile.gui.Graphics2D;
import net.yura.mobile.util.RemoteTest;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.ShitheadGame;
import net.yura.shithead.uicomponents.CardLocation;
import net.yura.shithead.uicomponents.GameView;
import net.yura.shithead.uicomponents.UICard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.awt.EventQueue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import javax.microedition.lcdui.Image;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * checks that clicking on the game screen sends the correct command, what the commands do is tested in the core tests
 */
class GameUIActionsTest {

    private static final String ME = "me";

    /**
     * all the commands sent by the game screen
     */
    private final List<String> commands = new ArrayList<>();
    private ShitheadGame game;
    private Player me;
    private Player other;
    private GameView gameView;

    @BeforeEach
    void openGame() {
        HeadlessRunner.startTestApp();

        game = new ShitheadGame(Arrays.asList(ME, "other"));
        game.getDeck().getCards().clear();
        game.getDeck().getCards().addAll(cards("6C", "9C"));
        me = game.getPlayer(ME);
        me.getHand().addAll(cards("4H", "5H", "6H"));
        me.getUpcards().addAll(cards("JS", "QS", "KS"));
        me.getDowncards().addAll(cards("4D", "5D", "6D"));
        other = game.getPlayer("other");
        other.getHand().addAll(cards("7H", "8H", "9H"));
        other.getUpcards().addAll(cards("7S", "8S", "9S"));
        other.getDowncards().addAll(cards("7D", "8D", "9D"));

        GameUI gameUI = new GameUI(NewGameSettingsTest.gameText(), game);
        gameUI.uiGameActionListener = commands::add;
        gameUI.setMyUsername(ME);
        gameView = GameUIPlayTest.findGameView(DesktopPane.getDesktopPane().getSelectedFrame());
        await().until(() -> gameView.getWidth() > 0); // the UI thread sets the size
    }

    @Test
    void clickingAHandCardAndAnUpCardSwapsThem() throws Exception {
        GameUIPlayTest.layoutCards(gameView);
        GameUIPlayTest.click(gameView, myCard("4H"));
        GameUIPlayTest.click(gameView, myCard("KS"));

        assertEquals(Collections.singletonList("swap me KS 4H"), commands);
        assertTrue(gameView.getSelectedCards().isEmpty());
    }

    @Test
    void clickingAnotherCardInTheSamePileSelectsItInstead() throws Exception {
        GameUIPlayTest.layoutCards(gameView);
        GameUIPlayTest.click(gameView, myCard("4H"));
        GameUIPlayTest.click(gameView, myCard("5H"));

        assertTrue(commands.isEmpty());
        assertEquals(cards("5H"), gameView.getSelectedCards());
    }

    @Test
    void clickingTheWastePilePicksItUp() throws Exception {
        startPlaying();
        GameUIPlayTest.click(gameView, GameUIPlayTest.findCardInPile(gameView, CardLocation.WASTE));

        assertEquals(Collections.singletonList("pickup"), commands);
    }

    @Test
    void clickingTheDeckPlaysTheTopCard() throws Exception {
        startPlaying();
        GameUIPlayTest.click(gameView, GameUIPlayTest.findCardInPile(gameView, CardLocation.DECK));

        assertEquals(Collections.singletonList("play deck"), commands);
    }

    @Test
    void clickingWhenItIsNotMyTurnDoesNothing() throws Exception {
        startPlaying();
        game.setCurrentPlayer(1);
        // clicking any card plays a down card when the current player only has down cards left, so make sure we can not play theirs
        other.getHand().clear();
        other.getUpcards().clear();
        GameUIPlayTest.layoutCards(gameView);
        GameUIPlayTest.click(gameView, GameUIPlayTest.findCardInPile(gameView, CardLocation.DECK));
        GameUIPlayTest.click(gameView, GameUIPlayTest.findCardInPile(gameView, CardLocation.WASTE));
        GameUIPlayTest.click(gameView, myCard("4H"));

        assertTrue(commands.isEmpty());
    }

    @Test
    void allPossibleMovesAreHighlightedOnlyOnMyTurn() throws Exception {
        GameUIPlayTest.layoutCards(gameView);
        assertEquals(0, highlighted(CardLocation.DECK)); // still rearranging

        startPlaying();
        // there are 2 cards in the deck, but only the top one is highlighted
        assertEquals(1, highlighted(CardLocation.DECK));
        assertEquals(1, highlighted(CardLocation.WASTE));
        assertEquals(3, highlighted(CardLocation.HAND));
        assertEquals(0, highlighted(CardLocation.UP));
        assertEquals(0, highlighted(CardLocation.DOWN));

        game.setCurrentPlayer(1);
        GameUIPlayTest.layoutCards(gameView);
        for (CardLocation location : CardLocation.values()) {
            assertEquals(0, highlighted(location), location.name());
        }
    }

    @Test
    void downCardsAreHighlightedWhenTheyAreTheOnlyCardsLeft() throws Exception {
        me.getHand().clear();
        me.getUpcards().clear();
        startPlaying();
        assertEquals(3, highlighted(CardLocation.DOWN));

        game.setPlayers(Collections.singletonList(me)); // game over
        GameUIPlayTest.layoutCards(gameView);
        assertFalse(gameView.getPlayerHand(ME).isWaitingForInput());
        assertEquals(0, highlighted(CardLocation.DOWN));
    }

    @Test
    void burnedWastePileIsNotHighlighted() throws Exception {
        startPlaying();
        game.setWastePile(new ArrayList<>());
        EventQueue.invokeAndWait(gameView::doLayout);

        assertTrue(gameView.getTableCards().stream().anyMatch(c -> c.getLocation() == CardLocation.BURNED));
        assertEquals(0, highlighted(CardLocation.BURNED));
    }

    @Test
    void sortButtonSortsMyHand() {
        assertTrue(RemoteTest.clickText("Sort"));
        // the hand is already sorted, so this reverses it
        assertEquals(cards("6H", "5H", "4H"), me.getHand());
    }

    @Test
    void onlyTheLoserIsToldTheyAreTheShithead() throws Exception {
        startPlaying();
        assertFalse(paintedText().contains("Game Over!"));
        assertFalse(paintedText().contains("You're the Shithead!"));

        // the last player left in the game is the loser
        game.setPlayers(Collections.singletonList(me));
        assertTrue(paintedText().contains("You're the Shithead!"));
        assertFalse(paintedText().contains("Game Over!"));

        game.setPlayers(Collections.singletonList(other));
        assertTrue(paintedText().contains("Game Over!"));
        assertFalse(paintedText().contains("You're the Shithead!"));
    }

    private void startPlaying() throws Exception {
        game.setWastePile(cards("3H"));
        for (Player player : game.getPlayers()) {
            game.playerReady(player);
        }
        game.setCurrentPlayer(0);
        GameUIPlayTest.layoutCards(gameView);
    }

    private long highlighted(CardLocation location) {
        return Stream.concat(gameView.getTableCards().stream(), gameView.getPlayerHand(ME).getUiCards().stream())
                .filter(c -> c.getLocation() == location && c.isPlayable()).count();
    }

    private UICard myCard(String card) {
        return gameView.getPlayerHand(ME).getUiCards().stream().filter(c -> Card.valueOf(card).equals(c.getCard())).findFirst().get();
    }

    /**
     * @return all the text that is drawn when the game is painted
     */
    private List<String> paintedText() {
        List<String> text = new ArrayList<>();
        gameView.paintComponent(new Graphics2D(Image.createImage(gameView.getWidth(), gameView.getHeight()).getGraphics()) {
            @Override
            public void drawString(String string, int x, int y) {
                text.add(string);
            }
        });
        return text;
    }

    private static List<Card> cards(String... values) {
        return Arrays.stream(values).map(Card::valueOf).collect(Collectors.toList());
    }
}
