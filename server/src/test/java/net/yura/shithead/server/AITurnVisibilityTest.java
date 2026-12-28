package net.yura.shithead.server;

import net.yura.cardsengine.Card;
import net.yura.lobby.server.LobbySession;
import net.yura.lobby.server.ServerGameListener;
import net.yura.shithead.common.CommandParser;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.ShitheadGame;
import net.yura.shithead.common.json.SerializerUtil;
import org.junit.jupiter.api.Test;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.timeout;
import static org.mockito.Mockito.verify;

class AITurnVisibilityTest {

    @Test
    void handRefillsRemainPrivateAfterResignation() throws InterruptedException {
        ShitheadGame game = assertAITurn(cards("5H", "KH", "AH"), cards(), cards("8D", "9C"), cards(), "play hand 5H");

        assertTrue(game.getPlayer("player1-Resigned").getHand().contains(Card.valueOf("9C")));
        assertEquals(cards("8D"), game.getDeck().getCards());
    }

    @Test
    void deckDrawsStillRevealTheirPlayedCard() throws InterruptedException {
        assertAITurn(cards("3H", "4H", "5H"), cards(), cards("8D", "AH"), cards("KH"), "play deck AH");
    }

    @Test
    void failedDowncardPlaysStillRevealTheirCardAndPenalty() throws InterruptedException {
        ShitheadGame game = assertAITurn(cards(), cards("5H", "6S"), cards(), cards("KH"), "play down 5H");

        assertEquals(cards("5H", "KH"), game.getPlayer("player1-Resigned").getHand());
        assertTrue(game.getWastePile().isEmpty());
    }

    /**
     * the turn of a resigned player is only scheduled in memory, so after the server restarts it needs to be scheduled again
     */
    @Test
    void testResignedPlayerTakesTheirTurnAfterServerRestart() {
        ShitheadGame game = new ShitheadGame(Arrays.asList("player1-Resigned", "player2"));
        game.deal();
        for (Player player : game.getPlayers()) {
            game.playerReady(player);
        }
        game.setCurrentPlayer(0);
        ShitHeadServer beforeRestart = new ShitHeadServer();
        beforeRestart.game = game;
        byte[] savedGame = beforeRestart.saveGameState();
        beforeRestart.destroyServerGame();

        ShitHeadServer afterRestart = new ShitHeadServer();
        ServerGameListener listener = mock(ServerGameListener.class);
        afterRestart.addServerGameListener(listener);
        try {
            afterRestart.loadGame(savedGame);

            verify(listener, timeout(10000)).needInputFrom("player2");
            assertEquals("player2", afterRestart.game.getCurrentPlayer().getName());
        }
        finally {
            afterRestart.destroyServerGame();
        }
    }

    private ShitheadGame assertAITurn(List<Card> hand, List<Card> downcards, List<Card> deck, List<Card> waste, String expectedMutationCommand) throws InterruptedException {
        ShitHeadServer server = new ShitHeadServer();
        server.game = new ShitheadGame(Arrays.asList("player1", "player2"), 0);
        server.game.getPlayers().get(0).getHand().addAll(hand);
        server.game.getPlayers().get(0).getDowncards().addAll(downcards);
        server.game.getPlayers().get(1).getHand().add(Card.valueOf("4S"));
        server.game.getDeck().getCards().addAll(deck);
        server.game.setWastePile(new ArrayList<>(waste));
        for (Player player : server.game.getPlayers()) {
            server.game.playerReady(player);
        }
        ShitheadGame spectator = SerializerUtil.fromJSON(SerializerUtil.toJSON(server.game, "spectator"));
        LobbySession observer = new LobbySession();
        server.getAllClients().add(observer);
        List<String> mutationCommands = Collections.synchronizedList(new ArrayList<>());
        List<Collection<LobbySession>> recipients = Collections.synchronizedList(new ArrayList<>());
        CountDownLatch humanTurn = new CountDownLatch(1);
        ServerGameListener listener = mock(ServerGameListener.class);
        doAnswer(invocation -> {
            mutationCommands.add((String) invocation.getArgument(0));
            recipients.add(new ArrayList<>(invocation.getArgument(1)));
            return null;
        }).when(listener).messageFromGame(any(), any());
        doAnswer(invocation -> {
            humanTurn.countDown();
            return null;
        }).when(listener).needInputFrom(eq("player2"));
        server.addServerGameListener(listener);

        try {
            server.playerResigns("player1");

            assertTrue(humanTurn.await(5, TimeUnit.SECONDS), "The resigned player's AI turn must finish");
            assertEquals(Arrays.asList("rename player1 player1-Resigned", expectedMutationCommand), mutationCommands);
            assertTrue(recipients.stream().allMatch(clients -> clients.equals(Collections.singletonList(observer))));
            CommandParser parser = new CommandParser();
            for (String mutationCommand : mutationCommands) {
                parser.execute(spectator, mutationCommand);
            }
            assertEquals(SerializerUtil.toJSON(server.game, "spectator"), SerializerUtil.toJSON(spectator, "spectator"));
            return server.game;
        }
        finally {
            server.destroyServerGame();
        }
    }

    private List<Card> cards(String... values) {
        return Arrays.stream(values).map(Card::valueOf).collect(Collectors.toList());
    }
}
