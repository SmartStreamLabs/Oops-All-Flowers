package nl.gebruiker.oopsallflowers;

import java.util.List;
import net.minecraft.resources.Identifier;
import net.neoforged.neoforge.common.ModConfigSpec;

public final class OopsAllFlowersConfig {
    public static final List<String> DEFAULT_PLANTS = List.of(
            "minecraft:crimson_fungus",
            "minecraft:warped_fungus",
            "minecraft:dandelion",
            "minecraft:poppy",
            "minecraft:blue_orchid",
            "minecraft:allium",
            "minecraft:azure_bluet",
            "minecraft:red_tulip",
            "minecraft:orange_tulip",
            "minecraft:white_tulip",
            "minecraft:pink_tulip",
            "minecraft:cornflower",
            "minecraft:lily_of_the_valley",
            "minecraft:sunflower",
            "minecraft:lilac",
            "minecraft:rose_bush",
            "minecraft:peony",
            "minecraft:bamboo",
            "minecraft:red_mushroom",
            "minecraft:brown_mushroom",
            "minecraft:oak_sapling",
            "minecraft:spruce_sapling",
            "minecraft:birch_sapling",
            "minecraft:jungle_sapling",
            "minecraft:acacia_sapling",
            "minecraft:dark_oak_sapling",
            "minecraft:mangrove_propagule",
            "minecraft:cherry_sapling",
            "minecraft:sweet_berry_bush",
            "minecraft:big_dripleaf"
    );

    private static final ModConfigSpec.Builder BUILDER = new ModConfigSpec.Builder();

    public static final ModConfigSpec.ConfigValue<List<? extends String>> REPLACEABLE_PLANTS = BUILDER
            .comment("Block IDs that the Flower Replacer may replace.")
            .defineListAllowEmpty("replaceablePlants", DEFAULT_PLANTS, () -> "", OopsAllFlowersConfig::isResourceLocation);

    public static final ModConfigSpec.BooleanValue ALLOW_TAG_FALLBACK = BUILDER
            .comment("Allows tagged flowers, saplings, and mushrooms to be replaced even when not listed in replaceablePlants.")
            .define("allowTagFallback", true);

    public static final ModConfigSpec.BooleanValue ALLOW_MODDED_PLANTS = BUILDER
            .comment("Allows non-minecraft namespace plant IDs and tag fallback matches.")
            .define("allowModdedPlants", true);

    public static final ModConfigSpec SPEC = BUILDER.build();

    private OopsAllFlowersConfig() {
    }

    private static boolean isResourceLocation(Object value) {
        if (!(value instanceof String text) || text.isBlank()) {
            return false;
        }

        try {
            Identifier.parse(text);
            return true;
        } catch (IllegalArgumentException exception) {
            return false;
        }
    }
}
