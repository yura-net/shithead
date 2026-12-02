package net.yura.shithead.client;

import net.yura.mobile.gui.ActionListener;
import net.yura.mobile.gui.Application;
import net.yura.mobile.gui.DesktopPane;
import net.yura.mobile.gui.components.ComboBox;
import net.yura.mobile.gui.components.Component;
import net.yura.mobile.gui.components.Panel;
import net.yura.mobile.gui.components.Spinner;
import net.yura.mobile.util.Option;
import net.yura.mobile.util.RemoteTest;
import net.yura.shithead.common.ShitheadGame;
import org.junit.jupiter.api.Test;
import java.util.List;
import java.util.function.Predicate;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.*;

class NewGameScreenTest {

    @Test
    void testJokersAllowSixPlayers() {
        HeadlessRunner.runApplication(ShitHeadApplicationTest.TestApp.class);
        await().until(() -> RemoteTest.clickText(DesktopPane.getDesktopPane().getSelectedFrame(), "Single Player"));
        ShitHeadApplication app = (ShitHeadApplication) Application.getInstance();
        app.aiTurnDelay = 0;

        Panel dialog = DesktopPane.getDesktopPane().getSelectedFrame();
        // the first spinner is the number of players, the second is the number of decks
        Spinner players = (Spinner) find(dialog, c -> c instanceof Spinner);
        ComboBox reverse = (ComboBox) find(dialog, c -> c instanceof ComboBox
                && ((ComboBox) c).getItems().stream().anyMatch(o -> ShitheadGame.REVERSE_JOKER.equals(((Option) o).getKey())));

        // getNextValue returns null when the spinner is already at its maximum
        players.setValue(ShitheadGame.MAX_PLAYERS);
        assertNull(players.getNextValue());

        selectReverse(reverse, ShitheadGame.REVERSE_JOKER);
        assertEquals(ShitheadGame.MAX_PLAYERS_WITH_JOKERS, players.getNextValue());
        players.setValue(ShitheadGame.MAX_PLAYERS_WITH_JOKERS);
        assertNull(players.getNextValue());

        selectReverse(reverse, "none");
        assertEquals(ShitheadGame.MAX_PLAYERS, players.getValue());
        assertNull(players.getNextValue());

        selectReverse(reverse, ShitheadGame.REVERSE_JOKER);
        players.setValue(ShitheadGame.MAX_PLAYERS_WITH_JOKERS);
        assertTrue(RemoteTest.clickText(dialog, "Create"));
        assertEquals(ShitheadGame.MAX_PLAYERS_WITH_JOKERS, app.singlePlayerGame.getPlayers().size());
    }

    /**
     * same as what happens when an item is picked from the combobox popup list
     */
    private static void selectReverse(ComboBox reverse, String key) {
        for (Object item : reverse.getItems()) {
            if (key.equals(((Option) item).getKey())) {
                reverse.setSelectedItem(item);
            }
        }
        for (ActionListener listener : reverse.getActionListeners()) {
            listener.actionPerformed(reverse.getActionCommand());
        }
    }

    private static Component find(Component comp, Predicate<Component> test) {
        if (test.test(comp)) {
            return comp;
        }
        if (comp instanceof Panel) {
            for (Component child : (List<Component>) ((Panel) comp).getComponents()) {
                Component result = find(child, test);
                if (result != null) {
                    return result;
                }
            }
        }
        return null;
    }
}
