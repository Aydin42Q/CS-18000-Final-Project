import java.awt.Color;
import java.util.function.Supplier;

/** Weapon catalogue. Each stat table runs from rank 1 through rank 8. */
public enum WeaponType {
    PULSE_CANNON("Pulse Cannon", "Rapid midrange bolts that fan out as you upgrade",
            new Color(0, 255, 200), PulseCannon::new,
            new int[]{10, 13, 16, 20, 24, 29, 35, 44},
            new int[]{1, 1, 3, 3, 3, 4, 4, 6},
            new double[]{1, .95, .95, .90, .75, .75, .70, .60},
            new double[]{0, 0, 26, 28, 28, 35, 38, 54},
            new int[]{0, 18, 35, 55, 72, 90, 105, 120},
            new Milestone("MULTI-SHOT", "Triple shot (3-way spread)"),
            new Milestone("PIERCING", "Piercing bolts + faster cadence"),
            new Milestone("SPREAD BURST", "Six-shot spread burst")),

    POINT_DEFENSE("Point Defense", "Intercepts incoming shots and zaps nearby enemies",
            new Color(255, 170, 70), PointDefense::new,
            new int[]{15, 17, 20, 24, 28, 33, 38, 44},
            new int[]{1, 1, 2, 2, 2, 2, 2, 3},
            new double[]{1, .94, .94, .88, .84, .78, .71, .64},
            new double[]{0, 0, 0, 0, 0, 0, 0, 0},
            new int[]{0, 10, 20, 32, 42, 54, 65, 80},
            new Milestone("DUAL LOCK", "Targets up to two enemies at once"),
            new Milestone("POINT-BLANK", "Deals 50% more damage within half range"),
            new Milestone("TRIPLE LOCK", "Targets up to three enemies at once")),

    RAILGUN("Railgun", "Slow-firing precision bolts pierce enemies at long range",
            new Color(130, 180, 255), Railgun::new,
            new int[]{48, 58, 70, 84, 88, 97, 114, 134},
            new int[]{1, 1, 1, 1, 2, 2, 2, 2},
            new double[]{1, .95, .93, .90, .88, .84, .80, .76},
            new double[]{0, 0, 0, 0, 0, 0, 0, 0},
            new int[]{0, 30, 60, 90, 110, 140, 170, 210},
            new Milestone("OVERPENETRATION", "Pierces asteroids as well"),
            new Milestone("TWIN RAILS", "Fires two parallel piercing bolts"),
            new Milestone("WIDE RAILS", "Larger bolts hit a wider path")),

    PHOTON_BEAM("Photon Beam", "A forward piercing beam that intensifies during each burst",
            new Color(205, 110, 255), PhotonBeam::new,
            new int[]{5, 7, 8, 10, 12, 14, 16, 20},
            new int[]{1, 1, 1, 1, 1, 1, 1, 1},
            new double[]{1, .95, .95, .90, .88, .83, .78, .72},
            new double[]{0, 0, 0, 0, 0, 0, 0, 0},
            new int[]{0, 35, 55, 95, 115, 145, 180, 220},
            new Milestone("WIDE BEAM", "Widens the forward beam"),
            new Milestone("EXTENDED BURN", "Extends each beam burst"),
            new Milestone("OVERCHARGE", "Boosts damage at full focus")),

    MISSILE_BATTERY("Missile Battery", "Homing salvos spread across targets and explode on impact",
            new Color(210, 250, 85), MissileBattery::new,
            new int[]{24, 30, 32, 39, 44, 51, 60, 70},
            new int[]{1, 1, 2, 2, 2, 2, 2, 3},
            new double[]{1, .96, .96, .90, .88, .82, .77, .72},
            new double[]{0, 0, 14, 14, 14, 14, 14, 22},
            new int[]{0, 30, 60, 90, 120, 150, 180, 220},
            new Milestone("TWIN LAUNCH", "Launches two homing missiles"),
            new Milestone("BLAST WARHEAD", "Greatly expands the blast radius"),
            new Milestone("TRACKING SALVO", "Three missiles with sharper tracking")),

