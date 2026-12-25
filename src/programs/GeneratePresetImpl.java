package programs;

import com.battle.heroes.army.Army;
import com.battle.heroes.army.Unit;
import com.battle.heroes.army.programs.GeneratePreset;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public class GeneratePresetImpl implements GeneratePreset {
    private static final int TYPE_LIMIT = 11;
    private static final List<Cell> DEPLOYMENT = deploymentOrder();

    @Override
    public Army generate(List<Unit> unitList, int maxPoints) {
        if (maxPoints < 0) {
            throw new IllegalArgumentException("Бюджет не может быть отрицательным");
        }

        List<Unit> types = rankAffordableTypes(unitList, maxPoints);
        int[] counts = new int[types.size()];
        int remaining = maxPoints;
        int free = DEPLOYMENT.size();

        for (int i = 0; i < types.size() && remaining > 0 && free > 0; i++) {
            int cost = types.get(i).getCost();
            int affordable = remaining / cost;
            counts[i] = Math.min(affordable, Math.min(TYPE_LIMIT, free));
            remaining -= counts[i] * cost;
            free -= counts[i];
        }

        if (remaining > 0 && free > 0) {
            improveComposition(types, counts, remaining);
        }
        return deploy(types, counts);
    }

    private static List<Unit> rankAffordableTypes(List<Unit> templates, int budget) {
        Map<String, Unit> unique = new LinkedHashMap<>();
        for (Unit type : templates) {
            int cost = type.getCost();
            if (cost <= 0) {
                throw new IllegalArgumentException("Стоимость юнита должна быть положительной");
            }
            if (cost > budget) {
                continue;
            }
            String name = type.getUnitType();
            Unit previous = unique.get(name);
            if (previous == null || compareEfficiency(type, previous) < 0) {
                unique.put(name, type);
            }
        }
        List<Unit> types = new ArrayList<>(unique.values());
        types.sort(GeneratePresetImpl::compareEfficiency);
        return types;
    }

    // Сравниваем дроби крест-накрест, чтобы избежать округления
    private static int compareAttackPerPoint(Unit a, Unit b) {
        return Long.compare((long) b.getBaseAttack() * a.getCost(),
                (long) a.getBaseAttack() * b.getCost());
    }

    private static int compareEfficiency(Unit a, Unit b) {
        int attack = compareAttackPerPoint(a, b);
        if (attack != 0) {
            return attack;
        }
        int health = Long.compare((long) b.getHealth() * a.getCost(),
                (long) a.getHealth() * b.getCost());
        return health != 0 ? health : Integer.compare(b.getBaseAttack(), a.getBaseAttack());
    }

    // Сначала пробуем заменить копейщика, чтобы сохранить всадников
    private static void improveComposition(List<Unit> types, int[] counts, int remaining) {
        int last = types.size() - 1;
        for (int i = last - 1; i >= 0; i--) {
            int next = i + 1;
            // При замене копейщика нужны два свободных места в лимите лучников
            int needed = next == last ? 2 : 1;
            if (counts[i] == 0 || counts[next] == TYPE_LIMIT
                    || counts[last] + needed > TYPE_LIMIT) {
                continue;
            }
            Unit old = types.get(i);
            Unit replacement = types.get(next);
            Unit extra = types.get(last);
            // Если атака на очко уже выше, у предыдущих типов она тоже выше
            if (compareAttackPerPoint(old, extra) != 0) {
                break;
            }
            long pairCost = (long) replacement.getCost() + extra.getCost();
            long pairAttack = (long) replacement.getBaseAttack() + extra.getBaseAttack();
            if (pairCost - old.getCost() <= remaining && pairAttack > old.getBaseAttack()) {
                counts[i]--;
                counts[next]++;
                counts[last]++;
                return;
            }
        }
    }

    private static Army deploy(List<Unit> types, int[] counts) {
        Army army = new Army();
        int spent = 0;
        int front = 0;
        int rear = DEPLOYMENT.size() - 1;
        for (int i = 0; i < types.size(); i++) {
            Unit type = types.get(i);
            String name = type.getUnitType();
            boolean archer = "Archer".equals(name);
            for (int number = 1; number <= counts[i]; number++) {
                Cell cell = DEPLOYMENT.get(archer ? rear-- : front++);
                army.getUnits().add(new Unit(name + " " + number, name, type.getHealth(),
                        type.getBaseAttack(), type.getCost(), type.getAttackType(),
                        copyBonuses(type.getAttackBonuses()), copyBonuses(type.getDefenceBonuses()),
                        cell.x(), cell.y()));
            }
            spent += counts[i] * type.getCost();
        }
        army.setPoints(spent);
        return army;
    }

    private static Map<String, Double> copyBonuses(Map<String, Double> bonuses) {
        return bonuses == null ? new HashMap<>() : new HashMap<>(bonuses);
    }

    private record Cell(int x, int y) {}

    private static List<Cell> deploymentOrder() {
        List<Cell> cells = new ArrayList<>();
        // В стандартном строю оставляем проход на y = 9
        addColumn(cells, 2, 0, 8);
        addColumn(cells, 2, 10, 20);
        cells.add(new Cell(1, 8));
        addColumn(cells, 1, 10, 20);
        addColumn(cells, 0, 20, 9);
        cells.add(new Cell(1, 9));
        cells.add(new Cell(2, 9));
        // Лучники занимают клетки с конца списка, начиная с (0, 0)
        addColumn(cells, 1, 0, 7);
        addColumn(cells, 0, 8, 0);
        return List.copyOf(cells);
    }

    private static void addColumn(List<Cell> cells, int x, int fromY, int toY) {
        int step = fromY <= toY ? 1 : -1;
        for (int y = fromY; y != toY + step; y += step) {
            cells.add(new Cell(x, y));
        }
    }
}
