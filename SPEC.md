# Project Specification

## 1. Project Overview
This project is an Asteroids and Vampire Survivors inspired survivorlike where the player controls a physics based ship with momentum in a space with enemies and obstacles who also are physics based. The player's objective is to survive for at least 3 minutes and to collect Exp and money whilst doing so. Unpon victory the next, harder stage will be unlocked. Collecting enough Exp will allow the player to level up and to choose between 3 upgrades, either getting a new weapon or upgrading a previously aquired one. Level-ups can also improve general ship statistics. Money is used to permanently upgrade your character between runs using a shop in the main menu. The game's graphics are all rendered using simple, neon-vector based artstyle.

Term	Meaning
Sector	One of the three selectable maps
Phase	A timed difficulty stage within a run
Level	The player's experience level
Rank	An individual weapon or upgrade's improvement level
Run	One complete gameplay session

## 2. Technical Requirements
This project is coded in Java 25 using only native java libraries, with the sole exception of JUnit. The main ones are Swing and Graphics2D, but other Java native libraries are allowed as needed. The build must not use Maven or Gradle and be able to compile just through javac. The game should launch from a Main.java. There should be a testing suite using JUnit to test game features such as proper  health decrementing and incrementing, upgrade logic, enemy logic, etc. and should be able to run without instantiation a game window. All Java source files must be in the top-level directory

## 3. Game States
There are several screens and states that the game will be in. The game should launch to a main menu, with buttons for level select and upgrades. The menu should show game controls as well as the objective to survive. The upgrades button should take the player to a menu where they can spend their coins earned during game runs to permanantly upgrade their character. This menu should have a display of how many coins the player currently has. The level select will take the player to a menu that shows the levels they have unlocked, 3 levels are planned but if just starting only one should display. Player progression should be saved to a file and retrieved and written to often. Upon level selection, the player should be brought to the game world, and let to play through a level. During the game, when a player levels up the gamestate should be frozen and a menu appear to allow the player to select form one of three upgrades, or reroll the upgrades a single time for different options. Cooldowns, movement, projectiles and the survival timer must all freeze Upon 3 minutes of gametime elapsing the player should be presented with a victory screen and the option to continue playing endlessly. Upon player health reaching zero they should be presented with a run statistics screen and either a defeat or run completed prompt depending on if they survived 3 minutes. Players can start a fresh run after victory or defeat without restarting the application

## 4. World and Camera
The gameworld should be a large, finite, two dimensional plane that wraps around at the edges. The world should be larger than the view of the camera, which is centered on the player. Distance calculations should account for world wrapping. Enemies should spawn outside the view of the camera. Exact dimensions TBD

## 5. Player and Movement
Player movement is momentum based. W and S should provide foward and backwards thrust respectively while A and D thorugh turn the player left or right. The weapons should fire automatically on a toggle which is on by default, toggled by spacebar. The player should have 100 hitpoints on base and have 1 second of invulnerability upon getting damaged. There are upgrades that modify player statistics such as health or movement speed. Based player statistics TBD

## 6. Collision System
This is the collision matrix reflecting your existing choices.
Collision	Physical response	Damage
Player / Enemy	Bounce	Player
Player / Asteroid	Bounce	Both
Enemy / Enemy	Bounce	None
Enemy / Asteroid	Bounce	Both


Player projectile / Asteroid	Projectile hit	Asteroid
Enemy projectile / Player	Projectile hit	Player
Enemy projectile / Asteroid	Projectile destroyed	Asteroid

Asteroid / Asteroid	Bounce without damage
Enemy projectile / Enemy	Pass through without damage
Player / Asteroid	Both take damage
Player / Enemy	Only player takes damage


## 7. Weapons
Maximum equipped weapons	4
Maximum weapon rank	8
Firing behavior	Independent automatic firing
Targeting	Predominantly forward-facing
Cooldowns	Independent per weapon
Projectile velocity	Inherits ship velocity
Minimum projectile speed	Protected against excessive opposing momentum
Rank progression	Numerical improvements and special milestone ranks
Upgrade types	Individual and global

Weapon	General behavior
Pulse Cannon	Standard forward projectiles
Point Defense   Short range omnidirectionally targeting beam
Railgun	        Piercing projectiles
Photon Beam Continuous piercing beam with a cooldown between bursts
Missile Battery	Homing projectiles
Orbital Drones	Rotating defensive weapons
Mine Layer	Drops hazards behind player

## 8. Enemies
Scout	Pursues the player
Gunship	Fires from a distance
Interceptor	Performs high-speed charges
Dreadnought	Slow, durable attacker that shoots railgun shots
Kamikaze  Explodes near player
Annihilator  Shoots telegraphed beams


## 9. Asteroids and Pickups
Asteroid movement	Physics-based drifting
Asteroid collisions	Physical bouncing
Destructible	Yes
Damages player	Yes
Damages enemies	Yes
Can block enemy projectiles	Yes
Resource drops	Money, health, temporary power-ups

Pickup	Purpose
Experience crystals	Run progression
Money	Permanent progression
Health	Restore HP
Power-ups	Temporary beneficial effects

## 10. Experience and Run Upgrades
XP source	Destroyed enemies
Environmental kills	Still drop XP
Collection	Magnetic radius
Level-up behavior	Freeze simulation
Upgrade choices	3
Rerolls	1 per level-up
Upgrade categories	New weapons, individual weapon upgrades, global upgrades
Exhausted upgrade pool	Health or money rewards
Stat stacking	Different rules per statistic
Run upgrades persist	No

## 11. Sectors and Difficulty

Idividual run progression
Phase I 0.00 - 0.59

Phase II 1.00 - 1.59

Phase III 2.00 - 2.59

Endless 3.00 - Infinity

Each phase progressively introduces harder enemies with higher statistics and at a higher volume.

Number of selectable sectors	3
Normal unlock condition	Win previous sector
Victory	Survive 180 seconds
Endless mode	Optional continuation
Endless scaling	Increasing enemy numbers and statistics
Death before victory	Defeat
Death after victory	Completed run
Unlock-all button	Temporary bypass

Include a phase-skipping mechanism for the grader as well.

## 12. Permanent Progression
Persistant upgrades are the special twist.
Currency source	Money pickups
Currency retained after victory	Yes
Currency retained after defeat	Yes
Saving	As currency is collected
Purchase location	Main menu upgrade shop
Upgrades persist between runs	Yes
Upgrades persist between launches	Yes
Purchased benefits	Applied to newly started runs
Sector unlocks	Saved
Temporary grading unlocks	Not saved

## 13. Visual Design and Interface
Art style	Neon vector graphics
Rendering	Graphics2D
Player animation	Rotation and engine effects
Asteroid animation	Spinning
Enemy animation	Orientation and movement effects
Background	Space/starfield
HUD	HP, XP, level, time, phase, money
Level-up interface	Three choices and reroll
Menus	Consistent visual theme

## 14. Testing and Acceptance Criteria
This explicitly requires at least ten meaningful JUnit tests, with at least three testing permanent progression
Areas worth testing include:
- Movement and momentum.
- World wrapping and wrapped distance.
- Projectile velocity.
- Collision damage and separation.
- Health restoration and invulnerability.
- Experience progression.
- Weapon acquisition and rank restrictions.
- Victory, defeat and restarting.
- Permanent upgrade purchasing.
- Currency deduction and insufficient funds.
- Saving and loading permanent progression.
- Application of permanent upgrades to new runs.