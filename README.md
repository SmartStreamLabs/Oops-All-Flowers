# Oops All Flowers

NeoForge 26.1.2 mod that lets regular block placement replace supported plants.

## Features

- Right-click a supported plant with any block item to place that block in the plant's position.
- Handles two-block-tall plants, including sunflower, lilac, rose bush, peony, and big dripleaf.
- Avoids replacing crops, grass blocks, air, and block-entity blocks.
- Checks placement survival before removing the old plant.

## Config

The common config is generated at:

```text
config/oopsallflowers-common.toml
```

Options:

- `replaceablePlants`
- `allowTagFallback`
- `allowModdedPlants`

## Build

```bat
gradlew.bat build
```

The built jar is written to:

```text
build/libs/oopsallflowers-neoforge-26.1.2-1.0.0.jar
```