    ORBITAL_DRONES("Orbital Drones", "Orbiting blades sweep faster as the ship moves",
            new Color(110, 255, 175), OrbitalDrones::new,
            new int[]{9, 12, 14, 17, 20, 24, 29, 36},
            new int[]{1, 1, 2, 2, 3, 3, 3, 5},
            new double[]{1, .93, .93, .87, .85, .80, .74, .68},
            new double[]{0, 0, 0, 0, 0, 0, 0, 0},
            new int[]{0, 4, 4, 10, 10, 16, 22, 28},
            new Milestone("TWIN DRONES", "Adds a second orbiting drone"),
            new Milestone("COUNTER-ORBIT", "Adds an outer counter-rotating drone"),
            new Milestone("DEFENSE SWARM", "Adds two drones across both rings")),

    MINE_LAYER("Mine Layer", "Lays persistent mines behind you. Move to deploy faster.",
            new Color(255, 105, 95), MineLayer::new,
            new int[]{34, 41, 48, 56, 65, 75, 86, 104},
            new int[]{1, 1, 1, 1, 2, 2, 2, 2},
            new double[]{1, .96, .94, .88, .88, .82, .76, .70},
            new double[]{0, 0, 0, 0, 28, 28, 30, 36},
            new int[]{0, 5, 8, 14, 18, 24, 30, 54},
            new Milestone("PROXIMITY FUSE", "Mines trigger from nearby targets"),
            new Milestone("TWIN MINES", "Drops two mines in a rear spread"),
            new Milestone("HEAVY CHARGE", "Larger blast and trigger radius"));

    public static final int MAX_RANK = 8;

    public final String displayName;
    public final String description;
    public final Color color;

    private final Supplier<Weapon> factory;
    private final int[] damage;
    private final int[] projectiles;
    private final double[] cooldownMult;
    private final double[] spreadDegrees;
    private final int[] rangeBonus;
    private final Milestone rankThree;
    private final Milestone rankFive;
    private final Milestone rankEight;

    WeaponType(String displayName, String description, Color color, Supplier<Weapon> factory,
               int[] damage, int[] projectiles, double[] cooldownMult,
               double[] spreadDegrees, int[] rangeBonus,
               Milestone rankThree, Milestone rankFive, Milestone rankEight) {
        this.displayName = displayName;
        this.description = description;
        this.color = color;
        this.factory = factory;
        this.damage = damage;
        this.projectiles = projectiles;
        this.cooldownMult = cooldownMult;
        this.spreadDegrees = spreadDegrees;
        this.rangeBonus = rangeBonus;
        this.rankThree = rankThree;
        this.rankFive = rankFive;
        this.rankEight = rankEight;
    }

    public boolean implemented() { return factory != null; }

    public Weapon create() {
        if (!implemented()) throw new IllegalStateException("No Weapon subclass for " + name());
        return factory.get();
    }

    private static int idx(int rank) {
        return Math.max(1, Math.min(MAX_RANK, rank)) - 1;
    }

    public int damageAt(int rank) { return damage[idx(rank)]; }
    public int projectilesAt(int rank) { return projectiles[idx(rank)]; }
    public double cooldownMultAt(int rank) { return cooldownMult[idx(rank)]; }
    public double spreadDegreesAt(int rank) { return spreadDegrees[idx(rank)]; }
    public int rangeBonusAt(int rank) { return rangeBonus[idx(rank)]; }

    private Milestone milestoneAt(int rank) {
        return switch (rank) {
            case 3 -> rankThree;
            case 5 -> rankFive;
            case 8 -> rankEight;
            default -> null;
        };
    }

    public boolean isMilestone(int rank) { return milestoneAt(rank) != null; }

    /** Describes the improvement the player will receive by choosing this rank. */
    public String upgradeBlurb(int rank) {
        if (rank > MAX_RANK) return "Fully upgraded";
        if (rank <= 0) return displayName + " Lv." + rank;
        Milestone upgrade = milestoneAt(rank);
        return upgrade == null ? "+Damage / fire-rate / range" : upgrade.blurb();
    }

    public String milestone(int rank) {
        Milestone upgrade = milestoneAt(rank);
        return upgrade == null ? null : upgrade.label();
    }

    private record Milestone(String label, String blurb) {}
}
