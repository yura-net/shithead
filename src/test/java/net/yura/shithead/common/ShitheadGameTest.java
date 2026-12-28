package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Deck;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Stack;
import java.util.Vector;
import static org.junit.jupiter.api.Assertions.*;

class ShitheadGameTest {

    private ShitheadGame game;
    private Player p1;
    private Player p2;

    /**
     * @return how many of each card the deck should have, every standard card once per deck,
     * and a red and a black joker per deck only when the jokers reverse the direction
     */
    static Map<Card, Integer> expectedCards(int decks, boolean jokers) {
        Map<Card, Integer> expected = new HashMap<>();
        for (Suit suit : Suit.FOUR_SUITS) {
            for (Rank rank : Rank.THIRTEEN_RANKS) {
                expected.put(Card.getCardByRankSuit(rank, suit), decks);
            }
        }
        if (jokers) {
            expected.put(Card.RED_JOKER, decks);
            expected.put(Card.BLACK_JOKER, decks);
        }
        return expected;
    }

    static Map<Card, Integer> countCards(List<Card> cards) {
        Map<Card, Integer> counts = new HashMap<>();
        for (Card card : cards) {
            counts.merge(card, 1, Integer::sum);
        }
        return counts;
    }

    @Test
    void testNewDeckHasTheRightCards() {
        for (int decks = 1; decks <= 3; decks++) {
            for (String reverse : Arrays.asList(null, "none", "8", "3", "joker")) {
                Deck deck = ShitheadGame.newDeck(decks, reverse);
                String message = decks + " decks with reverse " + reverse;
                assertEquals(expectedCards(decks, "joker".equals(reverse)), countCards(deck.getCards()), message);
                assertEquals(("joker".equals(reverse) ? 54 : 52) * decks, deck.getCards().size(), message);
            }
        }
    }

    @Test
    void testNewDeckNumberOfDecksLimits() {
        assertThrows(IllegalArgumentException.class, () -> ShitheadGame.newDeck(0, null));
        assertEquals(5200, ShitheadGame.newDeck(100, null).getCards().size());
        assertThrows(IllegalArgumentException.class, () -> ShitheadGame.newDeck(101, null));
    }

    @BeforeEach
    void setUp() {
        // an empty deck to prevent hand refilling, which would break the tests
        game = new ShitheadGame(2, new Deck(0));
        assertNull(game.getCurrentPlayer());
        // Get players for easier testing
        List<Player> players = game.getPlayers();
        p1 = players.get(0);
        p2 = players.get(1);
    }

    @Test
    void testGameFlowAndWinCondition() {
        // All players are ready
        game.playerReady(p1);
        game.playerReady(p2);

        // Setup P1 to start
        p1.getHand().add(Card.getCardByRankSuit(Rank.THREE, Suit.SPADES));
        p1.getUpcards().add(Card.getCardByRankSuit(Rank.QUEEN, Suit.HEARTS));

        // Setup P2
        p2.getHand().add(Card.getCardByRankSuit(Rank.FOUR, Suit.HEARTS));
        p2.getUpcards().add(Card.getCardByRankSuit(Rank.KING, Suit.CLUBS));
        p2.getDowncards().add(Card.getCardByRankSuit(Rank.ACE, Suit.DIAMONDS));

        // P1 plays from hand
        assertTrue(game.playCards(Collections.singletonList(Card.getCardByRankSuit(Rank.THREE, Suit.SPADES))));
        assertTrue(p1.getHand().isEmpty());
        assertEquals(p2, game.getCurrentPlayer());

        // P2 plays from hand
        assertTrue(game.playCards(Collections.singletonList(Card.getCardByRankSuit(Rank.FOUR, Suit.HEARTS))));
        assertTrue(p2.getHand().isEmpty());
        assertEquals(p1, game.getCurrentPlayer());

        // P1 plays from upcards and wins
        assertTrue(game.playCards(Collections.singletonList(Card.getCardByRankSuit(Rank.QUEEN, Suit.HEARTS))));
        assertTrue(p1.getUpcards().isEmpty());
        assertTrue(game.isFinished(), "Game should be finished after P1 plays their last upcard");
    }

