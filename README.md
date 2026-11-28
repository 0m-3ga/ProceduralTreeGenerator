# Procedural Tree Generator

A Java/JavaFX app that grows a tree on screen, one step at a time. Branches split, bend toward the light and thin out as they grow, and leaves unfold on the thinnest twigs. Every tree is generated from a seed, so a tree you like can be reproduced exactly.

## Requirements

- JDK 21
- Internet access on the first run (Gradle downloads JavaFX 21.0.6 and the build plugins)

You don't need to install Gradle. The included wrapper (`gradlew`) handles it.

## Running it

From the project folder:

```bash
./gradlew :desktop:run         # Linux / macOS
.\gradlew.bat :desktop:run     # Windows PowerShell (in cmd, drop the .\)
```

You can also open the project in IntelliJ IDEA and run `HelloApplication`.

A window opens and the tree grows in about three seconds. When it finishes, the animation stops. Controls:

- **R** grows another tree with a new random seed
- **1, 2, 3** switch species (oak, pine, willow) and regrow the same seed
- **Drag the sun** to change where the light comes from. The tree redraws at once, leaning toward it

### Using a seed

Each tree's seed is shown in the top-left corner of the window and in the window title, and is printed to the console:

```
Seed: 1894523318272
```

Pass a seed to get the same first tree every time (pressing **R** always picks a new random seed):

```bash
./gradlew :desktop:run --args="12345"
```

The easiest way to find a tree you like is to try a few seeds (`1`, `2`, `3`, ...) and note the good ones. In IntelliJ, put the seed in the run configuration's **Program arguments** field.

## How it works

The tree starts as a single trunk segment pointing up. A `Timeline` ticks every 60 ms, and each tick does three things:

1. **Grow.** Every growing tip gets one new segment. Segments get shorter (×0.95) and thinner (×0.89) with depth, and their direction wobbles randomly (±8° on the trunk, ±25° on other branches). Sometimes a side branch sprouts at a wide angle. Growth stops at the species' `maxDepth`.
2. **Unfold leaves.** Leaves start at size 0 and grow to full size over several ticks.
3. **Redraw.** The canvas is cleared and every branch and leaf is drawn again.

When no tips are growing and every leaf is full size, the timeline stops.

### Light

Each species has a `lightAttraction` value between 0 and 1. Every new segment is bent toward the light by `lightAttraction × PHOTOTROPISM_STRENGTH`. The light points straight up by default and follows the sun when you drag it (it never tilts more than 50° from vertical, so trees stay on the canvas); branches still never grow downward. With a low value branches sprawl sideways; with a high value they curve upward into a compact crown. Side branches leave the trunk at a wide angle and then curve up over the next few segments.

### Leaves

Leaves only grow on thin branches. A thin segment may get one leaf, sometimes a second on the opposite side, and the end of every twig gets a leaf pointing straight along it. Each leaf is drawn in the species' `leafShape` (lobed for oak, narrow for willow, a needle for pine) in a random shade of its leaf colour, with a midrib and veins. The half of the leaf facing the light is drawn lighter.

### Bark and textures

All textures are drawn in code, so there are no image files. Each branch segment is a trapezoid that narrows to the thickness of the next segment, so the taper is smooth. Thick segments get a darker side, a lighter side facing the light, and a few short bark ridges; thin twigs are drawn as one flat shape. Bark is darker on old wood and lighter on twigs, in the species' `barkHue`, `barkSaturation` and `barkBrightness`. The shading follows the sun, mixed with a fixed light from the upper left so a vertical trunk still has a lit side.

### Seeds

All randomness comes from `GrowthEngine`, which takes a seed and a light direction. The same seed, species and light direction always give the same tree. Branches, leaves and bark use three separate random generators, so changing a leaf or bark setting never changes the branch shape for a given seed. The renderer adds no randomness of its own: it only turns the bark tone each branch was given into more values.

## Project structure

The project has two Gradle modules. `core` has no JavaFX in it, so the same engine can also be used by an Android app.

