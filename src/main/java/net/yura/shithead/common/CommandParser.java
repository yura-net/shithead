package net.yura.shithead.common;

import net.yura.cardsengine.Card;
import net.yura.shithead.common.json.SerializerUtil;
import java.io.UnsupportedEncodingException;
import java.net.URLDecoder;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public class CommandParser {

    private static final Logger logger = Logger.getLogger(CommandParser.class.getName());

    /**
     * This must be called on a FULL game, NOT spectator game
     * @param uiGameAction what the player wants to do, hidden cards are not named, e.g. "play deck" or "play down 0"
     * @return what will happen in the game, with any hidden cards named, e.g. "play deck 9D" or "play down 9D"
     * @see SerializerUtil#toJSON(ShitheadGame, String)
     */
    public static String getMutationCommand(ShitheadGame game, String uiGameAction) {
        if (uiGameAction.startsWith("play down ")) {
            int index = Integer.parseInt(uiGameAction.substring("play down ".length()));
            Player player = game.getCurrentPlayer();
            Card card = player.getDowncards().get(index);
            return "play down " + card;
        }
        if (uiGameAction.startsWith("play hand ")) {
            int playedCount = uiGameAction.split(" ").length - 2;
            int refillCount = Math.max(0, 3 - (game.getCurrentPlayer().getHand().size() - playedCount));
            List<Card> deck = game.getDeck().getCards();
            List<Card> cards = deck.subList(Math.max(0, deck.size() - refillCount), deck.size());
            if (!cards.isEmpty()) {
                return uiGameAction + " pickup " + cards.stream().map(Object::toString).collect(Collectors.joining(" "));
            }
        }
        if (uiGameAction.equals("play deck")) {
            Card card = game.getTopCardFromDeck();
            if (card == null) {
                throw new IllegalStateException("no cards in deck");
            }
            return "play deck " + card;
        }

        return uiGameAction;
    }

    /**
     * game engine mutation command (no hidden cards) can be called on spectator game
     */
    public void execute(ShitheadGame game, String mutationCommand) {
        logger.fine(mutationCommand);

        String[] tokens = mutationCommand.split(" ");
        if (tokens.length == 0) {
            throw new IllegalArgumentException("empty command");
        }

        switch (tokens[0]) {
            case "swap":
                if (!game.isRearranging()) {
                    throw new IllegalArgumentException("game not in rearranging mode");
                }
                if (tokens.length != 4) {
                    throw new IllegalArgumentException("incomplete rearrange command");
                }
                String playerName = decodePlayerName(tokens[1]);
                Player player = game.getPlayer(playerName);
                if (player == null) {
                    throw new IllegalArgumentException("player not found: " + playerName);
                }
                Card handCard = Card.valueOf(tokens[2]);
                Card upCard = Card.valueOf(tokens[3]);
                game.rearrangeCards(player, handCard, upCard);
                return;
            case "ready":
                if (!game.isRearranging()) {
                    throw new IllegalArgumentException("game not in rearranging mode");
                }
                if (tokens.length != 2) {
                    throw new IllegalArgumentException("incomplete ready command");
                }
                playerName = decodePlayerName(tokens[1]);
                player = game.getPlayer(playerName);
                if (player == null) {
                    throw new IllegalArgumentException("player not found: " + playerName);
                }

                game.playerReady(player);
                return;
            case "play":
                if (!game.isPlaying()) {
                    throw new IllegalArgumentException("game not in playing mode");
                }
                if (tokens.length < 3) {
                    throw new IllegalArgumentException("incomplete play command");
                }
                List<Card> cards;
                boolean isDowncardPlay = false;
                switch (tokens[1]) {
                    case "hand":
                        int end = tokens.length;
                        int pickUpIndex = Arrays.asList(tokens).indexOf("pickup");
                        if (pickUpIndex >= 0) {
                            end = pickUpIndex;
                            revealDeckCards(game, Arrays.asList(tokens).subList(pickUpIndex + 1, tokens.length));
                        }

                        cards = Arrays.asList(tokens).subList(2, end).stream().map(Card::valueOf).collect(Collectors.toList());
                        break;
                    case "up":
                        List<Card> upCardsToPlay = new ArrayList<>();
                        for (int i = 2; i < tokens.length; i++) {
                            upCardsToPlay.add(Card.valueOf(tokens[i]));
                        }
                        cards = upCardsToPlay;
                        break;
                    case "down":
                        isDowncardPlay = true;
                        if (tokens.length != 3) {
                            throw new IllegalArgumentException("can only play one downcard at a time");
                        }
                        Card card = Card.valueOf(tokens[2]);
                        cards = Collections.singletonList(card);
                        break;
                    case "deck":
                        if (tokens.length != 3) {
                            throw new IllegalArgumentException("incomplete play deck command");
                        }
                        revealDeckCards(game, Collections.singletonList(tokens[2]));
                        game.playCardFromDeck();
                        return;
                    default:
                        throw new IllegalArgumentException("invalid card source: " + tokens[1]);
                }

                if (!game.playCards(cards)) {
                    if (isDowncardPlay) {
                        // A failed downcard play is a valid game event, not an error.
                        // The penalty is handled by the game logic.
                    } else {
                        throw new IllegalArgumentException("invalid move: " + tokens[1] + " " + cards);
                    }
                }
                return;

            case "pickup":
                if (!game.isPlaying()) {
                    throw new IllegalArgumentException("game not in playing mode");
                }
                game.pickUpWastePile();
                return;

            // TODO this may not be needed as a game command as server and client can handle themselves
            case "rename":
                if (tokens.length != 3) {
                    throw new IllegalArgumentException("incomplete rename command");
                }
                String oldName = decodePlayerName(tokens[1]);
                String newName = decodePlayerName(tokens[2]);
                game.renamePlayer(oldName, newName);
                return;

            default:
                throw new IllegalArgumentException("unknown command: " + tokens[0]);
        }
    }

    /**
     * Fills hidden (null) cards at the top of the deck with the card strings from a mutation command,
     * the last card in the list being the top of the deck.
     * All cards are checked before any is set, so a bad command leaves the deck unchanged.
     */
    private static void revealDeckCards(ShitheadGame game, List<String> cardStrings) {
        List<Card> deck = game.getDeck().getCards();
        List<Card> top = deck.subList(deck.size() - cardStrings.size(), deck.size());
        List<Card> cards = cardStrings.stream().map(Card::valueOf).collect(Collectors.toList());
        for (int i = 0; i < cards.size(); i++) {
            if (top.get(i) != null && !top.get(i).equals(cards.get(i))) {
                throw new IllegalArgumentException("card " + cards.get(i) + " does not match deck card " + top.get(i));
            }
        }
        Collections.copy(top, cards);
    }

    public static String decodePlayerName(String encoded) {
        try {
            return URLDecoder.decode(encoded, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            throw new RuntimeException(e);
        }
    }

    public static String encodePlayerName(String encoded) {
        try {
            return URLEncoder.encode(encoded, StandardCharsets.UTF_8.name());
        } catch (UnsupportedEncodingException e) {
            throw new RuntimeException(e);
        }
    }
}
