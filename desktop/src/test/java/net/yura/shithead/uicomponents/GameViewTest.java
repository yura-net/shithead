package net.yura.shithead.uicomponents;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Deck;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import net.yura.mobile.gui.Animation;
import net.yura.mobile.gui.DesktopPane;
import net.yura.shithead.client.HeadlessRunner;
import net.yura.shithead.client.ShitHeadApplication;
import net.yura.shithead.common.AutoPlay;
import net.yura.shithead.common.CommandParser;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.ShitheadGame;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import java.awt.EventQueue;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Objects;
import java.util.Random;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Verifies pixel positions of every card after the initial deal animation
 * completes in a 5-player game.
 *
 * Screen: 320 x 560. Display density 1.0 (XULLoader.adjustSizeToDensity(n) == n).
 *
 * All expected coordinates are pre-calculated from the layout algorithm so
 * that the test body contains no runtime maths.
 */
class GameViewTest {

    // X offsets of 3 cards relative to their hand centre (spacing=2 between cards)
    // handWidth = 3*44 + 2*2 = 136, startX = -136/2 = -68, step = CARD_W+2 = 46
    private static final int[] THREE_CARD_X_OFFSETS = { -68, -22, 24 };

    // Vertical gap from hand centre to first card row: (CARD_H + 2*overlap) / 2 = (80+40)/2 = 60
    private static final int Y_START_OFFSET = 60;

    // Vertical gap between card layers (overlap = CARD_H/4 = 20)
    private static final int LAYER_GAP = 20;

    // Screen dimensions
    private static final int SCREEN_W = 320;
    private static final int SCREEN_H = 560;

    // -------------------------------------------------------------------------
    // Local player (alice) — bottom of the screen
    //
    // Hand centre y = SCREEN_H - padding(2) - extraHandHeight(0) - CARD_H(80)
    //                 - upCardsOffset(20) - handCardsOffset(40) + Y_START_OFFSET(60)
    //               = 560 - 2 - 0 - 80 - 20 - 40 + 60 = 478
    // yCardsStart   = 478 - 60 = 418
    // -------------------------------------------------------------------------
    private static final int LOCAL_PLAYER_CX = 160;  // screen centre X
    private static final int LOCAL_PLAYER_Y_DOWN = 418;
    private static final int LOCAL_PLAYER_Y_UP = 438;  // 418 + LAYER_GAP
    private static final int LOCAL_PLAYER_Y_HAND = 478;  // 418 + LAYER_GAP + CARD_H/2 (not-yet-ready offset)

    // -------------------------------------------------------------------------
    // Remote player hand centres for a 5-player game on 320x560
    //
    // angle = π/2 + 0.2π + 0.32π*position  (radiusX=145, radiusY=190)
    // handCentreX = 160 + (int)(145 * cos(angle))
    // handCentreY = 280 + (int)(190 * sin(angle))
    //
    //   bob   position=1 → angle≈1.02π → centre ( 16, 269)
    //   carol position=2 → angle≈1.34π → centre ( 91, 114)
    //   dave  position=3 → angle≈1.66π → centre (229, 114)
    //   eve   position=4 → angle≈1.98π → centre (304, 269)
    // -------------------------------------------------------------------------
    private static final String[] REMOTE_NAMES    = { "bob",  "carol", "dave",  "eve"  };
    private static final int[]    REMOTE_CENTRE_X = {  16,     91,     229,     304   };
    private static final int[]    REMOTE_CENTRE_Y = { 269,    114,     114,     269   };

    // -------------------------------------------------------------------------
    // Deck: 3 visible cards stacked at x=115 (=160 - CARD_W - padding/2 = 160-44-1)
    //
    // lowestY  = ALICE_Y_DOWN - adjustSizeToDensity(20) - padding = 418 - 20 - 2 = 396
    // stackH   = CARD_H + (3-1)*padding = 80 + 4 = 84
    // yStart   = min(lowestY - stackH, CENTER_Y - stackH/2) = min(312, 238) = 238
    // -------------------------------------------------------------------------
    private static final int   DECK_X  = 115;
    private static final int[] DECK_YS = { 238, 240, 242 };  // yStart + i*padding

