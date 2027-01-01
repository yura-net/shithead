package net.yura.shithead.uicomponents;

import net.yura.mobile.gui.Animation;
import net.yura.mobile.gui.DesktopPane;
import net.yura.mobile.gui.Font;
import net.yura.mobile.gui.Graphics2D;
import net.yura.mobile.gui.KeyEvent;
import net.yura.mobile.gui.components.Panel;
import net.yura.mobile.gui.layout.XULLoader;
import net.yura.mobile.util.Properties;
import net.yura.shithead.common.Player;
import net.yura.shithead.common.ShitheadGame;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import java.util.stream.StreamSupport;
import net.yura.cardsengine.Card;
import net.yura.cardsengine.Rank;
import org.apache.commons.collections4.iterators.ReverseListIterator;

public class GameView extends Panel {

    private GameViewListener gameCommandListener;

    private ShitheadGame game;
    private String myUsername;
    private String title;
    private Properties resBundle;
    // these 2 collections are changed by the layout while animate() is looping over them on another thread
    /**
     * cards that do not belong to a player: the deck, the waste pile and burned cards that are leaving the screen
     */
    private final List<UICard> tableUICards = new CopyOnWriteArrayList<UICard>();
    private final Map<Player, PlayerHand> playerHands = new ConcurrentHashMap<Player, PlayerHand>();
    /**
     * marks the last cards that were played, see showPlayedCards()
     * moves can come from any thread, but only the layout can change the UICards, so it runs this before anything else
     */
    private final AtomicReference<Runnable> lastPlayed = new AtomicReference<>();

    private final int padding = XULLoader.adjustSizeToDensity(2);
    private final int deckWasteGap = padding * 3;
    private static final Font bigFont = new Font(javax.microedition.lcdui.Font.FACE_PROPORTIONAL, javax.microedition.lcdui.Font.STYLE_PLAIN, javax.microedition.lcdui.Font.SIZE_LARGE);
    private static final int LOSER_BANNER_COLOR = 0xFF111111; // near black
    private static final int LOSER_BANNER_FOREGROUND_COLOR = 0xFFFFFFFF; // white, for the border and text
    private Font loserFont;
    private int loserFontWidth;

    public GameView() {

    }

    public void setTitle(String name) {
        title = name;
    }

    public void setResourceBundle(Properties resBundle) {
        this.resBundle = resBundle;
    }

    public void setGameCommandListener(GameViewListener gameCommandListener) {
        this.gameCommandListener = gameCommandListener;
    }

    public void setGame(ShitheadGame game) {
        this.game = game;
    }

    /**
     * WARNING! this method can get called at ANY time from both UI AND network threads
     */
    public void setMyUsername(String playerID) {
        this.myUsername = playerID;
        revalidate(); // this will call layoutCards() on UI thread
        repaint();
    }

    /**
     * Tell the next layout which cards were played and where from, this can get called from any thread.
     * It turns these cards face up where they are and marks them as WASTE, so everyone can see them when it moves them to the waste pile,
     * or to where the waste pile went if they burned it or could not be played.
     */
    public void showPlayedCards(Player player, CardLocation location, List<Card> cards) {
        lastPlayed.set(() -> {
            Stream<UICard> playerCards = playerHands.values().stream().filter(h -> h.player == player).flatMap(h -> h.getUiCards().stream());
            List<UICard> uiCards = Stream.concat(tableUICards.stream(), playerCards).collect(Collectors.toList());
            for (Card card : cards) {
                // if we do not know which card it is, then any unknown one will do
                List<UICard> matching = uiCards.stream()
                        .filter(c -> c.getLocation() == location && (c.getCard() == card || c.getCard() == null)).collect(Collectors.toList());
                // the last one is the top of the deck
                UICard uiCard = matching.stream().filter(c -> c.getCard() == card).findFirst().orElseGet(() -> matching.isEmpty() ? null : matching.get(matching.size() - 1));
                if (uiCard != null) {
                    if (uiCard.getCard() == null) {
                        uiCard.setCard(card);
                    }
                    uiCard.setFaceUp(true);
                    uiCard.setLocation(CardLocation.WASTE);
                }
            }
        });
    }

