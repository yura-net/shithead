package net.yura.shithead.client;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Deck;
import net.yura.mobile.gui.DesktopPane;
import net.yura.shithead.common.AutoPlay;
import net.yura.shithead.common.CommandParser;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.ShitheadGame;
import net.yura.shithead.uicomponents.CardLocation;
import net.yura.shithead.uicomponents.GameView;
import net.yura.shithead.uicomponents.UICard;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.awt.Component;
import java.awt.EventQueue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Random;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * checks that cards always end up in the correct place, whatever happens while they are moving
 */
class GameUILayoutTest {

    private Component screen;
    private ShitheadGame game;
    private GameUI gameUI;
    private GameView gameView;

    @BeforeEach
    void openGame() throws Exception {
        screen = HeadlessRunner.runApplication(ShitHeadApplicationTest.TestApp.class).getParent();
        await().until(() -> !DesktopPane.getDesktopPane().getAllFrames().isEmpty());

        Deck deck = new Deck(2);
        deck.setRandom(new Random(123));
        game = new ShitheadGame(Arrays.asList("alice", "bob", "carol", "dave"), deck);
        game.deal();
        game.getPlayers().forEach(game::playerReady);
        openGameUI();
    }

    /**
     * nothing is painted or laid out while the app is in the background, but the other players can still make many moves
     */
    @Test
    void manyMovesBeforeNextPaint() throws Exception {
        EventQueue.invokeAndWait(() -> playMoves(50));
        assertCardsInCorrectPlace();
    }

    @Test
    void manyMovesAndRotateBeforeNextPaint() throws Exception {
        EventQueue.invokeAndWait(() -> {
            playMoves(50);
            rotate();
        });
        assertCardsInCorrectPlace();
    }

    @Test
    void rotateWhileCardsAreMoving() throws Exception {
        EventQueue.invokeAndWait(this::rotate); // while the cards are being dealt
        assertCardsInCorrectPlace();
        EventQueue.invokeAndWait(this::rotate);

        game.getPlayers().get(0).getHand().set(0, Card.valueOf("XS"));
        game.setWastePile(new ArrayList<>(Arrays.asList(Card.valueOf("3S"), Card.valueOf("5H"))));
        gameView.revalidate();
        gameView.repaint();
        await().until(() -> cards(CardLocation.WASTE).size() == 2);
        assertCardsInCorrectPlace();

        gameUI.newCommand(CommandParser.getMutationCommand(game, "play hand XS"));
        await().until(() -> cards(CardLocation.BURNED).size() == 3);
        List<UICard> burned = cards(CardLocation.BURNED);
        EventQueue.invokeAndWait(this::rotate); // while the 10 is moving to the waste pile
        EventQueue.invokeAndWait(this::rotate);
        int wasteX = burned.get(0).getX();
        await().until(() -> burned.get(0).getX() > wasteX);
        EventQueue.invokeAndWait(this::rotate); // while the burned cards are leaving the screen, which is now wider
        assertCardsInCorrectPlace();
    }

    @Test
    void dealtCardsAreFaceUpWhileMovingAndOnceTheyArrive() throws Exception {
        assertDealtCardsFaceUp();
        cardsOnceArrived();
        EventQueue.invokeAndWait(new Thread()); // wait for the paint
        assertDealtCardsFaceUp();
    }

    private void assertDealtCardsFaceUp() {
        for (Player player : game.getPlayers()) {
            for (UICard card : gameView.getPlayerHand(player.getName()).getUiCards()) {
                boolean faceUp = card.getLocation() == CardLocation.UP_CARDS
                        || (card.getLocation() == CardLocation.HAND && player.getName().equals("alice"));
                assertEquals(faceUp, card.isFaceUp(), player.getName() + " " + card.getLocation() + " " + card);
            }
        }
    }

    /**
     * the waste pile is public, so cards another player picks up are only hidden once they arrive in their hand
     */
    @Test
    void pickedUpWasteCardsAreFaceUpUntilTheyArrive() throws Exception {
        game.setCurrentPlayer(1); // bob
        game.setWastePile(new ArrayList<>(Arrays.asList(Card.valueOf("3S"), Card.valueOf("5H"))));
        openGameUI();
        cardsOnceArrived();
        List<UICard> waste = cards(CardLocation.WASTE);

        gameUI.newCommand("pickup");
        EventQueue.invokeAndWait(new Thread()); // wait for the paint
        assertTrue(waste.stream().allMatch(c -> c.getLocation() == CardLocation.HAND && c.moving() && c.isFaceUp()));

        await().until(() -> waste.stream().noneMatch(UICard::isFaceUp));
        assertTrue(waste.stream().noneMatch(UICard::moving));
    }

    private void openGameUI() throws Exception {
        gameUI = new GameUI(NewGameSettingsTest.gameText(), game, command -> { });
        gameUI.setMyUsername("alice");
        gameView = GameUIPlayTest.findGameView(DesktopPane.getDesktopPane().getSelectedFrame());
        await().until(() -> gameView.getWidth() > 0); // the UI thread sets the size
        EventQueue.invokeAndWait(new Thread()); // wait for the layout to finish
    }

    private void playMoves(int moves) {
        for (int i = 0; i < moves; i++) {
            gameUI.newCommand(CommandParser.getMutationCommand(game, AutoPlay.getValidGameCommand(game)));
        }
    }

    private void rotate() {
        screen.setSize(screen.getHeight(), screen.getWidth());
        screen.doLayout();
    }

    /**
     * whatever happened before, all cards need to end up in the same place as when opening the same game again
     */
    private void assertCardsInCorrectPlace() throws Exception {
        EventQueue.invokeAndWait(new Thread()); // wait for the paint
        List<String> cards = cardsOnceArrived();
        openGameUI();
        assertEquals(cardsOnceArrived(), cards);
    }

    private List<String> cardsOnceArrived() {
        await().until(() -> cards(CardLocation.BURNED).isEmpty() && allCards().noneMatch(UICard::moving));
        return allCards().map(c -> c.getLocation() + " " + c.getCard() + " " + c.getX() + "," + c.getY()).sorted().collect(Collectors.toList());
    }

    private Stream<UICard> allCards() {
        return Stream.concat(gameView.getTableCards().stream(), game.getPlayers().stream().flatMap(p -> gameView.getPlayerHand(p.getName()).getUiCards().stream()));
    }

    private List<UICard> cards(CardLocation location) {
        return allCards().filter(c -> c.getLocation() == location).collect(Collectors.toList());
    }
}
