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
| Achievable win condition | Survive 3 minutes (180 s): [`GamePanel.update()`](GamePanel.java:337) fires [`enterVictory()`](GamePanel.java:345) once `runTime >= RunStats.VICTORY_TIME`. Press **L** to skip the timer ahead 30 s (test feature) to reach it fast. |
| Victory screen or message | [`RunEndMenu.victory()`](RunEndMenu.java:84) overlay ("SECTOR CLEARED") shown by [`enterVictory()`](GamePanel.java:345); offers **ENDLESS**, Main Menu and Quit. |
| Achievable lose condition | Ship health reaches 0: [`GamePanel.update()`](GamePanel.java:313) calls [`enterGameOver()`](GamePanel.java:365). |
| Defeat screen or message | Dying before victory shows [`RunEndMenu.defeat()`](RunEndMenu.java:68) ("SHIP DESTROYED"); dying after victory (in endless) shows [`RunEndMenu.completed()`](RunEndMenu.java:76) ("RUN COMPLETED"). |
| Restart after victory | From the victory screen choose **ENDLESS** to continue ([`continueEndless()`](GamePanel.java:172)); from the post-victory "RUN COMPLETED" screen use **RESTART** ([`handleMenuAction`](GamePanel.java:150) → [`restartRun()`](GamePanel.java:190)). |
| Restart after defeat | **RESTART** on the defeat screen ([`handleMenuAction`](GamePanel.java:150) → [`restartRun()`](GamePanel.java:190));|
| Restart resets all run-specific data | [`restartRun()`](GamePanel.java:190) clears entities, resets [`RunStats`](RunStats.java:101) and the timer; only the session `victoryEarned` flag and banked progression persist (for map unlocks). |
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
| At least ten meaningful JUnit tests | 8 headless JUnit classes covering movement, collisions, weapons, projectiles, health, world and progression |
| Movement tests | [`PlayerMovementTest.java`](PlayerMovementTest.java) (thrust, turning, drift, speed clamp) and [`WorldTest.java`](WorldTest.java) (wrapping) |
| Collision tests | [`CombatTest.java`](CombatTest.java): damage/death, wrapped overlap detection, momentum-based bounce and separation |
| Scoring or progression tests | [`ProgressionTest.java`](ProgressionTest.java): currency accrual, purchases and save/load |
| Victory and defeat tests | [`RunStatsTest.java`](RunStatsTest.java): the 3-minute completion threshold and the `RunEndMenu` victory/defeat/completed overlays + hit-testing (incl. the endless-continuation button) |
| Game logic testable without opening a window | Logic classes are Swing-free |
| All Java files in the top-level directory | |
| Main.java entry point | [`Main.java`](Main.java) |
| No Maven or Gradle dependencies | Compiles with plain `javac`; the only dependency is the bundled JUnit console jar in [`lib`](lib) |
| Compatible with Ed | Builds/runs with `javac` + `java` only; all graphics drawn in code (no external image files or paths) |
| README.md compilation instructions | |
| README.md running instructions | |
| Continuous or turn-based game loop | Continuous ~60 FPS update/render loop in [`GamePanel.run()`](GamePanel.java:55) |

## Twist — Persistent and Temporary Upgrades

| Requirement | Where to see it |
|---|---|
| Named additional feature | Persistent & temporary upgrades ([`ProgressionManager`](ProgressionManager.java:29)): banked money, permanent shop upgrades and sector unlocks that survive between runs and between launches |
| Meaningful impact on gameplay | |
| Accessible within one minute or performs meaningful background work | |
| Independently testable rules | Purchase, insufficient-funds, max-rank and save/load rules are exercised headlessly in [`ProgressionTest.java`](ProgressionTest.java) |
| At least three meaningful twist-related JUnit tests | 9 twist tests in [`ProgressionTest.java`](ProgressionTest.java) (currency, deduction, insufficient funds, rank caps, save/load, temp-unlock-not-saved, stat application) |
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
| Three-minute victory condition | [`RunStats.VICTORY_TIME`](RunStats.java:30) (180 s) checked in [`GamePanel.update()`](GamePanel.java:337); **L** skips the timer 30 s for fast testing. |
| Endless mode | **ENDLESS** on the victory screen resumes the same run via [`continueEndless()`](GamePanel.java:172); difficulty keeps scaling past 3 minutes and a later death shows the "RUN COMPLETED" screen. |
| Permanent upgrade shop | |
| Persistent currency | |
| Persistent purchased upgrades | |
| Persistent sector unlocks | |
| Run statistics screen | [`RunEndMenu`](RunEndMenu.java:24) renders survival time, level, coins, kills, asteroids, total damage and a per-weapon damage breakdown, backed by [`RunStats`](RunStats.java:24). |