    public List<UICard> getTableCards() {
        return tableUICards;
    }

    public PlayerHand getPlayerHand(String username) {
        Player player = game.getPlayer(username);
        // the player may have finished, and this map does not allow null
        return player == null ? null : playerHands.get(player);
    }

    public List<Card> getSelectedCards() {
        PlayerHand hand = getPlayerHand(myUsername);
        if (hand == null) {
            return Collections.emptyList();
        }
        // TODO maybe use hand.getSelectedCards
        return hand.getUiCards().stream().filter(UICard::isSelected).map(UICard::getCard).collect(Collectors.toList());
    }

    public void clearSelectedCards() {
        PlayerHand hand = getPlayerHand(myUsername);
        if (hand != null) {
            hand.getUiCards().forEach(c -> c.setSelected(false));
        }
    }

    @Override
    public void doLayout() {
        super.doLayout();
        layoutCards();
    }

    @Override
    public void paintComponent(Graphics2D g) {
        super.paintComponent(g);
        // the deck is first, so it does not cover any cards that are leaving it
        // this runs on every frame of the animation, so avoid creating objects
        paintTableCards(g, true);
        for (PlayerHand hand : playerHands.values()) {
            hand.paint(g, this);
        }
        paintTableCards(g, false);

        if (game.isFinished()) {
            if (game.getPlayer(myUsername) != null) {
                paintLoserBanner(g);
            }
            else {
                String text = resBundle.getString("game.over");
                g.setFont(bigFont);
                PlayerHand.drawOutline(g, 0xFFFFFFFF, 0xFF000000, text, (getWidth() - bigFont.getWidth(text)) / 2, getHeight() / 2 - CardImageManager.cardHeight / 2 - bigFont.getHeight());
            }
        }
        if (title != null) {
            g.setFont(bigFont);
            PlayerHand.drawOutline(g, 0xFFFFFFFF, 0xFF000000, title, (getWidth() - bigFont.getWidth(title)) / 2, padding);
        }

        // draw line that players are centered on
        //g.setColor(0xFFFF0000);
        //int w = getRadiusX() * 2;
        //int h = getRadiusY() * 2;
        //g.drawArc((getWidth() - w) / 2, (getHeight() - h) / 2,w,h,0,360);
    }

    private void paintTableCards(Graphics2D g, boolean deck) {
        for (int i = 0; i < tableUICards.size(); i++) {
            UICard uiCard = tableUICards.get(i);
            if (deck == (uiCard.getLocation() == CardLocation.DECK)) {
                uiCard.paint(g, this, game);
            }
        }
    }

    private void paintLoserBanner(Graphics2D g) {
        String text = resBundle.getString("game.shithead");
        if (loserFont == null || loserFontWidth != getWidth()) {
            // a negative font size is a custom size in density independent units
            int maxWidth = getWidth() * 9 / 10;
            Font font = new Font(javax.microedition.lcdui.Font.FACE_PROPORTIONAL, javax.microedition.lcdui.Font.STYLE_BOLD, -48);
            if (font.getWidth(text) > maxWidth) {
                font = new Font(javax.microedition.lcdui.Font.FACE_PROPORTIONAL, javax.microedition.lcdui.Font.STYLE_BOLD, -48 * maxWidth / font.getWidth(text));
            }
            loserFont = font;
            loserFontWidth = getWidth();
        }

        int bannerHeight = loserFont.getHeight() * 2;
        int bannerY = (getHeight() - bannerHeight) / 2;
        int border = XULLoader.adjustSizeToDensity(3);
        g.setColor(LOSER_BANNER_FOREGROUND_COLOR);
        g.fillRect(0, bannerY - border, getWidth(), bannerHeight + border * 2);
        g.setColor(LOSER_BANNER_COLOR);
        g.fillRect(0, bannerY, getWidth(), bannerHeight);

        g.setFont(loserFont);
        g.setColor(LOSER_BANNER_FOREGROUND_COLOR);
        g.drawString(text, (getWidth() - loserFont.getWidth(text)) / 2, bannerY + loserFont.getHeight() / 2);
    }