    @BeforeAll
    static void setupSwingMeEnvironment() throws Exception {
        HeadlessRunner.runApplication(ShitHeadApplication.class);
        await().atMost(10, TimeUnit.SECONDS)
                .until(() -> !DesktopPane.getDesktopPane().getAllFrames().isEmpty());
        EventQueue.invokeAndWait(new Thread());
    }

    @Test
    void testInitialCardPositionsAfterAnimation() throws Exception {
        assertLayout(newGame(1));
    }

    /**
     * With two decks the deck is larger but each player still holds 3 down/up/hand cards, so
     * all pixel positions are identical to the single-deck case.  The important thing this test
     * checks is that duplicate cards (same rank+suit from each deck) each get their own UICard
     * and end up at the correct, distinct position.
     */
    @Test
    void testInitialCardPositionsAfterAnimation_twoDecks() throws Exception {
        assertLayout(newGame(2));
    }

    @Test
    void testInitialCardPositionsAfterAnimation_threeDecks() throws Exception {
        assertLayout(newGame(3));
    }

    // -------------------------------------------------------------------------
    // Waste pile: stacked at x=161 (=160 + padding/2), same yStart as the deck (238)
    // older cards step by dip(1), the last 3 by padding(2),
    // cards that need their rank visible step by CARD_H/10 (8)
    // -------------------------------------------------------------------------
    private static final int WASTE_X = 161;

    /**
     * 5, 3, 4, 8, 8 with no invisible card: only the 8, 8 run on top is spread out
     */
    @Test
    void testWastePilePositions_sameRankRun() throws Exception {
        assertWastePile(null, new String[] {"5S", "3H", "4C", "8D", "8C"}, new int[] {238, 239, 240, 242, 250});
    }

    /**
     * 5, 3, 4, 8, 8 with invisible 8: the 4 under the 8s and both 8s are spread out
     */
    @Test
    void testWastePilePositions_invisibleCards() throws Exception {
        assertWastePile(Rank.EIGHT, new String[] {"5S", "3H", "4C", "8D", "8C"}, new int[] {238, 239, 240, 248, 256});
    }

    /**
     * 5, 4, 4, 8 with invisible 8: only one 4 under the 8 and the 8 are spread out,
     * as a burn can not happen with an invisible card in the sequence, so the other 4 does not matter
     */
    @Test
    void testWastePilePositions_invisibleCardOnSameRankRun() throws Exception {
        assertWastePile(Rank.EIGHT, new String[] {"5S", "4H", "4C", "8D"}, new int[] {238, 239, 241, 249});
    }

    private static void assertWastePile(Rank invisible, String[] cards, int[] expectedYs) throws Exception {
        ShitheadGame game = newGame(1);
        game.setInvisible(invisible);
        game.setWastePile(cards(cards));

        GameView view = new GameView();
        view.setGame(game);
        view.setMyUsername("alice");
        view.setSize(SCREEN_W, SCREEN_H);
        Animation.FPS = 1000;
        view.doLayout();

        await().atMost(10, TimeUnit.SECONDS).until(() -> view.getTableCards().stream().noneMatch(UICard::moving));

        List<UICard> waste = view.getTableCards().stream().filter(c -> c.getLocation() == CardLocation.WASTE).collect(Collectors.toList());
        assertEquals(cards.length, waste.size(), "waste visible card count");
        for (int i = 0; i < cards.length; i++) {
            Card card = Card.valueOf(cards[i]);
            UICard uiCard = waste.stream().filter(c -> card.equals(c.getCard())).findFirst().orElseThrow(() -> new AssertionError("no UICard for " + card));
            assertCardAt("waste[" + i + "] " + card, uiCard, WASTE_X, expectedYs[i]);
        }
    }

