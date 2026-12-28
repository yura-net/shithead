package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import net.yura.cardsengine.Rank;
import net.yura.cardsengine.Suit;
import net.yura.shithead.common.json.SerializerUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

public class CommandParserTest {

    private ShitheadGame game;
    private CommandParser parser;
    private Player player1;

    @BeforeEach
    public void setUp() throws Exception {
        // need minimum 2 players otherwise the game is over
        game = new ShitheadGame(2);
        parser = new CommandParser();
        player1 = game.getPlayers().get(0);
        Player player2 = game.getPlayers().get(1);

        // Clear all card piles for a clean slate
        player1.getHand().clear();
        player1.getUpcards().clear();
        player1.getDowncards().clear();
        game.setWastePile(new ArrayList<>());
        game.playerReady(player1);
        game.playerReady(player2);

        // Empty the deck for testing
        game.getDeck().getCards().clear();
    }

    /**
     * play an action from the UI, as opposed to a mutation command
     */
    static void executeUiGameAction(ShitheadGame game, String uiGameAction) {
        new CommandParser().execute(game, CommandParser.getMutationCommand(game, uiGameAction));
    }

    @Test
    public void testPlayFromHand() {
        player1.getHand().add(Card.getCardByRankSuit(Rank.FIVE, Suit.HEARTS));
        executeUiGameAction(game, "play hand 5H");
        assertEquals(1, game.getWastePile().size());
        assertEquals(0, player1.getHand().size());
    }

    @Test
    public void testPlayFromUpcards() {
        player1.getUpcards().add(Card.getCardByRankSuit(Rank.SIX, Suit.DIAMONDS));
        executeUiGameAction(game, "play up 6D");
        assertEquals(1, game.getWastePile().size());
        assertEquals(0, player1.getUpcards().size());
    }

    @Test
    public void testPlayFromDowncards() {
        Card downCard = Card.getCardByRankSuit(Rank.SEVEN, Suit.CLUBS);
        player1.getDowncards().add(downCard);
        String mutationCommand = CommandParser.getMutationCommand(game, "play down 0");
        assertEquals("play down " + downCard, mutationCommand);

        parser.execute(game, mutationCommand);
        assertEquals(1, game.getWastePile().size());
        assertEquals(0, player1.getDowncards().size());

        assertTrue(game.getWastePile().contains(downCard), "The played card should be in the waste pile");
        assertFalse(player1.getDowncards().contains(downCard), "The played card should be removed from the downcards");
    }

    @Test
    public void testPickUpWastePile() {
        game.setWastePile(new java.util.ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.EIGHT, Suit.SPADES))));
        executeUiGameAction(game, "pickup");
        assertEquals(0, game.getWastePile().size());
        assertEquals(1, player1.getHand().size());
    }

    @Test
    public void testInvalidCommand() {
        assertThrows(IllegalArgumentException.class, () -> {
            executeUiGameAction(game, "fly away");
        });
    }

    @Test
    public void testPlayNonExistentCard() {
        player1.getHand().add(Card.getCardByRankSuit(Rank.FIVE, Suit.HEARTS));
        String before = SerializerUtil.toJSON(game, null);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> executeUiGameAction(game, "play hand 6H"));

        assertEquals("invalid move: hand [6H]", exception.getMessage());
        assertEquals(before, SerializerUtil.toJSON(game, null));
    }

    @Test
    public void testInvalidMove() {
        game.setWastePile(new java.util.ArrayList<>(Collections.singletonList(Card.getCardByRankSuit(Rank.KING, Suit.HEARTS))));
        player1.getHand().add(Card.getCardByRankSuit(Rank.QUEEN, Suit.HEARTS));
        String before = SerializerUtil.toJSON(game, null);

        IllegalArgumentException exception = assertThrows(IllegalArgumentException.class,
                () -> executeUiGameAction(game, "play hand QH"));

        assertEquals("invalid move: hand [QH]", exception.getMessage());
        assertEquals(before, SerializerUtil.toJSON(game, null));
    }

    @Test
    public void testRearrangeCards() {
        // --- Setup: Place specific cards in hand and up-cards ---
        Card handCard = Card.getCardByRankSuit(Rank.ACE, Suit.SPADES);
        Card upCard = Card.getCardByRankSuit(Rank.KING, Suit.HEARTS);
        player1.getHand().add(handCard);
        player1.getUpcards().add(upCard);

        // In order to test the "rearrange" command, the game must be in the "rearranging" state.
        // The setUp() method puts the game into the "playing" state, so we need to reset it here.
        game.setPlayersReady(new HashSet<>());

        // --- Action: Execute the rearrange command ---
        // Command format: rearrange <player_name> <hand_card> <up_card>
        parser.execute(game, "swap Player%201 AS KH");

        // --- Verification: Check if cards were swapped ---
        assertFalse(player1.getHand().contains(handCard), "The hand card should no longer be in the hand.");
        assertTrue(player1.getUpcards().contains(handCard), "The hand card should now be in the up-cards.");
        assertTrue(player1.getHand().contains(upCard), "The up-card should now be in the hand.");
        assertFalse(player1.getUpcards().contains(upCard), "The up-card should no longer be in the up-cards.");
    }

    @Test
    public void testPlayDeckMismatchLeavesDeckUnchanged() {
        game.getDeck().getCards().add(Card.valueOf("7S"));
        assertThrows(IllegalArgumentException.class, () -> parser.execute(game, "play deck 8H"));
        assertEquals(Collections.singletonList(Card.valueOf("7S")), game.getDeck().getCards());
    }

    @Test
    public void testPlayDeckRevealsHiddenCard() {
        game.getDeck().getCards().add(null);
        parser.execute(game, "play deck 8H");
        assertTrue(game.getDeck().getCards().isEmpty());
        assertEquals(Collections.singletonList(Card.valueOf("8H")), game.getWastePile());
    }

    @Test
    public void testPlayDeckWithEmptyDeck() {
        String before = SerializerUtil.toJSON(game, null);
        assertThrows(RuntimeException.class, () -> parser.execute(game, "play deck 8H"));
        assertEquals(before, SerializerUtil.toJSON(game, null));
    }

    @Test
    public void testPickupRevealsHiddenCards() {
        player1.getHand().add(Card.valueOf("5H"));
        game.getDeck().getCards().addAll(Arrays.asList(null, null));
        parser.execute(game, "play hand 5H pickup 6H 7S");
        assertEquals(Arrays.asList(Card.valueOf("7S"), Card.valueOf("6H")), player1.getHand());
    }

    @Test
    public void testPickupMismatchLeavesDeckUnrevealed() {
        game.getDeck().getCards().addAll(Arrays.asList(null, Card.valueOf("5D")));
        assertThrows(IllegalArgumentException.class, () -> parser.execute(game, "play hand 9C pickup 4S 4H"));
        assertEquals(Arrays.asList(null, Card.valueOf("5D")), game.getDeck().getCards());
    }
}
