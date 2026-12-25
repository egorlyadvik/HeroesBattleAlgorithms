package programs;

import com.battle.heroes.army.Army;
import com.battle.heroes.army.Unit;
import com.battle.heroes.army.programs.GeneratePreset;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static java.util.stream.Collectors.counting;
import static java.util.stream.Collectors.groupingBy;
import static org.junit.jupiter.api.Assertions.*;

class GeneratePresetImplTest {
    private final GeneratePreset generator = new GeneratePresetImpl();

    private static Unit template(String type, int hp, int attack, int price) {
        String mode = type.equals("Archer") ? "Ranged combat" : "Close combat";
        return new Unit(type, type, hp, attack, price, mode,
                new HashMap<>(), new HashMap<>(), 0, 0);
    }

    // Характеристики из ArmyCreationScreen.createAvailableUnits()
    private static List<Unit> gameTypes() {
        return List.of(template("Knight", 30, 5, 50), template("Swordsman", 20, 4, 40),
                template("Pikeman", 15, 3, 30), template("Archer", 10, 2, 20));
    }

    private static void checkArmy(Army army, int budget) {
        assertNotNull(army);
        assertNotNull(army.getUnits());
        Set<String> names = new HashSet<>();
        Set<Integer> cells = new HashSet<>();
        Set<Unit> identities = Collections.newSetFromMap(new IdentityHashMap<>());
        Map<String, Integer> counts = new HashMap<>();
        long spent = 0;
        for (Unit u : army.getUnits()) {
            assertTrue(u.isAlive());
            assertTrue(identities.add(u), "Повторная ссылка на одного бойца");
            assertTrue(names.add(u.getName()), "Повтор имени " + u.getName());
            assertTrue(counts.merge(u.getUnitType(), 1, Integer::sum) <= 11);
            int x = u.getxCoordinate();
            int y = u.getyCoordinate();
            assertTrue(x >= 0 && x <= 2 && y >= 0 && y <= 20, "Клетка вне зоны компьютера");
            assertTrue(cells.add(21 * x + y), "Два бойца в одной клетке");
            spent += u.getCost();
        }
        assertTrue(spent <= budget);
        assertEquals(spent, army.getPoints(), "Очки должны совпадать с суммой цен");
    }

    @Test
    void standardPresetMatchesGameAndUsesAllPoints() {
        Army army = generator.generate(gameTypes(), 1500);
        checkArmy(army, 1500);
        assertEquals(1500, army.getPoints());
        assertEquals(42, army.getUnits().size());
        assertEquals(Map.of("Knight", 11L, "Swordsman", 11L, "Pikeman", 11L, "Archer", 9L),
                army.getUnits().stream().collect(groupingBy(Unit::getUnitType, counting())));
        for (Unit u : army.getUnits()) {
            assertTrue(u.getName().matches(u.getUnitType() + " ([1-9]|10|11)"));
        }
    }

    private record Score(int attack, int health) {
        boolean beats(Score other) {
            return other == null || attack > other.attack
                    || (attack == other.attack && health > other.health);
        }
    }

    private static Score score(Army army) {
        int attack = 0;
        int health = 0;
        for (Unit unit : army.getUnits()) {
            attack += unit.getBaseAttack();
            health += unit.getHealth();
        }
        return new Score(attack, health);
    }

    // Перебираем все 12⁴ составов и выбираем лучший по атаке, затем по здоровью
    private static Score[] optimalScores() {
        Score[] best = new Score[1551];
        for (int knights = 0; knights <= 11; knights++) {
            for (int swords = 0; swords <= 11; swords++) {
                for (int pikes = 0; pikes <= 11; pikes++) {
                    for (int bows = 0; bows <= 11; bows++) {
                        int cost = 50 * knights + 40 * swords + 30 * pikes + 20 * bows;
                        int attack = 5 * knights + 4 * swords + 3 * pikes + 2 * bows;
                        int health = 30 * knights + 20 * swords + 15 * pikes + 10 * bows;
                        Score candidate = new Score(attack, health);
                        if (candidate.beats(best[cost])) {
                            best[cost] = candidate;
                        }
                    }
                }
            }
        }
        for (int i = 1; i < best.length; i++) {
            if (best[i - 1].beats(best[i])) {
                best[i] = best[i - 1];
            }
        }
        return best;
    }

