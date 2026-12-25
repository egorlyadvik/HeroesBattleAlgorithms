package programs;

import com.battle.heroes.army.Army;
import com.battle.heroes.army.Unit;
import com.battle.heroes.army.programs.PrintBattleLog;
import com.battle.heroes.army.programs.Program;
import com.battle.heroes.army.programs.SuitableForAttackUnitsFinder;
import com.battle.heroes.army.programs.computer.ComputerArcherProgram;
import com.battle.heroes.army.programs.computer.ComputerKnightProgram;
import com.battle.heroes.army.programs.user.UserArcherProgram;
import com.battle.heroes.army.programs.user.UserKnightProgram;
import com.battle.heroes.util.GameSpeedUtil;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

@Timeout(10)
class SimulateBattleImplTest {
    private final SimulateBattleImpl battle = new SimulateBattleImpl();
    private final Army player = new Army();
    private final Army computer = new Army();
    private final GameSpeedUtil speed = new GameSpeedUtil(0);
    private final List<Hit> log = new ArrayList<>();

    private record Hit(Unit attacker, Unit target) {}

    @FunctionalInterface
    private interface Action {
        Unit run() throws InterruptedException;
    }

    @BeforeEach
    void connectLoggerAsGameScreenDoes() throws ReflectiveOperationException {
        var field = battle.getClass().getDeclaredField("printBattleLog");
        field.setAccessible(true);
        field.set(battle, (PrintBattleLog) (attacker, target) -> log.add(new Hit(attacker, target)));
    }

    private Unit add(Army army, String name, int attack) {
        Unit unit = new Unit(name, "Knight", 30, attack, 50, "Close combat",
                Map.of(), Map.of(), army == player ? 24 : 2, 10);
        army.getUnits().add(unit);
        act(unit, () -> null);
        return unit;
    }

    private void act(Unit actor, Action action) {
        actor.setProgram(new Program(actor, null, null, speed) {
            @Override
            public Unit attack() throws InterruptedException {
                return action.run();
            }
        });
    }

    private static Unit kill(Unit target) {
        target.setHealth(0);
        target.setAlive(false);
        return target;
    }

    private void expectTurns(Unit... expected) throws InterruptedException {
        battle.simulate(player, computer);
        assertEquals(List.of(expected), log.stream().map(Hit::attacker).toList());
    }

    @Test
    void emptyArmyEndsBattleBeforeFirstAttack() throws InterruptedException {
        Unit lone = add(player, "Lone", 3);
        act(lone, () -> fail("Противников нет"));
        expectTurns();
    }

    @Test
    void playerStartsAndEachSideUsesDescendingAttack() throws InterruptedException {
        Unit p2 = add(player, "P2", 2);
        Unit p5 = add(player, "P5", 5);
        Unit c3 = add(computer, "C3", 3);
        Unit c7 = add(computer, "C7", 7);
        act(c7, () -> kill(p5));
        act(c3, () -> kill(p2));
        expectTurns(p5, c7, p2, c3);
    }

    @Test
    void killingNextEnemyDoesNotGiveTheAttackerAnExtraTurn() throws InterruptedException {
        Unit p5 = add(player, "P5", 5);
        Unit p2 = add(player, "P2", 2);
        Unit c7 = add(computer, "C7", 7);
        Unit c3 = add(computer, "C3", 3);
        act(p5, () -> kill(c7));
        act(c7, () -> fail("Цель погибла до своего хода"));
        act(p2, () -> kill(c3));
        expectTurns(p5, c3, p2);
    }

    @Test
    void computerFinishesItsTurnsWhenPlayerHasAlreadyMoved() throws InterruptedException {
        Unit p = add(player, "P", 2);
        Unit c3 = add(computer, "C3", 3);
        Unit c2 = add(computer, "C2", 2);
        Unit c1 = add(computer, "C1", 1);
        act(c1, () -> kill(p));
        expectTurns(p, c3, c2, c1);
    }

    @Test
    void noExtraAttackAfterLastEnemyDies() throws InterruptedException {
        Unit p = add(player, "P", 5);
        Unit reserve = add(player, "Reserve", 1);
        Unit c = add(computer, "C", 3);
        act(p, () -> kill(c));
        act(reserve, () -> fail("После последнего убийства атак быть не должно"));
        expectTurns(p);
        assertEquals(List.of(new Hit(p, c)), log);
    }

    @Test
    void simultaneousDeathsStillProduceOneLogEntry() throws InterruptedException {
        Unit p = add(player, "P", 5);
        Unit c = add(computer, "C", 3);
        act(p, () -> {
            kill(p);
            return kill(c);
        });
        expectTurns(p);
        assertFalse(p.isAlive());
        assertFalse(c.isAlive());
        assertEquals(List.of(new Hit(p, c)), log);
    }