# Decision Log

### Entry 1 — Player Movement and Physics
**Decomposition steps:** 2–3
**Commit:** `1f5954f`

- Prompt(s): *Referencing the SPEC.md for design choices implement a base game environment with a player character rendered as a generic triangle type ship. Do not implement enemies or asteroids, only a game environment with movement and a player object*
- Result: Accepted - *Zoo implemented a satisfactory physics system and game-world*
- Verified by: Eyes, Gameplay - *I tested whether momentum is preserved afert releasing W, if turning works and directional velocity is preserved, that pressing S applied negative thrust rather than breaking, and that combined inputs worked. I also made sure the gameworld looked good enough.*
- Went wrong: *Nothing*

### Entry 2 — World Wrapping and Camera
**Decomposition step:** 4

- Prompt(s): *The player model dissapears when looping the world borders, fix this behavior.*
- Result: Accepted - *Zoo figured out that the camera was incorrectly set to jump to the wrong coordinates on world loop, placing the player off screen. This was fixed by Zoo.*
- Verified by: Eyes - *I tested that looping across the world border wouldn't incorrectly displace the player model.*
- Went wrong: Capability Limit - *The camera position was normalized into [0, WORLD_WIDTH] via World.wrapX in GamePanel.draw, but Player.draw computed screen position with x - cameraX. As the player wraps across the world seam (e.g. x ≈ 5 while cameraX jumps to ≈ 2505), that difference swings by a full world width, placing the ship thousands of pixels off-screen*

### Entry 3 — Scout Enemies and Collision Physics
**Decomposition steps:** 6–7
**Commit:** `a2153e0`

- Prompt(s): *Ok now I want you to implement 2 things: a Feature only for testing, and an enemy. Create an Enemy superclass that extends entity. Then create the first enemy for the Spec, the scout. The Scout should be shaped like a teardrop with the short end flattened, the short end being the thruster. Scouts should pursue the player and attempt to ram into them for contact damage. They should be able to scale as with all enemies, but they should start off with enough health to be killed with 3 shots from the cannon. Additionally, for testing purposes, make it so the P key spawns a scout within the game world testing environment,*
- Result: Accepted - *Zoo implemented an enemy class and the scout enemy. Initially they seemed fine but after some testing I realized they had no mass and no enemy/enemy collision. I had to re-prompt it and tell it to focus on the spec to get it to fix this issue.*
- Verified by: Eyes, Gameplay - *I spawned some enemies to see if they spawned outside player camera, I tested how gameplay felt, I tested multiple enemies at once, I tested that enemies could die, and I tested if they could damage the player.*
- Went wrong: Capability Limit - *Zoo implemeted enemies with no mass and interenemy collision*

### Entry 4 — Weapon Lock-On
**Decomposition step:** 5
**Commit:** `a2153e0`

- Prompt(s): *Currently the weapons fire straight from the nose of the player ship. Instead, make it so when enemies are within a 20 degree cone extending a set ammount (that can be modified by upgrades) from the ship, the pulse cannon locks onto enemies and fires in their direction. Other weapons will have different targeting ranges. When not locked on, display a faint marker for the targeting range*
- Result: Accepted - *Zoo implemented the targeting cone perfectly, but what I specified was subpar. The 20 degrees was too small so i expanded it to 40.*
- Verified by: Eyes, Gameplay - *I tested that the firing direction would change depending on enemy position, that it worked only in the cone, and how it felt to play with. Since it still felt kinda bad I expanded it.*
- Went wrong: Spec Gap - *I gave a specification that was not very good to Zoo*