    /**
     * steps to lay out cards
     * 1) find as many unused UICards as possible from deck/waste and player
     * 2) go through each player and arrange cards using the available UICards as a source
     * 3) arrange deck and waste
     * 4) the cards that are left have burned the waste pile, move them onto it, they leave the screen in a later layout, see animate()
     */
    private void layoutCards() {
        Runnable played = lastPlayed.getAndSet(null);
        if (played != null) {
            played.run();
        }

        List<Player> players = game.getPlayers();
        int localPlayerIndex = -1;
        if (myUsername != null) {
            for (int i = 0; i < players.size(); i++) {
                if (myUsername.equals(players.get(i).getName())) {
                    localPlayerIndex = i;
                    break;
                }
            }
        }

        // do not use removeIf, CopyOnWriteArrayList does not support it on iOS, on Android 7.1 and older,
        // or on any Android version when minSdkVersion is less than 24, as desugaring replaces it with the default method
        tableUICards.removeAll(tableUICards.stream().filter(c -> c.getLocation() == CardLocation.BURNED && c.getX() >= getWidth()).collect(Collectors.toList()));
        // once the card that did the burn has arrived on the waste pile, they all leave the screen together
        List<UICard> burned = tableUICards.stream().filter(c -> c.getLocation() == CardLocation.BURNED).collect(Collectors.toList());
        if (burned.stream().noneMatch(UICard::moving)) {
            burned.forEach(c -> c.setPosition(getWidth(), 0));
        }

        int wasteX = getWidth() / 2 + deckWasteGap / 2;
        List<UICard> oldPile = tableUICards.stream().filter(c -> c.getLocation() == CardLocation.WASTE && c.getX() == wasteX).collect(Collectors.toList());
        // if a player has more cards then the waste pile was picked up, otherwise any cards missing from it were burned
        boolean pickedUp = playerHands.values().stream().anyMatch(h -> h.player.getNoCards() > h.getUiCards().size());
        // take the cards that were just played out of the hands, see showPlayedCards()
        for (PlayerHand hand : playerHands.values()) {
            tableUICards.addAll(hand.getUiCards(CardLocation.WASTE));
            hand.setCards(hand.getUiCards().stream().filter(c -> c.getLocation() != CardLocation.WASTE).collect(Collectors.toList()));
        }

        List<UICard> available = getUnusedCards(tableUICards.stream().filter(c -> c.getLocation() == CardLocation.DECK).collect(Collectors.toList()), (List<Card>)game.getDeck().getCards());
        List<UICard> removedFromWaste = getUnusedCards(tableUICards.stream().filter(c -> c.getLocation() == CardLocation.WASTE).collect(Collectors.toList()), game.getWastePile());
        if (pickedUp) {
            available.addAll(removedFromWaste);
        }
        else {
            removedFromWaste.forEach(c -> {
                c.setLocation(CardLocation.BURNED);
                c.setPlayable(false);
            });
        }
        available.forEach(tableUICards::remove);

        // we always want to keep a slot for the current player, regardless if they are still alive or not
        int numSlots = players.size() + (localPlayerIndex == -1 ? 1 : 0);

        double spaceForOthers = 1.6 * Math.PI; // (288 deg)

        for (int i = 0; i < players.size(); i++) {
            Player player = players.get(i);
            // makes sure this player is always at playerPosition 0, goes from 0 to players.size()-1
            int playerPosition = (i - localPlayerIndex + numSlots) % numSlots; // zero is very bottom
            // 360 deg is 2 * PI, ZERO DEGREES POINTS TO THE RIGHT!!!
            double angle = Math.PI/2 + ((Math.PI*2)-spaceForOthers)/2 + (spaceForOthers / numSlots * playerPosition);
            // WARNING! this calculation sends an incorrect value for position 0, but it is ignored by the method
            layoutPlayer(available, player, angle, i == localPlayerIndex);
        }
        // check if any player has got rid of all cards and left the game
        playerHands.entrySet().removeIf(h -> {
            boolean remove = !players.contains(h.getKey());
            if (remove) available.addAll(h.getValue().getUiCards());
            return remove;
        });


        int centerX = getWidth() / 2;
        int centerY = getHeight() / 2;

        // this is the lowest Y that is allowed for the deck and waste, they should not overlap this point as then they overlap the player
        int lowestY = getHeight();
        if (localPlayerIndex >= 0) {
            PlayerHand localPlayerhand = playerHands.get(players.get(localPlayerIndex));
            lowestY = localPlayerhand.getYCardsStart() - XULLoader.adjustSizeToDensity(20) - padding;
        }




        // on our turn we can always click on the deck or waste pile, only the top card of each is highlighted
        boolean myTurn = isMyTurn();

        // Waste Pile
        int dip = XULLoader.adjustSizeToDensity(1);
        List<Card> wastePile = game.getWastePile();
        int wastePileSize = wastePile.size();
        if (wastePileSize > 0) {
            int stackHeightWaste = CardImageManager.cardHeight + (Math.min(wastePileSize, 3) - 1) * padding;
            int yStartWaste = Math.min(lowestY - stackHeightWaste, centerY - stackHeightWaste / 2);
            List<UICard> existingWasteUiCards = tableUICards.stream().filter(c -> c.getLocation() == CardLocation.WASTE).collect(Collectors.toList());
            int cardsToShow = getNumberOfWasteCardsToShow(wastePile, game.getInvisible());
            for (int i = 0; i < wastePileSize; i++) {
                Card card = wastePile.get(i);

                UICard wastePileCard = getUICard(available, existingWasteUiCards, card, CardLocation.WASTE, true);
                wastePileCard.setPosition(wasteX, yStartWaste);
                wastePileCard.setPlayable(myTurn && i == wastePileSize - 1);
                if (i >= wastePileSize - cardsToShow) {
                    yStartWaste = yStartWaste + CardImageManager.cardHeight / 10;
                }
                else if (i < (wastePileSize - 3)) {
                    yStartWaste = yStartWaste + dip;
                }
                else {
                    yStartWaste = yStartWaste + padding;
                }
            }
        }

        // Deck (now that we have finished doing anything that may mess about with the deck, e.g. removing any cards)
        int deckCardsToShow = Math.min(game.getDeck().getCards().size(), 3);
        List<UICard> deckUICards = tableUICards.stream().filter(c -> c.getLocation() == CardLocation.DECK).collect(Collectors.toList());

        if (deckCardsToShow > 0) {
            int stackHeightDeck = CardImageManager.cardHeight + (deckCardsToShow - 1) * padding;
            int yStartDeck = Math.min(lowestY - stackHeightDeck, centerY - stackHeightDeck / 2);

            // create deck cards
            while (deckUICards.size() < deckCardsToShow) {
                UICard newlyVisibleDeckCard = new UICard(null, CardLocation.DECK, false,
                        centerX - CardImageManager.cardWidth - deckWasteGap / 2, yStartDeck);
                deckUICards.add(newlyVisibleDeckCard);
                tableUICards.add(newlyVisibleDeckCard);
            }

            for (int i = 0; i < deckCardsToShow; i++) {
                UICard deckCard = deckUICards.get(i);
                deckCard.setPosition(centerX - CardImageManager.cardWidth - deckWasteGap / 2, yStartDeck + i * padding);
                deckCard.setPlayable(myTurn && i == deckCardsToShow - 1);
            }
        }

        // Burned cards
        // The card that burned the waste pile was marked as BURNED with the rest of the pile at the start of this method,
        // but it is still where it was played from. Move it on top of the old waste pile.
        // There can be more than 1, e.g. two 9s played onto two 9s, so each one is offset to keep the rank of the one under it visible.
        // If there was no pile, start from where a single waste card would go.
        removedFromWaste.stream().filter(c -> c.getLocation() == CardLocation.BURNED && !oldPile.contains(c)).forEach(available::add);
        int burnedY = oldPile.stream().mapToInt(UICard::getY).max()
                .orElse(Math.min(lowestY - CardImageManager.cardHeight, centerY - CardImageManager.cardHeight / 2));
        for (UICard card : available) {
            // null is a spare deck card, or an unknown card of another player in an online game
            if (card.getCard() != null) {
                burnedY = burnedY + CardImageManager.cardHeight / 10;
                updateCardInfo(card, card.getCard(), CardLocation.BURNED, true);
                card.setPosition(wasteX, burnedY);
            }
        }

        Animation.registerAnimated(this);
    }

