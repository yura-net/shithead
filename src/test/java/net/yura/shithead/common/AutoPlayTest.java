package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Deck;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

public class AutoPlayTest {

    @Test
    public void testFindBestVisibleCards() {
        // Given
        ShitheadGame game = mock(ShitheadGame.class);
        Player player = mock(Player.class);
        when(game.getCurrentPlayer()).thenReturn(player);

        List<Card> hand = Arrays.asList(
                Card.getCardByRankSuit(Rank.ACE, Suit.SPADES),
                Card.getCardByRankSuit(Rank.EIGHT, Suit.CLUBS),
                Card.getCardByRankSuit(Rank.EIGHT, Suit.DIAMONDS)
        );
        when(player.getHand()).thenReturn(hand);

        when(game.isPlayable(Rank.ACE, null)).thenReturn(true);
        when(game.isPlayable(Rank.EIGHT, null)).thenReturn(true);

        // When
        List<Card> bestCards = AutoPlay.findBestVisibleCards(game);

        // Then
        assertEquals(2, bestCards.size());
        assertTrue(bestCards.contains(Card.getCardByRankSuit(Rank.EIGHT, Suit.CLUBS)));
        assertTrue(bestCards.contains(Card.getCardByRankSuit(Rank.EIGHT, Suit.DIAMONDS)));
    }

    @Test
    public void testFindBestVisibleCardPrefersNormalCardOverTwo() {
        // Given
        ShitheadGame game = mock(ShitheadGame.class);
        Player player = mock(Player.class);
        when(game.getCurrentPlayer()).thenReturn(player);
        when(game.getWastePile()).thenReturn(Collections.emptyList());

        List<Card> hand = Arrays.asList(
                Card.getCardByRankSuit(Rank.THREE, Suit.CLUBS),
                Card.getCardByRankSuit(Rank.TWO, Suit.SPADES)
        );
        when(player.getHand()).thenReturn(hand);

        when(game.isPlayable(Rank.TWO, null)).thenReturn(true);
        when(game.isPlayable(Rank.THREE, null)).thenReturn(true);

        // When
        Card bestCard = AutoPlay.findBestVisibleCard(game);

        // Then
        assertEquals(Card.getCardByRankSuit(Rank.THREE, Suit.CLUBS), bestCard);
    }

    @Test
    public void testFindBestVisibleCardPrefersNormalCardOverTwoWhenWasteIsNotEmpty() {
        // Given
        ShitheadGame game = mock(ShitheadGame.class);
        Player player = mock(Player.class);
        when(game.getCurrentPlayer()).thenReturn(player);
        when(game.getTopCard()).thenReturn(Card.getCardByRankSuit(Rank.FOUR, Suit.HEARTS));

        List<Card> hand = Arrays.asList(
                Card.getCardByRankSuit(Rank.FIVE, Suit.CLUBS),
                Card.getCardByRankSuit(Rank.TWO, Suit.SPADES)
        );
        when(player.getHand()).thenReturn(hand);

        when(game.isPlayable(Rank.TWO, Card.getCardByRankSuit(Rank.FOUR, Suit.HEARTS))).thenReturn(true);
        when(game.isPlayable(Rank.FIVE, Card.getCardByRankSuit(Rank.FOUR, Suit.HEARTS))).thenReturn(true);

        // When
        Card bestCard = AutoPlay.findBestVisibleCard(game);

        // Then
        assertEquals(Card.getCardByRankSuit(Rank.FIVE, Suit.CLUBS), bestCard);
    }

    @Test
    void testGetValidGameCommandForRearrangingReady() {
        ShitheadGame game = new ShitheadGame(Arrays.asList("player1"));
        Player player = game.getPlayers().get(0);

        player.getHand().addAll(Arrays.asList(
                Card.getCardByRankSuit(Rank.THREE, Suit.SPADES),
                Card.getCardByRankSuit(Rank.FOUR, Suit.SPADES),
                Card.getCardByRankSuit(Rank.FIVE, Suit.SPADES)
        ));
        player.getUpcards().addAll(Arrays.asList(
                Card.getCardByRankSuit(Rank.SIX, Suit.SPADES),
                Card.getCardByRankSuit(Rank.SEVEN, Suit.SPADES),
                Card.getCardByRankSuit(Rank.EIGHT, Suit.SPADES)
        ));

        String command = AutoPlay.getValidGameCommand(game, "player1");
        assertEquals("ready player1", command);
    }

