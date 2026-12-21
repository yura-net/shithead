package net.yura.shithead.client;

import net.yura.cardsengine.Card;
import net.yura.mobile.gui.DesktopPane;
import net.yura.mobile.util.RemoteTest;
import net.yura.shithead.common.CommandParser;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.ShitheadGame;
import net.yura.shithead.uicomponents.CardImageManager;
import net.yura.shithead.uicomponents.CardLocation;
import net.yura.shithead.uicomponents.GameView;
import net.yura.shithead.uicomponents.UICard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import java.awt.Component;
import java.awt.EventQueue;
import java.awt.image.BufferedImage;
import java.io.File;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Collectors;
import javax.imageio.ImageIO;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GameUIActionsTest {

    private static final String ME = "me";
    private static final int LOSER_BANNER_COLOR = 0xFF111111;

    @TempDir
    File tempDir;

    private final List<String> commands = new ArrayList<>();
    private Component app;
    private ShitheadGame game;
    private Player me;
    private GameView gameView;

    @BeforeEach
    void openGame() {
        app = HeadlessRunner.runApplication(ShitHeadApplicationTest.TestApp.class);
        await().until(() -> !DesktopPane.getDesktopPane().getAllFrames().isEmpty());

        game = new ShitheadGame(Arrays.asList(ME, "other"));
        game.getDeck().getCards().clear();
        game.getDeck().getCards().addAll(cards("6C", "9C"));
        me = game.getPlayer(ME);
        me.getHand().addAll(cards("4H", "5H", "6H"));
        me.getUpcards().addAll(cards("JS", "QS", "KS"));
        me.getDowncards().addAll(cards("4D", "5D", "6D"));
        Player other = game.getPlayer("other");
        other.getHand().addAll(cards("7H", "8H", "9H"));
        other.getUpcards().addAll(cards("7S", "8S", "9S"));
        other.getDowncards().addAll(cards("7D", "8D", "9D"));

        CommandParser parser = new CommandParser();
        new GameUI(NewGameSettingsTest.gameText(), game, command -> {
            commands.add(command);
            parser.parse(game, command);
        }).setMyUsername(ME);
        gameView = GameUIPlayTest.findGameView(DesktopPane.getDesktopPane().getSelectedFrame());
    }

    @Test
    void clickingAHandCardAndAnUpCardSwapsThem() {
        layoutCards();
        click(myCard("4H"));
        click(myCard("KS"));

        assertEquals(Collections.singletonList("swap me KS 4H"), commands);
        assertEquals(cards("KS", "5H", "6H"), me.getHand());
        assertEquals(cards("JS", "QS", "4H"), me.getUpcards());
        assertTrue(gameView.getSelectedCards().isEmpty());
    }

    @Test
    void clickingAnotherCardInTheSamePileSelectsItInstead() {
        layoutCards();
        click(myCard("4H"));
        click(myCard("5H"));

        assertTrue(commands.isEmpty());
        assertEquals(cards("5H"), gameView.getSelectedCards());
    }

    @Test
    void clickingTheWastePilePicksItUp() {
        startPlaying("KH");
        click(topCard(CardLocation.WASTE));

        assertEquals(Collections.singletonList("pickup"), commands);
        assertEquals(cards("4H", "5H", "6H", "KH"), me.getHand());
        assertTrue(game.getWastePile().isEmpty());
    }

    @Test
    void clickingTheDeckPlaysTheTopCard() {
        startPlaying("3H");
        click(topCard(CardLocation.DECK));

        assertEquals(Collections.singletonList("play deck"), commands);
        assertEquals(cards("3H", "9C"), game.getWastePile());
        assertEquals("other", game.getCurrentPlayer().getName());
    }

    @Test
    void clickingTheDeckWhenItIsNotMyTurnDoesNothing() {
        startPlaying("3H");
        game.setCurrentPlayer(1);
        layoutCards();
        click(topCard(CardLocation.DECK));

        assertTrue(commands.isEmpty());
    }

    @Test
    void sortButtonSortsMyHand() {
        assertTrue(RemoteTest.clickText("Sort"));
        // the hand is already sorted, so this reverses it
        assertEquals(cards("6H", "5H", "4H"), me.getHand());
    }

    @Test
    void loserBannerIsOnlyShownToTheLoser() throws Exception {
        startPlaying("3H");
        assertNotEquals(LOSER_BANNER_COLOR, paintBannerPixel());

        game.setPlayers(new ArrayList<>(Collections.singletonList(me)));
        assertEquals(LOSER_BANNER_COLOR, paintBannerPixel());

        // someone else has lost
        me.setName("not me");
        assertNotEquals(LOSER_BANNER_COLOR, paintBannerPixel());
    }

    private void startPlaying(String wasteCard) {
        game.setWastePile(cards(wasteCard));
        for (Player player : game.getPlayers()) {
            game.playerReady(player);
        }
        game.setCurrentPlayer(0);
        layoutCards();
    }

    /**
     * lays out the cards and finishes moving them
     */
    private void layoutCards() {
        gameView.doLayout();
        for (int i = 0; i < 200; i++) {
            gameView.animate();
        }
    }

    private void click(UICard card) {
        gameView.processMouseEvent(DesktopPane.RELEASED, card.getX() + CardImageManager.cardWidth / 2, card.getY() + 1, null);
    }

    private UICard myCard(String card) {
        return gameView.getPlayerHand(ME).getUiCards().stream().filter(c -> Card.valueOf(card).equals(c.getCard())).findFirst().get();
    }

    private UICard topCard(CardLocation location) {
        return gameView.getDeckAndWasteCards().stream().filter(c -> c.getLocation() == location).reduce((a, b) -> b).get();
    }

    /**
     * @return the color at the left edge of the screen, half way down, only the banner is ever painted there
     */
    private int paintBannerPixel() throws Exception {
        DesktopPane.getDesktopPane().getSelectedFrame().repaint();
        EventQueue.invokeAndWait(new Thread());
        File file = new File(tempDir, "game.png");
        HeadlessRunner.saveToFile(app, file);
        BufferedImage image = ImageIO.read(file);
        return image.getRGB(2, image.getHeight() / 2);
    }

    private static List<Card> cards(String... values) {
        return Arrays.stream(values).map(Card::valueOf).collect(Collectors.toList());
    }
}