    private static List<UICard> burnedCards(GameView view) {
        return view.getTableCards().stream().filter(c -> c.getLocation() == CardLocation.BURNED).collect(Collectors.toList());
    }

    /**
     * the drawn card is identical to one that was just burned, as can happen with more than 1 deck
     */
    @Test
    void testBurnedCardsGatherOnWastePileThenLeaveScreenAndAreNotReused() throws Exception {
        ShitheadGame game = newGame(2);
        game.getPlayers().forEach(game::playerReady);
        game.setCurrentPlayer(1); // bob
        Card ten = Card.getCardByRankSuit(Rank.TEN, Suit.SPADES);
        game.getPlayers().get(1).getHand().set(0, ten);
        Card drawn = game.getTopCardFromDeck();
        game.setWastePile(new ArrayList<>(Collections.singletonList(drawn)));

        GameView view = new GameView();
        view.setGame(game);
        view.setMyUsername("alice");
        Animation.FPS = 1000;
        view.setSize(SCREEN_W, SCREEN_H);
        view.doLayout();
        await().atMost(10, TimeUnit.SECONDS).until(() -> !anyCardMoving(game, view));

        assertTrue(game.playCards(Collections.singletonList(ten)));
        assertTrue(game.getWastePile().isEmpty());
        assertTrue(game.getPlayer("bob").getHand().contains(drawn));
        view.doLayout();

        assertTrue(view.getPlayerHand("bob").getUiCards(CardLocation.HAND).stream().noneMatch(UICard::isFaceUp));
        List<UICard> burned = burnedCards(view);
        assertEquals(Arrays.asList(drawn, ten), burned.stream().map(UICard::getCard).collect(Collectors.toList()));
        assertTrue(burned.stream().allMatch(UICard::isFaceUp));

        await().atMost(10, TimeUnit.SECONDS).until(() -> burned.stream().noneMatch(UICard::moving));
        for (int i = 0; i < burned.size(); i++) {
            assertCardAt("burned " + burned.get(i), burned.get(i), WASTE_X, new int[] {240, 248}[i]);
        }

        view.doLayout();
        await().atMost(10, TimeUnit.SECONDS).until(() -> burned.stream().noneMatch(UICard::moving));
        burned.forEach(c -> assertCardAt("burned " + c, c, SCREEN_W, 0));
        view.doLayout();
        assertTrue(burnedCards(view).isEmpty());
    }

    /**
     * nothing is painted or laid out while the app is in the background, but the other players can still make many moves
     */
    @Test
    void testManyMovesBeforeNextLayout() {
        ShitheadGame game = newGame(2);
        AppView view = newView(game, SCREEN_W, SCREEN_H);
        playMoves(game, 50);
        view.revalidate(); // same as GameUI does after each move, but there is only 1 layout for all of them
        assertCardsArriveInCorrectPlace(game, view);
    }

    @Test
    void testManyMovesAndRotateBeforeNextLayout() {
        ShitheadGame game = newGame(2);
        AppView view = newView(game, SCREEN_W, SCREEN_H);
        playMoves(game, 50);
        view.revalidate();
        view.setSize(SCREEN_H, SCREEN_W);
        assertCardsArriveInCorrectPlace(game, view);
    }

    @Test
    void testRotateWhileCardsAreMoving() {
        ShitheadGame game = newGame(1);
        game.getPlayers().forEach(game::playerReady);
        game.setCurrentPlayer(1); // bob
        Card ten = Card.getCardByRankSuit(Rank.TEN, Suit.SPADES);
        game.getPlayers().get(1).getHand().set(0, ten);
        game.setWastePile(new ArrayList<>(cards("3S", "5H")));
        AppView view = newView(game, SCREEN_W, SCREEN_H);
        view.setSize(SCREEN_H, SCREEN_W); // while the cards are being dealt
        assertCardsArriveInCorrectPlace(game, view);

        assertTrue(game.playCards(Collections.singletonList(ten)));
        view.doLayout();
        assertEquals(3, burnedCards(view).size());
        view.setSize(SCREEN_W, SCREEN_H); // while the 10 is moving to the waste pile
        await().atMost(10, TimeUnit.SECONDS).until(() -> view.layoutRequested);
        view.doLayout();
        view.setSize(SCREEN_H, SCREEN_W); // while the burned cards are leaving the screen, which is now wider
        assertCardsArriveInCorrectPlace(game, view);
    }

