package net.yura.shithead.uicomponents;

import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;
import net.yura.lobby.mini.GameRenderer;
import net.yura.mobile.gui.DesktopPane;
import net.yura.mobile.gui.Icon;
import net.yura.cardsengine.Card;
import net.yura.mobile.gui.layout.XULLoader;
import javax.microedition.lcdui.Image;

public class CardImageManager {

    // at mdpi, the size of the card is half the image size
    // the images in the lib ARE kind of almost @2x, but they do not have it in the name
    public static final int cardWidth;
    public static final int cardHeight;

    static {
        String size = System.getProperty("display.size");
        int smallestSize = Math.min(DesktopPane.getDesktopPane().getWidth(), DesktopPane.getDesktopPane().getHeight());

        if ("large".equals(size) || "xlarge".equals(size)) {
            // notes, tablets and laptops
            cardWidth = XULLoader.adjustSizeToDensity(65); // actual width of images
            cardHeight = XULLoader.adjustSizeToDensity(120); // actual height of images
        }
        else if (smallestSize >= XULLoader.adjustSizeToDensity(390)) {
            // large phones iPhone 16 Pro+
            cardWidth = XULLoader.adjustSizeToDensity(49); // 0.75 * 65 = 48.75
            cardHeight = XULLoader.adjustSizeToDensity(90); // 0.75 * 120 = 90
        }
        else {
            // normal phones e.g. iPhone SE (1st gen)
            cardWidth = XULLoader.adjustSizeToDensity(44); // 44 is the SMALLEST to touch target according to apple
            cardHeight = XULLoader.adjustSizeToDensity(80); // 80
        }
    }

    // the key is the card and not its name, so painting a card does not create a new string, null is the back of a card
    private static final Map<Card, Icon> cardImages = new HashMap<>();

    public static Icon getCardImage(Card card) {
        if (card == null) {
            return getCardBackImage();
        }
        if (!cardImages.containsKey(card)) {
            String cardName = getCardName(card);
            GameRenderer.ScaledIcon icon = new GameRenderer.ScaledIcon(cardWidth, cardHeight);

            // avoid any system scaling, load images just as bin resources
            try (InputStream in = Card.class.getResourceAsStream("/cards/" + cardName + ".gif")) {
                icon.setIcon(new Icon(Image.createImage(in)));
            }
            catch (Exception ex) {
                throw new RuntimeException(ex);
            }

            // old method, load through standard image loading system, system may autoscale
            //Icon cardIcon = new Icon("/cards/" + cardName + ".gif");
            //if (cardIcon.getIconWidth() <= 0 || cardIcon.getIconHeight() <= 0) {
            //    throw new IllegalStateException("invalid icon size for card " + cardName + " " + cardIcon);
            //}
            //icon.setIcon(cardIcon);
            cardImages.put(card, icon);
        }
        return cardImages.get(card);
    }

    public static Icon getCardBackImage() {
        if (!cardImages.containsKey(null)) {
            Icon icon = new CardBack(cardWidth, cardHeight);
            cardImages.put(null, icon);
        }
        return cardImages.get(null);
    }

    private static String getCardName(Card card) {
        if (card.isJoker()) {
            return card.isRed() ? "2z" : "1z";
        }
        return "" + card.getRank().toInt() + Character.toLowerCase(card.getSuit().toChar());
    }
}