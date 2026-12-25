package programs;

import com.battle.heroes.army.Unit;
import com.battle.heroes.army.programs.Edge;
import com.battle.heroes.army.programs.UnitTargetPathFinder;
import org.junit.jupiter.api.Test;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class UnitTargetPathFinderImplTest {
    private static final int WIDTH = 27;
    private static final int HEIGHT = 21;
    private final UnitTargetPathFinder finder = new UnitTargetPathFinderImpl();

    private record Point(int x, int y) {}

    private static Unit knight(int x, int y) {
        return new Unit("Knight " + x + "-" + y, "Knight", 30, 5, 50, "Close combat",
                Map.of(), Map.of(), x, y);
    }

    private static Point position(Unit unit) {
        return new Point(unit.getxCoordinate(), unit.getyCoordinate());
    }

    private static Point position(Edge edge) {
        return new Point(edge.getX(), edge.getY());
    }

    private static boolean inside(Point p) {
        return p.x() >= 0 && p.x() < WIDTH && p.y() >= 0 && p.y() < HEIGHT;
    }

    private static Set<Point> obstacles(List<Unit> units, Point start, Point end) {
        Set<Point> occupied = new HashSet<>();
        for (Unit unit : units) {
            if (unit.isAlive()) {
                occupied.add(position(unit));
            }
        }
        occupied.remove(start);
        occupied.remove(end);
        return occupied;
    }

    // Проверяем свойства пути, поскольку кратчайших маршрутов может быть несколько
    private void check(Unit from, Unit to, List<Unit> units, int steps) {
        Point start = position(from);
        Point end = position(to);
        Set<Point> blocked = obstacles(units, start, end);
        List<Edge> path = finder.getTargetPath(from, to, units);
        assertNotNull(path);
        assertEquals(start, position(from));
        assertEquals(end, position(to));
        if (steps < 0) {
            assertTrue(path.isEmpty(), "Недоступная цель");
            return;
        }
        assertEquals(steps + 1, path.size(), () -> "Неверная длина: " + start + " -> " + end);
        assertEquals(start, position(path.get(0)));
        assertEquals(end, position(path.get(path.size() - 1)));
        Set<Point> visited = new HashSet<>();
        Point previous = null;
        for (Edge edge : path) {
            Point cell = position(edge);
            assertTrue(inside(cell), "Выход за границу");
            assertFalse(blocked.contains(cell), "Путь пересекает живого бойца");
            assertTrue(visited.add(cell), "Повтор клетки");
            if (previous != null) {
                assertTrue(Math.abs(cell.x() - previous.x()) <= 1);
                assertTrue(Math.abs(cell.y() - previous.y()) <= 1);
            }
            previous = cell;
        }
    }

    @Test
    void allEightNeighborsTakeOneStep() {
        Unit from = knight(13, 10);
        for (int dx = -1; dx <= 1; dx++) {
            for (int dy = -1; dy <= 1; dy++) {
                if (dx == 0 && dy == 0) {
                    continue;
                }
                Unit to = knight(13 + dx, 10 + dy);
                check(from, to, List.of(from, to), 1);
            }
        }
    }

    @Test
    void exampleFromAssignmentTakesTwoSteps() {
        check(knight(1, 2), knight(0, 0), List.of(), 2);
    }

    @Test
    void canPassBetweenTwoOccupiedCorners() {
        Unit from = knight(0, 0);
        Unit to = knight(2, 2);
        check(from, to, List.of(knight(0, 1), to, knight(1, 0), from), 2);
    }

    @Test
    void deathReopensTheOnlyShortestDiagonalWithoutStaleState() {
        Unit from = knight(25, 19);
        Unit to = knight(23, 17);
        Unit blocker = knight(24, 18);
        List<Unit> units = List.of(from, blocker, to);
        check(from, to, units, 3);
        blocker.setAlive(false);
        check(from, to, units, 2);
        assertFalse(blocker.isAlive());
        assertEquals(new Point(24, 18), position(blocker));
    }

    @Test
    void fullWallBlocksPathUntilOneCellOpensAtTheBoundary() {
        Unit from = knight(12, 0);
        Unit to = knight(14, 0);
        List<Unit> wall = new ArrayList<>();
        for (int y = 0; y < HEIGHT; y++) {
            wall.add(knight(13, y));
        }
        check(from, to, wall, -1);
        wall.get(20).setAlive(false);
        check(from, to, wall, 40);
    }

    @Test
    void longMazeRequiresRepeatedChangesOfDirection() {
        List<Unit> walls = new ArrayList<>();
        for (int x = 1; x < WIDTH; x += 2) {
            int opening = x % 4 == 1 ? 0 : 20;
            for (int y = 0; y < HEIGHT; y++) {
                if (y != opening) {
                    walls.add(knight(x, y));
                }
            }
        }
        // Из-за 13 стен с чередующимися проходами нужны 14 переходов по 20 шагов
        check(knight(0, 20), knight(26, 20), walls, 280);
    }

    @Test
    void sameCellMatchesGameBehavior() {
        Unit unit = knight(7, 5);
        check(unit, unit, List.of(unit), -1);
        check(unit, knight(7, 5), List.of(), -1);
    }

    @Test
    void enclosedGoalIsUnreachableInBothDirections() {
        Unit corner = knight(26, 20);
        Unit other = knight(2, 1);
        List<Unit> wall = List.of(knight(25, 20), knight(25, 19), knight(26, 19));
        check(other, corner, wall, -1);
        check(corner, other, wall, -1);
    }

    @Test
    void everyMaskInsideThreeByThreeSquareAgreesWithBfs() {
        Unit from = knight(0, 0);
        Unit to = knight(2, 2);
        for (int mask = 0; mask < 128; mask++) {
            List<Unit> units = new ArrayList<>(List.of(from, to));
            for (int i = 0; i < 3; i++) {
                units.add(knight(i, 3));
                units.add(knight(3, i));
            }
            units.add(knight(3, 3));
            for (int i = 1; i < 8; i++) {
                if ((mask & (1 << (i - 1))) != 0) {
                    units.add(knight(i % 3, i / 3));
                }
            }
            check(from, to, units, bfsDistance(from, to, units));
        }
    }

    @Test
    void randomBoardsAgreeWithIndependentBreadthFirstSearch() {
        Random random = new Random(20261222);
        for (int i = 0; i < 500; i++) {
            Unit from = knight(random.nextInt(WIDTH), random.nextInt(HEIGHT));
            Unit to;
            do {
                to = knight(random.nextInt(WIDTH), random.nextInt(HEIGHT));
            } while (position(from).equals(position(to)));
            List<Unit> units = new ArrayList<>(List.of(from, to));
            int density = (i % 5) * 20;
            for (int x = 0; x < WIDTH; x++) {
                for (int y = 0; y < HEIGHT; y++) {
                    if (random.nextInt(100) < density
                            && !(x == from.getxCoordinate() && y == from.getyCoordinate())
                            && !(x == to.getxCoordinate() && y == to.getyCoordinate())) {
                        units.add(knight(x, y));
                    }
                }
            }
            check(from, to, units, bfsDistance(from, to, units));
        }
    }

    private static int bfsDistance(Unit from, Unit to, List<Unit> units) {
        Point start = position(from);
        Point end = position(to);
        Set<Point> seen = obstacles(units, start, end);
        seen.add(start);
        var queue = new ArrayDeque<Point>();
        queue.add(start);
        int distance = 0;
        while (!queue.isEmpty()) {
            int layerSize = queue.size();
            for (int i = 0; i < layerSize; i++) {
                Point p = queue.removeFirst();
                if (p.equals(end)) {
                    return distance;
                }
                for (int x = p.x() - 1; x <= p.x() + 1; x++) {
                    for (int y = p.y() - 1; y <= p.y() + 1; y++) {
                        Point next = new Point(x, y);
                        if (inside(next) && seen.add(next)) {
                            queue.addLast(next);
                        }
                    }
                }
            }
            distance++;
        }
        return -1;
    }
}