```
core/src/main/java/org/example/treegrowthsimulation/
├── math/
│   └── Vector2.java         Immutable 2D vector
├── tree/
│   ├── Tree.java            Holds the trunk, branches, growing tips and leaves
│   ├── Branch.java          One segment: start, direction, length, thickness, bark tone
│   ├── Leaf.java            Position, angle, size, shade and growth progress
│   ├── LeafShape.java       Leaf outlines (oval, lobed, narrow, needle), shared by every renderer
│   └── TreeSpecies.java     Per-species settings (see below)
└── simulation/
    └── GrowthEngine.java    Grows branches and leaves; owns the seed and light direction

desktop/src/main/java/org/example/treegrowthsimulation/
├── Launcher.java            Entry point for packaged builds
├── HelloApplication.java    JavaFX window, keys, draggable sun and animation loop
└── rendering/
    └── TreeRenderer.java    Draws textured branches and leaves to the canvas
```

## Customising the tree

### Species settings (`TreeSpecies.java`)

```java
//   segmentLength, initialThickness, lightAttraction, branchingProbability,
//   branchingDecay, maxBranchGenerations, maxTips,
//   sideAngleMin, sideAngleMax, trunkBareSegments, maxDepth,
//   leafSize, leafHue, leafShape,
//   barkHue, barkSaturation, barkBrightness
OAK(30, 40, 0.3, 0.35, 0.985, 4, 60, 65, 115, 12, 40,
        11, 105, LeafShape.LOBED, 28, 0.50, 0.36),
```

| Setting | Effect |
|---|---|
| `segmentLength` | Overall size of the tree |
| `initialThickness` | Trunk thickness; branches scale down from it |
| `lightAttraction` | 0 = sprawling, 1 = upright |
| `branchingProbability` | How often side branches sprout (try 0.2 for sparse, 0.5 for dense) |
| `branchingDecay` | Branching chance is multiplied by this per depth level (1 = no decay; lower = sparser upper crown) |
| `maxBranchGenerations` | How many generations of side branches are allowed (trunk = 0) |
| `maxTips` | Cap on growing tips per tick; stops a lucky seed from growing a huge tree |
| `sideAngleMin`, `sideAngleMax` | Range of angles (degrees) between a side branch and its parent |
| `trunkBareSegments` | How many trunk segments grow before the first side branch (a bare lower trunk) |
| `maxDepth` | How many segments a branch can grow (taller tree) |
| `leafSize` | Full-grown leaf length in pixels |
| `leafHue` | Leaf colour in degrees (120 is pure green; lower is yellower, higher is bluer) |
| `leafShape` | `OVAL`, `LOBED`, `NARROW` or `NEEDLE` (outlines are defined in `LeafShape.java`) |
| `barkHue`, `barkSaturation`, `barkBrightness` | Trunk bark colour (hue in degrees; thinner twigs are drawn lighter) |

### Engine constants (`GrowthEngine.java`)

| Constant | Effect |
|---|---|
| `PHOTOTROPISM_STRENGTH` | Scales how strongly `lightAttraction` bends branches |
| `LEAF_CHANCE` | Chance a thin segment grows leaves; lower for a sparser canopy |
| `SECOND_LEAF_CHANCE` | Chance of a second leaf on the opposite side |
| `LEAF_THICKNESS_RATIO` | Only branches thinner than this fraction of the trunk get leaves |
| `LEAF_GROWTH_PER_UPDATE` | How fast leaves unfold |

For a wider crown, lower `lightAttraction` (for example to 0.3) and, if needed, lower `PHOTOTROPISM_STRENGTH`. While tweaking, keep the seed fixed so you can see what each change does.

## Performance note

Branching is limited by `branchingDecay`, `maxBranchGenerations` and `maxTips`, which gives roughly 350 to 1,500 branches for most seeds, for all three species (the biggest tree in 300 test seeds per species had about 2,100). If a large tree feels slow, lower `LEAF_CHANCE` or `branchingProbability`, or raise `VEIN_MIN_LENGTH` in `TreeRenderer.java` so fewer leaves get veins. A full redraw of a large oak is about 5,500 draw calls (pine and willow about 4,000).

## Adding a species

Add a new constant to the `TreeSpecies` enum with its own values. It gets the next number key automatically (the first constant is **1**, up to **9**).
