package net.yura.shithead.server;

import net.yura.cardsengine.Rank;
import net.yura.lobby.model.Game;
import net.yura.lobby.server.AbstractTurnBasedServerGame;
import net.yura.lobby.server.LobbySession;
import net.yura.shithead.common.AutoPlay;
import net.yura.shithead.common.CommandParser;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.ShitheadGame;
import net.yura.shithead.common.json.SerializerUtil;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import java.util.stream.Collectors;

public class ShitHeadServer extends AbstractTurnBasedServerGame {

    private static Logger logger = Logger.getLogger(ShitHeadServer.class.getName());

    ShitheadGame game;
    private final CommandParser commandParser;

    public ShitHeadServer() {
        this.commandParser = new CommandParser();
    }

    /**
     * the live lobby server calls this instead of setId, setTimeout and setOptions, but it is not in the version we import
     */
    // TODO after the lobby upgrade add @Override and call super.setGameDetails(game) instead of setting id, startGameOptions and timeout
    public void setGameDetails(Game game) {
        id = game.getId();
        startGameOptions = game.getOptions();
        timeout = game.getTimeout() <= 0 ? 60 : game.getTimeout();

        // check game is valid at earliest possible time (before it is created), and throw error if not
        newGame(Arrays.asList("player1", "player2"), startGameOptions);
    }

    @Override
    public void startGame(String[] players) {
        // TODO may need to shuffle the players
        game = newGame(Arrays.asList(players), startGameOptions);
        game.deal();
        // we are in re-arrange mode, anyone can go

        // TODO as we never call getInputFromClient, we never end up timing out any player if they do not go
        // so game can get stuck if any player does not send ready

        // tell all users the game has started and we want input from all of them
        for (Player player : game.getPlayers()) {
            listoner.needInputFrom(player.getName());
        }
    }

    /**
     * @throws IllegalArgumentException if there is any option, or value of an option, that is not supported
     */
    private static ShitheadGame newGame(List<String> players, String startGameOptions) {
        Map<String, String> options = SerializerUtil.optionsFromJson(startGameOptions);
        if (!Arrays.asList("numDecks", "goLow", "invisible", "reverse").containsAll(options.keySet())) {
            throw new IllegalArgumentException("unsupported option in " + startGameOptions);
        }
        int numDecks = options.containsKey("numDecks") ? Integer.parseInt(options.get("numDecks")) : 1;
        String reverse = options.get("reverse");
        ShitheadGame game = new ShitheadGame(players, ShitheadGame.newDeck(numDecks, reverse));
        game.setGoLow(rankFromOption(options.get("goLow")));
        game.setInvisible(rankFromOption(options.get("invisible")));
        game.setReverseRank(ShitheadGame.REVERSE_JOKER.equals(reverse) ? null : rankFromOption(reverse));
        return game;
    }

    private static Rank rankFromOption(String value) {
        Rank rank = SerializerUtil.rankFromString(value);
        if (rank == null && value != null) {
            throw new IllegalArgumentException("unsupported card " + value);
        }
        return rank;
    }

    @Override
    public void clientHasJoined(LobbySession lobbySession) {
        String username = lobbySession.getUsername();
        String json = SerializerUtil.toJSON(game, username);
        // TODO maybe we want to gzip
        listoner.messageFromGame(json, Collections.singletonList(lobbySession));
    }

    @Override
    public void destroyGame() { }

    @Override
    public void playerJoins(String s) { }

    // old method
    public boolean playerResigns(String username) { return playerResigns(username, false); }

    // new method
    public boolean playerResigns(String username, boolean gameTriggered) {
        Player resignedPlayer = game.getPlayer(username);
        if (resignedPlayer == null) {
            throw new IllegalArgumentException("player not in the game " + username +" (gameTriggered=" + gameTriggered + ")");
        }

        // rename the player to a new resigned name both here and on clients
        String newResignedName = username + (gameTriggered ? "-AutoResigned" : "-Resigned");
        String renameCommand = "rename " + CommandParser.encodePlayerName(username) + " " + CommandParser.encodePlayerName(newResignedName);
        commandParser.execute(game, renameCommand);
        // TODO do we need to actually send this out? as clients are already notified when a player resigns from a game
        listoner.messageFromGame(renameCommand, getAllClients());


        // in the case this player is not ready yet, mark them as ready
        if (!game.getPlayersReady().contains(resignedPlayer)) {
            String makePlayerReady = "ready " + CommandParser.encodePlayerName(newResignedName);
            commandParser.execute(game, makePlayerReady);
            listoner.messageFromGame(makePlayerReady, getAllClients());

            if (game.isPlaying()) {
                // if marking this player as ready has transitioned us into the playing state of the game, then we now need input
                getNextTurn();
            }
        }
        //check if we need to take a turn
        else if (resignedPlayer.equals(game.getCurrentPlayer())) {
            getNextTurn();
        }

        List<Player> notResignedPlayers = game.getPlayers().stream().filter(p -> !p.getName().endsWith("Resigned")).collect(Collectors.toList());
        // only schedule game for deletion if game is over or there are no more humans left
        if (game.isFinished() || notResignedPlayers.isEmpty()) {
            // TODO there is a new gameFinished that takes a Map of username -> score
            // we may want to keep a full list of game players from the start somewhere to use that
            // we can get a list of all players from the game by getting game.getReadyPlayers()
            return gameFinished((String)null); // game.getPlayers().get(0).getName()
        }
        return false;
    }