    private static void playMoves(ShitheadGame game, int moves) {
        game.getPlayers().forEach(game::playerReady);
        CommandParser parser = new CommandParser();
        for (int i = 0; i < moves; i++) {
            parser.parse(game, AutoPlay.getValidGameCommand(game));
        }
    }

    /**
     * same as in the app, this only does a layout when something asks for it, so we can see if any cards get stuck
     */
    private static class AppView extends GameView {
        volatile boolean layoutRequested;

        @Override
        public void revalidate() {
            layoutRequested = true;
        }

        @Override
        public void doLayout() {
            layoutRequested = false;
            super.doLayout();
        }
    }

    private static AppView newView(ShitheadGame game, int width, int height) {
        AppView view = new AppView();
        view.setGame(game);
        view.setMyUsername("alice");
        Animation.FPS = 1000;
        view.setSize(width, height);
        view.doLayout();
        return view;
    }

    /**
     * whatever happened before, all cards need to end up in the same place as in a new view of the same game
     */
    private static void assertCardsArriveInCorrectPlace(ShitheadGame game, AppView view) {
        assertEquals(cardsOnceArrived(game, newView(game, view.getWidth(), view.getHeight())), cardsOnceArrived(game, view));
    }

    private static List<String> cardsOnceArrived(ShitheadGame game, AppView view) {
        await().atMost(10, TimeUnit.SECONDS).until(() -> {
            if (view.layoutRequested) {
                view.doLayout();
            }
            return !anyCardMoving(game, view) && burnedCards(view).isEmpty();
        });
        return Stream.concat(view.getTableCards().stream(), game.getPlayers().stream().flatMap(p -> view.getPlayerHand(p.getName()).getUiCards().stream()))
                .map(c -> c.getLocation() + " " + c.getCard() + " " + c.getX() + "," + c.getY()).sorted().collect(Collectors.toList());
    }

    @Test
    void testGetNumberOfWasteCardsToShow() {
        assertEquals(1, GameView.getNumberOfWasteCardsToShow(cards("5S"), null));
        assertEquals(1, GameView.getNumberOfWasteCardsToShow(cards("5S", "6S"), null));
        assertEquals(2, GameView.getNumberOfWasteCardsToShow(cards("5S", "6S", "6H"), null));
        assertEquals(3, GameView.getNumberOfWasteCardsToShow(cards("5S", "6S", "6H", "6D"), null));
        // 8 is not invisible, so the 4 underneath does not need showing
        assertEquals(1, GameView.getNumberOfWasteCardsToShow(cards("3S", "4S", "8H"), null));
    }

    @Test
    void testGetNumberOfWasteCardsToShow_invisible() {
        assertEquals(3, GameView.getNumberOfWasteCardsToShow(cards("3S", "4S", "8H", "8D"), Rank.EIGHT));
        // only one card under the invisible cards matters, a burn can not happen with an invisible card in the sequence
        assertEquals(2, GameView.getNumberOfWasteCardsToShow(cards("3S", "4S", "4H", "8D"), Rank.EIGHT));
        assertEquals(3, GameView.getNumberOfWasteCardsToShow(cards("4C", "4S", "4H", "8D", "8C"), Rank.EIGHT));
        // no invisible card on top, so all cards of the same rank are shown
        assertEquals(3, GameView.getNumberOfWasteCardsToShow(cards("3S", "4S", "4H", "4D"), Rank.EIGHT));
        assertEquals(2, GameView.getNumberOfWasteCardsToShow(cards("3S", "4S", "8D"), Rank.EIGHT));
        // invisible card not on top makes no difference
        assertEquals(1, GameView.getNumberOfWasteCardsToShow(cards("8S", "4S", "5H"), Rank.EIGHT));
        // only invisible cards, they all get shown
        assertEquals(2, GameView.getNumberOfWasteCardsToShow(cards("8S", "8H"), Rank.EIGHT));
        assertEquals(1, GameView.getNumberOfWasteCardsToShow(cards("8S"), Rank.EIGHT));
    }

