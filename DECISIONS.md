# Name

Aydin Qazi

# Twist

My twist is persistent and temporary upgrades.

# Justification

This twist, upgrades on level up and permanent upgrades using collected coins, presents an emergent game-loop. Play a map and level up to collect more coins, use coins to upgrade your character, use your stronger character to level up even more and collect more coins, ad infinitum.

The progression tests check coin deductions, insufficient funds, saving and reloading purchases, and applying purchased bonuses to new runs.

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
| 14 | Visual polish and balancing | Eyes + playtesting |

# Grader Tour

## Screens and Flow

| Requirement | Where to see it |
|---|---|
| Title screen with game name | Launch the game to see **Space Survivors** on the [title screen](./FrontEndMenu.java#L80). |
| Instructions explaining the objective | The title screen explains the [three-minute survival goal and the purpose of XP and coins](./FrontEndMenu.java#L112). |
| Instructions explaining the controls | See **Flight Controls** on the [title screen](./FrontEndMenu.java#L306) and the [keyboard hints](./GamePanel.java#L1355) during a run. |
| Ability to start a game | Choose **Level Select**, then **Sector 1**. [Level selection](./FrontEndMenu.java#L140) |
| Achievable win condition | Survive 180 seconds in a sector. Press **L** during play to advance the timer 30 seconds per tap for grading. [Victory check](./GamePanel.java#L553) |
| Victory screen or message | **SECTOR CLEARED** offers **Endless**, **Main Menu**, and **Quit**. [Victory overlay](./RunEndMenu.java#L84) |
| Achievable lose condition | The run ends when hull HP reaches zero. [Death check](./GamePanel.java#L537) |
| Defeat screen or message | **SHIP DESTROYED** appears after a loss. Dying in Endless shows **RUN COMPLETED**. [Run-end overlays](./RunEndMenu.java#L68) |
| Restart after victory | Choose **Main Menu**, then **Level Select** to start a fresh run. After dying in Endless, choose **Restart** on **RUN COMPLETED**. [Run-end actions](./GamePanel.java#L331) |
| Restart after defeat | Choose **Restart** on **SHIP DESTROYED** for a fresh run in the same sector. [Run-end actions](./GamePanel.java#L331) |
| Restart resets all run-specific data | Resets the timer, run stats, XP, ship bonuses, entities and loadout. The new run starts with the Pulse Cannon and reapplies purchased bonuses. [Run initialization](./GamePanel.java#L368) |
| At least two continuously updated HUD statistics | The HUD shows hull HP, banked coins, time, phase, XP and level. [HUD](./GamePanel.java#L1302) |

## The World

| Requirement | Where to see it |
|---|---|
| Controllable player character | Fly the ship with **W/S** for thrust and **A/D** to turn. [Player movement](./Player.java#L86) |
| Responsive player controls | Hold thrust while turning, then release thrust to drift. [Keyboard input](./InputHandler.java#L31) |
| Player obeys world boundaries and collision rules | Fly across an edge to wrap around. Colliding with an asteroid bounces and damages both the asteroid and the ship. [World wrapping](./World.java#L46), [asteroid collisions](./GamePanel.java#L1057) |
| First autonomous opponent or hazard | Scouts chase and ram the ship. Press **1** during play to spawn one. [Scout](./Scout.java) |
| Second behaviorally distinct opponent or hazard | Gunships fire from a distance. Press **2** during play to spawn one. [Gunship](./Gunship.java) |
| First interactive world object | Shoot a drifting asteroid to destroy it and roll a pickup drop. [Asteroid drops](./GamePanel.java#L526) |
| Second interactive world object | Fly near XP crystals from defeated enemies to collect XP. [Enemy drops](./GamePanel.java#L514) |
| Third interactive world object | Collect a health pickup from a destroyed asteroid to restore hull HP. [Pickup effects](./GamePanel.java#L1117) |
| First stage | **Phase I**, 0:00–0:59 in a sector run. Sector 1 opens with Scouts and Gunships. [Enemy rosters](./GamePanel.java#L690) |
| Second stage | **Phase II**, 1:00–1:59. Interceptors, Kamikazes and Dreadnoughts enter the roster. [Enemy rosters](./GamePanel.java#L690) |
| Third stage | **Phase III**, 2:00–2:59. Annihilators join the waves. [Enemy rosters](./GamePanel.java#L690) |
| Progressive difficulty between stages | Later phases raise the enemy cap and Scout pack size. Spawn intervals shorten and enemy stats rise with time. [Wave spawning](./GamePanel.java#L739), [enemy scaling](./EnemyDifficulty.java#L12) |
| Stage-skipping mechanism for the grader | In a numbered sector, tap **L** twice to advance one minute and reach the next phase. [Timer shortcut](./GamePanel.java#L447) |

## Art and Animation

| Requirement | Where to see it |
|---|---|
| Distinct player artwork | The player ship has a cyan-green outline, orange engine plume and pulsing shield ring when invulnerable. [Ship drawing](./Player.java#L185) |
| Distinct artwork for each enemy type | Press **1–6** during play to see the Scout, Gunship, Interceptor, Dreadnought, Kamikaze and Annihilator hulls. [Enemy roster and spawn keys](./EnemyType.java) |
| Distinct artwork for each world object | Asteroids have irregular rock outlines. XP crystals, coins, health and power-ups each have their own icon. [Asteroids](./Asteroid.java#L237), [pickup icons](./Pickup.java#L135) |
| Recognizable artwork without placeholder shapes | Look for the Gunship's winged hull and twin engines, irregular asteroid silhouettes, and the health pickup's green cross. [Gunship drawing](./Gunship.java#L128), [asteroid drawing](./Asteroid.java#L237), [pickup icons](./Pickup.java#L135) |
| Player animation | Turn with **A/D** to see the hull rotate and hold **W** to see the engine plume. [Ship drawing](./Player.java#L185) |
| Animation of at least one opponent | Spawn a Scout with **1** and watch it turn and extend its thruster flare during a lunge. [Scout drawing](./Scout.java#L189) |
| Consistent visual style | Neon ship outlines, pickups and menus sit over a dark starfield with sector-specific nebula colors. [World drawing](./World.java#L137), [title screen](./FrontEndMenu.java#L80) |
| Readable text and interface | Check the labeled title controls, the in-game HUD and **Esc** for the ship-stats pause screen. [Title controls](./FrontEndMenu.java#L306), [HUD](./GamePanel.java#L1302), [pause screen](./PauseMenu.java#L53) |

## Code and Testing

| Requirement | Where to see it |
|---|---|
| At least ten meaningful JUnit tests | 157 headless JUnit tests across 22 top-level test classes, covering physics, combat, menus, upgrades and progression. |
| Movement tests | [`PlayerMovementTest.java`](./PlayerMovementTest.java) (thrust, turning, drift, speed clamp) and [`WorldTest.java`](./WorldTest.java) (wrapping) |
| Collision tests | [`CombatTest.java`](./CombatTest.java) covers damage, death, wrapped overlap, momentum-based bounce and separation. |
| Scoring or progression tests | [`RunStatsTest.java`](./RunStatsTest.java) checks run tallies. [`LevelSystemTest.java`](./LevelSystemTest.java) and [`ProgressionTest.java`](./ProgressionTest.java) check XP, purchases, and save/load. |
| Victory and defeat tests | [`RunStatsTest.java`](./RunStatsTest.java) checks the 180-second completion threshold and button hit-testing on the victory, defeat and completed-run overlays. |
| Game logic testable without opening a window | Model tests call game logic directly, and Swing tests exercise panels headlessly. [Combat tests](./CombatTest.java), [pause tests](./GamePanelPauseTest.java) |
| All Java files in the top-level directory | Game and test sources are in the project root alongside [`Main.java`](./Main.java). |
| Main.java entry point | [`Main.java`](./Main.java) |
| No Maven or Gradle dependencies | Build with `javac`. The tests use the [JUnit console jar](./lib/junit-platform-console-standalone-1.10.2.jar). |
| Compatible with Ed | The project uses top-level Java sources, a `Main` entry point, and Graphics2D artwork drawn in code. [Entry point](./Main.java#L14) |
| README.md compilation instructions | [Compile the game](./README.md#compile). |
| README.md running instructions | [Run the game](./README.md#run). |
| Continuous or turn-based game loop | The continuous game loop advances the simulation using elapsed time and requests Swing repaints. [Game loop](./GamePanel.java#L404) |

## Twist — Persistent and Temporary Upgrades

| Requirement | Where to see it |
|---|---|
| Named additional feature | Coins buy permanent ship bonuses, and XP earns temporary stat or weapon upgrades during a run. [Permanent progression](./ProgressionManager.java), [level-up offers](./UpgradeGenerator.java) |
| Meaningful impact on gameplay | Each Reinforced Hull purchase adds 25 max HP to future runs. Level-up cards can boost damage or improve a weapon for the current run. [Shop catalog](./ProgressionManager.java#L86), [level-up effects](./GamePanel.java#L621) |
| Accessible within one minute or performs meaningful background work | Tap **C** twice on the title screen to grant 50 test coins, then buy **Reinforced Hull** under **Upgrades → Survival**. In a run, press **K** to open a level-up immediately. [Test coins](./FrontEndMenu.java#L126), [test level-up](./GamePanel.java#L459) |
| Independently testable rules | [`ProgressionTest.java`](./ProgressionTest.java) covers purchases, insufficient funds, rank limits and persistence. [`UpgradeGeneratorTest.java`](./UpgradeGeneratorTest.java) checks temporary upgrade offers. |
| At least three meaningful twist-related JUnit tests | [`ProgressionTest.java`](./ProgressionTest.java) has 15 tests, including coin deduction, insufficient funds, save/load and permanent bonuses on new runs. [`GamePanelProgressionTest.java`](./GamePanelProgressionTest.java) checks the in-game path. |
| At least two twist-related decomposition steps | Steps 10 (experience and upgrades), 12 (permanent purchase logic), and 13 (persistent saving and loading). |

## Additional Game Features

| Feature | Where to see it |
|---|---|
| Momentum-based movement | Thrust with **W**, then release it to drift. [Player movement](./Player.java#L86) |
| Reverse thrust | Hold **S** to accelerate opposite the ship's heading. [Player movement](./Player.java#L86) |
| Wrapping world | Fly across an edge to emerge on the opposite side. [World wrapping](./World.java#L46) |
| Player-centered camera | The camera follows the ship across world seams. [Camera setup](./GamePanel.java#L1178) |
| Automatic firing toggle | Auto-fire starts on. Press **Space** to toggle it and check the HUD indicator. [Input](./InputHandler.java#L31) |
| Weapon lock-on | Bring an enemy into the Pulse Cannon's forward targeting cone. The cannon aims at the target and the faint cone marker disappears while locked. [Target acquisition](./Weapon.java#L80), [targeting marker](./GamePanel.java#L1259) |
| Multiple equippable weapons | Take new weapon cards on level-up to fill up to four HUD slots. Each weapon has its own cooldown. [Loadout](./WeaponLoadout.java), [weapon HUD](./WeaponHud.java#L23) |
| Individual weapon ranks | Choose an upgrade card for an equipped weapon to raise its rank up to 8. [Weapon ranks](./WeaponType.java#L83) |
| Global run upgrades | Choose ship-stat cards for bonuses such as damage, fire rate or max HP for the current run. [Stat upgrade catalog](./StatType.java), [card effects](./GamePanel.java#L621) |
| Physics-based enemy collisions | Watch enemies bounce off each other and the ship on contact. [Enemy collisions](./GamePanel.java#L946) |
| Destructible asteroids | Shoot asteroids until they break and may drop loot. [Asteroid hits and drops](./GamePanel.java#L499) |
| Experience crystals | Kill enemies and collect their crystals to fill the XP bar. [XP drops](./GamePanel.java#L514) |
| Money pickups | Collect gold coins from asteroid drops to increase the banked balance. [Pickup effects](./GamePanel.java#L1117) |
| Health pickups | Collect a health cross to recover HP up to the current maximum. [Healing](./Player.java#L379) |
| Temporary power-ups | Asteroids can drop Rapid Fire or Invulnerability. The HUD counts down the active effect. [Power-ups](./PowerUpType.java#L20), [HUD](./GamePanel.java#L1344) |
| Magnetic experience collection | Fly near an XP crystal to pull it toward the ship. Cargo Magnet increases the collection radius. [Pickup pull](./GamePanel.java#L1095), [shop catalog](./ProgressionManager.java#L86) |
| Paused level-up selection | Collect enough XP or press **K** to freeze the run. Click an upgrade card or press **1–3** to choose. [Level-up flow](./GamePanel.java#L570) |
| Upgrade reroll | On the level-up screen click **Reroll** or press **R** once for a fresh roll of cards. [Reroll action](./GamePanel.java#L598) |
| Three selectable sectors | **Level Select** offers Sector 1, 2 and 3 as they unlock. Sandbox is always available for free flight with manual enemy spawns. [Level selection](./FrontEndMenu.java#L140) |
| Sequential sector unlocking | Clear Sector 1 to unlock Sector 2, then clear Sector 2 to unlock Sector 3. [Victory unlock logic](./GamePanel.java#L647) |
| Temporary unlock-all button | **Unlock All** in **Level Select** makes all three sectors available for the current launch. [Temporary unlocks](./ProgressionManager.java#L266) |
| Three-minute victory condition | A numbered sector is cleared once the ship survives 180 seconds. [Victory check](./GamePanel.java#L553) |
| Endless mode | **Endless** on the victory screen resumes the same run with continued difficulty scaling. The next death shows **RUN COMPLETED**. [Endless continuation](./GamePanel.java#L355), [run-end handling](./GamePanel.java#L674) |
| Permanent upgrade shop | Choose **Upgrades** on the title screen to spend banked coins in the **Flight**, **Weapons** or **Survival** tab. [Shop screen](./FrontEndMenu.java#L178) |
| Persistent currency | Coins save on collection and can be spent between runs. The save is `.space-survivors/progression.sav` under the user's home directory. [Coin saving](./ProgressionManager.java#L141), [save path](./Main.java#L37) |
| Persistent purchased upgrades | Purchases save the new rank and apply its bonuses at the start of future runs. [Purchase logic](./ProgressionManager.java#L190), [applying bonuses](./GamePanel.java#L390) |
| Persistent sector unlocks | Earn the next sector by clearing a permanently unlocked sector. Earned unlocks are written to the progression save. [Victory unlock logic](./GamePanel.java#L647), [sector saving](./ProgressionManager.java#L254) |
| Run statistics screen | Victory and run-end screens show time, level, coins, kills, asteroids destroyed, total damage and per-weapon damage. [Run summary](./RunEndMenu.java#L206) |

# Decision Log

### Entry 1 — Player Movement and Physics

**Decomposition steps:** 2–3

**Commit:** `1f5954f`

- **Prompt(s):** *Referencing the SPEC.md for design choices implement a base game environment with a player character rendered as a generic triangle type ship. Do not implement enemies or asteroids, only a game environment with movement and a player object*
- **Result:** Accepted - *Zoo implemented a satisfactory physics system and game-world*
- **Verified by:** Eyes, Gameplay - *I tested whether momentum is preserved afert releasing W, if turning works and directional velocity is preserved, that pressing S applied negative thrust rather than breaking, and that combined inputs worked. I also made sure the gameworld looked good enough.*
- **Went wrong:** *Nothing*

### Entry 2 — World Wrapping and Camera

**Decomposition step:** 4

- **Prompt(s):** *The player model dissapears when looping the world borders, fix this behavior.*
- **Result:** Accepted - *Zoo figured out that the camera was incorrectly set to jump to the wrong coordinates on world loop, placing the player off screen. This was fixed by Zoo.*
- **Verified by:** Eyes - *I tested that looping across the world border wouldn't incorrectly displace the player model.*
- **Went wrong:** Capability Limit - *The camera position was normalized into [0, WORLD_WIDTH] via World.wrapX in GamePanel.draw, but Player.draw computed screen position with x - cameraX. As the player wraps across the world seam (e.g. x ≈ 5 while cameraX jumps to ≈ 2505), that difference swings by a full world width, placing the ship thousands of pixels off-screen*

### Entry 3 — Scout Enemies and Collision Physics

**Decomposition steps:** 6–7

**Commit:** `a2153e0`

- **Prompt(s):** *Ok now I want you to implement 2 things: a Feature only for testing, and an enemy. Create an Enemy superclass that extends entity. Then create the first enemy for the Spec, the scout. The Scout should be shaped like a teardrop with the short end flattened, the short end being the thruster. Scouts should pursue the player and attempt to ram into them for contact damage. They should be able to scale as with all enemies, but they should start off with enough health to be killed with 3 shots from the cannon. Additionally, for testing purposes, make it so the P key spawns a scout within the game world testing environment,*
- **Result:** Accepted - *Zoo implemented an enemy class and the scout enemy. Initially they seemed fine but after some testing I realized they had no mass and no enemy/enemy collision. I had to re-prompt it and tell it to focus on the spec to get it to fix this issue.*
- **Verified by:** Eyes, Gameplay - *I spawned some enemies to see if they spawned outside player camera, I tested how gameplay felt, I tested multiple enemies at once, I tested that enemies could die, and I tested if they could damage the player.*
- **Went wrong:** Capability Limit - *Zoo implemeted enemies with no mass and interenemy collision*

### Entry 4 — Weapon Lock-On

**Decomposition step:** 5

**Commit:** `a2153e0`

- **Prompt(s):** *Currently the weapons fire straight from the nose of the player ship. Instead, make it so when enemies are within a 20 degree cone extending a set ammount (that can be modified by upgrades) from the ship, the pulse cannon locks onto enemies and fires in their direction. Other weapons will have different targeting ranges. When not locked on, display a faint marker for the targeting range*
- **Result:** Accepted - *Zoo implemented the targeting cone perfectly, but what I specified was subpar. The 20 degrees was too small so i expanded it to 40.*
- **Verified by:** Eyes, Gameplay - *I tested that the firing direction would change depending on enemy position, that it worked only in the cone, and how it felt to play with. Since it still felt kinda bad I expanded it.*
- **Went wrong:** Spec Gap - *I gave a specification that was not very good to Zoo*

### Entry 5 — Asteroids and Pickups

**Decomposition step:** 8

- **Prompt(s):** *Ok now referencing the spec, implement Asteroids as an extension of the entity class. Make asteroids spawn randomly and not too densely, make their shape irregular and randomly rendered, and make them drop 1 of three things, or nothing. Either a coin (1, 5, 25, or 100 as the levels scale), health (5, 10, 20, 50), or a powerup (rapid fire and invulnerability, with a framework for more). Asteroid collisions should do damage based on velocity, similar to the scout.* Then *change it and the spec to have both asteroids and players damaged on collision*, and *the powerups stutter and throw errors.*
- **Result:** Accepted - *Zoo built the asteroid entity with irregular random shapes, drift physics and velocity-based damage, plus a tiered coin/health/powerup drop system on an extensible framework. It implemented most things well, though the game froze when picking up a powerup. The powerup error took two rounds: first Zoo made a modelLock for the render/update race which was a seperate problem, then it fixed the real problem, an invalid `%0.1f` HUD format string that threw every frame a powerup was active.*
- **Verified by:** JUnit, Gameplay - *67 tests pass including 12 new asteroid/powerup cases. I confirmed coins, health and asteroids work, reproduced the powerup stutter, and verified powerups now apply and expire cleanly.*
- **Went wrong:** Capability Limit - *Zoo introduced an invalid `%0.1f` format string, and the update/render threading race; all only surfaced once a powerup was picked up.*

### Entry 6 — Power-up HUD stutter

- **Prompt(s):** “the powerups stutter and throw errors”
- **Result:** REJECTED modelLock alone as a fix for the stutter. It addressed a race between the game update and drawing code, but the HUD still broke when a power-up was active. ACCEPTED Zoo’s follow-up change from %0.1f to %.1f in the power-up countdown.
- **Verified by:** Headless render test. The HUD drew normally until I activated Rapid Fire, then threw MissingFormatWidthException. With the corrected format, the HUD rendered while Rapid Fire was active and after it expired.
- **Went wrong:** The 0 in %0.1f asks Java to pad the number with zeros, which requires a field width. The game only used that format when drawing an active power-up’s countdown, so the error showed up right after pickup. %.1f displays the timer to one decimal place.

### Entry 7 — Experience, Level-Ups and the Upgrade Framework

**Decomposition step:** 10

- **Prompt(s):** *Referencing SPEC.md, make enemies drop experience that fills a bar at the top of the UI; on level-up present up to three choices (new weapon / weapon upgrade / stat upgrade). We only have one weapon, so show fewer options when upgrades run short, and if there are no weapon upgrades at all award 25 coins and heal 25 HP. Weapons get numeric bonuses for most upgrades but qualitative ones at ranks 3/5/8 (max rank 8). Stats must be randomized and escalate over the run; weapon upgrades must be static and consistent. Build a framework that fits more weapons and any number of stats.*
- **Result:** Accepted — *Zoo built an enum-driven framework: `StatType` and `WeaponType`. `LevelSystem` tracks the XP curve and queues one pending level-up per level gained; `UpgradeGenerator` is a pure, seedable function producing ≤3 cards. The weapon model was refactored onto a shared `Weapon` base with a `WeaponLoadout` (cap 6), and `PulseCannon` now fans volleys and unlocks piercing bolts at rank 5. The `GamePanel` freezes into a `LEVEL_UP` phase presenting the `LevelUpMenu` overlay; the HUD gained a full-width top XP bar.*
- **Verified by:** JUnit, Gameplay — *110 tests pass (77 pre-existing + 33 new). New coverage: `LevelSystemTest`, `UpgradeGeneratorTest`, `WeaponRankTest`, `PlayerStatTest` and `FrameworkTest`.*
- **Went wrong:** Nothing

# Art Attribution

The game's artwork is generated by the project's Java code. Graphics2D draws the ships, asteroids, pickups, effects and interface, and [`World.java`](World.java#L137) generates the starfield and nebula backgrounds. The project uses no external artwork assets.