    /**
     * How many cards from the top of the waste pile need to be spread out so their rank can be seen.
     * 1 means just the top card, e.g. 3, 4, 8, 8 with invisible 8 returns 3 (the 4, 8 and 8).
     * If there are invisible cards (or jokers) on top, this is those cards and the one card under them that the next player has to beat
     * (a burn can not happen with an invisible card in the sequence, so any more cards of that rank do not matter),
     * otherwise this is the top card and any other cards of that same rank under it, so you can see how many there are.
     */
    static int getNumberOfWasteCardsToShow(List<Card> wastePile, Rank invisible) {
        int size = wastePile.size();
        int count = 1;
        while (count < size && (wastePile.get(size - count).isJoker() || wastePile.get(size - count).getRank().equals(invisible))) {
            count++;
        }
        if (count > 1) {
            return count;
        }
        Rank rank = wastePile.get(size - count).getRank();
        while (count < size && rank.equals(wastePile.get(size - count - 1).getRank())) {
            count++;
        }
        return count;
    }

    static List<UICard> getUnusedCards(List<UICard> oldUICards, List<Card> currentCards) {
        List<Card> actual = new ArrayList<>(currentCards);
        int numCards = actual.size(); // currentCards can change at any time

        List<UICard> available = oldUICards.stream().filter(c -> c.getCard() != null && !actual.remove(c.getCard())).collect(Collectors.toList());

        // if we have removed unneeded cards, but we still have too many unknown cards, take out the extra unknown cards
        while (numCards < oldUICards.size() - available.size()) {
            available.add(oldUICards.stream().filter(c -> c.getCard() == null && !available.contains(c)).findFirst().orElseThrow(() -> new IllegalStateException("no null cards found in: " + oldUICards)));
        }
        oldUICards.removeAll(available);
        return available;
    }