    @Test
    void testGetNumberOfWasteCardsToShow_joker() {
        assertEquals(1, GameView.getNumberOfWasteCardsToShow(cards("RJ"), null));
        assertEquals(2, GameView.getNumberOfWasteCardsToShow(cards("3S", "4S", "RJ"), null));
        assertEquals(3, GameView.getNumberOfWasteCardsToShow(cards("3S", "4S", "BJ", "RJ"), null));
        // joker and invisible card are both see through
        assertEquals(3, GameView.getNumberOfWasteCardsToShow(cards("3S", "4S", "8S", "RJ"), Rank.EIGHT));
        // joker under the top cards does not matter
        assertEquals(2, GameView.getNumberOfWasteCardsToShow(cards("RJ", "5S", "5H"), null));
        assertEquals(1, GameView.getNumberOfWasteCardsToShow(cards("RJ", "5S"), null));
    }

    private static List<Card> cards(String... cards) {
        return Arrays.stream(cards).map(Card::valueOf).collect(Collectors.toList());
    }

    private static ShitheadGame newGame(int decks) {
        Deck deck = new Deck(decks);
        deck.setRandom(new Random(123));
        ShitheadGame game = new ShitheadGame(Arrays.asList("alice", "bob", "carol", "dave", "eve"), deck);
        game.deal();
        return game;
    }

    private static void assertLayout(ShitheadGame game) throws Exception {
        GameView view = new GameView();
        view.setGame(game);
        view.setMyUsername("alice");
        view.setSize(SCREEN_W, SCREEN_H); // triggers doLayout() → layoutCards()

        Animation.FPS = 1000; // speed up animation thread

        assertLayout(game, view);
        // we want to make sure its still correct after doing another layout
        assertLayout(game, view);
    }

    private static void assertLayout(ShitheadGame game, GameView view) {
        view.doLayout();

        await().atMost(10, TimeUnit.SECONDS).until(() -> !anyCardMoving(game, view));

        // Local player
        assertPlayerCards("alice", view.getPlayerHand("alice"),
                LOCAL_PLAYER_CX, LOCAL_PLAYER_Y_DOWN, LOCAL_PLAYER_Y_UP, LOCAL_PLAYER_Y_HAND);

        // Remote players
        for (int i = 0; i < REMOTE_NAMES.length; i++) {
            int yStart = REMOTE_CENTRE_Y[i] - Y_START_OFFSET;
            assertPlayerCards(REMOTE_NAMES[i], view.getPlayerHand(REMOTE_NAMES[i]),
                    REMOTE_CENTRE_X[i], yStart, yStart + LAYER_GAP, yStart + LAYER_GAP * 2);
        }

        // Deck
        List<UICard> deckCards = view.getTableCards();
        assertEquals(3, deckCards.size(), "deck visible card count");
        for (int i = 0; i < deckCards.size(); i++) {
            assertEquals(CardLocation.DECK, deckCards.get(i).getLocation());
            assertCardAt("deck[" + i + "]", deckCards.get(i), DECK_X, DECK_YS[i]);
        }

        // Every UICard across all player hands must be a distinct object — if two cards share a
        // UICard the one-UICard-per-card invariant (needed for correct positioning) is broken.
        assertAllUICardsUnique(game, view);
    }

