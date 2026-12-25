package programs;

import com.battle.heroes.army.Army;
import com.battle.heroes.army.Unit;
import com.battle.heroes.army.programs.Edge;
import com.battle.heroes.army.programs.PrintBattleLog;
import com.battle.heroes.army.programs.SimulateBattle;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class SimulateBattleImpl implements SimulateBattle {
    private static final int WIDTH = 27;
    private static final int HEIGHT = 21;
    private static final int DEPLOYMENT_WIDTH = 3;
    private final SuitableForAttackUnitsFinderImpl finder = new SuitableForAttackUnitsFinderImpl();

    // GameScreen ищет это поле по имени через getDeclaredField
    private PrintBattleLog printBattleLog = (attacker, target) -> {};

    @Override
    public void simulate(Army playerArmy, Army computerArmy) throws InterruptedException {
        TurnOrder player = new TurnOrder(playerArmy);
        TurnOrder computer = new TurnOrder(computerArmy);
        long previousHealth = Long.MIN_VALUE;

        while (true) {
            long health = player.prepareRound() + computer.prepareRound();
            if (battleOver(player, computer)) {
                return;
            }

            // После раунда без урона проверяем и те цели, которые случайно не выбрали
            if (health == previousHealth
                    && !canDealDamage(player, playerArmy, computerArmy, true)
                    && !canDealDamage(computer, computerArmy, playerArmy, false)) {
                return;
            }
            previousHealth = health;

            while (true) {
                boolean playerMoved = takeTurn(player);
                if (battleOver(player, computer)) {
                    return;
                }

                boolean computerMoved = takeTurn(computer);
                if (battleOver(player, computer)) {
                    return;
                }

                if (!playerMoved && !computerMoved) {
                    break;
                }
            }
        }
    }

    private static boolean battleOver(TurnOrder player, TurnOrder computer) {
        return !player.hasSurvivors() || !computer.hasSurvivors();
    }

    // Боец расходует ход, даже если attack() вернул null
    private boolean takeTurn(TurnOrder side) throws InterruptedException {
        Unit unit = side.next();
        if (unit == null) {
            return false;
        }
        if (Thread.interrupted()) {
            throw new InterruptedException();
        }
        Unit target = unit.getProgram().attack();
        printBattleLog.printBattleLog(unit, target);
        return true;
    }

    private boolean canDealDamage(TurnOrder side, Army allies, Army enemies, boolean leftTarget) {
        ArrayDeque<Edge> starts = new ArrayDeque<>();
        for (Unit unit : side.units) {
            if (unit.getBaseAttack() <= 0) {
                continue;
            }
            if ("Archer".equals(unit.getUnitType())) {
                return true;
            }
            if (onBoard(unit)) {
                starts.addLast(new Edge(unit.getxCoordinate(), unit.getyCoordinate()));
            }
        }
        if (starts.isEmpty()) {
            return false;
        }

        // Группируем цели по тем же трём столбцам, что и игровая программа
        int firstX = leftTarget ? 0 : WIDTH - DEPLOYMENT_WIDTH;
        List<List<Unit>> columns = new ArrayList<>();
        for (int i = 0; i < DEPLOYMENT_WIDTH; i++) {
            columns.add(new ArrayList<>());
        }
        for (Unit enemy : enemies.getUnits()) {
            int column = enemy.getxCoordinate() - firstX;
            if (column >= 0 && column < DEPLOYMENT_WIDTH && onBoard(enemy)) {
                columns.get(column).add(enemy);
            }
        }
        List<Unit> targets = finder.getSuitableUnits(columns, leftTarget);
        return !targets.isEmpty() && hasRoute(starts, targets, allies, enemies);
    }

    private static boolean onBoard(Unit unit) {
        return inside(unit.getxCoordinate(), unit.getyCoordinate());
    }

    private static boolean inside(int x, int y) {
        return x >= 0 && x < WIDTH && y >= 0 && y < HEIGHT;
    }

    // Запускаем один поиск в ширину от всех атакующих до любой доступной цели
    private static boolean hasRoute(ArrayDeque<Edge> queue, List<Unit> targets,
                                    Army allies, Army enemies) {
        boolean[][] closed = new boolean[WIDTH][HEIGHT];
        boolean[][] goal = new boolean[WIDTH][HEIGHT];
        for (Army army : List.of(allies, enemies)) {
            for (Unit unit : army.getUnits()) {
                if (unit.isAlive() && onBoard(unit)) {
                    closed[unit.getxCoordinate()][unit.getyCoordinate()] = true;
                }
            }
        }
        for (Unit target : targets) {
            goal[target.getxCoordinate()][target.getyCoordinate()] = true;
        }
        // Из занятых стартовых клеток можно выйти
        while (!queue.isEmpty()) {
            Edge cell = queue.removeFirst();
            int x = cell.getX();
            int y = cell.getY();
            for (int nx = x - 1; nx <= x + 1; nx++) {
                for (int ny = y - 1; ny <= y + 1; ny++) {
                    if (!inside(nx, ny) || (nx == x && ny == y)) {
                        continue;
                    }
                    if (goal[nx][ny]) {
                        return true;
                    }
                    if (!closed[nx][ny]) {
                        closed[nx][ny] = true;
                        queue.addLast(new Edge(nx, ny));
                    }
                }
            }
        }
        return false;
    }

    private static final class TurnOrder {
        private static final Comparator<Unit> BY_ATTACK =
                Comparator.comparingInt(Unit::getBaseAttack).reversed();

        private final ArrayList<Unit> units;
        private int nextTurn;
        private int firstAlive;

        TurnOrder(Army army) {
            // Игра использует исходный список для отрисовки, в том числе погибших бойцов
            units = new ArrayList<>(army.getUnits());
        }

        long prepareRound() {
            units.removeIf(unit -> !unit.isAlive() || unit.getProgram() == null);
            units.sort(BY_ATTACK);
            nextTurn = 0;
            firstAlive = 0;
            long health = 0;
            for (Unit unit : units) {
                health += unit.getHealth();
            }
            return health;
        }

        Unit next() {
            while (nextTurn < units.size()) {
                Unit unit = units.get(nextTurn++);
                if (unit.isAlive()) {
                    return unit;
                }
            }
            return null;
        }

        boolean hasSurvivors() {
            // При проверке выживших учитываем и тех, кто уже ходил
            while (firstAlive < units.size() && !units.get(firstAlive).isAlive()) {
                firstAlive++;
            }
            return firstAlive < units.size();
        }
    }
}
