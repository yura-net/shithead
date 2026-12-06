package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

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
        game.setInvisibleRank(Rank.THREE);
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
    public void testFindBestVisibleCardsPlaysAllAcesWhenNothingElseIsLeft() {
        ShitheadGame game = new ShitheadGame(Arrays.asList("player1", "player2"));
        game.playerReady(game.getPlayers().get(0));
        game.playerReady(game.getPlayers().get(1));
        game.setCurrentPlayer(0);
        game.setWastePile(new ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.ACE, Suit.HEARTS))));

        Player player = game.getCurrentPlayer();
        Card aceClubs = Card.getCardByRankSuit(Rank.ACE, Suit.CLUBS);
        Card aceSpades = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
        Card king = Card.getCardByRankSuit(Rank.KING, Suit.HEARTS);
        player.getHand().addAll(Arrays.asList(aceClubs, aceSpades, king));

        // the king can not go on the ace, so play one ace and keep the other for later
        assertEquals(Collections.singletonList(aceClubs), AutoPlay.findBestVisibleCards(game));

        // with only aces left there is nothing to keep one for, holding one back would just pass
        // single aces back and forth with the other player forever
        player.getHand().remove(king);
        assertEquals(Arrays.asList(aceClubs, aceSpades), AutoPlay.findBestVisibleCards(game));
        assertEquals("play hand AC AS", AutoPlay.getValidGameCommand(game));
    }
}
