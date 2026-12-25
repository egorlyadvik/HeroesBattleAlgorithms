package programs;

import com.battle.heroes.army.Unit;
import com.battle.heroes.army.programs.Edge;
import com.battle.heroes.army.programs.UnitTargetPathFinder;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.PriorityQueue;

public class UnitTargetPathFinderImpl implements UnitTargetPathFinder {
    private static final int WIDTH = 27;
    private static final int HEIGHT = 21;
    private static final int[][] DIRECTIONS = {
            {-1, -1}, {-1, 1}, {1, -1}, {1, 1},
            {-1, 0}, {1, 0}, {0, -1}, {0, 1}
    };

    private record Node(int x, int y, int steps, int heuristic, Node next) {
        int priority() {
            return steps + heuristic;
        }
    }

    @Override
    public List<Edge> getTargetPath(Unit attackUnit, Unit targetUnit, List<Unit> existingUnitList) {
        int startX = attackUnit.getxCoordinate();
        int startY = attackUnit.getyCoordinate();
        int targetX = targetUnit.getxCoordinate();
        int targetY = targetUnit.getyCoordinate();
        if (!inside(startX, startY) || !inside(targetX, targetY)
                || (startX == targetX && startY == targetY)) {
            return List.of();
        }

        // В closed отмечаем и препятствия, и уже обработанные клетки
        boolean[][] closed = new boolean[WIDTH][HEIGHT];
        for (Unit unit : existingUnitList) {
            int x = unit.getxCoordinate();
            int y = unit.getyCoordinate();
            if (unit.isAlive() && inside(x, y)) {
                closed[x][y] = true;
            }
        }
        closed[startX][startY] = false;
        closed[targetX][targetY] = false;

        // Ищем от цели, чтобы ссылки next вели от атакующего к цели
        Node[][] best = new Node[WIDTH][HEIGHT];
        PriorityQueue<Node> queue = new PriorityQueue<>(
                Comparator.comparingInt(Node::priority).thenComparingInt(Node::heuristic));
        Node target = new Node(targetX, targetY, 0, estimate(targetX, targetY, startX, startY), null);
        best[targetX][targetY] = target;
        queue.add(target);

        while (!queue.isEmpty()) {
            Node current = queue.remove();
            if (closed[current.x][current.y]) {
                continue;
            }
            if (current.x == startX && current.y == startY) {
                return restorePath(current);
            }
            closed[current.x][current.y] = true;

            int steps = current.steps + 1;
            for (int[] direction : DIRECTIONS) {
                int x = current.x + direction[0];
                int y = current.y + direction[1];
                if (!inside(x, y) || closed[x][y]) {
                    continue;
                }
                if (best[x][y] != null && steps >= best[x][y].steps) {
                    continue;
                }
                best[x][y] = new Node(x, y, steps, estimate(x, y, startX, startY), current);
                queue.add(best[x][y]);
            }
        }
        return List.of();
    }

    private static int estimate(int x, int y, int goalX, int goalY) {
        // На пустом поле с диагоналями расстояние Чебышёва равно числу шагов
        return Math.max(Math.abs(goalX - x), Math.abs(goalY - y));
    }

    private static boolean inside(int x, int y) {
        return x >= 0 && x < WIDTH && y >= 0 && y < HEIGHT;
    }

    private static List<Edge> restorePath(Node current) {
        List<Edge> path = new ArrayList<>(current.steps + 1);
        while (current != null) {
            path.add(new Edge(current.x, current.y));
            current = current.next;
        }
        return path;
    }
}