    /**
     * these 2 methods calculate the line on which the other players sit on
     */
    int getRadiusX() {
        return width / 2 - XULLoader.adjustSizeToDensity(15);
    }
    int getRadiusY() {
        return Math.max(
                // this is the minimal size, if we are less than this we will end up overlapping the deck and waste
                // any value less than 150, e.g. 145, ends up with the stack starting to overlap the player name label on iPhone SE (1st gen)
                XULLoader.adjustSizeToDensity(150),
                // this is best looking values, it needs to be big to allow for overlapping menubar
                height / 2 - XULLoader.adjustSizeToDensity(90));
    }

    private void layoutPlayer(List<UICard> available, Player player, double angle, boolean isLocalPlayer) {
        int centerX = width / 2;
        int centerY = height / 2;
        int radiusX = getRadiusX();
        int radiusY = getRadiusY();


        PlayerHand hand = playerHands.get(player);
        if (hand == null) {
            hand = new PlayerHand(game, player, gameCommandListener);
            playerHands.put(player, hand);
        }
        // this can get updated if the player resigns
        hand.isLocalPlayer = isLocalPlayer;
        hand.setWaitingForInput(!game.isFinished()
                && (game.isRearranging() ? !game.getPlayersReady().contains(player) : game.getCurrentPlayer() == player));

        Card top = game.getTopCard();

        // find as many available (not in use) UICards at the start, so we can reuse these when we need a new UICard
        List<UICard> oldDownUiCards = hand.getUiCards(CardLocation.DOWN);
        available.addAll(0, getUnusedCards(oldDownUiCards, player.getDowncards()));
        List<UICard> oldUpUiCards = hand.getUiCards(CardLocation.UP);
        available.addAll(0, getUnusedCards(oldUpUiCards, player.getUpcards()));
        List<UICard> oldHandUiCards = hand.getUiCards(CardLocation.HAND);
        available.addAll(0, getUnusedCards(oldHandUiCards, player.getHand()));

        List<UICard> downUiCards = player.getDowncards().stream()
                .map(card -> getUICard(available, oldDownUiCards, card, CardLocation.DOWN, false))
                .collect(Collectors.toList());
        oldDownUiCards.removeAll(downUiCards);
        available.addAll(0, oldDownUiCards);

        List<UICard> handUiCards = player.getHand().stream()
                .map(card -> getUICard(available, oldHandUiCards, card, CardLocation.HAND, isLocalPlayer))
                .collect(Collectors.toList());
        oldHandUiCards.removeAll(handUiCards);
        available.addAll(0, oldHandUiCards);

        List<UICard> upUiCards = player.getUpcards().stream()
                .map(card -> getUICard(available, oldUpUiCards, card, CardLocation.UP, true))
                .collect(Collectors.toList());
        oldUpUiCards.removeAll(upUiCards);
        available.addAll(0, oldUpUiCards);

        if (isLocalPlayer && hand.isWaitingForInput()) {
            boolean handActive = !player.getHand().isEmpty();
            boolean upcardsActive = game.isRearranging() || (player.getHand().isEmpty() && !player.getUpcards().isEmpty());

            if (handActive) {
                handUiCards.forEach(c -> c.setPlayable(game.isPlayable(c.getCard().getRank(), top)));
            }
            if (upcardsActive) {
                upUiCards.forEach(c -> c.setPlayable(game.isPlayable(c.getCard().getRank(), top)));
            }
            if (!handActive && !upcardsActive) {
                // we do not know what these cards are, so any of them can be tried
                downUiCards.forEach(c -> c.setPlayable(true));
            }
        }

        hand.setCards(Stream.of(downUiCards, upUiCards, handUiCards)
                .flatMap(List::stream)
                .collect(Collectors.toList()));

        int threeCardsWidth = CardImageManager.cardWidth * 3 + XULLoader.adjustSizeToDensity(4); // 4 = 2 * PlayerHand.padding

        if (isLocalPlayer) {
            int maxWidth = Math.max(getWidth() - XULLoader.adjustSizeToDensity(66), threeCardsWidth);
            int handRows = hand.calculateNumRows(handUiCards, maxWidth);
            int upCardsOffset = PlayerHand.overlap;
            int handCardsOffset = game.getPlayersReady().contains(player) ? PlayerHand.overlap : CardImageManager.cardHeight / 2;
            int extraHandHeight = handRows > 1 ? (handRows - 1) * CardImageManager.cardHeight / 2 : 0;

            // starting at the bottom of the screen, find the top position
            hand.setPosition(centerX, height
                    -padding
                    -extraHandHeight
                    -CardImageManager.cardHeight
                    -upCardsOffset
                    -handCardsOffset
                    // add half a player area (as we will then remove this again in the layoutCard calculations
                    + (CardImageManager.cardHeight + 2 * PlayerHand.overlap) / 2);

            hand.layoutHand(downUiCards, 0, maxWidth);
            hand.layoutHand(upUiCards, upCardsOffset, maxWidth);
            hand.layoutHand(handUiCards, upCardsOffset + handCardsOffset, maxWidth);

        } else {
            int x = centerX + (int) (radiusX * Math.cos(angle));
            int y = centerY + (int) (radiusY * Math.sin(angle));
            hand.setPosition(x, y);
            hand.layoutHand(downUiCards, 0, threeCardsWidth);
            hand.layoutHand(upUiCards, PlayerHand.overlap, threeCardsWidth);
            hand.layoutHand(handUiCards, PlayerHand.overlap * 2, threeCardsWidth);
        }
    }