    @Test
    void testPickUpWastePile() {
        // Setup so P1 plays a King and P2 must pick it up.
        // P1 must start
        p1.getHand().add(Card.getCardByRankSuit(Rank.THREE, Suit.CLUBS)); // To start
        p1.getHand().add(Card.getCardByRankSuit(Rank.KING, Suit.CLUBS));
        p1.getUpcards().add(Card.getCardByRankSuit(Rank.ACE, Suit.SPADES));

        // P2 has a high card and an unplayable card
        p2.getHand().add(Card.getCardByRankSuit(Rank.FOUR, Suit.HEARTS)); // to not start
        p2.getHand().add(Card.getCardByRankSuit(Rank.SIX, Suit.DIAMONDS));

        game.playerReady(p1);
        game.playerReady(p2); // P1 starts.

        // P1 plays the 3.
        game.playCards(Collections.singletonList(Card.getCardByRankSuit(Rank.THREE, Suit.CLUBS)));
        // P2's turn. Plays the 4.
        game.playCards(Collections.singletonList(Card.getCardByRankSuit(Rank.FOUR, Suit.HEARTS)));
        // P1's turn. Plays the King.
        game.playCards(Collections.singletonList(Card.getCardByRankSuit(Rank.KING, Suit.CLUBS)));

        // P2's turn. Top card is King. P2 has a 6. Cannot play.
        assertFalse(game.playCards(Collections.singletonList(Card.getCardByRankSuit(Rank.SIX, Suit.DIAMONDS))));

        // P2 picks up the pile
        int cardsInHandBefore = p2.getHand().size();
        int cardsInWasteBefore = game.getWastePile().size();
        game.pickUpWastePile();

        assertEquals(cardsInHandBefore + cardsInWasteBefore, p2.getHand().size());
        assertEquals(0, game.getWastePile().size());
        assertEquals(p1, game.getCurrentPlayer());
    }

    @Test
    void testPlayFromDowncards() {
        // Ensure hands and upcards are empty for both players
        p1.getHand().clear();
        p1.getUpcards().clear();
        p2.getHand().clear();
        p2.getUpcards().clear();

        p1.getDowncards().add(Card.getCardByRankSuit(Rank.ACE, Suit.DIAMONDS));
        p2.getDowncards().add(Card.getCardByRankSuit(Rank.KING, Suit.HEARTS));


        // All players are ready
        game.playerReady(p1);
        game.playerReady(p2);
        // Since hand and upcards are empty, the first player will be p1 (index 0) by default.
        // No need to set it manually.

        // P1 plays their downcard (blind)
        assertTrue(game.playCards(Collections.singletonList(Card.getCardByRankSuit(Rank.ACE, Suit.DIAMONDS))));
        assertTrue(p1.getDowncards().isEmpty());
        assertEquals(1, game.getWastePile().size());
    }

    @Test
    void testPlaySpecialCards() {
        // All players are ready
        game.playerReady(p1);
        game.playerReady(p2);

        // Give players upcards so they don't win immediately
        p1.getUpcards().add(Card.getCardByRankSuit(Rank.ACE, Suit.HEARTS));
        p2.getUpcards().add(Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS));

        // Test playing a Two on any card
        p1.getHand().add(Card.getCardByRankSuit(Rank.THREE, Suit.SPADES));
        p2.getHand().add(Card.getCardByRankSuit(Rank.FOUR, Suit.HEARTS));
        game.playCards(Collections.singletonList(Card.getCardByRankSuit(Rank.THREE, Suit.SPADES)));

        p2.getHand().add(Card.getCardByRankSuit(Rank.TWO, Suit.CLUBS));
        assertTrue(game.playCards(Collections.singletonList(Card.getCardByRankSuit(Rank.TWO, Suit.CLUBS))));
        assertEquals(2, game.getWastePile().size());

