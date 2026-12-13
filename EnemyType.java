/** Roster entries shared by encounter spawning and the manual spawn controls. */
enum EnemyType {
    SCOUT("Scout"),
    GUNSHIP("Gunship"),
    INTERCEPTOR("Interceptor"),
    DREADNOUGHT("Dreadnought"),
    KAMIKAZE("Kamikaze"),
    ANNIHILATOR("Annihilator");

    private static final EnemyType[] SPAWN_ORDER = values();
    private final String name;

    EnemyType(String name) {
        this.name = name;
    }

    static EnemyType forSpawnNumber(int number) {
        return SPAWN_ORDER[number - 1];
    }

    String spawnHint() { return "[" + (ordinal() + 1) + "] " + name; }

    Enemy create(double x, double y, EnemyDifficulty difficulty) {
        return switch (this) {
            case SCOUT -> new Scout(x, y, difficulty);
            case GUNSHIP -> new Gunship(x, y, difficulty);
            case INTERCEPTOR -> new Interceptor(x, y, difficulty);
            case DREADNOUGHT -> new Dreadnought(x, y, difficulty);
            case KAMIKAZE -> new Kamikaze(x, y, difficulty);
            case ANNIHILATOR -> new Annihilator(x, y, difficulty);
        };
    }
}
