# Reflection — Asteroids and Pickups

I picked Entry 5, “Asteroids and Pickups.” I wanted asteroids to be both a hazard and a source of pickups. Zoo, the AI assistant, built irregular drifting asteroids and drops for coins, health, and temporary power-ups. Picking up a power-up made the game stutter, and it took two attempts to fix it. [Decision log](DECISIONS.md#entry-5--asteroids-and-pickups)

## Prompts I logged

1. Initial feature

   > Ok now referencing the spec, implement Asteroids as an extension of the entity class. Make asteroids spawn randomly and not too densely, make their shape irregular and randomly rendered, and make them drop 1 of three things, or nothing. Either a coin (1, 5, 25, or 100 as the levels scale), health (5, 10, 20, 50), or a powerup (rapid fire and invulnerability, with a framework for more). Asteroid collisions should do damage based on velocity, similar to the scout.

2. Collision follow-up

   > change it and the spec to have both asteroids and players damaged on collision

3. Bug report

   > the powerups stutter and throw errors.

## What Zoo produced

After my collision follow-up, the ship and asteroid both took damage based on their relative speed and bounced apart. This is the collision code from `GamePanel.java` in commit `86b1714`.

```java
if (player.collides(a)) {
    double closing = relativeClosingSpeed(player, a);
    player.takeDamage(a.damageForRelativeSpeed(closing));
    a.takeDamage(Math.max(1, (int) Math.round(closing / 40.0)));
    player.bounceOff(a, ASTEROID_RESTITUTION);
}
```

For the stutter, Zoo first put both the game loop’s `update(dt)` and Swing’s `draw(g2)` inside `synchronized (modelLock)` blocks. That addressed a race where drawing could iterate over the game’s entity lists while the update thread modified them. I rejected the lock alone as a fix for the stutter because the failure still occurred with a power-up active.

The countdown was the cause. The HUD reached it only when `left > 0`, so each attempt to paint the HUD with an active power-up threw `MissingFormatWidthException`. The logged format, `%0.1f`, requested zero-padding without specifying a field width. My recovery was to reproduce the failure headlessly by activating Rapid Fire and painting the HUD, then check the same state with Zoo’s follow-up patch. I accepted the change to `%.1f`, which kept one decimal place. This is the corrected rendering code from the same commit.

```java
double left = player.getPowerUpRemaining(t);
if (left > 0) {
    g2.setColor(t.color);
    g2.drawString(String.format("%s %.1fs", t.displayName, left), 16, chipY);
    chipY += 20;
}
```

## What I verified

In gameplay I checked that coins and health worked, reproduced the stutter on pickup, and checked that power-ups applied and expired after the fix. I logged 67 passing JUnit tests, including 12 new asteroid and pickup cases. I reran the suite at `86b1714` and got 67 passes. The Rapid Fire unit test checked the fire-rate multiplier and expiration by updating the player. The headless check covered the HUD itself by painting it to an offscreen image. [Headless check in the decision log](DECISIONS.md#entry-6--power-up-hud-stutter)

I replayed the headless check using the committed code and a temporary copy where I restored the logged `%0.1f` format with `modelLock` still in place.

| HUD state | Restored format `%0.1f` | Committed format `%.1f` |
| --- | --- | --- |
| Before Rapid Fire | Painted | Painted |
| Rapid Fire active | `java.util.MissingFormatWidthException: %0.1f` | Painted |
| After Rapid Fire expired | Painted | Painted |

## What I’d do differently

Next time I’d include the exception and the exact trigger in my bug report. I’d ask Zoo to reproduce the failing paint call before suggesting a patch, then keep the render test alongside the pickup tests so a passing timer test can’t hide a broken HUD.
