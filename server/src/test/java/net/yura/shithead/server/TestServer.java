package net.yura.shithead.server;

import net.yura.lobby.database.Database;
import net.yura.lobby.database.GameTypeRoom;
import net.yura.lobby.database.impl.MemoryDatabase;
import net.yura.lobby.netty.Server;
import java.util.Optional;

public class TestServer {

    public static final String GAME_TYPE_NAME = "Shithead";

    public static void main(String[] args) {
        System.out.println("starting test server...");
        startTestServer(1964);
    }

    public static Server startTestServer(int port) {
        Database db = new MemoryDatabase();

        db.startTransaction();
        Optional<GameTypeRoom> gameType = db.getGameTypes().stream().filter(gt -> GAME_TYPE_NAME.equals(gt.getName())).findFirst();

        GameTypeRoom shithead;
        if (gameType.isPresent()) {
            shithead = gameType.get();
            shithead.setServerJar(null);
        }
        else {
            shithead = new GameTypeRoom();
            shithead.setName(GAME_TYPE_NAME);
            shithead.setServerClass(ShitHeadServer.class.getName());
            shithead.setClientClass("not needed");
        }

        db.saveGameType(shithead);
        db.endTransaction();

        Server server = new Server(port, db);
        try {
            server.start();
        } catch (InterruptedException e) {
            throw new RuntimeException(e);
        }

        return server;
    }
}