    private UICard getUICard(List<UICard> available, List<UICard> currentHandCardsAtLocation, Card card, CardLocation location, boolean isFaceUp) {
        // Prefer a UICard already at this location for this card, matched by value (equals).
        // Searching positionally within each player's own list means Card singletons shared across
        // decks each get their own UICard without cross-player contamination.
        UICard uiCard = currentHandCardsAtLocation.stream().filter(c -> c.getCard() == card).findFirst().orElse(null);
        if (uiCard != null) {
            currentHandCardsAtLocation.remove(uiCard);
        }

        if (uiCard == null) {
            if (!available.isEmpty()) {
                // prefer exact value match, fall back to a spare null (deck) card
                uiCard = available.stream().filter(c -> c.getCard() == card).findFirst().orElseGet(
                        () -> available.stream().filter(c -> c.getCard() == null).findFirst().orElse(null)
                );
                if (uiCard != null) {
                    available.remove(uiCard);
                }
            }
            if (uiCard == null) {
                uiCard = StreamSupport.stream(((Iterable<UICard>) () -> new ReverseListIterator<>(tableUICards)).spliterator(), false)
                        .filter(c -> c.getLocation() == CardLocation.DECK).findFirst().orElse(null);
                if (uiCard == null) {
                    // dealing a brand new card, this should ONLY happen at the start of the game
                    System.out.println("Dealing new card on table (ONLY AT START OF GAME)");
                    uiCard = new UICard();
                }
            }
        }
        updateCardInfo(uiCard, card, location, isFaceUp);
        return uiCard;
    }

