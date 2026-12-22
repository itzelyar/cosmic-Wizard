# Cosmic Wizard

A Forge mod for **Minecraft 26.2** (Forge **65.1.10**, Java 25). It adds a boss with two phases, the mansion he lives in, and the **Star Portal Core** he drops.

## The fight
The Wizard waits in the big hall of his mansion. The fight starts when you come within 14 blocks (and he can see you) or when you hit him. If nobody fights him for 5 minutes, he heals and starts over.

### Phase 1: The Wizard (120 health, diamond armor, cosmic staff)
| Attack | What happens | What you can do |
|---|---|---|
| **Golden shield** | A round shield, 3 blocks wide, that always floats between him and you. It blocks everything, also arrows and hits from behind: it jumps in front of you in the same tick. | One hit **breaks it for 5 seconds**. That's your chance to hurt him. Then it comes back. |
| **Ice prison + fireball** | A ring of snow follows you, turns bright and **stops**. Then everything inside freezes and he shoots a big fireball (15 damage) at you. | Run out of the ring when it stops. Caught? Hold up a shield to block the fireball. A friend can break the ice with 3 hits. |
| **Lightning** | 5 strikes (7 when he is below half health). Rings of sparks show where they hit (9 damage each). | Keep moving, don't stand in the rings. |
| **Staff burst** | If you stand right next to him for 2 seconds, a golden ring grows and pushes everyone away. | Step back when you see the ring. |

### The fake death
At 0 health he falls over, the boss bar disappears and everything goes quiet. Then his **staff breaks**, cosmic dust swirls around him, he rises, his diamond armor bursts... and he is back with a new name, a new boss bar and full health. This takes 8 seconds and nobody can hurt him during it.

### Phase 2: The Cosmic Wizard (250 health, flies, no shield)
| Attack | What happens | What you can do |
|---|---|---|
| **Portal punch** | His fist glows and a dotted line shows where he will go. He dashes at you, punches you (10 damage), and a **blue star portal opens right behind you** and pulls you in. You land somewhere else in this dimension, in the Nether or in the End. | Dodge sideways, or **block with a shield**: then no portal opens. |
| **Way back** | A second star always opens next to the place where you land. It leads back to the fight, so you never get stuck. | Walk into it. It stays for 10 minutes. |
| **Portal step** | He walks through a pair of linked star portals. | You can use them too. |
| **Star barrage** | 7 small star portals around him shoot stars (6 damage each). | Run sideways. |
| **Lightning** | 7 strikes. | Same as in phase 1. |

He drops the **Star Portal Core**, 4-8 diamonds, 4-8 ender pearls, 8-16 amethyst shards and a lot of experience.

## Star Portal Core
Right-click opens a menu:
- type **X, Y and Z** (wrong text turns red and the button stays grey, nothing can crash),
- pick the **dimension** with the arrows: Overworld, Nether, End and every dimension from other mods,
- **My position** fills in where you are right now,
- **Way back: ON** also opens a star on the other side that leads back,
- **Create Portal** opens a blue star portal in front of you.

The portal stays open for 30 seconds. Everybody can use it: you, your friends, animals, items and arrows. If your spot is inside blocks, you come out at the first free place above it.
The core has a 10 second cooldown and 100 uses. Repair it with **Echo Shards** in an anvil.

## The mansion
The mansion spawns in new chunks in plains, sunflower plains, meadows, forests (normal, flower, birch, old birch, dark), cherry groves, savannas, snowy plains and taigas. It has the great hall, a library, a bedroom, a laboratory, a star room, an observatory tower and a small turret, with **6 loot chests**.

## Commands for testing
| Command | What it does |
|---|---|
| `/summon cosmicwizard:cosmic_wizard` | summon the boss |
| `/summon cosmicwizard:cosmic_wizard ~ ~ ~ {Phase:2}` | summon him right in phase 2 |
| `/locate structure cosmicwizard:wizard_mansion` | find the nearest mansion |
| `/place structure cosmicwizard:wizard_mansion` | build a mansion where you stand (with the boss inside) |
| `/give @s cosmicwizard:star_portal_core` | get the Star Portal Core |

He ignores players in Creative mode, so use `/gamemode survival` to fight him.

## Tuning
Start the game once with the mod, then open **`config/cosmicwizard-common.toml`**. Every setting has a comment. 20 ticks = 1 second.

| What | Section | Settings (default) |
|---|---|---|
| Health | `[boss]` | `phase1Health` (120), `phase2Health` (250) |
| When the fight starts, how far he goes, reset | `[boss]` | `startDistance` (14), `leashDistance` (24), `resetAfterSeconds` (300) |
| Boss bar colors, sound volume | `[boss]` | `phase1BarColor` (YELLOW), `phase2BarColor` (BLUE), `soundVolume` (1.0) |
| Shield | `[shield]` | `hitsToBreak` (1), `cooldownSeconds` (5) |
| Ice and fireball | `[ice_and_fire]` | `iceWarningTicks` (26), `iceSeconds` (3), `fireballDamage` (15), `fireballBurnSeconds` (3) |
| Lightning | `[lightning]` | `strikes` (5), `warningTicks` (18), `damage` (9) |
| Portal punch | `[phase2]` | `punchDamage` (10), `punchCooldownSeconds` (11) |
| **Portal destinations** | `[phase2]` | `punchDestinations` (`"same", "same", "minecraft:the_nether", "minecraft:the_end"`), `sameDimensionMinDistance` (26), `sameDimensionMaxDistance` (48) |
| Way back after a punch | `[phase2]` | `returnPortalSeconds` (600, 0 = stays until you use it) |
| Star barrage | `[phase2]` | `barrageStars` (7), `starDamage` (6) |
| Star Portal Core | `[star_portal_core]` | `cooldownSeconds` (10), `durabilityPerPortal` (1, 0 = never wears out), `portalSeconds` (30), `blockedDimensions` (empty) |

**Sounds:** every sound of the fight has its own name (`shield.break`, `portal.open`, `wizard.fight_start`...). A resource pack can replace each one in `assets/cosmicwizard/sounds.json`.
**How often mansions spawn:** `data/cosmicwizard/worldgen/structure_set/wizard_mansions.json` (`spacing`, `separation`). **Biomes:** `data/cosmicwizard/tags/worldgen/biome/has_structure/wizard_mansion.json`. **Loot:** `data/cosmicwizard/loot_table/`.

## Where is what in the code (`src/main/java/com/cosmicwizard`)
| File | What is in it |
|---|---|
| `CosmicWizardMod` | registers entities, items, sounds, config and events |
| `Config` | every number you can change |
| `entity/CosmicWizard` | the boss: AI, attacks, fake death, phases, boss bar |
| `entity/StarPortal`, `portal/PortalTravel` | the star portals, safe landing, destinations |
| `entity/IcePrison`, `CosmicFireball`, `StarBolt` | what he conjures |
| `item/StarPortalCoreItem` | the item and all the checks on the server |
| `network/` | the two packets (`SimpleChannel`) between the menu and the server |
| `client/` | models, renderers, the golden shield and the menu |

## Building
You need nothing on your computer: GitHub Actions builds the jar (`.github/workflows/build.yml`). Open the **Actions** tab, then the newest run, and download **cosmicwizard-jar**.
To build it yourself: Java 25 and Gradle 9.5.0, then `gradle build`. The jar is in `build/libs`.