    @Test
    void startOfNextRoundReflectsChangedAttack() throws InterruptedException {
        Unit strong = add(player, "Strong", 5);
        Unit weak = add(player, "Weak", 2);
        Unit c = add(computer, "C", 4);
        act(c, () -> {
            weak.setBaseAttack(8);
            return null;
        });
        act(weak, () -> log.size() == 2 ? null : kill(c));
        expectTurns(strong, c, weak, weak);
    }

    @Test
    void nullAndSelfAreLoggedExactlyAsReturnedAndDoNotEndBattle() throws InterruptedException {
        Unit p = add(player, "P", 5);
        Unit c = add(computer, "C", 3);
        act(p, () -> log.isEmpty() ? null : kill(c));
        act(c, () -> c);
        expectTurns(p, c, p);
        assertEquals(List.of(new Hit(p, null), new Hit(c, c), new Hit(p, c)), log);
    }

    @Test
    void realArchersApplyDamageAndSetAliveFlag() throws InterruptedException {
        Unit p = new Unit("Archer 1", "Archer", 10, 2, 20, "Ranged combat",
                Map.of(), Map.of(), 26, 0);
        Unit c = new Unit("Archer 2", "Archer", 10, 2, 20, "Ranged combat",
                Map.of(), Map.of(), 0, 0);
        player.getUnits().add(p);
        computer.getUnits().add(c);
        p.setProgram(new UserArcherProgram(p, player, computer, speed));
        c.setProgram(new ComputerArcherProgram(c, computer, player, speed));
        expectTurns(p, c, p, c, p, c, p, c, p);
        assertEquals(2, p.getHealth());
        assertEquals(0, c.getHealth());
        assertFalse(c.isAlive());
    }

    @Test
    void realKnightsUseOurTargetSelectionAndPathFinder() throws InterruptedException {
        Unit p = add(player, "Knight 1", 5);
        Unit c = add(computer, "Knight 2", 5);
        var finder = new SuitableForAttackUnitsFinderImpl();
        var paths = new UnitTargetPathFinderImpl();
        p.setProgram(new UserKnightProgram(p, player, computer, speed, finder, paths));
        c.setProgram(new ComputerKnightProgram(c, computer, player, speed, finder, paths));
        expectTurns(p, c, p, c, p, c, p, c, p, c, p);
        assertEquals(5, p.getHealth());
        assertFalse(c.isAlive());
        assertEquals(24, p.getxCoordinate());
        assertEquals(2, c.getxCoordinate());
    }

    private Unit at(Army army, int x, int y) {
        Unit u = add(army, "Knight " + x + "-" + y, 5);
        u.setxCoordinate(x);
        u.setyCoordinate(y);
        return u;
    }

    // Бойцы без программы перекрывают все три выхода из угла
    private Unit boxedKnight(Army army) {
        int x = army == player ? 26 : 0;
        int adjacent = army == player ? 25 : 1;
        Unit knight = at(army, x, 0);
        at(army, x, 1).setProgram(null);
        at(army, adjacent, 0).setProgram(null);
        at(army, adjacent, 1).setProgram(null);
        return knight;
    }

    @Test
    void realMeleeProgramsStopWhenBothKnightsAreEnclosed() throws InterruptedException {
        Unit p = boxedKnight(player);
        Unit c = boxedKnight(computer);
        var finder = new SuitableForAttackUnitsFinderImpl();
        var paths = new UnitTargetPathFinderImpl();
        p.setProgram(new UserKnightProgram(p, player, computer, speed, finder, paths));
        c.setProgram(new ComputerKnightProgram(c, computer, player, speed, finder, paths));
        expectTurns(p, c);
        assertEquals(List.of(new Hit(p, p), new Hit(c, null)), log);
        assertEquals(60, p.getHealth() + c.getHealth());
    }

