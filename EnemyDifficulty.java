/** Independent enemy stat multipliers sampled when an enemy spawns. */
record EnemyDifficulty(double health, double damage, double speed, double size) {
    static EnemyDifficulty uniform(double scale) {
        return new EnemyDifficulty(scale, scale, scale, scale);
    }

    EnemyDifficulty scaledBy(EnemyDifficulty multipliers) {
        return new EnemyDifficulty(health * multipliers.health, damage * multipliers.damage,
                speed * multipliers.speed, size * multipliers.size);
    }

    static EnemyDifficulty atTime(double seconds) {
        double minutes = Math.max(0, seconds) / 60.0;
        double regularMinutes = Math.min(minutes, RunStats.VICTORY_TIME / 60.0);
        double endlessMinutes = minutes - regularMinutes;

        // Health keeps climbing in endless mode. Speed and size taper off
        // so warned attack paths remain readable and leave room to maneuver.
        double health = 1.0 + 0.30 * regularMinutes + 0.10 * regularMinutes * regularMinutes
                + 1.60 * Math.log1p(endlessMinutes);
        double damage = 1.0 + 1.65 * (1.0 - Math.exp(-minutes / 3.25));
        double movement = 1.0 - Math.exp(-minutes / 3.0);
        return new EnemyDifficulty(health, damage, 1.0 + 0.55 * movement, 1.0 + 0.34 * movement);
    }
}
