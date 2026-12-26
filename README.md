# Beamworks

Build your own laser weapons for Minecraft 1.21.1 (NeoForge). There are no tiers: a better gun is a better design.

Needs **Create 6.0.6 or newer** for 1.21.1. This is source code: build the jar first and put only that in `mods`.

## Get it and build it

You need [Git](https://git-scm.com) and a **Java 21** JDK (for example Temurin 21 from https://adoptium.net). Newer versions such as Java 27 do not work with this build.

First time:

```
git clone https://github.com/demirdb/beamworks.git
cd beamworks
gradlew.bat build
```

After that, to update:

```
git pull
gradlew.bat build
```

The jar appears in `build/libs`. On Mac or Linux use `./gradlew build`. `gradlew.bat runClient` starts a test game with the mod and Create loaded.

If `java -version` is not 21, set it for the current window first:

```
for /d %i in ("C:\Program Files\Eclipse Adoptium\jdk-21*") do set "JAVA_HOME=%i"
```

GitHub also builds every version by itself: open the Actions tab, pick the latest run and download `beamworks-jar`.

If something fails, the useful parts are the first error lines, or the newest file in `crash-reports`.

## First gun

1. In Creative, place a **Test Power Cell**. It gives every part within 8 blocks 1,000 FE/t without cables. Place more for more power.
2. Place a **Crystal Emitter**. It fires the way you were looking.
3. Give the emitter a redstone signal.

In Survival, connect any generator that pushes FE to a line of **Power Conduits**, and run the line past your emitters, amplifiers and capacitors. Cables from other mods work too.

## Controls

| Action | Result |
|---|---|
| Engineer's Goggles | Heat, FE, tank, setting and beam of the part you look at |
| Create wrench | Turns the part. Sneak to pick it up |
| Beam Tuner | Changes the part's setting |
| Dye on an emitter | Changes the beam colour |
| Bucket on a tank part | Fills it by hand |

## Triggering

An emitter fires when redstone reaches it in any of these ways, so a trigger never needs its own side:

- directly, on the emitter itself
- anywhere on a **Power Conduit** line touching it. One signal fires every emitter on that line together, on the same tick
- on a capacitor that feeds it, or any other capacitor in that bank
- on a cooling part touching it (fins, water jacket, fan or thermal generator)

Emitters that should fire separately need separate conduit lines. Keep Redstone Links off the firing side, where the beam destroys them.

## How power works

- FE goes **into** a part and is used only there. Parts do not pass FE to each other, so each one that needs power must touch a conduit or cable.
- **Power Conduits** join up by themselves and split power evenly between everything on the line. They heat up with the **square** of the flow: fine at 5,000 FE/t, very hot at 14,000, and they burn out and catch fire above that. Use two separate lines, or put fins or water jackets against the line.
- An emitter has **no input limit**. It burns whatever you feed it, so a bigger power plant means a stronger steady beam. Above its normal rate (1,000 FE/t, or 2,000 for electric) it wastes more as heat, so cooling is the real limit.
- Emitters start at 2,000 FE/t and build up by 4% per tick. On **automatic** (the default) they stop where your cooling can hold about 70% heat, so better cooling directly means more power. **No limit** removes that safety. Capacitor shots skip both, so they can still melt an emitter.
- A **capacitor** stores 100,000 FE for one big shot and charges as fast as you can feed it. Point its copper end into an emitter and give the emitter a redstone signal.
- A capacitor placed next to an emitter turns to face it by itself. Sneak while placing to aim it yourself. Goggles tell you if it is not connected.
- Capacitors pointing into other capacitors form a **bank** that fires together, up to 64 per emitter side. The one touching the emitter holds the settings.
- The tuner sets how many ticks the shot takes (1, 5 or 20), and whether it waits until full or fires at any charge.
- One emitter melts if too much goes through it at once. For a bigger cannon, split the bank over several emitters and merge the beams in a combiner.

## Combining beams

Aim two or more beams into a **Beam Combiner**. It takes beams from five sides and sends one out of the amber side, which points the way you were looking when you placed it.

```
Emitter -> [Combiner] <- Emitter
               |
          amber side
               v
          one big beam
```

Powers add up and colours mix. Beams landing on the same tick get a blast bonus, larger for mixed types. The strongest beam decides the type.

## Designs that beat bigger ones

- **Reactions.** A block already heated by one beam takes a blast up to 4 times the energy, and a block shaken by a sonic beam up to 2 times. Shaken blocks also melt with up to 60% less energy. Crack, heat, then blast.
- **Heat is power.** A Thermal Generator turns heat from touching parts back into FE, and works better the hotter it is. One generator on an emitter near melting recovers far more than four on a cool one.
- **Automatic control.** Comparators read heat from every part, and charge from capacitors. Use one to open a gate mirror just before the resonator melts, or to start a fan only when needed.
- **Timing.** Shutters at the same RPM, one of them offset, fire alternately. Two in step land together for the bonus.
- **Beam shape.** A wide lens before a focusing lens gives a sharper point, and wide beams heat mirrors less.

## Piping plasma gas and water

Both are normal fluids, so Create's pipes and Mechanical Pumps carry them. No buckets needed.

1. Put a Basin over a lit Blaze Burner with a Mechanical Mixer above it.
2. Pipe water into the basin, and feed redstone and amethyst shards in with a belt, chute or funnel.
3. Connect a Fluid Pipe to the basin, add a Mechanical Pump that points away from it, and run the pipe to any side of the Plasma Emitter.
4. Put a Fluid Tank in the line as a buffer.

One batch makes 1,000 mB, enough for 200,000 FE of beam. Water Jackets are filled the same way.

## First-contact blasts

The front of a beam explodes when it lands on something it was not touching a moment ago. A steady beam does that once. A chopped beam does it on every pulse.

- Basic beams can just crack stone. Size grows with the cube root of power, so 8 times the power is twice the size.
- Melting very hard blocks such as obsidian and netherite takes a serious machine. Blasting and melting are separate jobs.
- **Longer gaps** make bigger blasts, up to about one second.
- **Wide beams** blast more. **Tightly focused beams** do not explode at all and drill instead.
- Two beams joining in a combiner on the same tick get a blast bonus, and different types get a larger one.

## Parts

| Part | Use |
|---|---|
| Crystal Emitter | Precise, 64 blocks per leg |
| Electric Emitter | Lightning, 14 blocks per leg, chains to nearby mobs and through metal |
| Power Conduit | Carries FE between generators and parts |
| Capacitor | Point it into an emitter. Stores 100,000 FE for one big shot |
| Amplifier | Adds up to 50% power using its own FE |
| Focusing Lens | Sharpest at its set distance, weaker elsewhere |
| Wide Lens | Spreads the beam. Placed before a focusing lens, it gives a sharper point |
| Mirror | Turns the beam 90 degrees |
| Splitter Prism | Half goes straight on, half goes out of the red side |
| Shutter Wheel | Needs a shaft from the side (top or bottom for a flat beam). RPM sets how fast it chops, the tuner sets how long it stays open |
| Cooling Fins | Pull heat from touching parts. Much stronger next to water |
| Cooling Fan | Shaft in the back. Blows through five parts in a line, best over fins |
| Water Jacket | Pipe water in. The water carries heat away from touching parts |
| Plasma Emitter | FE plus 1 mB of fuel per 200 FE. Plasma gas gives explosions, lava gives a short hot cutting beam |
| Sonic Emitter | No FE, power comes from RPM. Pushes mobs and breaks glass |
| Thermal Generator | Makes FE from the heat of touching parts and pushes it into anything beside it |
| Beam Combiner | Merges every beam that enters it and sends it out of the amber side |
| Gate Mirror | A mirror that lets the beam straight through while it has a redstone signal |

A failing part explodes with the energy inside it, so a full capacitor or an overdriven emitter leaves a crater.

Plasma gas: mix redstone, an amethyst shard and 250 mB of water in a heated Create basin.

## Builds to try

- **Sniper:** capacitor, crystal emitter (set to capacitors only), focusing lens set to 32.
- **Cutter:** crystal emitter, focusing lens set to 4, target four blocks from the lens.
- **Factory gun:** emitter, then amplifiers with fins on their sides, then a prism to share the load between two lenses.
- **Bomb:** capacitors around an emitter, no fins, signal left on.
- **Resonator:** build a square loop where a combiner feeds amplifiers, then mirrors lead the beam back into the combiner. Make one corner a gate mirror and feed the combiner from a crystal emitter outside the loop. Power grows every lap. Give the gate a signal to release it all at once. Wait too long and the mirrors melt.

## Not in this version

- Create Aeronautics (Sable) vehicles. Test on the ground for now.
- Ponder scenes, steam as a resource, fuses and missiles.
- Normal Create contraptions are not supported.

## Changing the balance

- `core/PartKind.java`: heat, cooling and storage of every part
- `core/BeamType.java`: range, power and colour of every beam
- `core/Optics.java`: what each part does to a beam

World settings (block melting, explosions, largest blast size, damage) are in `beamworks-server.toml`.