    private static void assertPlayerCards(String name, PlayerHand hand,
                                          int cx, int downY, int upY, int handY) {
        assertLayer(name + " down", hand.getUiCards(CardLocation.DOWN_CARDS), cx, downY);
        assertLayer(name + " up",   hand.getUiCards(CardLocation.UP_CARDS),   cx, upY);
        assertLayer(name + " hand", hand.getUiCards(CardLocation.HAND),       cx, handY);
    }

    private static void assertLayer(String label, List<UICard> cards, int cx, int expectedY) {
        assertEquals(3, cards.size(), label + " count");
        for (int i = 0; i < cards.size(); i++) {
            assertCardAt(label + "[" + i + "]", cards.get(i), cx + THREE_CARD_X_OFFSETS[i], expectedY);
        }
    }

    private static void assertCardAt(String label, UICard card, int expectedX, int expectedY) {
        assertEquals(expectedX, card.getX(), label + " x");
        assertEquals(expectedY, card.getY(), label + " y");
    }

    private static void assertAllUICardsUnique(ShitheadGame game, GameView view) {
        IdentityHashMap<UICard, String> seen = new IdentityHashMap<>();
        List<UICard> allCards = new ArrayList<>(view.getTableCards());
        for (Player player : game.getPlayers()) {
            PlayerHand hand = view.getPlayerHand(player.getName());
            if (hand != null) {
                allCards.addAll(hand.getUiCards());
            }
        }
        for (UICard card : allCards) {
            String prev = seen.put(card, card.toString());
            if (prev != null) {
                fail("UICard used for multiple cards: " + card);
            }
        }
    }

    private static boolean anyCardMoving(ShitheadGame game, GameView view) {
        if (view.getTableCards().stream().anyMatch(UICard::moving)) return true;
        for (Player player : game.getPlayers()) {
            PlayerHand hand = view.getPlayerHand(player.getName());
            if (hand == null) continue;
            for (UICard card : hand.getUiCards()) {
                if (card.moving()) return true;
            }
        }
        return false;
    }

    @Test
    void testGetUnusedCards_AllMatched() {
        Card c1 = Card.valueOf("7H");
        Card c2 = Card.valueOf("8S");
        List<UICard> source = new ArrayList<>(Arrays.asList(
                new UICard(c1, CardLocation.HAND, true, 0, 0),
                new UICard(c2, CardLocation.HAND, true, 0, 0)
        ));
        List<Card> actual = Arrays.asList(c1, c2);

        List<UICard> result = GameView.getUnusedCards(source, actual);

        assertTrue(result.isEmpty());
        assertEquals(2, source.size());
    }

    @Test
    void testGetUnusedCards_SomeUnmatched() {
        Card c1 = Card.valueOf("7H");
        Card c2 = Card.valueOf("8S");
        Card c3 = Card.valueOf("9D");
        UICard ui1 = new UICard(c1, CardLocation.HAND, true, 0, 0);
        UICard ui2 = new UICard(c2, CardLocation.HAND, true, 0, 0);
        List<UICard> source = new ArrayList<>(Arrays.asList(ui1, ui2));
        List<Card> actual = Arrays.asList(c1, c3); // c2 is missing from actual, c3 is new

        List<UICard> result = GameView.getUnusedCards(source, actual);

        assertEquals(1, result.size());
        assertEquals(ui2, result.get(0));
        assertEquals(1, source.size());
        assertEquals(ui1, source.get(0));
    }

    @Test
    void testGetUnusedCards_NullCards() {
        Card c1 = Card.valueOf("7H");
        UICard ui1 = new UICard(c1, CardLocation.HAND, true, 0, 0);
        UICard uiNull1 = new UICard(null, CardLocation.DECK, false, 0, 0);
        UICard uiNull2 = new UICard(null, CardLocation.DECK, false, 0, 0);
        List<UICard> source = new ArrayList<>(Arrays.asList(ui1, uiNull1, uiNull2));

        // actual only has c1 and one unknown card. So one null UICard should be returned.
        List<Card> actual = Arrays.asList(c1, null);

        List<UICard> result = GameView.getUnusedCards(source, actual);

        assertEquals(1, result.size());
        assertEquals(uiNull1, result.get(0));
        assertEquals(2, source.size());
        assertTrue(source.contains(ui1));
        assertTrue(source.contains(uiNull2));
    }