    @Override
    public void midgamePlayerLogin(String oldName, String newName) {

        // TODO is this really needed, can we just use player events in new lobby version
        //game.renamePlayer(oldName, newName);

        String renameCommand = "rename " + CommandParser.encodePlayerName(oldName) + " " + CommandParser.encodePlayerName(newName);

        commandParser.execute(game, renameCommand);
        listoner.messageFromGame(renameCommand, getAllClients());
    }

    @Override
    public void playerTimedOut(String username) {
        // TODO for now just resign player, if we want to add skips counter then we need to extend TurnBasedGame
        //listoner.sendChatroomMessage(username + " has timed out and has been resigned from the game.");
        listoner.resignPlayer(username); // this will send chat message about AutoResign
    }

    @Override
    public void objectFromPlayer(String username, Object o) {
        String command = (String) o;
        String action = command.split(" ")[0];
        if ("rename".equals(action)) {
            throw new SecurityException("illegal command from player " + username + ": clients are not allowed to send '" + action + "' commands");
        }

        if (game.isRearranging() && !username.equals(CommandParser.decodePlayerName(command.split(" ")[1]))) {
            throw new RuntimeException("not your player");
        }
        if (game.isPlaying() && !username.equals(game.getCurrentPlayer().getName())) {
            logger.warning("not your turn error! currentPlayer=" + game.getCurrentPlayer().getName() +" fromPlayer=" + username +" command=" + command);
            throw new RuntimeException("not your turn");
        }

        executeAndBroadcast(username, command);

        if (game.isPlaying()) {
            getNextTurn();
        }
        // TODO if we have only 1 player left to be marked as ready, we can already set them as current player
        // TODO BUT maybe its good that we dont kick off any timers before everyone is ready,
        // gives everyone a chance to join the game even if the timeout for turns is small
        else if (game.isFinished()) {
            gameFinished((String)null);
        }
    }

    /**
     * execute a command on the game and notify all clients of the move
     * @param username the player making the move, only a client with this username will be told any cards picked up
     */
    private void executeAndBroadcast(String username, String command) {
        String mutation = CommandParser.getMutationCommand(game, command);
        commandParser.execute(game, mutation);

        Collection<LobbySession> allClients = getAllClients();
        if (mutation.startsWith("play hand ") && mutation.contains("pickup")) {
            // for picking up a card we ONLY want to tell the actual player what the card is
            Map<Boolean, List<LobbySession>> isPlayer = allClients.stream().collect(Collectors.partitioningBy(c -> username.equals(c.getUsername())));
            if (!isPlayer.get(true).isEmpty()) {
                listoner.messageFromGame(mutation, isPlayer.get(true));
            }
            if (!isPlayer.get(false).isEmpty()) {
                listoner.messageFromGame(command, isPlayer.get(false));
            }
        }
        else {
            listoner.messageFromGame(mutation, allClients);
        }
    }

    /**
     * get next command from AI or client app
     */
    private void getNextTurn() {
        Player whosTurn = game.getCurrentPlayer();
        boolean doAITurn = whosTurn.getName().endsWith("Resigned");
        getInputFromClient(doAITurn ? null : whosTurn.getName());

        if (doAITurn) {
            scheduler.schedule(() -> {
                executeAndBroadcast(whosTurn.getName(), AutoPlay.getValidGameCommand(game));

                if (game.isFinished()) {
                    gameFinished((String)null);
                }
                else {
                    getNextTurn();
                }
            }, 2, TimeUnit.SECONDS);
        }
    }

    /**
     * 1.0.0 does not know about any start game options, support for them was added in 1.1.0
     * the client version is the app name and the version, e.g. "AndroidShithead 1.0.0"
     */
    @Override
    public boolean isSupportedClient(LobbySession lobbySession) {
        // TODO if new options are added, make sure client supports them before returning true
        return !lobbySession.getClientVersion().endsWith(" 1.0.0") || SerializerUtil.optionsFromJson(startGameOptions).isEmpty();
    }

    // old method
    public void loadGame(byte[] bytes) { loadGame(null, bytes); }

    // new method
    public void loadGame(String[] lobbyPlayer, byte[] bytes) {
        game = SerializerUtil.fromJSON(new String(bytes, StandardCharsets.UTF_8));

        // no client will ever send us the move of a resigned player, so we need to schedule it again
        if (game.isPlaying() && game.getCurrentPlayer().getName().endsWith("Resigned")) {
            getNextTurn();
        }
    }

    @Override
    public byte[] saveGameState() {
        String json = SerializerUtil.toJSON(game, null);
        return json.getBytes(StandardCharsets.UTF_8);
    }
}
