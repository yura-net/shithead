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
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.Random;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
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
        screen = HeadlessRunner.startTestApp();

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

        gameUI.executeMutationCommand(CommandParser.getMutationCommand(game, "play hand XS"));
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
    void burnedCardsLeaveTheScreenOnAndroidApi24to25AndIOS() throws Exception {
        Field tableUICards = GameView.class.getDeclaredField("tableUICards");
        tableUICards.setAccessible(true);
        EventQueue.invokeAndWait(() -> {
            try {
                tableUICards.set(gameView, new AndroidApi24to25AndIOSCopyOnWriteArrayList<>(gameView.getTableCards()));
            }
            catch (IllegalAccessException ex) {
                throw new IllegalStateException(ex);
            }
        });
        game.getPlayers().get(0).getHand().set(0, Card.valueOf("XS"));
        game.setWastePile(new ArrayList<>(Arrays.asList(Card.valueOf("3S"), Card.valueOf("5H"))));
        GameUIPlayTest.layoutCards(gameView);

        gameUI.executeMutationCommand(CommandParser.getMutationCommand(game, "play hand XS"));
        GameUIPlayTest.layoutCards(gameView); // the 10 moves to the waste pile
        GameUIPlayTest.layoutCards(gameView); // the burned cards leave the screen
        GameUIPlayTest.layoutCards(gameView); // the burned cards are removed
        assertTrue(cards(CardLocation.BURNED).isEmpty());
    }

    /**
     * This class is missing these methods, so it gets the default ones, that use {@link ListIterator#remove()} and
     * {@link ListIterator#set(Object)}, which this class does not support:
     * <ul>
     * <li>Android API 24 to 25 (7.0 and 7.1): removeIf, this was fixed in API 26 (8.0)</li>
     * <li>ALL versions of Android when minSdkVersion is less than 24: removeIf, replaceAll and sort,
     * as desugaring always uses the default methods</li>
     * <li>iOS (Multi-OS Engine): removeIf, replaceAll and sort</li>
     * </ul>
     */
    private static class AndroidApi24to25AndIOSCopyOnWriteArrayList<E> extends CopyOnWriteArrayList<E> {

        AndroidApi24to25AndIOSCopyOnWriteArrayList(Collection<E> elements) {
            super(elements);
        }

        @Override
        public boolean removeIf(Predicate<? super E> filter) {
            boolean removed = false;
            Iterator<E> each = iterator();
            while (each.hasNext()) {
                if (filter.test(each.next())) {
                    each.remove();
                    removed = true;
                }
            }
            return removed;
        }

        @Override
        public void replaceAll(UnaryOperator<E> operator) {
            ListIterator<E> each = listIterator();
            while (each.hasNext()) {
                each.set(operator.apply(each.next()));
            }
        }

        @Override
        public void sort(Comparator<? super E> comparator) {
            List<E> sorted = new ArrayList<>(this);
            sorted.sort(comparator);
            ListIterator<E> each = listIterator();
            for (E element : sorted) {
                each.next();
                each.set(element);
            }
        }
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
                boolean faceUp = card.getLocation() == CardLocation.UP
                        || (card.getLocation() == CardLocation.HAND && player.getName().equals("alice"));
                assertEquals(faceUp, card.isFaceUp(), player.getName() + " " + card.getLocation() + " " + card);
            }
        }
    }

    /**
     * the waste pile is public, so cards another player picks up pause to be seen, and are only hidden once they arrive in their hand
     */
    @Test
    void pickedUpWasteCardsAreFaceUpUntilTheyArrive() throws Exception {
        game.setCurrentPlayer(1); // bob
        game.setWastePile(new ArrayList<>(Arrays.asList(Card.valueOf("3S"), Card.valueOf("5H"))));
        openGameUI();
        cardsOnceArrived();
        List<UICard> waste = cards(CardLocation.WASTE);
        int wasteX = waste.get(0).getX();

        gameUI.executeMutationCommand("pickup");
        EventQueue.invokeAndWait(new Thread()); // wait for the paint
        assertTrue(waste.stream().allMatch(c -> c.getLocation() == CardLocation.HAND && c.moving() && c.isFaceUp()));
        Thread.sleep(300);
        assertTrue(waste.stream().allMatch(c -> c.getX() == wasteX));

        await().until(() -> waste.stream().noneMatch(UICard::isFaceUp));
        assertTrue(waste.stream().noneMatch(UICard::moving));
    }

    @Test
    void hiddenCardsAreShownWhenPlayed() throws Exception {
        for (boolean online : new boolean[] {false, true}) {
            assertShownWhenPlayed("play deck 9D", "3S", CardLocation.DECK, CardLocation.WASTE, online);
            assertShownWhenPlayed("play deck XD", "3S", CardLocation.DECK, CardLocation.BURNED, online);
            assertShownWhenPlayed("play deck 9D", "AS", CardLocation.DECK, CardLocation.HAND, online);
            assertShownWhenPlayed("play down 9D", "3S", CardLocation.DOWN, CardLocation.WASTE, online);
            assertShownWhenPlayed("play down XD", "3S", CardLocation.DOWN, CardLocation.BURNED, online);
            assertShownWhenPlayed("play down 9D", "AS", CardLocation.DOWN, CardLocation.HAND, online);
            assertShownWhenPlayed("play hand 9D", "3S", CardLocation.HAND, CardLocation.WASTE, online);
            assertShownWhenPlayed("play hand XD", "3S", CardLocation.HAND, CardLocation.BURNED, online);
        }
    }

    /**
     * bob plays a card that is face down, everyone needs to see it as it moves to where it ended up
     */
    private void assertShownWhenPlayed(String mutationCommand, String waste, CardLocation from, CardLocation to, boolean online) throws Exception {
        Card played = Card.valueOf(mutationCommand.split(" ")[2]);
        Deck deck = new Deck(1);
        deck.getCards().removeAll(Arrays.asList(played, Card.valueOf(waste)));
        game = new ShitheadGame(Arrays.asList("alice", "bob"), deck);
        game.deal();
        game.getPlayers().forEach(game::playerReady);
        game.setCurrentPlayer(1);
        game.setWastePile(new ArrayList<>(Arrays.asList(Card.valueOf(waste))));
        Player bob = game.getPlayer("bob");
        if (from == CardLocation.DOWN) {
            bob.getHand().clear();
            bob.getUpcards().clear();
        }
        List<Card> pile = from == CardLocation.DECK ? game.getDeck().getCards() : from == CardLocation.HAND ? bob.getHand() : bob.getDowncards();
        pile.set(pile.size() - 1, played);
        if (online) {
            Collections.fill(game.getDeck().getCards(), null);
            Collections.fill(bob.getHand(), null);
            Collections.fill(bob.getDowncards(), null);
        }
        openGameUI();
        GameUIPlayTest.layoutCards(gameView);
        List<UICard> before = cards(from);

        gameUI.executeMutationCommand(mutationCommand);
        EventQueue.invokeAndWait(new Thread()); // wait for the paint

        String message = mutationCommand + " onto " + waste + (online ? " online" : "");
        UICard card = before.stream().filter(c -> c.getCard() == played).findFirst().orElseThrow(() -> new AssertionError(message));
        assertTrue(card.isFaceUp(), message);
        assertTrue(card.moving(), message);
        assertEquals(to, card.getLocation(), message);
    }

    /**
     * with 2 decks a player can draw a card that is identical to one they have just played
     */
    @Test
    void playedCardsComeFromTheHandWhenAnIdenticalCardIsDrawn() throws Exception {
        for (String player : new String[] {"alice", "bob"}) {
            assertPlayedFromHand(player, "3S", CardLocation.WASTE);
            assertPlayedFromHand(player, "9S 9H", CardLocation.BURNED); // 4 of a kind
        }
    }

    private void assertPlayedFromHand(String player, String waste, CardLocation to) throws Exception {
        game = new ShitheadGame(Arrays.asList("alice", "bob"), 2);
        game.deal();
        game.getPlayers().forEach(game::playerReady);
        game.setCurrentPlayer(game.getPlayers().indexOf(game.getPlayer(player)));
        game.setWastePile(Arrays.stream(waste.split(" ")).map(Card::valueOf).collect(Collectors.toList()));
        List<Card> hand = game.getPlayer(player).getHand();
        hand.clear();
        hand.addAll(Arrays.asList(Card.valueOf("9C"), Card.valueOf("9D"), Card.valueOf("4C")));
        game.getDeck().getCards().addAll(Arrays.asList(Card.valueOf("5C"), Card.valueOf("9D")));
        openGameUI();
        GameUIPlayTest.layoutCards(gameView);
        List<UICard> played = gameView.getPlayerHand(player).getUiCards(CardLocation.HAND).subList(0, 2);

        gameUI.executeMutationCommand("play hand 9C 9D pickup 5C 9D");
        EventQueue.invokeAndWait(new Thread()); // wait for the paint

        assertTrue(cards(to).containsAll(played), player + " onto " + waste);
    }

    private void openGameUI() throws Exception {
        gameUI = new GameUI(NewGameSettingsTest.gameText(), game);
        gameUI.setMyUsername("alice");
        gameView = GameUIPlayTest.findGameView(DesktopPane.getDesktopPane().getSelectedFrame());
        await().until(() -> gameView.getWidth() > 0); // the UI thread sets the size
        EventQueue.invokeAndWait(new Thread()); // wait for the layout to finish
    }

    private void playMoves(int moves) {
        for (int i = 0; i < moves; i++) {
            gameUI.executeMutationCommand(CommandParser.getMutationCommand(game, AutoPlay.getValidGameAction(game)));
        }
    }

    private void rotate() {
        screen.setSize(screen.getHeight(), screen.getWidth());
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