    @Test
    void testGetUnusedCards_EmptyActual() {
        Card c1 = Card.valueOf("7H");
        UICard ui1 = new UICard(c1, CardLocation.HAND, true, 0, 0);
        List<UICard> source = new ArrayList<>(Arrays.asList(ui1));
        List<Card> actual = Arrays.asList();

        List<UICard> result = GameView.getUnusedCards(source, actual);

        assertEquals(1, result.size());
        assertEquals(ui1, result.get(0));
        assertTrue(source.isEmpty());
    }

    @Test
    void testGetUnusedCards_DoesNotReturnSameNullCardTwice() {
        Card c1 = Card.valueOf("7H");

        UICard ui1 = new UICard(c1, CardLocation.HAND, true, 0, 0);
        UICard uiNull1 = new UICard(null, CardLocation.DECK, false, 0, 0);
        UICard uiNull2 = new UICard(null, CardLocation.DECK, false, 0, 0);

        List<UICard> source = new ArrayList<>(Arrays.asList(
                ui1,
                uiNull1,
                uiNull2
        ));

        List<Card> actual = Collections.singletonList(c1);

        List<UICard> result = GameView.getUnusedCards(source, actual);

        assertEquals(2, result.size());

        // should contain both null cards
        assertTrue(result.contains(uiNull1));
        assertTrue(result.contains(uiNull2));

        // should not contain duplicates
        assertEquals(2, new HashSet<>(result).size());
    }

    @Test
    void testGetUnusedCardsCountsDuplicateSingletonCardsSeparately() {
        List<Card> cards = new ArrayList<>(new Deck(3).getCards());
        Card duplicateCard = cards.stream()
                .filter(card -> cards.stream().filter(other -> other == card).count() >= 3)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no card with three copies found"));
        Card otherCard = cards.stream()
                .filter(card -> card != duplicateCard)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("no other card found"));

        List<UICard> source = new ArrayList<>(Arrays.asList(
                new UICard(duplicateCard, CardLocation.HAND, true, 0, 0),
                new UICard(duplicateCard, CardLocation.HAND, true, 0, 0),
                new UICard(duplicateCard, CardLocation.HAND, true, 0, 0),
                new UICard(otherCard, CardLocation.HAND, true, 0, 0)));
        List<Card> actual = Arrays.asList(duplicateCard, duplicateCard, otherCard);

        List<UICard> available = GameView.getUnusedCards(source, actual);

        assertEquals(1, available.size(), "one duplicate should be unused");
        assertEquals(duplicateCard, available.get(0).getCard(), "unused card");
        assertEquals(3, source.size(), "remaining source cards");
    }

    @Test
    void testGetUnusedCards_DuplicateUICard_OrderMatters() {
        Card c7H = Card.valueOf("7H");
        Card c8S = Card.valueOf("8S");

        // KEY: 8S comes FIRST in the list, then the two 7H duplicates
        UICard ui8S = new UICard(c8S, CardLocation.HAND, true, 0, 0);
        UICard ui7H_1 = new UICard(c7H, CardLocation.HAND, true, 0, 0);
        UICard ui7H_2 = new UICard(c7H, CardLocation.HAND, true, 0, 0);

        List<UICard> source = new ArrayList<>(Arrays.asList(ui8S, ui7H_1, ui7H_2));
        List<Card> actual = Arrays.asList(c7H, c8S); // one of each

        List<UICard> result = GameView.getUnusedCards(source, actual);

        assertEquals(1, result.size());
        // The freed card must be the duplicate 7H, not the 8S
        assertEquals(c7H, result.get(0).getCard());
        // 8S must still be in source
        assertTrue(source.stream().anyMatch(c -> Objects.equals(c8S, c.getCard())));
    }
}