    @Test
    void everyBudgetMatchesIndependentExhaustiveSearch() {
        Score[] best = optimalScores();
        List<Unit> types = gameTypes();
        assertEquals(new Score(150, 805), best[1500]);
        for (int budget = 0; budget < best.length; budget++) {
            Army army = generator.generate(types, budget);
            checkArmy(army, budget);
            assertEquals(best[budget], score(army), "Бюджет " + budget);
        }
        assertEquals(best[1540], score(generator.generate(types, Integer.MAX_VALUE)));
    }

    @Test
    void sixtyPointsBuyASwordsmanAndAnArcher() {
        Army army = generator.generate(gameTypes(), 60);
        assertEquals(60, army.getPoints());
        assertEquals(List.of("Swordsman", "Archer"),
                army.getUnits().stream().map(Unit::getUnitType).toList());
    }

    @Test
    void budgetBelowCheapestPriceGivesEmptyArmy() {
        Army army = generator.generate(gameTypes(), 19);
        assertTrue(army.getUnits().isEmpty());
        assertEquals(0, army.getPoints());
    }

    @Test
    void orderOfGameTemplatesDoesNotAffectSelectionOrMutateInput() {
        List<Unit> input = new ArrayList<>(gameTypes());
        Collections.reverse(input);
        List<Unit> original = List.copyOf(input);
        Army result = generator.generate(input, 1500);
        assertEquals(original, input);
        assertEquals(generator.generate(gameTypes(), 1500).getUnits().stream().map(Unit::getName).toList(),
                result.getUnits().stream().map(Unit::getName).toList());
        checkArmy(result, 1500);
    }

    @Test
    void attackPerPointOutweighsAbsoluteAttackAndHealth() {
        Unit tank = template("Knight", 300, 9, 50);
        Unit swift = template("Pikeman", 1, 6, 30);
        Army army = generator.generate(List.of(tank, swift), 60);
        assertEquals(List.of("Pikeman", "Pikeman"),
                army.getUnits().stream().map(Unit::getUnitType).toList());
    }

    @Test
    void healthPerPointBreaksATieEvenWhenAbsoluteHealthIsLower() {
        Unit large = template("Knight", 30, 10, 50);
        Unit small = template("Swordsman", 27, 8, 40);
        Army army = generator.generate(List.of(large, small), 50);
        assertEquals("Swordsman", army.getUnits().get(0).getUnitType());
        assertEquals(40, army.getPoints());
    }

    @Test
    void repeatedTemplateCannotBypassTypeLimit() {
        Unit bow = template("Archer", 10, 2, 20);
        Army army = generator.generate(List.of(bow, bow, template("Archer", 10, 2, 20)), 300);
        checkArmy(army, 300);
        assertEquals(11, army.getUnits().size());
        assertEquals(220, army.getPoints());
    }

    @Test
    void templatesAndRecruitsDoNotShareMutableState() {
        Unit source = template("Archer", 10, 2, 20);
        source.getAttackBonuses().put("Knight", 1.5);
        source.getDefenceBonuses().put("Pikeman", 0.8);
        var army = generator.generate(List.of(source), 40);
        Unit first = army.getUnits().get(0);
        Unit second = army.getUnits().get(1);
        assertNotSame(source, first);
        assertNotSame(source, second);
        assertEquals("Ranged combat", first.getAttackType());
        assertEquals(source.getAttackBonuses(), first.getAttackBonuses());
        assertEquals(source.getDefenceBonuses(), first.getDefenceBonuses());
        first.getAttackBonuses().clear();
        first.getDefenceBonuses().clear();
        first.setHealth(1);
        first.setAlive(false);
        for (Unit other : List.of(second, source)) {
            assertEquals(Map.of("Knight", 1.5), other.getAttackBonuses());
            assertEquals(Map.of("Pikeman", 0.8), other.getDefenceBonuses());
            assertTrue(other.isAlive());
            assertEquals(10, other.getHealth());
        }
        assertEquals("Archer", source.getName());
    }

    @Test
    void everyMeleeFighterCanLeaveTheStartingFormation() {
        Army army = generator.generate(gameTypes(), 1500);
        Unit enemy = template("Knight", 30, 5, 50);
        enemy.setxCoordinate(24);
        enemy.setyCoordinate(10);
        List<Unit> all = new ArrayList<>(army.getUnits());
        all.add(enemy);
        var finder = new UnitTargetPathFinderImpl();
        for (Unit fighter : army.getUnits()) {
            if ("Close combat".equals(fighter.getAttackType())) {
                assertFalse(finder.getTargetPath(fighter, enemy, all).isEmpty(), fighter.getName());
            }
        }
    }
}