    @Test
    void testGetValidGameCommandForRearrangingSwap() {
        ShitheadGame game = new ShitheadGame(Arrays.asList("player1"));
        Player player = game.getPlayers().get(0);

        player.getHand().addAll(Arrays.asList(
                Card.getCardByRankSuit(Rank.SIX, Suit.SPADES),
                Card.getCardByRankSuit(Rank.SEVEN, Suit.SPADES),
                Card.getCardByRankSuit(Rank.EIGHT, Suit.SPADES)
        ));
        player.getUpcards().addAll(Arrays.asList(
                Card.getCardByRankSuit(Rank.THREE, Suit.SPADES),
                Card.getCardByRankSuit(Rank.FOUR, Suit.SPADES),
                Card.getCardByRankSuit(Rank.FIVE, Suit.SPADES)
        ));

        String command = AutoPlay.getValidGameCommand(game, "player1");
        assertEquals("swap player1 3S 6S", command);
    }

    @Test
    void testRearrangingDuplicateCardsDoesNotLoseMissingCopies() {
        assertEquals("swap player1 4C AS", getRearrangingCommand(Arrays.asList("AS", "AS", "3C"), Arrays.asList("AS", "4C", "5C")));
    }

    @Test
    void testRearrangingDuplicateCardsDoesNotBecomeReadyPrematurely() {
        assertEquals("swap player1 3C AS", getRearrangingCommand(Arrays.asList("AS", "3C", "3C"), Arrays.asList("AS", "AS", "3C")));
    }

    private static String getRearrangingCommand(List<String> hand, List<String> upcards) {
        Player player = new Player("player1");
        hand.stream().map(Card::valueOf).forEach(player.getHand()::add);
        upcards.stream().map(Card::valueOf).forEach(player.getUpcards()::add);
        return AutoPlay.getRearrangingCommand(player);
    }

    @Test
    public void testFindBestVisibleCardsSavesInvisibleThree() {
        ShitheadGame game = new ShitheadGame(Arrays.asList("player1", "player2"));
        game.setInvisible(Rank.THREE);
        game.playerReady(game.getPlayers().get(0));
        game.playerReady(game.getPlayers().get(1));
        game.setCurrentPlayer(0);
        game.setWastePile(new ArrayList<>(Arrays.asList(Card.getCardByRankSuit(Rank.NINE, Suit.HEARTS), Card.getCardByRankSuit(Rank.THREE, Suit.HEARTS))));

        Player player = game.getCurrentPlayer();
        Card three = Card.getCardByRankSuit(Rank.THREE, Suit.CLUBS);
        Card four = Card.getCardByRankSuit(Rank.FOUR, Suit.CLUBS);
        Card jack = Card.getCardByRankSuit(Rank.JACK, Suit.CLUBS);
        player.getHand().addAll(Arrays.asList(three, four, jack));

        // four can not beat the nine under the three, jack can, and three is kept for later
        assertEquals(Collections.singletonList(jack), AutoPlay.findBestVisibleCards(game));

        player.getHand().remove(jack);
        assertEquals(Collections.singletonList(three), AutoPlay.findBestVisibleCards(game));
    }

    @Test
    public void testFindBestVisibleCardsSavesJoker() {
        ShitheadGame game = new ShitheadGame(Arrays.asList("player1", "player2"));
        game.playerReady(game.getPlayers().get(0));
        game.playerReady(game.getPlayers().get(1));
        game.setCurrentPlayer(0);
        game.setWastePile(new ArrayList<>(Arrays.asList(Card.getCardByRankSuit(Rank.NINE, Suit.HEARTS), Card.RED_JOKER)));

        Player player = game.getCurrentPlayer();
        Card four = Card.getCardByRankSuit(Rank.FOUR, Suit.CLUBS);
        Card jack = Card.getCardByRankSuit(Rank.JACK, Suit.CLUBS);
        player.getHand().addAll(Arrays.asList(Card.BLACK_JOKER, Card.RED_JOKER, four, jack));

        // four can not beat the nine under the joker, jack can, and the jokers are kept for later
        assertEquals(Collections.singletonList(jack), AutoPlay.findBestVisibleCards(game));

        // only play one joker at a time
        player.getHand().remove(jack);
        assertEquals(Collections.singletonList(Card.BLACK_JOKER), AutoPlay.findBestVisibleCards(game));
        assertEquals("play hand BJ", AutoPlay.getValidGameCommand(game));
    }