    private void updateCardInfo(UICard uiCard, Card card, CardLocation location, boolean isFaceUp) {
        CardLocation oldLocation = uiCard.getLocation();
        if (oldLocation == CardLocation.DECK || oldLocation == CardLocation.WASTE || oldLocation == CardLocation.BURNED) {
            tableUICards.remove(uiCard);
        }
        // if we are moving from deck to waste, we WANT to remove it and add to make sure its at the top
        if (location == CardLocation.DECK || location == CardLocation.WASTE || location == CardLocation.BURNED) {
            tableUICards.add(uiCard);
        }
        if (card != uiCard.getCard()) {
            uiCard.setCard(card);
        }
        uiCard.setPlayable(false);
        uiCard.setLocation(location);
        // a face up card stays face up until it has arrived, see animate()
        if (isFaceUp || (location == oldLocation && !uiCard.moving())) {
            uiCard.setFaceUp(isFaceUp);
        }
    }

    private boolean isMyTurn() {
        Player currentPlayer = game.getCurrentPlayer();
        return currentPlayer != null && currentPlayer.getName().equals(myUsername) && game.isPlaying();
    }

    @Override
    public void processMouseEvent(int type, int x, int y, KeyEvent buttons) {

        if (type == DesktopPane.RELEASED) {
            for (int i = tableUICards.size() - 1; i >= 0; i--) {
                UICard uiCard = tableUICards.get(i);
                // if user clicks on waste pile during our turn, this mean we should pick up the waste pile
                if (uiCard.contains(x, y) && isMyTurn()) {
                    if (uiCard.getLocation() == CardLocation.WASTE) {
                        clearSelectedCards();
                        gameCommandListener.pickUpWaste();
                        return;
                    }
                    else if (uiCard.getLocation() == CardLocation.DECK) {
                        clearSelectedCards();
                        gameCommandListener.playDeck();
                        return;
                    }
                }
            }
            for (PlayerHand hand : playerHands.values()) {
                // only allow clicking on my own cards
                if (hand.player.getName().equals(myUsername) && hand.isWaitingForInput()) {
                    if (hand.processMouseEvent(type, x, y, buttons)) {
                        repaint();
                        return;
                    }
                }
            }
        }
    }

    @Override
    public void animate() {
        boolean more = false;
        boolean arrived = false;
        for (UICard uiCard : tableUICards) {
            if (uiCard.animate()) {
                more = true;
            }
            if (uiCard.getLocation() == CardLocation.BURNED) {
                arrived = true;
            }
        }
        for (PlayerHand hand : playerHands.values()) {
            List<UICard> cards = hand.getUiCards();
            for (int i = cards.size() - 1; i >= 0; i--) {
                UICard uiCard = cards.get(i);
                if (uiCard.animate()) {
                    more = true;
                }
                if (!hand.isLocalPlayer && uiCard.getLocation() == CardLocation.HAND && uiCard.isFaceUp()) {
                    arrived = true;
                }
            }
        }
        if (more) {
            repaint();
            Animation.registerAnimated(this);
        }
        else if (arrived) {
            // layoutCards() will now send burned cards off the screen, or remove them if they are already there,
            // and turn over cards that were face up while they moved to another player's hand
            revalidate();
            repaint();
        }
    }
}
