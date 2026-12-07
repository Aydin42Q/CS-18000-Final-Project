# Name

Aydin Qazi

# Twist

My twist is persistent and temporary upgrades.

# Justification

This twist, upgrades on level up and permanent upgrades using
collected coins, presents an emergent game-loop. Play a map and
level up to collect more coins, use coins to upgrade your
character, use your stronger character to level up even more
and collect more coins, ad infinitum.

The tests will verify whether purchases correctly deduct coins, 
are prevented when funds are insufficient, survive closing and reopening the game,
and correctly affect newly started runs.

# Decomposition Table

| # | Step | Oracle |
|---|------|--------|
| 1 | Basic rendering | Eyes |
| 2 | Player controls | Eyes + manual play |
| 3 | Movement physics | JUnit + manual play |
| 4 | World wrapping and camera | JUnit + eyes |
| 5 | Weapons and projectiles | JUnit + eyes |
| 6 | Collision physics | JUnit + manual play |
| 7 | Enemies and spawning | JUnit + eyes |
| 8 | Asteroids and pickups | JUnit + manual play |
| 9 | Health and defeat | JUnit + run |
| 10 | Experience and upgrades | JUnit + manual play |
| 11 | Sectors, phases and victory | JUnit + run |
| 12 | Permanent purchase logic | JUnit |
| 13 | Persistent saving and loading | JUnit + file inspection |
| 14 | Upgrade menu and stat application | JUnit + eyes |
| 15 | Visual polish and balancing | Eyes + playtesting |


# Grader Tour

## Screens and Flow

| Requirement | Where to see it |
|---|---|
| Title screen with game name | |
| Instructions explaining the objective | |
| Instructions explaining the controls | |
| Ability to start a game | |
| Achievable win condition | |
| Victory screen or message | |
| Achievable lose condition | |
| Defeat screen or message | |
| Restart after victory | |
| Restart after defeat | |
| Restart resets all run-specific data | |
| At least two continuously updated HUD statistics | |

## The World

| Requirement | Where to see it |
|---|---|
| Controllable player character | |
| Responsive player controls | |
| Player obeys world boundaries and collision rules | |
| First autonomous opponent or hazard | |
| Second behaviorally distinct opponent or hazard | |
| First interactive world object | |
| Second interactive world object | |
| Third interactive world object | |
| First stage | |
| Second stage | |
| Third stage | |
| Progressive difficulty between stages | |
| Stage-skipping mechanism for the grader | |

## Art and Animation

| Requirement | Where to see it |
|---|---|
| Distinct player artwork | |
| Distinct artwork for each enemy type | |
| Distinct artwork for each world object | |
| Recognizable artwork without placeholder shapes | |
| Player animation | |
| Animation of at least one opponent | |
| Consistent visual style | |
| Readable text and interface | |

## Code and Testing

| Requirement | Where to see it |
|---|---|
| At least ten meaningful JUnit tests | Run [`test.bat`](test.bat): 8 headless JUnit classes under [`tests`](tests) covering movement, collisions, weapons, projectiles, health, world and progression |
| Movement tests | [`tests/PlayerMovementTest.java`](tests/PlayerMovementTest.java) (thrust, turning, drift, speed clamp) and [`tests/WorldTest.java`](tests/WorldTest.java) (wrapping) |
| Collision tests | [`tests/CombatTest.java`](tests/CombatTest.java): damage/death, wrapped overlap detection, momentum-based bounce and separation |
| Scoring or progression tests | [`tests/ProgressionTest.java`](tests/ProgressionTest.java): currency accrual, purchases and save/load |
| Victory and defeat tests | |
| Game logic testable without opening a window | Logic classes are Swing-free; the whole suite runs headlessly via [`test.bat`](test.bat) without instantiating a window |
| All Java files in the top-level directory | |
| Main.java entry point | [`src/Main.java`](src/Main.java) |
| No Maven or Gradle dependencies | [`build.bat`](build.bat)/[`test.bat`](test.bat) compile with plain `javac`; the only dependency is the bundled JUnit console jar in [`lib`](lib) |
| Compatible with Ed | Builds/runs with `javac` + `java` only; all graphics drawn in code (no external image files or paths) |
| README.md compilation instructions | |
| README.md running instructions | |
| Continuous or turn-based game loop | Continuous ~60 FPS update/render loop in [`GamePanel.run()`](src/GamePanel.java:55) |

## Twist — Persistent and Temporary Upgrades

| Requirement | Where to see it |
|---|---|
| Named additional feature | Persistent & temporary upgrades ([`ProgressionManager`](src/ProgressionManager.java:29)): banked money, permanent shop upgrades and sector unlocks that survive between runs and between launches |
| Meaningful impact on gameplay | |
| Accessible within one minute or performs meaningful background work | |
| Independently testable rules | Purchase, insufficient-funds, max-rank and save/load rules are exercised headlessly in [`tests/ProgressionTest.java`](tests/ProgressionTest.java) |
| At least three meaningful twist-related JUnit tests | 9 twist tests in [`tests/ProgressionTest.java`](tests/ProgressionTest.java) (currency, deduction, insufficient funds, rank caps, save/load, temp-unlock-not-saved, stat application) |
| At least two twist-related decomposition steps | Decomposition steps 12 (permanent purchase logic), 13 (persistent saving/loading) and 14 (upgrade menu & stat application) |

## Additional Game Features

| Feature | Where to see it |
|---|---|
| Momentum-based movement | |
| Reverse thrust | |
| Wrapping world | |
| Player-centered camera | |
| Automatic firing toggle | |
| Weapon lock-on | |
| Multiple equippable weapons | |
| Individual weapon ranks | |
| Global run upgrades | |
| Physics-based enemy collisions | |
| Destructible asteroids | |
| Experience crystals | |
| Money pickups | |
| Health pickups | |
| Temporary power-ups | |
| Magnetic experience collection | |
| Paused level-up selection | |
| Upgrade reroll | |
| Three selectable sectors | |
| Sequential sector unlocking | |
| Temporary unlock-all button | |
| Three-minute victory condition | |
| Endless mode | |
| Permanent upgrade shop | |
| Persistent currency | |
| Persistent purchased upgrades | |
| Persistent sector unlocks | |
| Run statistics screen | |

# Decision Log

### Entry 1 — Player Movement and Physics
**Decomposition steps:** 2–3
**Commit:** `1f5954f`

- **Prompt(s):**
- **Result:**
- **Verified by:**
- **Went wrong:**

### Entry 2 — World Wrapping and Camera
**Decomposition step:** 4

- **Prompt(s):**
- **Result:**
- **Verified by:**
- **Went wrong:**

### Entry 3 — Scout Enemies and Collision Physics
**Decomposition steps:** 6–7
**Commit:** `a2153e0`

- **Prompt(s):**
- **Result:**
- **Verified by:**
- **Went wrong:**

### Entry 4 — Weapon Lock-On
**Decomposition step:** 5
**Commit:** `a2153e0`

- **Prompt(s):**
- **Result:**
- **Verified by:**
- **Went wrong:**

### Entry 5 — TBD

- **Prompt(s):**
- **Result:**
- **Verified by:**
- **Went wrong:**

### Entry 6 — TBD

- **Prompt(s):**
- **Result:**
- **Verified by:**
- **Went wrong:**

### Entry 7 — TBD (Optional)

- **Prompt(s):**
- **Result:**
- **Verified by:**
- **Went wrong:**

### Entry 8 — TBD (Optional)

- **Prompt(s):**
- **Result:**
- **Verified by:**
- **Went wrong:**

# Art Attribution

<!-- Document the origin of all artwork used in the game. -->