    @Test
    public void testFindBestVisibleCardsPlaysAllAcesWhenNothingElseToKeep() {
        ShitheadGame game = new ShitheadGame(Arrays.asList("player1", "player2"));
        game.playerReady(game.getPlayers().get(0));
        game.playerReady(game.getPlayers().get(1));
        game.setCurrentPlayer(0);
        game.setWastePile(new ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.KING, Suit.HEARTS))));

        Player player = game.getCurrentPlayer();
        Card aceOfSpades = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
        Card aceOfClubs = Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS);
        Card four = Card.getCardByRankSuit(Rank.FOUR, Suit.CLUBS);
        player.getHand().addAll(Arrays.asList(aceOfSpades, aceOfClubs, four));

        // four can not beat the king, so play one ace and keep the other for later
        assertEquals(Collections.singletonList(aceOfSpades), AutoPlay.findBestVisibleCards(game));

        // nothing else left to keep, so play both, holding one back can make players pass them back and forth forever
        player.getHand().remove(four);
        assertEquals(Arrays.asList(aceOfSpades, aceOfClubs), AutoPlay.findBestVisibleCards(game));
    }

    @Test
    public void testFindBestVisibleCardsKeepsBestCardsForLast() {
        ShitheadGame game = newGame("KH");
        game.setInvisible(Rank.EIGHT);
        List<Card> hand = game.getCurrentPlayer().getHand();
        hand.addAll(cards("XC", "8C", "AC", "2C", "KC"));

        for (String expected : Arrays.asList("KC", "2C", "AC", "8C", "XC")) {
            assertEquals(cards(expected), AutoPlay.findBestVisibleCards(game));
            hand.removeAll(cards(expected));
        }
    }

    @Test
    public void testFindBestVisibleCardsBurnsPileWithFourOfAKind() {
        ShitheadGame game = newGame("3H", "QH", "QS");
        game.getCurrentPlayer().getHand().addAll(cards("QC", "KC", "QD"));
        assertEquals(cards("QC", "QD"), AutoPlay.findBestVisibleCards(game));

        // even with cards we would normally keep
        game = newGame("2H", "2S", "2D");
        game.getCurrentPlayer().getHand().addAll(cards("3C", "2C"));
        assertEquals(cards("2C"), AutoPlay.findBestVisibleCards(game));

        // not enough to burn
        game = newGame("2S", "2D");
        game.getCurrentPlayer().getHand().addAll(cards("3C", "2C"));
        assertEquals(cards("3C"), AutoPlay.findBestVisibleCards(game));
    }

    @Test
    public void testFindBestVisibleCardsDoesNotStartPileWithGoLow() {
        ShitheadGame game = newGame();
        game.setGoLow(Rank.SEVEN);
        game.getCurrentPlayer().getHand().addAll(cards("7C", "KC"));
        assertEquals(cards("KC"), AutoPlay.findBestVisibleCards(game));

        game.setWastePile(new ArrayList<>(cards("4H")));
        assertEquals(cards("7C"), AutoPlay.findBestVisibleCards(game));
    }

    @Test
    public void testFindBestVisibleCardsPlaysAllAcesOnAnAce() {
        ShitheadGame game = newGame("AH");
        game.getCurrentPlayer().getHand().addAll(cards("AS", "AC", "4C"));
        assertEquals(cards("AS", "AC"), AutoPlay.findBestVisibleCards(game));
    }

    /**
     * with only AI players left, nobody else can break them out of passing the same cards back and forth
     */
    @Test
    public void testGameWithOnlyAIPlayersFinishes() {
        Deck deck = new Deck(1);
        deck.setRandom(new Random(2515)); // with this seed, always making the best move goes on forever
        ShitheadGame game = new ShitheadGame(2, deck);
        game.setGoLow(Rank.SEVEN);
        game.setInvisible(Rank.EIGHT);
        game.setReverseRank(Rank.KING);
        game.deal();
        for (Player player : game.getPlayers()) {
            game.playerReady(player);
        }

        CommandParser parser = new CommandParser();
        Map<String, Integer> positions = new HashMap<>();
        for (int turn = 0; turn < 2000 && !game.isFinished(); turn++) {
            parser.parse(game, AutoPlay.getValidGameCommand(game, positions));
        }
        assertTrue(game.isFinished(), "game not finished after 2000 turns");
    }

    private static ShitheadGame newGame(String... wastePile) {
        ShitheadGame game = new ShitheadGame(Arrays.asList("player1", "player2"));
        game.playerReady(game.getPlayers().get(0));
        game.playerReady(game.getPlayers().get(1));
        game.setCurrentPlayer(0);
        game.setWastePile(new ArrayList<>(cards(wastePile)));
        return game;
    }

    private static List<Card> cards(String... cards) {
        return Arrays.stream(cards).map(Card::valueOf).collect(Collectors.toList());
    }
}