    @Test
    void realKnightsCanSelectATrappedTargetForSeventeenRoundsThenWin()
            throws InterruptedException {
        // Соседняя клетка свободна, но добраться до неё снаружи нельзя
        for (Army army : List.of(player, computer)) {
            for (int[] pos : new int[][]{{0, 0}, {0, 1}, {1, 1}, {2, 0}, {2, 1}}) {
                at(army, army == player ? 26 - pos[0] : pos[0], pos[1]);
            }
        }
        int misses = 17 * 10;
        var finder = new SuitableForAttackUnitsFinderImpl();
        var paths = new UnitTargetPathFinderImpl();
        // Задаём только выбор цели, остальное выполняют игровые программы
        SuitableForAttackUnitsFinder choose = (columns, left) -> {
            var targets = finder.getSuitableUnits(columns, left);
            assertTrue(log.size() < 1000, "Бой не продвигается");
            if (log.size() < misses) {
                Unit rear = (left ? computer : player).getUnits().get(0);
                assertTrue(targets.contains(rear));
                return List.of(rear);
            }
            var byX = Comparator.comparingInt(Unit::getxCoordinate);
            return List.of(targets.stream().max(left ? byX : byX.reversed()).orElseThrow());
        };
        for (Unit u : player.getUnits()) {
            u.setProgram(new UserKnightProgram(u, player, computer, speed, choose, paths));
        }
        for (Unit u : computer.getUnits()) {
            u.setProgram(new ComputerKnightProgram(u, computer, player, speed, choose, paths));
        }
        battle.simulate(player, computer);
        assertTrue(log.size() > misses);
        assertTrue(log.subList(0, misses).stream().allMatch(h ->
                h.target() == null || h.target() == h.attacker()));
        assertTrue(log.stream().skip(misses).anyMatch(h ->
                h.target() != null && h.target() != h.attacker()));
        assertNotEquals(player.getUnits().stream().anyMatch(Unit::isAlive),
                computer.getUnits().stream().anyMatch(Unit::isAlive));
    }

    @Test
    void randomBattlesMatchIndependentTurnByTurnModel() throws InterruptedException {
        Random random = new Random(20261223);
        for (int trial = 0; trial < 500; trial++) {
            log.clear();
            player.getUnits().clear();
            computer.getUnits().clear();
            for (Army side : List.of(player, computer)) {
                Army opponents = side == player ? computer : player;
                int count = 1 + random.nextInt(10);
                for (int i = 0; i < count; i++) {
                    Unit actor = add(side, (side == player ? "P" : "C") + i, 1 + random.nextInt(8));
                    actor.setHealth(1 + random.nextInt(30));
                    act(actor, () -> {
                        Unit target = opponents.getUnits().stream().filter(Unit::isAlive)
                                .findFirst().orElseThrow();
                        target.setHealth(target.getHealth() - actor.getBaseAttack());
                        target.setAlive(target.getHealth() > 0);
                        return target;
                    });
                }
            }
            List<Hit> expected = referenceBattle();
            battle.simulate(player, computer);
            assertEquals(expected, log, "Сценарий " + trial);
        }
    }

    // Эталонная модель заново выбирает сильнейшего бойца и отдельно хранит здоровье
    private List<Hit> referenceBattle() {
        List<Hit> result = new ArrayList<>();
        Map<Unit, Integer> health = new HashMap<>();
        List<Unit> allies = new ArrayList<>(player.getUnits());
        List<Unit> enemies = new ArrayList<>(computer.getUnits());
        for (List<Unit> army : List.of(allies, enemies)) {
            for (Unit unit : army) {
                health.put(unit, unit.getHealth());
            }
        }
        while (!allies.isEmpty() && !enemies.isEmpty()) {
            var moved = new HashSet<Unit>();
            List<Unit> side = allies;
            while (!allies.isEmpty() && !enemies.isEmpty()) {
                List<Unit> other = side == allies ? enemies : allies;
                Unit actor = side.stream().filter(u -> !moved.contains(u))
                        .max(Comparator.comparingInt(Unit::getBaseAttack)).orElse(null);
                if (actor != null) {
                    moved.add(actor);
                    Unit target = other.get(0);
                    result.add(new Hit(actor, target));
                    if (health.merge(target, -actor.getBaseAttack(), Integer::sum) <= 0) {
                        other.remove(0);
                    }
                } else if (moved.containsAll(other)) {
                    break;
                }
                side = other;
            }
        }
        return result;
    }

    @Test
    void twentyThousandFightersRequireOnlyLinearSurvivalChecksInOneRound()
            throws InterruptedException {
        int size = 10_000;
        int[] checks = {0};
        class CountedUnit extends Unit {
            CountedUnit(int index) {
                super("Unit " + index, "Knight", 30, 5, 50, "Close combat",
                        Map.of(), Map.of(), 0, 0);
            }

            @Override
            public boolean isAlive() {
                checks[0]++;
                return super.isAlive();
            }
        }

        for (int i = 0; i < size; i++) {
            Unit p = new CountedUnit(i);
            Unit c = new CountedUnit(i);
            player.getUnits().add(p);
            computer.getUnits().add(c);
            act(p, () -> kill(c));
            act(c, () -> null);
        }
        battle.simulate(player, computer);
        // Первый противник погибает до своего хода, остальные успевают походить
        assertEquals(2 * size - 1, log.size());
        assertTrue(checks[0] <= 12 * 2 * size, "Лишние проверки isAlive: " + checks[0]);
    }
}