        // Test playing a Ten to burn the pile and play again
        p1.getHand().add(Card.getCardByRankSuit(Rank.TEN, Suit.DIAMONDS));
        assertTrue(game.playCards(Collections.singletonList(Card.getCardByRankSuit(Rank.TEN, Suit.DIAMONDS))));
        assertEquals(0, game.getWastePile().size());
        assertEquals(p1, game.getCurrentPlayer(), "Player should play again after burning the pile");
    }

    @Test
    public void testPlayDeckCardSuccess() {
        // given
        Deck deck = new Deck(1);
        ShitheadGame game = new ShitheadGame(2, deck);
        game.deal();
        game.playerReady(game.getPlayers().get(0));
        game.playerReady(game.getPlayers().get(1));
        Player originalPlayer = game.getCurrentPlayer();
        Player otherPlayer = game.getPlayers().stream().filter(p -> p != originalPlayer).findFirst().get();

        Vector cards = deck.getCards();
        Stack stack = new Stack();
        stack.addAll(cards);
        // Make sure the top card is playable
        stack.set(stack.size() - 1, Card.getCardByRankSuit(Rank.ACE, Suit.SPADES));
        cards.clear();
        cards.addAll(stack);

        Card topCard = (Card) deck.getCards().get(deck.getCards().size() - 1);
        int initialDeckSize = deck.getCards().size();

        // when
        String mutationCommand = CommandParser.getMutationCommand(game, "play deck");
        assertEquals("play deck " + topCard, mutationCommand);

        // then
        new CommandParser().execute(game, mutationCommand);
        assertEquals(initialDeckSize - 1, deck.getCards().size());
        assertTrue(game.getWastePile().contains(topCard));
        assertEquals(otherPlayer, game.getCurrentPlayer());
    }

    @Test
    public void testPlayDeckCardFail() {
        // given
        ShitheadGame game = new ShitheadGame(2);
        game.deal();
        game.playerReady(game.getPlayers().get(0));
        game.playerReady(game.getPlayers().get(1));
        Player originalPlayer = game.getCurrentPlayer();
        Player otherPlayer = game.getPlayers().stream().filter(p -> p != originalPlayer).findFirst().get();

        // Make the top card of the deck unplayable
        game.setWastePile(new java.util.ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.KING, Suit.SPADES))));
        Deck deck = game.getDeck();
        Vector cards = deck.getCards();
        Stack stack = new Stack();
        stack.addAll(cards);
        stack.set(stack.size() - 1, Card.getCardByRankSuit(Rank.THREE, Suit.CLUBS));
        cards.clear();
        cards.addAll(stack);

        Card topCard = (Card) deck.getCards().get(deck.getCards().size() - 1);
        int initialDeckSize = deck.getCards().size();
        int initialHandSize = originalPlayer.getHand().size();

        // when
        String mutationCommand = CommandParser.getMutationCommand(game, "play deck");
        assertEquals("play deck " + topCard, mutationCommand);

        // then
        new CommandParser().execute(game, mutationCommand);
        assertEquals(initialDeckSize - 1, deck.getCards().size());
        assertEquals(0, game.getWastePile().size());
        assertEquals(initialHandSize + 2, originalPlayer.getHand().size()); // +1 for the card from the deck, +1 for the card from the waste pile
        assertTrue(originalPlayer.getHand().contains(topCard));
        assertEquals(otherPlayer, game.getCurrentPlayer());
    }

    @Test
    void testChooseFirstPlayer() {
        // given
        p1.getUpcards().add(Card.getCardByRankSuit(Rank.FOUR, Suit.CLUBS));
        p2.getUpcards().add(Card.getCardByRankSuit(Rank.THREE, Suit.DIAMONDS));

        // when
        game.playerReady(p1);
        game.playerReady(p2);

        // then
        assertEquals(p2, game.getCurrentPlayer());
    }

    @Test
    void testRearrangeCardsMaintainsPosition() {
        // given
        Card h1 = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
        Card h2 = Card.getCardByRankSuit(Rank.TWO, Suit.SPADES);
        Card h3 = Card.getCardByRankSuit(Rank.THREE, Suit.SPADES);
        p1.getHand().addAll(Arrays.asList(h1, h2, h3));

        Card u1 = Card.getCardByRankSuit(Rank.FOUR, Suit.CLUBS);
        Card u2 = Card.getCardByRankSuit(Rank.FIVE, Suit.CLUBS);
        Card u3 = Card.getCardByRankSuit(Rank.SIX, Suit.CLUBS);
        p1.getUpcards().addAll(Arrays.asList(u1, u2, u3));

        // when
        game.rearrangeCards(p1, h2, u3); // Swap 2nd hand card with 3rd up card

        // then
        assertEquals(3, p1.getHand().size());
        assertEquals(3, p1.getUpcards().size());

        // Check that the cards are in the correct new positions
        assertEquals(u3, p1.getHand().get(1));
        assertEquals(h2, p1.getUpcards().get(2));

        // Check that other cards have not moved
        assertEquals(h1, p1.getHand().get(0));
        assertEquals(h3, p1.getHand().get(2));
        assertEquals(u1, p1.getUpcards().get(0));
        assertEquals(u2, p1.getUpcards().get(1));
    }

    @Test
    void testRearrangeCardsOrderIndependent() {
        // given
        Card h1 = Card.getCardByRankSuit(Rank.ACE, Suit.DIAMONDS);
        Card h2 = Card.getCardByRankSuit(Rank.TWO, Suit.DIAMONDS);
        Card h3 = Card.getCardByRankSuit(Rank.THREE, Suit.DIAMONDS);
        p1.getHand().addAll(Arrays.asList(h1, h2, h3));

        Card u1 = Card.getCardByRankSuit(Rank.SEVEN, Suit.HEARTS);
        Card u2 = Card.getCardByRankSuit(Rank.EIGHT, Suit.HEARTS);
        Card u3 = Card.getCardByRankSuit(Rank.NINE, Suit.HEARTS);
        p1.getUpcards().addAll(Arrays.asList(u1, u2, u3));

        // when
        game.rearrangeCards(p1, u2, h1); // Swap 2nd up card with 1st hand card (arguments reversed)

        // then
        assertEquals(3, p1.getHand().size());
        assertEquals(3, p1.getUpcards().size());

        // Check that the cards are in the correct new positions
        assertEquals(u2, p1.getHand().get(0));
        assertEquals(h1, p1.getUpcards().get(1));

        // Check that other cards have not moved
        assertEquals(h2, p1.getHand().get(1));
        assertEquals(h3, p1.getHand().get(2));
        assertEquals(u1, p1.getUpcards().get(0));
        assertEquals(u3, p1.getUpcards().get(2));
    }

    @Test
    void testCannotRearrangeCardsWhenReady() {
        // given
        Card handCard = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
        Card upCard = Card.getCardByRankSuit(Rank.KING, Suit.HEARTS);
        p1.getHand().add(handCard);
        p1.getUpcards().add(upCard);

        // when
        game.playerReady(p1);

        // then
        assertThrows(IllegalStateException.class, () -> {
            game.rearrangeCards(p1, handCard, upCard);
        });
    }

    @Test
    void testPlayAceOnKing() {
        // All players are ready
        game.playerReady(p1);
        game.playerReady(p2);

        // Set up the waste pile with a King on top
        game.setWastePile(new java.util.ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.KING, Suit.SPADES))));

        // Give player 1 an Ace
        Card ace = Card.getCardByRankSuit(Rank.ACE, Suit.HEARTS);
        p1.getHand().add(ace);

        // Attempt to play the Ace on the King
        assertTrue(game.playCards(Collections.singletonList(ace)), "An Ace should be playable on a King");
    }

    @Test
    void testSevenGoLow_lowCardIsAccepted() {
        game.setGoLow(Rank.SEVEN);
        game.playerReady(p1);
        game.playerReady(p2);

        // Waste pile topped with a Seven
        game.setWastePile(new java.util.ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.SEVEN, Suit.SPADES))));

        // Give p1 a Five (lower than 7) – must be accepted
        Card five = Card.getCardByRankSuit(Rank.FIVE, Suit.HEARTS);
        p1.getHand().add(five);
        p1.getUpcards().add(Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS));

        assertTrue(game.playCards(Collections.singletonList(five)), "A Five should be playable on a Seven when Seven is the go low card");
        assertEquals(2, game.getWastePile().size());
    }

    @Test
    void testSevenGoLow_equalCardIsAccepted() {
        game.setGoLow(Rank.SEVEN);
        game.playerReady(p1);
        game.playerReady(p2);

        game.setWastePile(new java.util.ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.SEVEN, Suit.SPADES))));

        Card seven = Card.getCardByRankSuit(Rank.SEVEN, Suit.HEARTS);
        p1.getHand().add(seven);
        p1.getUpcards().add(Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS));

        assertTrue(game.playCards(Collections.singletonList(seven)), "A Seven should be playable on a Seven when Seven is the go low card");
    }

    @Test
    void testSevenGoLow_higherCardIsRejected() {
        game.setGoLow(Rank.SEVEN);
        game.playerReady(p1);
        game.playerReady(p2);

        game.setWastePile(new java.util.ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.SEVEN, Suit.SPADES))));

        // Give p1 a Nine (higher than 7) – must be rejected
        Card nine = Card.getCardByRankSuit(Rank.NINE, Suit.DIAMONDS);
        p1.getHand().add(nine);

        assertFalse(game.playCards(Collections.singletonList(nine)), "A Nine should NOT be playable on a Seven when Seven is the go low card");
        // Waste pile unchanged
        assertEquals(1, game.getWastePile().size());
        assertEquals(Rank.SEVEN, game.getWastePile().get(0).getRank());
    }

    @Test
    void testSevenGoLow_aceIsRejected() {
        game.setGoLow(Rank.SEVEN);
        game.playerReady(p1);
        game.playerReady(p2);

        game.setWastePile(new java.util.ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.SEVEN, Suit.CLUBS))));

        // Ace ranks highest (14) and must be rejected
        Card ace = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
        p1.getHand().add(ace);

        assertFalse(game.playCards(Collections.singletonList(ace)), "An Ace should NOT be playable on a Seven when Seven is the go low card");
    }

    @Test
    void testSevenGoLow_twoIsAlwaysPlayable() {
        game.setGoLow(Rank.SEVEN);
        game.playerReady(p1);
        game.playerReady(p2);

        game.setWastePile(new java.util.ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.SEVEN, Suit.HEARTS))));

        Card two = Card.getCardByRankSuit(Rank.TWO, Suit.DIAMONDS);
        p1.getHand().add(two);
        p1.getUpcards().add(Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS));

        assertTrue(game.playCards(Collections.singletonList(two)), "A Two should always be playable, even on a Seven when Seven is the go low card");
    }

    @Test
    void testSevenGoLow_tenIsAlwaysPlayable() {
        game.setGoLow(Rank.SEVEN);
        game.playerReady(p1);
        game.playerReady(p2);

        game.setWastePile(new java.util.ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.SEVEN, Suit.DIAMONDS))));

        Card ten = Card.getCardByRankSuit(Rank.TEN, Suit.CLUBS);
        p1.getHand().add(ten);
        p1.getUpcards().add(Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS));

        assertTrue(game.playCards(Collections.singletonList(ten)), "A Ten should always be playable (burns the pile), even on a Seven when Seven is the go low card");
        assertEquals(0, game.getWastePile().size(), "Pile should be burned after playing Ten");
    }

    @Test
    void testSevenGoLow_ruleDoesNotApplyWhenDisabled() {
        // goLow defaults to null – high card on 7 must be accepted normally
        game.playerReady(p1);
        game.playerReady(p2);

        game.setWastePile(new java.util.ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.SEVEN, Suit.SPADES))));

        Card king = Card.getCardByRankSuit(Rank.KING, Suit.HEARTS);
        p1.getHand().add(king);
        p1.getUpcards().add(Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS));

        assertTrue(game.playCards(Collections.singletonList(king)), "A King should be playable on a Seven when there is no go low card");
    }

    @Test
    void testFiveGoLow() {
        game.setGoLow(Rank.FIVE);

        Card five = Card.getCardByRankSuit(Rank.FIVE, Suit.SPADES);
        assertTrue(game.isPlayable(Rank.FOUR, five));
        assertTrue(game.isPlayable(Rank.FIVE, five));
        assertFalse(game.isPlayable(Rank.SIX, five));
    }

    @Test
    void testEightGoLow() {
        game.setGoLow(Rank.EIGHT);

        Card eight = Card.getCardByRankSuit(Rank.EIGHT, Suit.SPADES);
        assertTrue(game.isPlayable(Rank.THREE, eight));
        assertTrue(game.isPlayable(Rank.EIGHT, eight));
        assertFalse(game.isPlayable(Rank.NINE, eight));

        // Seven is now a normal card
        Card seven = Card.getCardByRankSuit(Rank.SEVEN, Suit.SPADES);
        assertFalse(game.isPlayable(Rank.THREE, seven));
        assertTrue(game.isPlayable(Rank.NINE, seven));
    }

    @Test
    void testNineGoLow() {
        game.setGoLow(Rank.NINE);

        Card nine = Card.getCardByRankSuit(Rank.NINE, Suit.SPADES);
        assertTrue(game.isPlayable(Rank.THREE, nine));
        assertTrue(game.isPlayable(Rank.NINE, nine));
        assertTrue(game.isPlayable(Rank.TEN, nine)); // always playable
        assertFalse(game.isPlayable(Rank.JACK, nine));
    }

    @Test
    void testGoLowAndInvisibleCanNotBeTheSameRank() {
        game.setGoLow(Rank.EIGHT);
        assertThrows(IllegalArgumentException.class, () -> game.setInvisible(Rank.EIGHT));
        assertNull(game.getInvisible());

        game.setGoLow(null);
        game.setInvisible(Rank.EIGHT);
        assertThrows(IllegalArgumentException.class, () -> game.setGoLow(Rank.EIGHT));
        assertNull(game.getGoLow());
    }

    @Test
    void testInvisibleThree_threeIsPlayableOnAnything() {
        game.setInvisible(Rank.THREE);
        game.playerReady(p1);
        game.playerReady(p2);

        game.setWastePile(new ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.ACE, Suit.SPADES))));

        Card three = Card.getCardByRankSuit(Rank.THREE, Suit.HEARTS);
        p1.getHand().add(three);
        p1.getUpcards().add(Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS));

        assertTrue(game.playCards(Collections.singletonList(three)), "A Three should be playable on an Ace when Three is invisible");
        assertEquals(2, game.getWastePile().size());
        assertEquals(Card.getCardByRankSuit(Rank.ACE, Suit.SPADES), game.getTopCard());
    }

    @Test
    void testInvisibleThree_nextPlayerMustBeatCardUnderneath() {
        game.setInvisible(Rank.THREE);
        game.playerReady(p1);
        game.playerReady(p2);

        game.setWastePile(new ArrayList<>(Arrays.asList(Card.getCardByRankSuit(Rank.NINE, Suit.SPADES), Card.getCardByRankSuit(Rank.THREE, Suit.HEARTS))));

        Card four = Card.getCardByRankSuit(Rank.FOUR, Suit.HEARTS);
        Card jack = Card.getCardByRankSuit(Rank.JACK, Suit.HEARTS);
        p1.getHand().addAll(Arrays.asList(four, jack));
        p1.getUpcards().add(Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS));

        assertFalse(game.playCards(Collections.singletonList(four)), "A Four should NOT beat a Nine hidden under an invisible Three");
        assertTrue(game.playCards(Collections.singletonList(jack)), "A Jack should beat a Nine hidden under an invisible Three");
    }

    @Test
    void testInvisibleThree_multipleThreesAreAllSkipped() {
        game.setInvisible(Rank.THREE);

        game.setWastePile(new ArrayList<>(Arrays.asList(Card.getCardByRankSuit(Rank.SEVEN, Suit.SPADES),
                Card.getCardByRankSuit(Rank.THREE, Suit.HEARTS), Card.getCardByRankSuit(Rank.THREE, Suit.CLUBS))));

        assertEquals(Card.getCardByRankSuit(Rank.SEVEN, Suit.SPADES), game.getTopCard());
    }

    @Test
    void testInvisibleThree_onlyThreesMeansAnyCardIsPlayable() {
        game.setInvisible(Rank.THREE);
        game.setWastePile(new ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.THREE, Suit.HEARTS))));

        assertNull(game.getTopCard());
        assertTrue(game.isPlayable(Rank.FOUR, game.getTopCard()));
    }

    @Test
    void testInvisibleThree_sevenGoLowStillAppliesUnderThree() {
        game.setInvisible(Rank.THREE);
        game.setGoLow(Rank.SEVEN);
        game.setWastePile(new ArrayList<>(Arrays.asList(Card.getCardByRankSuit(Rank.SEVEN, Suit.SPADES), Card.getCardByRankSuit(Rank.THREE, Suit.HEARTS))));

        assertTrue(game.isPlayable(Rank.FIVE, game.getTopCard()));
        assertFalse(game.isPlayable(Rank.NINE, game.getTopCard()));
    }

    @Test
    void testInvisibleThree_fourThreesBurnThePile() {
        game.setInvisible(Rank.THREE);
        game.playerReady(p1);
        game.playerReady(p2);

        game.setWastePile(new ArrayList<>(Arrays.asList(Card.getCardByRankSuit(Rank.KING, Suit.SPADES),
                Card.getCardByRankSuit(Rank.THREE, Suit.HEARTS), Card.getCardByRankSuit(Rank.THREE, Suit.CLUBS))));

        List<Card> threes = Arrays.asList(Card.getCardByRankSuit(Rank.THREE, Suit.SPADES), Card.getCardByRankSuit(Rank.THREE, Suit.DIAMONDS));
        p1.getHand().addAll(threes);
        p1.getUpcards().add(Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS));

        assertTrue(game.playCards(threes));
        assertEquals(0, game.getWastePile().size(), "Four Threes should burn the pile");
    }

    @Test
    void testInvisibleThree_ruleDoesNotApplyWhenDisabled() {
        game.setWastePile(new ArrayList<>(Arrays.asList(Card.getCardByRankSuit(Rank.NINE, Suit.SPADES), Card.getCardByRankSuit(Rank.THREE, Suit.HEARTS))));

        assertEquals(Card.getCardByRankSuit(Rank.THREE, Suit.HEARTS), game.getTopCard());
        assertTrue(game.isPlayable(Rank.FOUR, game.getTopCard()));
        assertFalse(game.isPlayable(Rank.THREE, Card.getCardByRankSuit(Rank.NINE, Suit.SPADES)));
    }

    @Test
    void testInvisibleEight_nextPlayerMustBeatCardUnderneath() {
        game.setInvisible(Rank.EIGHT);
        game.playerReady(p1);
        game.playerReady(p2);

        game.setWastePile(new ArrayList<>(Arrays.asList(Card.getCardByRankSuit(Rank.QUEEN, Suit.SPADES), Card.getCardByRankSuit(Rank.EIGHT, Suit.HEARTS))));

        Card nine = Card.getCardByRankSuit(Rank.NINE, Suit.HEARTS);
        Card king = Card.getCardByRankSuit(Rank.KING, Suit.HEARTS);
        p1.getHand().addAll(Arrays.asList(nine, king));
        p1.getUpcards().add(Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS));

        assertFalse(game.playCards(Collections.singletonList(nine)), "A Nine should NOT beat a Queen hidden under an invisible Eight");
        assertTrue(game.playCards(Collections.singletonList(king)), "A King should beat a Queen hidden under an invisible Eight");
    }

    @Test
    void testInvisibleEight_eightIsPlayableOnAnythingAndThreeIsNormal() {
        game.setInvisible(Rank.EIGHT);
        Card ace = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);

        assertTrue(game.isPlayable(Rank.EIGHT, ace));
        assertFalse(game.isPlayable(Rank.THREE, ace));

        game.setWastePile(new ArrayList<>(Arrays.asList(ace, Card.getCardByRankSuit(Rank.THREE, Suit.HEARTS))));
        assertEquals(Card.getCardByRankSuit(Rank.THREE, Suit.HEARTS), game.getTopCard());
    }

    private static ShitheadGame createStartedGame(int numPlayers) {
        List<String> names = new ArrayList<>();
        for (int i = 0; i < numPlayers; i++) {
            names.add("Player " + (i + 1));
        }
        // empty deck so hands are not refilled
        ShitheadGame game = new ShitheadGame(names, new Deck(0));
        for (Player player : game.getPlayers()) {
            game.playerReady(player);
        }
        game.setCurrentPlayer(0);
        return game;
    }

    @Test
    void testReverseEight_reversesDirection() {
        ShitheadGame game = createStartedGame(3);
        game.setReverseRank(Rank.EIGHT);
        List<Player> players = game.getPlayers();
        Card eight = Card.getCardByRankSuit(Rank.EIGHT, Suit.HEARTS);
        players.get(0).getHand().addAll(Arrays.asList(eight, Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS)));
        Card nine = Card.getCardByRankSuit(Rank.NINE, Suit.HEARTS);
        players.get(2).getHand().addAll(Arrays.asList(nine, Card.getCardByRankSuit(Rank.ACE, Suit.HEARTS)));

        assertFalse(game.isReversed());
        assertTrue(game.playCards(Collections.singletonList(eight)));
        assertTrue(game.isReversed());
        assertSame(players.get(2), game.getCurrentPlayer(), "after a reverse the previous player should go next");

        // a normal card keeps going in the reversed direction
        assertTrue(game.playCards(Collections.singletonList(nine)));
        assertTrue(game.isReversed());
        assertSame(players.get(1), game.getCurrentPlayer());
    }

    @Test
    void testReverseEight_mustStillBeatTopCard() {
        ShitheadGame game = createStartedGame(3);
        game.setReverseRank(Rank.EIGHT);
        game.setWastePile(new ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.NINE, Suit.SPADES))));
        Card eight = Card.getCardByRankSuit(Rank.EIGHT, Suit.HEARTS);
        game.getPlayers().get(0).getHand().addAll(Arrays.asList(eight, Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS)));

        assertFalse(game.playCards(Collections.singletonList(eight)), "a reverse Eight is not playable on a Nine");
        assertFalse(game.isReversed());
        // a reverse eight is not invisible
        game.setWastePile(new ArrayList<>(Arrays.asList(Card.getCardByRankSuit(Rank.NINE, Suit.SPADES), eight)));
        assertEquals(eight, game.getTopCard());
    }

    @Test
    void testReverseThree_twoReversesGoBackToNormalDirection() {
        ShitheadGame game = createStartedGame(4);
        game.setReverseRank(Rank.THREE);
        List<Player> players = game.getPlayers();
        Card three1 = Card.getCardByRankSuit(Rank.THREE, Suit.HEARTS);
        Card three2 = Card.getCardByRankSuit(Rank.THREE, Suit.SPADES);
        players.get(0).getHand().addAll(Arrays.asList(three1, Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS)));
        players.get(3).getHand().addAll(Arrays.asList(three2, Card.getCardByRankSuit(Rank.ACE, Suit.HEARTS)));

        assertTrue(game.playCards(Collections.singletonList(three1)));
        assertSame(players.get(3), game.getCurrentPlayer());
        assertTrue(game.playCards(Collections.singletonList(three2)));
        assertFalse(game.isReversed());
        assertSame(players.get(0), game.getCurrentPlayer());
    }

    @Test
    void testReverse_playingMultipleReverseCardsReversesOnce() {
        ShitheadGame game = createStartedGame(3);
        game.setReverseRank(Rank.EIGHT);
        List<Card> eights = Arrays.asList(Card.getCardByRankSuit(Rank.EIGHT, Suit.HEARTS), Card.getCardByRankSuit(Rank.EIGHT, Suit.CLUBS));
        game.getPlayers().get(0).getHand().addAll(eights);
        game.getPlayers().get(0).getHand().add(Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS));

        assertTrue(game.playCards(eights));
        assertTrue(game.isReversed());
        assertSame(game.getPlayers().get(2), game.getCurrentPlayer());
    }

    @Test
    void testPlayDeckCardAppliesSpecialRules() {
        ShitheadGame game = createStartedGame(3);
        game.setReverseRank(Rank.EIGHT);
        Player lastPlayer = game.getPlayers().get(2);

        game.getDeck().getCards().add(Card.valueOf("8H"));
        game.playCardFromDeck();
        assertTrue(game.isReversed());
        assertSame(lastPlayer, game.getCurrentPlayer());

        game.setWastePile(new ArrayList<>(Arrays.asList(Card.valueOf("9H"), Card.valueOf("9C"), Card.valueOf("9D"))));
        game.getDeck().getCards().add(Card.valueOf("9S"));
        game.playCardFromDeck();
        assertTrue(game.getWastePile().isEmpty(), "four of a kind should burn the pile");
        assertSame(lastPlayer, game.getCurrentPlayer(), "the player who burns the pile plays again");
    }

    @Test
    void testReverse_pickUpUsesReversedDirection() {
        ShitheadGame game = createStartedGame(3);
        game.setReversed(true);
        game.setWastePile(new ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.KING, Suit.CLUBS))));
        game.pickUpWastePile();
        assertSame(game.getPlayers().get(2), game.getCurrentPlayer());
        game.setWastePile(new ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.KING, Suit.HEARTS))));
        game.pickUpWastePile();
        assertSame(game.getPlayers().get(1), game.getCurrentPlayer());
    }

    @Test
    void testReverse_ruleDoesNotApplyWhenDisabled() {
        ShitheadGame game = createStartedGame(3);
        Card eight = Card.getCardByRankSuit(Rank.EIGHT, Suit.HEARTS);
        game.getPlayers().get(0).getHand().addAll(Arrays.asList(eight, Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS)));

        assertTrue(game.playCards(Collections.singletonList(eight)));
        assertFalse(game.isReversed());
        assertSame(game.getPlayers().get(1), game.getCurrentPlayer());
    }

    @Test
    void testReverse_winningPlayerPassesTurnInReversedDirection() {
        ShitheadGame game = createStartedGame(4);
        game.setReverseRank(Rank.EIGHT);
        List<Player> players = new ArrayList<>(game.getPlayers());
        game.setCurrentPlayer(1);
        Card eight = Card.getCardByRankSuit(Rank.EIGHT, Suit.HEARTS);
        players.get(1).getHand().add(eight);

        assertTrue(game.playCards(Collections.singletonList(eight)));
        assertFalse(game.getPlayers().contains(players.get(1)));
        assertSame(players.get(0), game.getCurrentPlayer());
    }

    @Test
    void testWinningLastPlayerPassesTurnToFirstPlayer() {
        ShitheadGame game = createStartedGame(3);
        Player first = game.getPlayers().get(0);
        Player winner = game.getPlayers().get(2);
        game.setCurrentPlayer(2);
        Card five = Card.getCardByRankSuit(Rank.FIVE, Suit.HEARTS);
        winner.getHand().add(five);

        assertTrue(game.playCards(Collections.singletonList(five)));
        // a normal turn would also pass to the first player, so check the winner was removed
        assertFalse(game.getPlayers().contains(winner));
        assertSame(first, game.getCurrentPlayer());
    }

    @Test
    void testJoker_isPlayableOnAnythingAndReversesDirection() {
        ShitheadGame game = createStartedGame(3);
        List<Player> players = game.getPlayers();
        Card ace = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
        game.setWastePile(new ArrayList<>(Collections.singletonList(ace)));
        players.get(0).getHand().addAll(Arrays.asList(Card.RED_JOKER, Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS)));

        assertTrue(game.isPlayable(null, ace));
        assertTrue(game.playCards(Collections.singletonList(Card.RED_JOKER)));
        assertTrue(game.isReversed());
        assertSame(players.get(2), game.getCurrentPlayer());
        assertEquals(Arrays.asList(ace, Card.RED_JOKER), game.getWastePile());
    }

    @Test
    void testJoker_nextPlayerMustBeatCardUnderneath() {
        ShitheadGame game = createStartedGame(3);
        game.setReverseRank(Rank.EIGHT);
        Card nine = Card.getCardByRankSuit(Rank.NINE, Suit.SPADES);
        game.setWastePile(new ArrayList<>(Arrays.asList(nine, Card.BLACK_JOKER, Card.RED_JOKER)));
        assertEquals(nine, game.getTopCard());
        assertFalse(game.isPlayable(Rank.FOUR, game.getTopCard()));
        assertTrue(game.isPlayable(Rank.JACK, game.getTopCard()));

        game.setWastePile(new ArrayList<>(Collections.singletonList(Card.RED_JOKER)));
        assertNull(game.getTopCard());
    }

    @Test
    void testJoker_fourJokersBurnThePile() {
        ShitheadGame game = createStartedGame(3);
        Card king = Card.getCardByRankSuit(Rank.KING, Suit.SPADES);
        game.setWastePile(new ArrayList<>(Arrays.asList(king, Card.BLACK_JOKER, Card.RED_JOKER)));
        List<Card> jokers = Arrays.asList(Card.BLACK_JOKER, Card.RED_JOKER);
        Player player = game.getCurrentPlayer();
        player.getHand().addAll(jokers);
        player.getHand().add(Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS));

        assertTrue(game.playCards(jokers));
        assertEquals(0, game.getWastePile().size(), "four jokers should burn the pile like any four of a kind");
        assertEquals(player, game.getCurrentPlayer(), "the player who burns the pile plays again");
        assertTrue(game.isReversed());
    }

    @Test
    void testJoker_threeJokersOnTopOfARankDoNotBurn() {
        ShitheadGame game = createStartedGame(3);
        Card king = Card.getCardByRankSuit(Rank.KING, Suit.SPADES);
        game.setWastePile(new ArrayList<>(Arrays.asList(king, Card.BLACK_JOKER)));
        List<Card> jokers = Arrays.asList(Card.BLACK_JOKER, Card.RED_JOKER);
        game.getCurrentPlayer().getHand().addAll(jokers);
        game.getCurrentPlayer().getHand().add(Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS));

        assertTrue(game.playCards(jokers));
        assertEquals(4, game.getWastePile().size(), "a king and three jokers are not four of a kind");
        assertEquals(king, game.getTopCard());
    }

    @Test
    void testJoker_canNotBeMixedWithOtherCards() {
        ShitheadGame game = createStartedGame(3);
        Card ace = Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS);
        game.getPlayers().get(0).getHand().addAll(Arrays.asList(Card.RED_JOKER, ace));
        assertFalse(game.playCards(Arrays.asList(Card.RED_JOKER, ace)));
        assertFalse(game.playCards(Arrays.asList(ace, Card.RED_JOKER)));
    }

    @Test
    void testJoker_dealAndChooseFirstPlayerWithJokers() {
        // 2 decks with jokers and 5 players, jokers are often in the upcards
        for (int i = 0; i < 20; i++) {
            ShitheadGame game = new ShitheadGame(5, new Deck(2, ShitheadGame.JOKERS_PER_DECK));
            game.deal();
            for (Player player : game.getPlayers()) {
                game.playerReady(player);
            }
            assertNotNull(game.getCurrentPlayer());
        }
        assertNull(ShitheadGame.findLowestStartCard(Arrays.asList(Card.BLACK_JOKER, Card.RED_JOKER)));
    }
}