### Entry 5 — Asteroids and Pickups
**Decomposition step:** 8

- Prompt(s): *Ok now referencing the spec, implement Asteroids as an extension of the entity class. Make asteroids spawn randomly and not too densely, make their shape irregular and randomly rendered, and make them drop 1 of three things, or nothing. Either a coin (1, 5, 25, or 100 as the levels scale), health (5, 10, 20, 50), or a powerup (rapid fire and invulnerability, with a framework for more). Asteroid collisions should do damage based on velocity, similar to the scout.* Then *change it and the spec to have both asteroids and players damaged on collision*, and *the powerups stutter and throw errors.*
- Result: Accepted - *Zoo built the asteroid entity with irregular random shapes, drift physics and velocity-based damage, plus a tiered coin/health/powerup drop system on an extensible framework. It implemented most things well, though the game froze when picking up a powerup. The powerup error took two rounds: first Zoo made a modelLock for the render/update race which was a seperate problem, then it fixed the real problem, an invalid `%0.1f` HUD format string that threw every frame a powerup was active.*
- Verified by: JUnit, Gameplay - *67 tests pass including 12 new asteroid/powerup cases. I confirmed coins, health and asteroids work, reproduced the powerup stutter, and verified powerups now apply and expire cleanly.*
- Went wrong: Capability Limit - *Zoo introduced an invalid `%0.1f` format string, and the update/render threading race; all only surfaced once a powerup was picked up.*

### Entry 6 — Experience, Level-Ups and the Upgrade Framework
**Decomposition step:** 10 (and 14)

- **Prompt(s):** *Referencing SPEC.md, make enemies drop experience that fills a bar at the top of the UI; on level-up present up to three choices (new weapon / weapon upgrade / stat upgrade). We only have one weapon, so show fewer options when upgrades run short, and if there are no weapon upgrades at all award 25 coins and heal 25 HP. Weapons get numeric bonuses for most upgrades but qualitative ones at ranks 3/5/8 (max rank 8). Stats must be randomized and escalate over the run; weapon upgrades must be static and consistent. Build a framework that fits more weapons and any number of stats.*
- **Result:** Accepted — *Zoo built an enum-driven framework: `StatType` (one line per stat, with a time-escalating roll band) and `WeaponType` (a fixed per-rank stat table plus the 3/5/8 milestones). `LevelSystem` tracks the XP curve and queues one pending level-up per level gained; `UpgradeGenerator` is a pure, seedable function producing ≤3 cards (weapon options first, topped up with distinct randomized stats, or a single consolation card when the weapon pool is exhausted). The weapon model was refactored onto a shared `Weapon` base with a `WeaponLoadout` (cap 6), and `PulseCannon` now fans volleys and unlocks piercing bolts at rank 5. The `GamePanel` freezes into a `LEVEL_UP` phase presenting the `LevelUpMenu` overlay; the HUD gained a full-width top XP bar. Existing test contracts (the 8-arg `Projectile` constructor, rank-1 `PulseCannon` behaviour, `Scout` constructor) were preserved.*
- **Verified by:** JUnit, Gameplay — *110 tests pass (77 pre-existing + 33 new). New coverage: `LevelSystemTest` (curve, multi-level queueing), `UpgradeGeneratorTest` (card bounds, weapon/stat split, consolation, stat-band compliance), `WeaponRankTest` (rank cap at 8, milestone 3/5/8 semantics, table-clamped accessors), `PlayerStatTest` (per-stat dispatch, additive MAX_HEALTH, run-bonus reset that keeps permanent shop HP, enemy XP scaling) and `FrameworkTest` (stat escalation, XP pickup payload, per-bolt piercing hit bookkeeping).*
- **Went wrong:** Nothing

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