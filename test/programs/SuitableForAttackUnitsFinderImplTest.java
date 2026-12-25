package programs;

import com.battle.heroes.army.Unit;
import org.junit.jupiter.api.Test;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class SuitableForAttackUnitsFinderImplTest {
    private final SuitableForAttackUnitsFinderImpl finder = new SuitableForAttackUnitsFinderImpl();

    private static Unit knight(int x, int y) {
        return new Unit("Knight " + x + "-" + y, "Knight", 30, 5, 50,
                "Close combat", Map.of(), Map.of(), x, y);
    }

    private static void assertTargets(List<Unit> actual, Unit... expected) {
        assertEquals(expected.length, actual.size());
        assertEquals(Set.of(expected), new HashSet<>(actual));
    }

    @Test
    void emptyArmyHasNoTargets() {
        assertTrue(finder.getSuitableUnits(List.of(), true).isEmpty());
        assertTrue(finder.getSuitableUnits(List.of(List.of(), List.of(), List.of()), false).isEmpty());
    }

    @Test
    void leftArmyIsExposedOnTheRight() {
        Unit front = knight(2, 0);
        var columns = List.of(List.of(knight(0, 0)), List.of(knight(1, 0)), List.of(front));
        assertTargets(finder.getSuitableUnits(columns, true), front);
    }

    @Test
    void rightArmyIsExposedOnTheLeft() {
        Unit front = knight(24, 20);
        var columns = List.of(List.of(front), List.of(knight(25, 20)), List.of(knight(26, 20)));
        assertTargets(finder.getSuitableUnits(columns, false), front);
    }

    @Test
    void gapLeavesBothFightersExposed() {
        Unit a = knight(0, 7);
        Unit b = knight(2, 7);
        List<List<Unit>> columns = List.of(List.of(a), List.of(), List.of(b));
        assertTargets(finder.getSuitableUnits(columns, true), a, b);
    }

    @Test
    void deadFightersNeitherBlockNorBecomeTargets() {
        Unit a = knight(24, 12);
        Unit b = knight(25, 12);
        Unit c = knight(26, 12);
        var columns = List.of(List.of(a), List.of(b), List.of(c));
        assertTargets(finder.getSuitableUnits(columns, false), a);
        b.setAlive(false);
        assertTargets(finder.getSuitableUnits(columns, false), a, c);
        a.setAlive(false);
        c.setAlive(false);
        assertTrue(finder.getSuitableUnits(columns, false).isEmpty());
    }

    @Test
    void onlyHorizontalNeighborsBlockAndTargetsCanBeShuffled() {
        Unit a = knight(0, 8);
        Unit b = knight(0, 7);
        Unit c = knight(1, 9);
        List<List<Unit>> columns = List.of(List.of(a, b), List.of(c), List.of());
        List<Unit> targets = finder.getSuitableUnits(columns, true);
        assertTargets(targets, a, b, c);
        Collections.swap(targets, 0, 1);
        assertEquals(List.of(a, b), columns.get(0));
    }
}
