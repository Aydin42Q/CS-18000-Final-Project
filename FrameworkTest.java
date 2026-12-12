import static org.junit.jupiter.api.Assertions.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;

/**
 * Framework-level guarantees for the pieces the brief asks to be extensible:
 * stat escalation ({@link StatType}), the XP pickup payload ({@link Pickup}) and
 * the per-bolt piercing hit bookkeeping ({@link Projectile}) that the rank-5
 * milestone relies on. All exercised headlessly per SPEC §14.
 */
class FrameworkTest {

    @Nested
    @DisplayName("StatType escalation")
    class StatEscalation {

        @Test
        @DisplayName("The roll band rises with run time for every stat")
        void bandRisesWithTime() {
            for (StatType s : StatType.values()) {
                double[] early = s.bandAt(0.0);
                double[] late = s.bandAt(180.0);
                assertTrue(late[0] >= early[0], s + " lower bound must not shrink");
                assertTrue(late[1] >= early[1], s + " upper bound must not shrink");
                assertTrue(late[1] > early[1], s + " band should grow over a full run");
            }
        }

        @Test
        @DisplayName("Band is well-ordered (max >= min) and non-negative at any time")
        void bandWellOrdered() {
            for (StatType s : StatType.values()) {
                double[] b = s.bandAt(60.0);
                assertTrue(b[0] >= 0.0);
                assertTrue(b[1] >= b[0]);
            }
        }

        @Test
        @DisplayName("format renders percent stats with a % and flat stats without")
        void formatMatchesUnit() {
            assertEquals("+10%", StatType.GLOBAL_DAMAGE.format(10.0));
            assertEquals("+12", StatType.MAGNET.format(12.0));
        }
    }

    @Nested
    @DisplayName("XP pickups")
    class XpPickups {

        @Test
        @DisplayName("Pickup.xp carries the XP kind and a floored-to-1 value")
        void xpFactory() {
            Pickup pk = Pickup.xp(100, 200, 7);
            assertEquals(Pickup.Kind.XP, pk.getKind());
            assertEquals(7, pk.getAmount());
            assertEquals(1, Pickup.xp(0, 0, 0).getAmount(), "amount clamped to at least 1");
        }
    }

    @Nested
    @DisplayName("Piercing bolts")
    class Piercing {

        private static Projectile bolt(boolean piercing) {
            return new Projectile(800, 800, 1, 0, 0, 0, 2.0, 5, "Pulse Cannon", piercing);
        }

        @Test
        @DisplayName("A normal bolt reports non-piercing and tracks no struck targets")
        void normalBolt() {
            Projectile p = bolt(false);
            assertFalse(p.isPiercing());
            assertFalse(p.hasStruck(new Scout(810, 800, 1.0)));
        }

        @Test
        @DisplayName("A piercing bolt records each enemy once via hasStruck/markStruck")
        void piercingBoltTracksHits() {
            Projectile p = bolt(true);
            Scout a = new Scout(810, 800, 1.0);
            Scout b = new Scout(820, 800, 1.0);

            assertFalse(p.hasStruck(a));
            p.markStruck(a);
            assertTrue(p.hasStruck(a));
            // A distinct enemy is unaffected by hitting `a`.
            assertFalse(p.hasStruck(b));
        }

        @Test
        @DisplayName("Struck set is per-bolt, not shared across bolts")
        void struckStateIsPerBolt() {
            Projectile p1 = bolt(true);
            Projectile p2 = bolt(true);
            Scout s = new Scout(810, 800, 1.0);
            p1.markStruck(s);
            assertTrue(p1.hasStruck(s));
            assertFalse(p2.hasStruck(s));
        }
    }
}
