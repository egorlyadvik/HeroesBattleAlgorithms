package programs;

import com.battle.heroes.army.Unit;
import com.battle.heroes.army.programs.SuitableForAttackUnitsFinder;

import java.util.ArrayList;
import java.util.List;

public class SuitableForAttackUnitsFinderImpl implements SuitableForAttackUnitsFinder {
    private static final int WIDTH = 27;
    private static final int HEIGHT = 21;

    @Override
    public List<Unit> getSuitableUnits(List<List<Unit>> unitsByRow, boolean isLeftArmyTarget) {
        boolean[][] occupied = new boolean[WIDTH][HEIGHT];
        for (List<Unit> column : unitsByRow) {
            for (Unit unit : column) {
                if (unit.isAlive()) {
                    occupied[unit.getxCoordinate()][unit.getyCoordinate()] = true;
                }
            }
        }

        // Левую армию атакуют справа, правую — слева
        int direction = isLeftArmyTarget ? 1 : -1;
        List<Unit> targets = new ArrayList<>();
        for (List<Unit> column : unitsByRow) {
            for (Unit unit : column) {
                if (!unit.isAlive()) {
                    continue;
                }
                int frontX = unit.getxCoordinate() + direction;
                if (frontX < 0 || frontX >= WIDTH || !occupied[frontX][unit.getyCoordinate()]) {
                    targets.add(unit);
                }
            }
        }
        return targets;
    }
}
